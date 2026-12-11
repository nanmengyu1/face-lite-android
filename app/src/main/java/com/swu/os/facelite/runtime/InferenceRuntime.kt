package com.swu.os.facelite.runtime

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Process
import android.os.SystemClock
import android.os.Trace
import com.swu.os.facelite.ipc.FrameRequest
import com.swu.os.facelite.ipc.InferenceCallback
import com.swu.os.facelite.ipc.InferenceErrorCode
import com.swu.os.facelite.ipc.InferenceJson
import com.swu.os.facelite.ipc.LatencyWindow
import com.swu.os.facelite.pipeline.FacePipeline
import com.swu.os.facelite.recognition.EmbeddingStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Collections
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.Semaphore
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class InferenceRuntime(
    private val context: Context,
    private var config: RuntimeSettings,
) : AutoCloseable {
    val configThreadCount: Int
        get() = config.threadCount

    val configQueueCapacity: Int
        get() = config.queueCapacity

    val configInFlightLimit: Int
        get() = config.maxInFlight

    val configEdgeFaceVariant: EdgeFaceModelVariant
        get() = config.edgeFaceVariant

    val configBackpressurePolicy: BackpressurePolicy
        get() = config.backpressurePolicy

    val configAdaptiveThresholdMs: Int
        get() = config.adaptiveLatencyThresholdMs

    private val appContext = context.applicationContext
    private val store = EmbeddingStore(appContext)
    private val permits = Semaphore(config.maxInFlight)
    private val processed = AtomicLong()
    private val failed = AtomicLong()
    private val dropped = AtomicLong()
    private val cancelled = ConcurrentHashMap.newKeySet<Long>()
    private val latency = LatencyWindow()
    private val pipelinePools = Collections.synchronizedList(ArrayList<FacePipeline>())
    private val threadPipelines = ThreadLocal<FacePipeline>()
    private val threadCounter = AtomicInteger()
    private var executor = createExecutor(config)

    fun submit(
        request: FrameRequest,
        serviceReceivedNs: Long,
        callback: InferenceCallback,
    ): Boolean {
        if (!permits.tryAcquire()) {
            dropped.incrementAndGet()
            callback.onError(
                request.requestId,
                InferenceErrorCode.SERVICE_REJECTED,
                "Service in-flight limit reached",
            )
            return false
        }
        return try {
            executor.execute {
                try {
                    if (cancelled.remove(request.requestId)) {
                        callback.onError(
                            request.requestId,
                            InferenceErrorCode.REQUEST_CANCELLED,
                            "Request cancelled before inference",
                        )
                        return@execute
                    }
                    processFrame(request, serviceReceivedNs, callback)
                } finally {
                    permits.release()
                }
            }
            true
        } catch (_: RejectedExecutionException) {
            permits.release()
            dropped.incrementAndGet()
            callback.onError(
                request.requestId,
                InferenceErrorCode.SERVICE_REJECTED,
                "Inference queue is full",
            )
            false
        }
    }

    fun cancel(requestId: Long) {
        cancelled.add(requestId)
    }

    fun templateNamesJson(): String =
        JSONArray(store.names()).toString()

    fun deleteTemplate(name: String): Boolean {
        store.delete(name)
        return name !in store.names()
    }

    fun statusJson(): String {
        val latencySnapshot = latency.snapshot()
        return JSONObject().apply {
            put("servicePid", Process.myPid())
            put("serviceTid", Process.myTid())
            put("threadCount", config.threadCount)
            put("queueCapacity", config.queueCapacity)
            put("inFlightLimit", config.maxInFlight)
            put("edgeFaceVariant", config.edgeFaceVariant.name)
            put("backpressurePolicy", config.backpressurePolicy.name)
            put("adaptiveLatencyThresholdMs", config.adaptiveLatencyThresholdMs)
            put("availablePermits", permits.availablePermits())
            put("activeWorkers", executor.activeCount)
            put("queueSize", executor.queue.size)
            put("processedFrames", processed.get())
            put("failedTasks", failed.get())
            put("droppedTasks", dropped.get())
            put("inferenceAverageMs", latencySnapshot.averageMs)
            put("inferenceP50Ms", latencySnapshot.p50Ms)
            put("inferenceP95Ms", latencySnapshot.p95Ms)
        }.toString()
    }

    private fun processFrame(
        request: FrameRequest,
        serviceReceivedNs: Long,
        callback: InferenceCallback,
    ) {
        val inferenceStartedNs = SystemClock.elapsedRealtimeNanos()
        Trace.beginSection("FaceLite.service.decode")
        val bitmap = try {
            BitmapFactory.decodeByteArray(request.jpegData, 0, request.jpegData.size)
        } catch (_: Throwable) {
            null
        } finally {
            Trace.endSection()
        }
        if (bitmap == null) {
            failed.incrementAndGet()
            callback.onError(request.requestId, InferenceErrorCode.BAD_IMAGE, "Cannot decode JPEG frame")
            return
        }

        try {
            val pipeline = pipeline()
            Trace.beginSection("FaceLite.inference")
            val result = try {
                pipeline.process(
                    bitmap = bitmap,
                    runHeavyStage = request.runHeavyStage,
                    recognize = request.recognize,
                    registrationName = request.registrationName,
                )
            } finally {
                Trace.endSection()
            }
            val inferenceFinishedNs = SystemClock.elapsedRealtimeNanos()
            val response = InferenceJson.resultFromPipeline(
                request = request,
                result = result,
                serviceReceivedNs = serviceReceivedNs,
                inferenceStartedNs = inferenceStartedNs,
                inferenceFinishedNs = inferenceFinishedNs,
                resultSentNs = SystemClock.elapsedRealtimeNanos(),
            ).copy(
                modelVariant = config.edgeFaceVariant.name,
                modelSizeBytes = currentModelSizeBytes(),
            )
            processed.incrementAndGet()
            latency.add(result.heavyStageMs.takeIf { it > 0 } ?: result.detectionMs)
            Trace.beginSection("FaceLite.binder.result")
            try {
                callback.onResult(response)
            } finally {
                Trace.endSection()
            }
        } catch (error: Throwable) {
            failed.incrementAndGet()
            callback.onError(
                request.requestId,
                InferenceErrorCode.INFERENCE_FAILED,
                error.message ?: error.javaClass.simpleName,
            )
        } finally {
            bitmap.recycle()
        }
    }

    private fun pipeline(): FacePipeline {
        threadPipelines.get()?.let { return it }
        val created = FacePipeline(
            context = appContext,
            edgeFaceModelAssetPath = config.edgeFaceVariant.assetPath,
        )
        pipelinePools += created
        threadPipelines.set(created)
        return created
    }

    private fun currentModelSizeBytes(): Long =
        File(appContext.filesDir, File(config.edgeFaceVariant.assetPath).name)
            .takeIf { it.exists() }
            ?.length()
            ?: 0L

    private fun createExecutor(settings: RuntimeSettings): ThreadPoolExecutor {
        val factory = ThreadFactory { runnable ->
            Thread(runnable, "InferenceWorker-${threadCounter.incrementAndGet()}")
        }
        return ThreadPoolExecutor(
            settings.threadCount,
            settings.threadCount,
            0L,
            TimeUnit.MILLISECONDS,
            ArrayBlockingQueue(settings.queueCapacity),
            factory,
            ThreadPoolExecutor.AbortPolicy(),
        )
    }

    override fun close() {
        val oldExecutor = executor
        oldExecutor.shutdown()
        Thread({
            var terminated = runCatching {
                oldExecutor.awaitTermination(10, TimeUnit.SECONDS)
            }.getOrDefault(false)
            if (!terminated) {
                runCatching { oldExecutor.shutdownNow() }
                terminated = runCatching {
                    oldExecutor.awaitTermination(5, TimeUnit.SECONDS)
                }.getOrDefault(false)
            }
            if (terminated) {
                synchronized(pipelinePools) {
                    pipelinePools.forEach { runCatching { it.close() } }
                    pipelinePools.clear()
                }
            }
        }, "InferenceRuntimeShutdown").apply { isDaemon = true }.start()
    }
}

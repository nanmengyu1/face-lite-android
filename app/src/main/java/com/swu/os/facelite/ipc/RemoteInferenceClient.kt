package com.swu.os.facelite.ipc

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.RemoteException
import android.os.SystemClock
import android.os.Trace
import com.swu.os.facelite.runtime.RuntimeMode
import com.swu.os.facelite.runtime.RuntimeSettings
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicInteger

class RemoteInferenceClient(
    context: Context,
    private val settings: RuntimeSettings,
    private val stateListener: (Boolean, String) -> Unit,
) : InferenceClient {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val timeoutHandler = Handler(Looper.getMainLooper())
    private val clientPermits = Semaphore(settings.maxInFlight)
    private val clientInFlight = AtomicInteger()
    private val outstanding = ConcurrentHashMap<Long, InferenceCallback>()
    private val ipcLatency = LatencyWindow()

    @Volatile
    private var service: IInferenceService? = null

    @Volatile
    private var connected = false

    @Volatile
    private var closed = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (closed) return
            val remote = IInferenceService.Stub.asInterface(binder)
            service = remote
            connected = try {
                remote.reconfigure(
                    settings.threadCount,
                    settings.queueCapacity,
                    settings.maxInFlight,
                    settings.edgeFaceVariant.name,
                    settings.backpressurePolicy.name,
                    settings.adaptiveLatencyThresholdMs,
                )
            } catch (_: RemoteException) {
                false
            }
            if (connected) {
                runCatching {
                    binder?.linkToDeath(
                        { failOutstanding("Inference service died") },
                        0,
                    )
                }
                stateListener(true, "推理服务已连接")
            } else {
                stateListener(false, "推理服务连接失败")
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            connected = false
            service = null
            failOutstanding("Inference service disconnected")
            stateListener(false, "推理服务已断开，正在重连")
            scheduleReconnect()
        }
    }

    init {
        bind()
    }

    private fun bind() {
        if (closed) return
        val intent = Intent(appContext, InferenceService::class.java)
        val accepted = runCatching {
            appContext.bindService(intent, connection, Context.BIND_AUTO_CREATE)
        }.getOrDefault(false)
        if (!accepted) {
            failOutstanding("Unable to bind inference service")
            stateListener(false, "无法连接推理服务")
            scheduleReconnect()
        }
    }

    private fun scheduleReconnect() {
        if (closed) return
        service = null
        mainHandler.postDelayed({
            if (!closed && !connected) bind()
        }, RECONNECT_DELAY_MS)
    }

    override fun submitFrame(request: FrameRequest, callback: InferenceCallback): Boolean {
        val remote = service
        if (!connected || remote == null) {
            callback.onError(
                request.requestId,
                InferenceErrorCode.CLIENT_DISCONNECTED,
                "Inference service is not connected",
            )
            return false
        }
        if (request.jpegData.size > MAX_BINDER_PAYLOAD_BYTES) {
            callback.onError(
                request.requestId,
                InferenceErrorCode.BAD_IMAGE,
                "JPEG frame exceeds safe Binder payload size",
            )
            return false
        }
        if (!clientPermits.tryAcquire()) {
            callback.onError(
                request.requestId,
                InferenceErrorCode.CLIENT_BACKPRESSURE,
                "Client in-flight limit reached",
            )
            return false
        }

        clientInFlight.incrementAndGet()
        outstanding[request.requestId] = callback
        val remoteCallback = object : IInferenceCallback.Stub() {
            override fun onResult(resultJson: String) {
                finish(request.requestId)
                val result = try {
                    InferenceJson.decodeResult(resultJson).copy(clientPid = Process.myPid()).receivedNow()
                } catch (error: Throwable) {
                    callback.onError(
                        request.requestId,
                        InferenceErrorCode.INFERENCE_FAILED,
                        "Invalid result from inference service: ${error.message}",
                    )
                    return
                }
                ipcLatency.add(result.ipcMs)
                callback.onResult(result)
            }

            override fun onError(
                requestId: Long,
                errorCode: Int,
                message: String,
            ) {
                finish(requestId)
                callback.onError(requestId, errorCode, message)
            }
        }

        val timeout = Runnable {
            if (outstanding.remove(request.requestId) != null) {
                releaseRequestSlot()
                callback.onError(
                    request.requestId,
                    InferenceErrorCode.REQUEST_TIMEOUT,
                    "Inference request timed out",
                )
            }
        }
        timeoutHandler.postDelayed(timeout, REQUEST_TIMEOUT_MS)
        val binderSentNs = SystemClock.elapsedRealtimeNanos()

        return try {
            Trace.beginSection("FaceLite.binder.submit")
            try {
                remote.submitFrame(
                    request.requestId,
                    request.jpegData,
                    request.runHeavyStage,
                    request.recognize,
                    request.registrationName,
                    request.ownerAccountId,
                    request.frameArrivedNs,
                    binderSentNs,
                    remoteCallback,
                )
            } finally {
                Trace.endSection()
            }
            true
        } catch (error: RemoteException) {
            timeoutHandler.removeCallbacks(timeout)
            finish(request.requestId)
            callback.onError(
                request.requestId,
                InferenceErrorCode.CLIENT_DISCONNECTED,
                error.message ?: "IPC call failed",
            )
            false
        }
    }

    override fun templateNames(ownerAccountId: String): List<String> {
        val remote = service ?: return emptyList()
        return try {
            val array = JSONArray(remote.listTemplateNamesJson(ownerAccountId))
            List(array.length()) { index -> array.getString(index) }
        } catch (_: RemoteException) {
            emptyList()
        }
    }

    override fun deleteTemplate(ownerAccountId: String, name: String): Boolean = try {
        service?.deleteTemplate(ownerAccountId, name) ?: false
    } catch (_: RemoteException) {
        false
    }

    override fun statusJson(): String {
        val remoteStatus = runCatching {
            service?.getStatusJson()
        }.getOrNull()
        val value = remoteStatus?.let(::JSONObject) ?: JSONObject()
        val latencySnapshot = ipcLatency.snapshot()
        return value.apply {
            put("mode", RuntimeMode.DUAL_PROCESS.name)
            put("serviceConnected", connected)
            put("clientPid", Process.myPid())
            put("clientInFlight", clientInFlight.get())
            put("ipcAverageMs", latencySnapshot.averageMs)
            put("ipcP50Ms", latencySnapshot.p50Ms)
            put("ipcP95Ms", latencySnapshot.p95Ms)
        }.toString()
    }

    private fun finish(requestId: Long) {
        if (outstanding.remove(requestId) != null) releaseRequestSlot()
    }

    private fun releaseRequestSlot() {
        clientInFlight.updateAndGet { value -> (value - 1).coerceAtLeast(0) }
        clientPermits.release()
    }

    private fun failOutstanding(message: String) {
        val callbacks = outstanding.entries.toList()
        outstanding.clear()
        callbacks.forEach { (requestId, callback) ->
            releaseRequestSlot()
            callback.onError(requestId, InferenceErrorCode.CLIENT_DISCONNECTED, message)
        }
    }

    override fun close() {
        closed = true
        timeoutHandler.removeCallbacksAndMessages(null)
        mainHandler.removeCallbacksAndMessages(null)
        failOutstanding("Inference client closed")
        runCatching { appContext.unbindService(connection) }
        service = null
        connected = false
    }

    companion object {
        private const val MAX_BINDER_PAYLOAD_BYTES = 900 * 1024
        private const val REQUEST_TIMEOUT_MS = 8_000L
        private const val RECONNECT_DELAY_MS = 1_000L
    }
}

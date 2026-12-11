package com.swu.os.facelite.ipc

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.SystemClock
import android.os.Trace
import com.swu.os.facelite.runtime.InferenceRuntime
import com.swu.os.facelite.runtime.BackpressurePolicy
import com.swu.os.facelite.runtime.EdgeFaceModelVariant
import com.swu.os.facelite.runtime.RuntimeSettings

class InferenceService : Service() {
    private val settingsLock = Any()

    @Volatile
    private lateinit var runtime: InferenceRuntime

    private val binder = object : IInferenceService.Stub() {
        override fun submitFrame(
            requestId: Long,
            jpegData: ByteArray,
            runHeavyStage: Boolean,
            recognize: Boolean,
            registrationName: String?,
            frameArrivedNs: Long,
            binderSentNs: Long,
            callback: IInferenceCallback,
        ) {
            val serviceReceivedNs = SystemClock.elapsedRealtimeNanos()
            Trace.beginSection("FaceLite.binder.receive")
            try {
                runtime.submit(
                    request = FrameRequest(
                        requestId = requestId,
                        jpegData = jpegData,
                        runHeavyStage = runHeavyStage,
                        recognize = recognize,
                        registrationName = registrationName,
                        frameArrivedNs = frameArrivedNs,
                        binderSentNs = binderSentNs,
                    ),
                    serviceReceivedNs = serviceReceivedNs,
                    callback = InferenceCallback(
                        onResult = { result ->
                            runCatching { callback.onResult(InferenceJson.encodeResult(result)) }
                        },
                        onError = { id, code, message ->
                            runCatching { callback.onError(id, code, message) }
                        },
                    ),
                )
            } finally {
                Trace.endSection()
            }
        }

        override fun cancel(requestId: Long) {
            runtime.cancel(requestId)
        }

        override fun getStatusJson(): String = runtime.statusJson()

        override fun listTemplateNamesJson(): String = runtime.templateNamesJson()

        override fun deleteTemplate(name: String): Boolean = runtime.deleteTemplate(name)

        override fun reconfigure(
            threadCount: Int,
            queueCapacity: Int,
            inFlightLimit: Int,
            edgeFaceVariant: String,
            backpressurePolicy: String,
            adaptiveLatencyThresholdMs: Int,
        ): Boolean {
            val normalized = runCatching {
                RuntimeSettings(
                    threadCount = threadCount,
                    queueCapacity = queueCapacity,
                    maxInFlight = inFlightLimit,
                    edgeFaceVariant = EdgeFaceModelVariant.valueOf(edgeFaceVariant),
                    backpressurePolicy = BackpressurePolicy.valueOf(backpressurePolicy),
                    adaptiveLatencyThresholdMs = adaptiveLatencyThresholdMs,
                ).normalized()
            }.getOrNull() ?: return false
            synchronized(settingsLock) {
                val oldRuntime = runtime
                if (
                    normalized.threadCount == oldRuntime.configThreadCount &&
                    normalized.queueCapacity == oldRuntime.configQueueCapacity &&
                    normalized.maxInFlight == oldRuntime.configInFlightLimit &&
                    normalized.edgeFaceVariant == oldRuntime.configEdgeFaceVariant &&
                    normalized.backpressurePolicy == oldRuntime.configBackpressurePolicy &&
                    normalized.adaptiveLatencyThresholdMs == oldRuntime.configAdaptiveThresholdMs
                ) {
                    return true
                }
                runtime = InferenceRuntime(applicationContext, normalized)
                oldRuntime.close()
            }
            return true
        }
    }

    override fun onCreate() {
        super.onCreate()
        runtime = InferenceRuntime(this, RuntimeSettings())
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        runtime.close()
        super.onDestroy()
    }
}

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
            ownerAccountId: String,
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
                        ownerAccountId = ownerAccountId,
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

        override fun listTemplateNamesJson(ownerAccountId: String): String =
            runtime.templateNamesJson(ownerAccountId)

        override fun deleteTemplate(ownerAccountId: String, name: String): Boolean =
            runtime.deleteTemplate(ownerAccountId, name)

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
                if (normalized.sameInferenceConfiguration(oldRuntime.activeConfiguration)) {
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

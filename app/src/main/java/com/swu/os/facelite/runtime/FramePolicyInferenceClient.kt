package com.swu.os.facelite.runtime

import com.swu.os.facelite.ipc.FrameRequest
import com.swu.os.facelite.ipc.InferenceCallback
import com.swu.os.facelite.ipc.InferenceClient
import com.swu.os.facelite.ipc.InferenceErrorCode
import com.swu.os.facelite.ipc.InferenceResponse
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class FramePolicyInferenceClient(
    private val delegate: InferenceClient,
    private val settings: RuntimeSettings,
) : InferenceClient {
    private val pending = PendingFrameBuffer()
    private val lastEndToEndMs = AtomicLong(0L)
    private val drainLock = Any()

    override fun submitFrame(request: FrameRequest, callback: InferenceCallback): Boolean =
        submitInternal(request, callback)

    private fun submitInternal(
        request: FrameRequest,
        callback: InferenceCallback,
        allowBuffering: Boolean = true,
    ): Boolean {
        val buffered = AtomicBoolean(false)
        val wrapped = InferenceCallback(
            onResult = { result ->
                lastEndToEndMs.set(result.endToEndMs)
                callback.onResult(annotate(result))
                drainPending()
            },
            onError = { requestId, errorCode, message ->
                if (
                    allowBuffering &&
                    errorCode == InferenceErrorCode.CLIENT_BACKPRESSURE &&
                    shouldCoalesce()
                ) {
                    buffered.set(true)
                    pending.offer(request, callback)?.let { previous ->
                        previous.callback.onError(
                            previous.request.requestId,
                            InferenceErrorCode.FRAME_COALESCED,
                            "Superseded by a newer frame",
                        )
                    }
                } else {
                    callback.onError(requestId, errorCode, message)
                    drainPending()
                }
            },
        )
        val accepted = delegate.submitFrame(request, wrapped)
        return accepted || buffered.get()
    }

    private fun drainPending() {
        synchronized(drainLock) {
            val next = pending.poll() ?: return
            submitInternal(next.request, next.callback, allowBuffering = false)
        }
    }

    private fun shouldCoalesce(): Boolean = when (settings.backpressurePolicy) {
        BackpressurePolicy.BOUNDED_QUEUE -> false
        BackpressurePolicy.LATEST_ONLY -> true
        BackpressurePolicy.ADAPTIVE ->
            lastEndToEndMs.get() >= settings.adaptiveLatencyThresholdMs
    }

    private fun annotate(result: InferenceResponse): InferenceResponse = result.copy(
        modelVariant = settings.edgeFaceVariant.name,
        backpressurePolicy = settings.backpressurePolicy.name,
        coalescedFrames = pending.coalescedCount(),
        pendingFramePresent = pending.isPresent(),
        oldestPendingAgeMs = pending.oldestPendingAgeMs(),
    )

    override fun templateNames(): List<String> = delegate.templateNames()

    override fun deleteTemplate(name: String): Boolean = delegate.deleteTemplate(name)

    override fun statusJson(): String {
        val value = runCatching { JSONObject(delegate.statusJson()) }.getOrDefault(JSONObject())
        return value.apply {
            put("modelVariant", settings.edgeFaceVariant.name)
            put("backpressurePolicy", settings.backpressurePolicy.name)
            put("adaptiveLatencyThresholdMs", settings.adaptiveLatencyThresholdMs)
            put("coalescedFrames", pending.coalescedCount())
            put("pendingFramePresent", pending.isPresent())
            put("oldestPendingAgeMs", pending.oldestPendingAgeMs())
            put("lastEndToEndMs", lastEndToEndMs.get())
        }.toString()
    }

    override fun close() {
        pending.clear()?.callback?.onError(
            0L,
            InferenceErrorCode.REQUEST_CANCELLED,
            "Inference client closed with a pending frame",
        )
        delegate.close()
    }
}

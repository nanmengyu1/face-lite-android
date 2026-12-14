package com.swu.os.facelite.runtime

import android.os.SystemClock
import com.swu.os.facelite.ipc.FrameRequest
import com.swu.os.facelite.ipc.InferenceCallback
import com.swu.os.facelite.ipc.InferenceClient
import com.swu.os.facelite.ipc.InferenceErrorCode
import com.swu.os.facelite.ipc.InferenceResponse
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicLong

class FramePolicyInferenceClient(
    private val delegate: InferenceClient,
    private val settings: RuntimeSettings,
) : InferenceClient {
    private data class Pending(val request: FrameRequest, val callback: InferenceCallback)

    private val lock = Any()
    private val lastEndToEndMs = AtomicLong()
    private var pending: Pending? = null
    private var pendingSinceNs = 0L
    private var coalesced = 0L

    override fun submitFrame(request: FrameRequest, callback: InferenceCallback): Boolean =
        submit(request, callback, allowBuffering = true)

    private fun submit(
        request: FrameRequest,
        callback: InferenceCallback,
        allowBuffering: Boolean,
    ): Boolean {
        var buffered = false
        val wrapped = InferenceCallback(
            onResult = { result ->
                lastEndToEndMs.set(result.endToEndMs)
                callback.onResult(annotate(result))
                drain()
            },
            onError = { requestId, code, message ->
                if (
                    allowBuffering &&
                    code == InferenceErrorCode.CLIENT_BACKPRESSURE &&
                    shouldCoalesce()
                ) {
                    buffered = true
                    saveLatest(Pending(request, callback))?.let { previous ->
                        previous.callback.onError(
                            previous.request.requestId,
                            InferenceErrorCode.FRAME_COALESCED,
                            "Superseded by a newer frame",
                        )
                    }
                } else {
                    callback.onError(requestId, code, message)
                    drain()
                }
            },
        )
        return delegate.submitFrame(request, wrapped) || buffered
    }

    private fun saveLatest(value: Pending): Pending? = synchronized(lock) {
        pending.also {
            pending = value
            pendingSinceNs = value.request.frameArrivedNs.takeIf { it > 0L }
                ?: SystemClock.elapsedRealtimeNanos()
            if (it != null) coalesced++
        }
    }

    private fun takeLatest(): Pending? = synchronized(lock) {
        pending.also {
            pending = null
            pendingSinceNs = 0L
        }
    }

    private fun drain() {
        takeLatest()?.let { next ->
            submit(next.request, next.callback, allowBuffering = false)
        }
    }

    private fun shouldCoalesce(): Boolean = when (settings.backpressurePolicy) {
        BackpressurePolicy.BOUNDED_QUEUE -> false
        BackpressurePolicy.LATEST_ONLY -> true
        BackpressurePolicy.ADAPTIVE ->
            lastEndToEndMs.get() >= settings.adaptiveLatencyThresholdMs
    }

    private fun annotate(result: InferenceResponse): InferenceResponse = synchronized(lock) {
        result.copy(
            modelVariant = settings.edgeFaceVariant.name,
            backpressurePolicy = settings.backpressurePolicy.name,
            coalescedFrames = coalesced,
            pendingFramePresent = pending != null,
            oldestPendingAgeMs = if (pending != null) {
                (SystemClock.elapsedRealtimeNanos() - pendingSinceNs).coerceAtLeast(0L) / 1_000_000L
            } else {
                0L
            },
        )
    }

    override fun templateNames(ownerAccountId: String): List<String> =
        delegate.templateNames(ownerAccountId)

    override fun deleteTemplate(ownerAccountId: String, name: String): Boolean =
        delegate.deleteTemplate(ownerAccountId, name)

    override fun statusJson(): String {
        val value = runCatching { JSONObject(delegate.statusJson()) }.getOrDefault(JSONObject())
        return synchronized(lock) {
            value.apply {
                put("modelVariant", settings.edgeFaceVariant.name)
                put("backpressurePolicy", settings.backpressurePolicy.name)
                put("adaptiveLatencyThresholdMs", settings.adaptiveLatencyThresholdMs)
                put("coalescedFrames", coalesced)
                put("pendingFramePresent", pending != null)
                put("oldestPendingAgeMs", if (pending != null) {
                    (SystemClock.elapsedRealtimeNanos() - pendingSinceNs).coerceAtLeast(0L) / 1_000_000L
                } else {
                    0L
                })
                put("lastEndToEndMs", lastEndToEndMs.get())
            }.toString()
        }
    }

    override fun close() {
        takeLatest()?.callback?.onError(
            0L,
            InferenceErrorCode.REQUEST_CANCELLED,
            "Inference client closed with a pending frame",
        )
        delegate.close()
    }
}

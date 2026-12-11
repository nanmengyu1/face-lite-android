package com.swu.os.facelite.runtime

import android.os.SystemClock
import com.swu.os.facelite.ipc.FrameRequest
import com.swu.os.facelite.ipc.InferenceCallback
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

data class PendingFrame(
    val request: FrameRequest,
    val callback: InferenceCallback,
)

class PendingFrameBuffer {
    private val pending = AtomicReference<PendingFrame?>()
    private val pendingSinceNs = AtomicLong(0L)
    private val coalesced = AtomicLong(0L)

    fun offer(request: FrameRequest, callback: InferenceCallback): PendingFrame? {
        val previous = pending.getAndSet(PendingFrame(request, callback))
        pendingSinceNs.set(request.frameArrivedNs.takeIf { it > 0 } ?: SystemClock.elapsedRealtimeNanos())
        if (previous != null) coalesced.incrementAndGet()
        return previous
    }

    fun poll(): PendingFrame? {
        val value = pending.getAndSet(null)
        pendingSinceNs.set(0L)
        return value
    }

    fun clear(): PendingFrame? {
        pendingSinceNs.set(0L)
        return pending.getAndSet(null)
    }

    fun isPresent(): Boolean = pending.get() != null

    fun coalescedCount(): Long = coalesced.get()

    fun oldestPendingAgeMs(): Long {
        val since = pendingSinceNs.get()
        return if (since > 0L && isPresent()) {
            ((SystemClock.elapsedRealtimeNanos() - since).coerceAtLeast(0L)) / 1_000_000L
        } else {
            0L
        }
    }
}

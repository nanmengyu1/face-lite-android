package com.swu.os.facelite.ipc

import android.content.Context
import android.os.Process
import android.os.SystemClock
import com.swu.os.facelite.runtime.InferenceRuntime
import com.swu.os.facelite.runtime.RuntimeMode
import com.swu.os.facelite.runtime.RuntimeSettings
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicInteger

class LocalInferenceClient(
    context: Context,
    private val settings: RuntimeSettings,
) : InferenceClient {
    private val runtime = InferenceRuntime(context, settings)
    private val clientPermits = Semaphore(settings.maxInFlight)
    private val clientInFlight = AtomicInteger()
    private val ipcLatency = LatencyWindow()

    override fun submitFrame(request: FrameRequest, callback: InferenceCallback): Boolean {
        if (!clientPermits.tryAcquire()) {
            callback.onError(
                request.requestId,
                InferenceErrorCode.CLIENT_BACKPRESSURE,
                "Client in-flight limit reached",
            )
            return false
        }
        clientInFlight.incrementAndGet()
        val serviceReceivedNs = SystemClock.elapsedRealtimeNanos()
        val localRequest = request.copy(binderSentNs = serviceReceivedNs)
        val accepted = runtime.submit(
            request = localRequest,
            serviceReceivedNs = serviceReceivedNs,
            callback = InferenceCallback(
                onResult = { result ->
                    clientInFlight.decrementAndGet()
                    clientPermits.release()
                    val received = result.copy(clientPid = Process.myPid()).receivedNow()
                    ipcLatency.add(received.ipcMs)
                    callback.onResult(received)
                },
                onError = { requestId, code, message ->
                    clientInFlight.decrementAndGet()
                    clientPermits.release()
                    callback.onError(requestId, code, message)
                },
            ),
        )
        return accepted
    }

    override fun templateNames(ownerAccountId: String): List<String> {
        val array = JSONArray(runtime.templateNamesJson(ownerAccountId))
        return List(array.length()) { index -> array.getString(index) }
    }

    override fun deleteTemplate(ownerAccountId: String, name: String): Boolean =
        runtime.deleteTemplate(ownerAccountId, name)

    override fun statusJson(): String {
        val serviceStatus = JSONObject(runtime.statusJson())
        val latencySnapshot = ipcLatency.snapshot()
        return serviceStatus.apply {
            put("mode", RuntimeMode.SINGLE_PROCESS.name)
            put("serviceConnected", true)
            put("clientPid", Process.myPid())
            put("clientInFlight", clientInFlight.get())
            put("ipcAverageMs", latencySnapshot.averageMs)
            put("ipcP50Ms", latencySnapshot.p50Ms)
            put("ipcP95Ms", latencySnapshot.p95Ms)
        }.toString()
    }

    override fun close() {
        runtime.close()
    }
}

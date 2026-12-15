package com.swu.os.facelite.ipc

import android.os.SystemClock
import com.swu.os.facelite.detection.FaceDetection
import com.swu.os.facelite.pipeline.PipelineResult
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentLinkedQueue

data class FrameRequest(
    val requestId: Long,
    val jpegData: ByteArray,
    val runHeavyStage: Boolean,
    val recognize: Boolean,
    val registrationName: String?,
    val ownerAccountId: String,
    val frameArrivedNs: Long,
    val binderSentNs: Long = 0L,
)

data class InferenceResponse(
    val requestId: Long,
    val imageWidth: Int,
    val imageHeight: Int,
    val faces: List<FaceDetection>,
    val faceLabels: List<String> = emptyList(),
    val livenessRealProbability: Float?,
    val livenessClassIndex: Int?,
    val livenessStable: Boolean?,
    val identityName: String?,
    val identitySimilarity: Float?,
    val registeredName: String?,
    val enrollmentQualityScore: Int? = null,
    val registrationRejected: Boolean = false,
    val detectionMs: Long,
    val livenessMs: Long,
    val recognitionMs: Long,
    val heavyStageMs: Long,
    val clientPid: Int,
    val servicePid: Int,
    val workerTid: Long,
    val frameArrivedNs: Long,
    val binderSentNs: Long,
    val serviceReceivedNs: Long,
    val inferenceStartedNs: Long,
    val inferenceFinishedNs: Long,
    val resultSentNs: Long,
    val resultReceivedNs: Long = 0L,
    val errorCode: Int = 0,
    val errorMessage: String = "",
    val modelVariant: String = "",
    val modelSizeBytes: Long = 0L,
    val backpressurePolicy: String = "",
    val coalescedFrames: Long = 0L,
    val pendingFramePresent: Boolean = false,
    val oldestPendingAgeMs: Long = 0L,
) {
    val endToEndMs: Long
        get() = if (resultReceivedNs > 0 && frameArrivedNs > 0) {
            (resultReceivedNs - frameArrivedNs) / 1_000_000L
        } else {
            0L
        }

    val ipcOutboundMs: Long
        get() = if (binderSentNs > 0 && serviceReceivedNs > 0) {
            (serviceReceivedNs - binderSentNs) / 1_000_000L
        } else {
            0L
        }

    val ipcReturnMs: Long
        get() = if (resultSentNs > 0 && resultReceivedNs > 0) {
            (resultReceivedNs - resultSentNs) / 1_000_000L
        } else {
            0L
        }

    val ipcMs: Long
        get() = ipcOutboundMs + ipcReturnMs

    fun receivedNow(): InferenceResponse = copy(resultReceivedNs = SystemClock.elapsedRealtimeNanos())
}

data class InferenceCallback(
    val onResult: (InferenceResponse) -> Unit,
    val onError: (Long, Int, String) -> Unit,
)

object InferenceErrorCode {
    const val CLIENT_DISCONNECTED = 1
    const val CLIENT_BACKPRESSURE = 2
    const val SERVICE_REJECTED = 3
    const val BAD_IMAGE = 4
    const val INFERENCE_FAILED = 5
    const val REQUEST_TIMEOUT = 6
    const val REQUEST_CANCELLED = 7
    const val INVALID_CONFIGURATION = 8
    const val FRAME_COALESCED = 9
}

class LatencyWindow(private val capacity: Int = 128) {
    private val samples = ConcurrentLinkedQueue<Long>()

    fun add(valueMs: Long) {
        if (valueMs < 0) return
        samples.add(valueMs)
        while (samples.size > capacity) samples.poll()
    }

    fun snapshot(): LatencySnapshot {
        val sorted = samples.toList().sorted()
        if (sorted.isEmpty()) return LatencySnapshot(0L, 0L, 0L)
        val average = sorted.average().toLong()
        return LatencySnapshot(
            averageMs = average,
            p50Ms = percentile(sorted, 0.50),
            p95Ms = percentile(sorted, 0.95),
        )
    }

    private fun percentile(sorted: List<Long>, fraction: Double): Long {
        val index = ((sorted.lastIndex) * fraction).toInt().coerceIn(0, sorted.lastIndex)
        return sorted[index]
    }
}

data class LatencySnapshot(
    val averageMs: Long,
    val p50Ms: Long,
    val p95Ms: Long,
)

object InferenceJson {
    fun encodeResult(result: InferenceResponse): String = JSONObject().apply {
        put("requestId", result.requestId)
        put("imageWidth", result.imageWidth)
        put("imageHeight", result.imageHeight)
        put("faces", JSONArray().apply {
            result.faces.forEach { face ->
                put(JSONObject().apply {
                    put("left", face.left)
                    put("top", face.top)
                    put("right", face.right)
                    put("bottom", face.bottom)
                    put("score", face.score)
                    put("landmarks", JSONArray().apply {
                        face.landmarks.forEach(::put)
                    })
                })
            }
        })
        put("faceLabels", JSONArray().apply {
            result.faceLabels.forEach(::put)
        })
        putNullable("livenessRealProbability", result.livenessRealProbability)
        putNullable("livenessClassIndex", result.livenessClassIndex)
        putNullable("livenessStable", result.livenessStable)
        putNullable("identityName", result.identityName)
        putNullable("identitySimilarity", result.identitySimilarity)
        putNullable("registeredName", result.registeredName)
        putNullable("enrollmentQualityScore", result.enrollmentQualityScore)
        put("registrationRejected", result.registrationRejected)
        put("detectionMs", result.detectionMs)
        put("livenessMs", result.livenessMs)
        put("recognitionMs", result.recognitionMs)
        put("heavyStageMs", result.heavyStageMs)
        put("clientPid", result.clientPid)
        put("servicePid", result.servicePid)
        put("workerTid", result.workerTid)
        put("frameArrivedNs", result.frameArrivedNs)
        put("binderSentNs", result.binderSentNs)
        put("serviceReceivedNs", result.serviceReceivedNs)
        put("inferenceStartedNs", result.inferenceStartedNs)
        put("inferenceFinishedNs", result.inferenceFinishedNs)
        put("resultSentNs", result.resultSentNs)
        put("modelVariant", result.modelVariant)
        put("modelSizeBytes", result.modelSizeBytes)
        put("backpressurePolicy", result.backpressurePolicy)
        put("coalescedFrames", result.coalescedFrames)
        put("pendingFramePresent", result.pendingFramePresent)
        put("oldestPendingAgeMs", result.oldestPendingAgeMs)
    }.toString()

    fun decodeResult(json: String): InferenceResponse = try {
        val value = JSONObject(json)
        val faceArray = value.getJSONArray("faces")
        val faces = ArrayList<FaceDetection>(faceArray.length())
        for (index in 0 until faceArray.length()) {
            val face = faceArray.getJSONObject(index)
            val landmarkArray = face.getJSONArray("landmarks")
            val landmarks = FloatArray(landmarkArray.length()) { landmarkIndex ->
                landmarkArray.getDouble(landmarkIndex).toFloat()
            }
            faces += FaceDetection(
                left = face.getDouble("left").toFloat(),
                top = face.getDouble("top").toFloat(),
                right = face.getDouble("right").toFloat(),
                bottom = face.getDouble("bottom").toFloat(),
                score = face.getDouble("score").toFloat(),
                landmarks = landmarks,
            )
        }
        val labelArray = value.optJSONArray("faceLabels") ?: JSONArray()
        val faceLabels = List(labelArray.length()) { index -> labelArray.optString(index) }
        InferenceResponse(
            requestId = value.getLong("requestId"),
            imageWidth = value.getInt("imageWidth"),
            imageHeight = value.getInt("imageHeight"),
            faces = faces,
            faceLabels = faceLabels,
            livenessRealProbability = value.optNullableFloat("livenessRealProbability"),
            livenessClassIndex = value.optNullableInt("livenessClassIndex"),
            livenessStable = value.optNullableBoolean("livenessStable"),
            identityName = value.optNullableString("identityName"),
            identitySimilarity = value.optNullableFloat("identitySimilarity"),
            registeredName = value.optNullableString("registeredName"),
            enrollmentQualityScore = value.optNullableInt("enrollmentQualityScore"),
            registrationRejected = value.optBoolean("registrationRejected", false),
            detectionMs = value.getLong("detectionMs"),
            livenessMs = value.getLong("livenessMs"),
            recognitionMs = value.getLong("recognitionMs"),
            heavyStageMs = value.getLong("heavyStageMs"),
            clientPid = value.getInt("clientPid"),
            servicePid = value.getInt("servicePid"),
            workerTid = value.getLong("workerTid"),
            frameArrivedNs = value.getLong("frameArrivedNs"),
            binderSentNs = value.getLong("binderSentNs"),
            serviceReceivedNs = value.getLong("serviceReceivedNs"),
            inferenceStartedNs = value.getLong("inferenceStartedNs"),
            inferenceFinishedNs = value.getLong("inferenceFinishedNs"),
            resultSentNs = value.getLong("resultSentNs"),
            modelVariant = value.optString("modelVariant"),
            modelSizeBytes = value.optLong("modelSizeBytes"),
            backpressurePolicy = value.optString("backpressurePolicy"),
            coalescedFrames = value.optLong("coalescedFrames"),
            pendingFramePresent = value.optBoolean("pendingFramePresent"),
            oldestPendingAgeMs = value.optLong("oldestPendingAgeMs"),
        )
    } catch (error: Exception) {
        throw IllegalArgumentException("Invalid inference result JSON", error)
    }

    fun resultFromPipeline(
        request: FrameRequest,
        result: PipelineResult,
        serviceReceivedNs: Long,
        inferenceStartedNs: Long,
        inferenceFinishedNs: Long,
        resultSentNs: Long,
    ): InferenceResponse = InferenceResponse(
        requestId = request.requestId,
        imageWidth = result.imageWidth,
        imageHeight = result.imageHeight,
        faces = result.faces,
        faceLabels = result.faceLabels,
        livenessRealProbability = result.liveness?.realProbability,
        livenessClassIndex = result.liveness?.classIndex,
        livenessStable = result.livenessStable,
        identityName = result.match?.name,
        identitySimilarity = result.match?.similarity,
        registeredName = result.registeredName,
        enrollmentQualityScore = result.enrollmentQualityScore,
        registrationRejected = result.registrationRejected,
        detectionMs = result.detectionMs,
        livenessMs = result.livenessMs,
        recognitionMs = result.recognitionMs,
        heavyStageMs = result.heavyStageMs,
        clientPid = 0,
        servicePid = android.os.Process.myPid(),
        workerTid = android.os.Process.myTid().toLong(),
        frameArrivedNs = request.frameArrivedNs,
        binderSentNs = request.binderSentNs,
        serviceReceivedNs = serviceReceivedNs,
        inferenceStartedNs = inferenceStartedNs,
        inferenceFinishedNs = inferenceFinishedNs,
        resultSentNs = resultSentNs,
    )

    private fun JSONObject.putNullable(key: String, value: Any?) {
        put(key, value ?: JSONObject.NULL)
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (has(key) && !isNull(key)) getString(key) else null

    private fun JSONObject.optNullableFloat(key: String): Float? =
        if (has(key) && !isNull(key)) getDouble(key).toFloat() else null

    private fun JSONObject.optNullableInt(key: String): Int? =
        if (has(key) && !isNull(key)) getInt(key) else null

    private fun JSONObject.optNullableBoolean(key: String): Boolean? =
        if (has(key) && !isNull(key)) getBoolean(key) else null
}

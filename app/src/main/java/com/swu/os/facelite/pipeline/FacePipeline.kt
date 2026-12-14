package com.swu.os.facelite.pipeline

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import com.swu.os.facelite.alignment.FaceAligner
import com.swu.os.facelite.detection.FaceDetection
import com.swu.os.facelite.detection.ScrfdDetector
import com.swu.os.facelite.liveness.LivenessDetector
import com.swu.os.facelite.liveness.LivenessResult
import com.swu.os.facelite.liveness.LivenessSmoother
import com.swu.os.facelite.recognition.EdgeFaceDetector
import com.swu.os.facelite.recognition.EmbeddingStore
import com.swu.os.facelite.recognition.IdentityMatcher
import com.swu.os.facelite.recognition.IdentityMatch

data class PipelineResult(
    val imageWidth: Int,
    val imageHeight: Int,
    val faces: List<FaceDetection>,
    val faceLabels: List<String>,
    val liveness: LivenessResult?,
    val livenessStable: Boolean?,
    val match: IdentityMatch?,
    val registeredName: String?,
    val detectionMs: Long,
    val heavyStageMs: Long,
    val livenessMs: Long = 0L,
    val recognitionMs: Long = 0L,
)

class FacePipeline(
    context: Context,
    edgeFaceModelAssetPath: String = EdgeFaceDetector.DEFAULT_MODEL_ASSET,
) : AutoCloseable {
    companion object {
        const val RECOGNITION_THRESHOLD = 0.45f
        const val REAL_PROBABILITY_THRESHOLD = 0.65f
        private const val MAX_IDENTIFY_FACES = 3
    }

    private val appContext = context.applicationContext
    private val detector = ScrfdDetector(context)
    private val edgeFace = EdgeFaceDetector(context, edgeFaceModelAssetPath)
    private val livenessDetector = LivenessDetector(context)
    private val store = EmbeddingStore(appContext)
    private val livenessSmoother = LivenessSmoother()

    fun process(
        bitmap: Bitmap,
        runHeavyStage: Boolean,
        recognize: Boolean,
        registrationName: String?,
        ownerAccountId: String,
    ): PipelineResult {
        val detectionStarted = SystemClock.elapsedRealtimeNanos()
        val detection = detector.detect(bitmap)
        val detectionMs = elapsedMs(detectionStarted)

        fun result(
            faceLabels: List<String> = List(detection.faces.size) { "" },
            liveness: LivenessResult? = null,
            livenessStable: Boolean? = null,
            match: IdentityMatch? = null,
            registeredName: String? = null,
            heavyStartedNs: Long? = null,
            livenessMs: Long = 0L,
            recognitionMs: Long = 0L,
        ) = PipelineResult(
            imageWidth = bitmap.width,
            imageHeight = bitmap.height,
            faces = detection.faces,
            faceLabels = faceLabels,
            liveness = liveness,
            livenessStable = livenessStable,
            match = match,
            registeredName = registeredName,
            detectionMs = detectionMs,
            heavyStageMs = heavyStartedNs?.let(::elapsedMs) ?: 0L,
            livenessMs = livenessMs,
            recognitionMs = recognitionMs,
        )

        if (!runHeavyStage || detection.faces.isEmpty()) {
            livenessSmoother.reset()
            return result()
        }

        if (registrationName == null && detection.faces.size > 1) {
            val heavyStarted = SystemClock.elapsedRealtimeNanos()
            val livenessStarted = SystemClock.elapsedRealtimeNanos()
            val labels = MutableList(detection.faces.size) { "" }
            var firstLiveness: LivenessResult? = null
            var firstMatch: IdentityMatch? = null
            detection.faces.take(MAX_IDENTIFY_FACES).forEachIndexed { index, face ->
                val live = livenessDetector.detect(bitmap, face)
                if (live == null) {
                    labels[index] = "识别中"
                    return@forEachIndexed
                }
                if (firstLiveness == null) firstLiveness = live
                if (!isReal(live)) {
                    labels[index] = "非真人"
                    return@forEachIndexed
                }
                val aligned = FaceAligner.align(bitmap, face.landmarks)
                if (aligned == null) {
                    labels[index] = "无法判断"
                    return@forEachIndexed
                }
                val embedding = try {
                    edgeFace.embed(aligned)
                } finally {
                    aligned.recycle()
                }
                val matched = if (recognize) {
                    IdentityMatcher.match(
                        embedding,
                        store.all(ownerAccountId),
                        RECOGNITION_THRESHOLD,
                    )
                } else {
                    null
                }
                if (firstMatch == null) firstMatch = matched
                labels[index] = matched?.let { "已识别：${it.name}" } ?: "未注册"
            }
            return result(
                faceLabels = labels,
                liveness = firstLiveness,
                livenessStable = firstLiveness?.let(::isReal),
                match = firstMatch,
                heavyStartedNs = heavyStarted,
                livenessMs = elapsedMs(livenessStarted),
                recognitionMs = elapsedMs(livenessStarted),
            )
        }

        if (detection.faces.size != 1) {
            livenessSmoother.reset()
            return result()
        }

        val heavyStarted = SystemClock.elapsedRealtimeNanos()
        val face = detection.faces.first()
        val livenessStarted = SystemClock.elapsedRealtimeNanos()
        val liveness = livenessDetector.detect(bitmap, face)
            ?: return result(
                faceLabels = listOf("识别中"),
                heavyStartedNs = heavyStarted,
                livenessMs = elapsedMs(livenessStarted),
            )
        val livenessMs = elapsedMs(livenessStarted)
        val stable = livenessSmoother.add(isReal(liveness))

        if (!stable) {
            return result(
                faceLabels = listOf(if (isReal(liveness)) "识别中" else "非真人"),
                liveness = liveness,
                livenessStable = false,
                heavyStartedNs = heavyStarted,
                livenessMs = livenessMs,
            )
        }

        val recognitionStarted = SystemClock.elapsedRealtimeNanos()
        val aligned = FaceAligner.align(bitmap, face.landmarks)
            ?: return result(
                faceLabels = listOf("无法判断"),
                liveness = liveness,
                livenessStable = true,
                heavyStartedNs = heavyStarted,
                livenessMs = livenessMs,
                recognitionMs = elapsedMs(recognitionStarted),
            )
        val embedding = try {
            edgeFace.embed(aligned)
        } finally {
            aligned.recycle()
        }

        if (registrationName != null) {
            store.save(ownerAccountId, registrationName, embedding)
            return result(
                faceLabels = listOf("已注册：$registrationName"),
                liveness = liveness,
                livenessStable = true,
                match = IdentityMatch(registrationName, 1f),
                registeredName = registrationName,
                heavyStartedNs = heavyStarted,
                livenessMs = livenessMs,
                recognitionMs = elapsedMs(recognitionStarted),
            )
        }

        val match = if (recognize) {
            IdentityMatcher.match(
                embedding,
                store.all(ownerAccountId),
                RECOGNITION_THRESHOLD,
            )
        } else {
            null
        }
        return result(
            faceLabels = listOf(match?.let { "已识别：${it.name}" } ?: "未注册"),
            liveness = liveness,
            livenessStable = true,
            match = match,
            heavyStartedNs = heavyStarted,
            livenessMs = livenessMs,
            recognitionMs = elapsedMs(recognitionStarted),
        )
    }

    fun templateNames(ownerAccountId: String): List<String> = store.names(ownerAccountId)

    fun deleteTemplate(ownerAccountId: String, name: String) {
        store.delete(ownerAccountId, name)
        livenessSmoother.reset()
    }

    override fun close() {
        detector.close()
        edgeFace.close()
        livenessDetector.close()
    }

    private fun isReal(liveness: LivenessResult): Boolean =
        liveness.classIndex == LivenessDetector.REAL_CLASS_INDEX &&
            liveness.realProbability >= REAL_PROBABILITY_THRESHOLD

    private fun elapsedMs(startNanos: Long): Long =
        (SystemClock.elapsedRealtimeNanos() - startNanos) / 1_000_000L
}

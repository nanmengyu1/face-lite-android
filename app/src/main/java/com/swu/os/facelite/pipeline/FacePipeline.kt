package com.swu.os.facelite.pipeline

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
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
import kotlin.math.abs
import kotlin.math.hypot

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
    val enrollmentQualityScore: Int? = null,
    val registrationRejected: Boolean = false,
)

class FacePipeline(
    context: Context,
    edgeFaceModelAssetPath: String = EdgeFaceDetector.DEFAULT_MODEL_ASSET,
) : AutoCloseable {
    companion object {
        const val RECOGNITION_THRESHOLD = 0.45f
        const val REAL_PROBABILITY_THRESHOLD = 0.65f
        private const val MAX_IDENTIFY_FACES = 3
        private const val MIN_ENROLLMENT_QUALITY = 60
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
            enrollmentQualityScore: Int? = null,
            registrationRejected: Boolean = false,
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
            enrollmentQualityScore = enrollmentQualityScore,
            registrationRejected = registrationRejected,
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
            return result(
                faceLabels = List(detection.faces.size) {
                    if (registrationName != null) "请保持单人" else ""
                },
                registrationRejected = registrationName != null,
            )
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
            val quality = enrollmentQuality(bitmap, face)
            if (quality < MIN_ENROLLMENT_QUALITY) {
                return result(
                    faceLabels = listOf("质量不足 $quality"),
                    liveness = liveness,
                    livenessStable = true,
                    heavyStartedNs = heavyStarted,
                    livenessMs = livenessMs,
                    recognitionMs = elapsedMs(recognitionStarted),
                    enrollmentQualityScore = quality,
                    registrationRejected = true,
                )
            }
            store.save(ownerAccountId, registrationName, embedding)
            return result(
                faceLabels = listOf("已注册：$registrationName · ${quality}分"),
                liveness = liveness,
                livenessStable = true,
                match = IdentityMatch(registrationName, 1f),
                registeredName = registrationName,
                heavyStartedNs = heavyStarted,
                livenessMs = livenessMs,
                recognitionMs = elapsedMs(recognitionStarted),
                enrollmentQualityScore = quality,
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

    private fun enrollmentQuality(bitmap: Bitmap, face: FaceDetection): Int {
        val boxWidth = (face.right - face.left).coerceAtLeast(1f)
        val boxHeight = (face.bottom - face.top).coerceAtLeast(1f)
        val areaRatio = boxWidth * boxHeight / (bitmap.width * bitmap.height).toFloat()
        val sizeScore = when {
            areaRatio >= 0.12f -> 30
            areaRatio >= 0.06f -> 20
            else -> 8
        }
        val confidenceScore = when {
            face.score >= 0.85f -> 20
            face.score >= 0.70f -> 15
            else -> 8
        }
        val landmarks = face.landmarks
        val eyeDistance = if (landmarks.size >= 4) {
            hypot(
                (landmarks[0] - landmarks[2]).toDouble(),
                (landmarks[1] - landmarks[3]).toDouble(),
            ).toFloat()
        } else {
            0f
        }
        val scaleScore = when {
            eyeDistance / bitmap.width >= 0.07f -> 20
            eyeDistance / bitmap.width >= 0.04f -> 12
            else -> 4
        }
        val symmetryScore = if (landmarks.size >= 4 && eyeDistance > 1f) {
            if (abs(landmarks[1] - landmarks[3]) / eyeDistance <= 0.25f) 15 else 7
        } else {
            0
        }
        val left = face.left.toInt().coerceIn(0, bitmap.width - 1)
        val top = face.top.toInt().coerceIn(0, bitmap.height - 1)
        val right = face.right.toInt().coerceIn(left + 1, bitmap.width)
        val bottom = face.bottom.toInt().coerceIn(top + 1, bitmap.height)
        var brightnessSum = 0.0
        var samples = 0
        for (row in 0 until 5) {
            val y = top + ((bottom - top - 1) * (row + 0.5f) / 5f).toInt()
            for (column in 0 until 5) {
                val x = left + ((right - left - 1) * (column + 0.5f) / 5f).toInt()
                val color = bitmap.getPixel(x.coerceIn(0, bitmap.width - 1), y.coerceIn(0, bitmap.height - 1))
                brightnessSum += 0.299 * Color.red(color) +
                    0.587 * Color.green(color) +
                    0.114 * Color.blue(color)
                samples++
            }
        }
        val brightness = brightnessSum / samples.coerceAtLeast(1)
        val lightScore = if (brightness in 55.0..210.0) 15 else 6
        return (sizeScore + confidenceScore + scaleScore + symmetryScore + lightScore)
            .coerceIn(0, 100)
    }

    private fun elapsedMs(startNanos: Long): Long =
        (SystemClock.elapsedRealtimeNanos() - startNanos) / 1_000_000L

}

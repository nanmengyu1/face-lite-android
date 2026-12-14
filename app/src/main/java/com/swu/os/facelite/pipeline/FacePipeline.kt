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
    ): PipelineResult {
        val detectionStarted = SystemClock.elapsedRealtimeNanos()
        val detection = detector.detect(bitmap)
        val detectionMs = elapsedMs(detectionStarted)

        fun result(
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
            liveness = liveness,
            livenessStable = livenessStable,
            match = match,
            registeredName = registeredName,
            detectionMs = detectionMs,
            heavyStageMs = heavyStartedNs?.let(::elapsedMs) ?: 0L,
            livenessMs = livenessMs,
            recognitionMs = recognitionMs,
        )

        if (!runHeavyStage || detection.faces.size != 1) {
            if (detection.faces.size != 1) livenessSmoother.reset()
            return result()
        }

        val heavyStarted = SystemClock.elapsedRealtimeNanos()
        val face = detection.faces.first()
        val livenessStarted = SystemClock.elapsedRealtimeNanos()
        val liveness = livenessDetector.detect(bitmap, face)
            ?: return result(
                heavyStartedNs = heavyStarted,
                livenessMs = elapsedMs(livenessStarted),
            )
        val livenessMs = elapsedMs(livenessStarted)
        val stable = livenessSmoother.add(
            liveness.classIndex == LivenessDetector.REAL_CLASS_INDEX &&
                liveness.realProbability >= REAL_PROBABILITY_THRESHOLD,
        )

        if (!stable) {
            return result(
                liveness = liveness,
                livenessStable = false,
                heavyStartedNs = heavyStarted,
                livenessMs = livenessMs,
            )
        }

        val recognitionStarted = SystemClock.elapsedRealtimeNanos()
        val aligned = FaceAligner.align(bitmap, face.landmarks)
            ?: return result(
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
            store.save(registrationName, embedding)
            return result(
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
                store.all(),
                RECOGNITION_THRESHOLD,
            )
        } else {
            null
        }
        return result(
            liveness = liveness,
            livenessStable = true,
            match = match,
            heavyStartedNs = heavyStarted,
            livenessMs = livenessMs,
            recognitionMs = elapsedMs(recognitionStarted),
        )
    }

    fun templateNames(): List<String> = store.names()

    fun deleteTemplate(name: String) {
        store.delete(name)
        livenessSmoother.reset()
    }

    override fun close() {
        detector.close()
        edgeFace.close()
        livenessDetector.close()
    }

    private fun elapsedMs(startNanos: Long): Long =
        (SystemClock.elapsedRealtimeNanos() - startNanos) / 1_000_000L
}

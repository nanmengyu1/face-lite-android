package com.swu.os.facelite.pipeline

import android.content.Context
import android.graphics.Bitmap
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
)

class FacePipeline(context: Context) : AutoCloseable {
    companion object {
        const val RECOGNITION_THRESHOLD = 0.45f
        const val REAL_PROBABILITY_THRESHOLD = 0.65f
    }

    private val appContext = context.applicationContext
    private val detector = ScrfdDetector(context)
    private val edgeFace = EdgeFaceDetector(context)
    private val livenessDetector = LivenessDetector(context)
    private val store = EmbeddingStore(appContext)
    private val livenessSmoother = LivenessSmoother()

    fun process(
        bitmap: Bitmap,
        runHeavyStage: Boolean,
        recognize: Boolean,
        registrationName: String?,
    ): PipelineResult {
        val detectionStarted = System.currentTimeMillis()
        val detection = detector.detect(bitmap)
        val detectionMs = System.currentTimeMillis() - detectionStarted

        if (!runHeavyStage || detection.faces.size != 1) {
            if (detection.faces.size != 1) livenessSmoother.reset()
            return PipelineResult(
                imageWidth = bitmap.width,
                imageHeight = bitmap.height,
                faces = detection.faces,
                liveness = null,
                livenessStable = null,
                match = null,
                registeredName = null,
                detectionMs = detectionMs,
                heavyStageMs = 0,
            )
        }

        val heavyStarted = System.currentTimeMillis()
        val face = detection.faces.first()
        val liveness = livenessDetector.detect(bitmap, face)
            ?: return PipelineResult(
                bitmap.width,
                bitmap.height,
                detection.faces,
                null,
                null,
                null,
                null,
                detectionMs,
                System.currentTimeMillis() - heavyStarted,
            )
        val stable = livenessSmoother.add(
            liveness.classIndex == LivenessDetector.REAL_CLASS_INDEX &&
                liveness.realProbability >= REAL_PROBABILITY_THRESHOLD,
        )

        if (!stable) {
            return PipelineResult(
                bitmap.width,
                bitmap.height,
                detection.faces,
                liveness,
                false,
                null,
                null,
                detectionMs,
                System.currentTimeMillis() - heavyStarted,
            )
        }

        val aligned = FaceAligner.align(bitmap, face.landmarks)
            ?: return PipelineResult(
                bitmap.width,
                bitmap.height,
                detection.faces,
                liveness,
                true,
                null,
                null,
                detectionMs,
                System.currentTimeMillis() - heavyStarted,
            )
        val embedding = try {
            edgeFace.embed(aligned)
        } finally {
            aligned.recycle()
        }

        if (registrationName != null) {
            store.save(registrationName, embedding)
            return PipelineResult(
                bitmap.width,
                bitmap.height,
                detection.faces,
                liveness,
                true,
                IdentityMatch(registrationName, 1f),
                registrationName,
                detectionMs,
                System.currentTimeMillis() - heavyStarted,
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
        return PipelineResult(
            bitmap.width,
            bitmap.height,
            detection.faces,
            liveness,
            true,
            match,
            null,
            detectionMs,
            System.currentTimeMillis() - heavyStarted,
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
}

package com.swu.os.facelite.detection

data class FaceDetection(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val score: Float,
    val landmarks: FloatArray,
)

data class InferenceResult(
    val faces: List<FaceDetection>,
    val imageWidth: Int,
    val imageHeight: Int,
    val preprocessMs: Long,
    val inferenceMs: Long,
    val postprocessMs: Long,
) {
    val totalMs: Long
        get() = preprocessMs + inferenceMs + postprocessMs
}

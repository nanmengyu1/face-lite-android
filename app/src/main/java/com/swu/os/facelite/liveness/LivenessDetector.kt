package com.swu.os.facelite.liveness

import ai.onnxruntime.OnnxTensor
import android.content.Context
import android.graphics.Bitmap
import com.swu.os.facelite.detection.FaceDetection
import com.swu.os.facelite.model.BitmapTensor
import com.swu.os.facelite.model.OnnxModelRunner
import com.swu.os.facelite.model.toFloatArray
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

data class LivenessResult(
    val realProbability: Float,
    val classIndex: Int,
)

class LivenessDetector(
    context: Context,
    modelAssetPath: String = "models/minifasnetv2.onnx",
) : AutoCloseable {
    companion object {
        const val MODEL_NAME = "MiniFASNetV2"
        const val INPUT_SIZE = 80
        const val REAL_CLASS_INDEX = 1
        private const val CROP_SCALE = 2.7f
    }

    private val model = OnnxModelRunner(context, modelAssetPath)

    fun detect(source: Bitmap, face: FaceDetection): LivenessResult? {
        val crop = createCrop(source, face) ?: return null
        val resized = Bitmap.createScaledBitmap(crop, INPUT_SIZE, INPUT_SIZE, true)
        if (crop !== resized && crop !== source) crop.recycle()

        val input = BitmapTensor.toNchw(
            resized,
            INPUT_SIZE,
            BitmapTensor.ChannelOrder.BGR,
            BitmapTensor.Normalization.RAW,
        )
        resized.recycle()
        val logits = model.run(input, longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())) {
            (it[0] as OnnxTensor).toFloatArray()
        }
        val probabilities = softmax(logits)
        val classIndex = probabilities.indices.maxByOrNull { probabilities[it] } ?: 0
        return LivenessResult(
            realProbability = probabilities[REAL_CLASS_INDEX],
            classIndex = classIndex,
        )
    }

    override fun close() {
        model.close()
    }

    private fun createCrop(source: Bitmap, face: FaceDetection): Bitmap? {
        val boxWidth = face.right - face.left
        val boxHeight = face.bottom - face.top
        if (boxWidth <= 1f || boxHeight <= 1f) return null

        val scale = min(
            (source.height - 1f) / boxHeight,
            min((source.width - 1f) / boxWidth, CROP_SCALE),
        )
        val newWidth = boxWidth * scale
        val newHeight = boxHeight * scale
        val centerX = face.left + boxWidth / 2f
        val centerY = face.top + boxHeight / 2f

        var left = centerX - newWidth / 2f
        var top = centerY - newHeight / 2f
        var right = centerX + newWidth / 2f
        var bottom = centerY + newHeight / 2f
        if (left < 0f) {
            right -= left
            left = 0f
        }
        if (top < 0f) {
            bottom -= top
            top = 0f
        }
        if (right > source.width - 1f) {
            left -= right - source.width + 1f
            right = source.width - 1f
        }
        if (bottom > source.height - 1f) {
            top -= bottom - source.height + 1f
            bottom = source.height - 1f
        }

        val cropLeft = left.toInt().coerceIn(0, source.width - 2)
        val cropTop = top.toInt().coerceIn(0, source.height - 2)
        val cropRight = right.toInt().coerceIn(cropLeft + 1, source.width - 1)
        val cropBottom = bottom.toInt().coerceIn(cropTop + 1, source.height - 1)
        val width = cropRight - cropLeft + 1
        val height = cropBottom - cropTop + 1
        if (width < 2 || height < 2) return null
        val cropped = Bitmap.createBitmap(source, cropLeft, cropTop, width, height)
        // Bitmap.createBitmap may return the immutable source itself when the
        // crop covers the whole image; never hand the caller-owned bitmap back.
        return if (cropped === source) {
            source.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            cropped
        }
    }

    private fun softmax(logits: FloatArray): FloatArray {
        val maximum = logits.maxOrNull() ?: 0f
        val exponentials = FloatArray(logits.size) { exp((logits[it] - maximum).toDouble()).toFloat() }
        val total = exponentials.sum().coerceAtLeast(1e-12f)
        return FloatArray(exponentials.size) { exponentials[it] / total }
    }
}

package com.swu.os.facelite.recognition

import ai.onnxruntime.OnnxTensor
import android.content.Context
import android.graphics.Bitmap
import com.swu.os.facelite.model.BitmapTensor
import com.swu.os.facelite.model.OnnxModelRunner
import com.swu.os.facelite.model.toFloatArray
import kotlin.math.sqrt

class EdgeFaceDetector(
    context: Context,
    modelAssetPath: String = DEFAULT_MODEL_ASSET,
) : AutoCloseable {
    companion object {
        const val MODEL_NAME = "EdgeFace-XXS"
        const val INPUT_SIZE = 112
        const val EMBEDDING_SIZE = 512
        const val DEFAULT_MODEL_ASSET = "models/edgeface_xxs.onnx"
    }

    private val model = OnnxModelRunner(context, modelAssetPath)

    fun embed(bitmap: Bitmap): FloatArray {
        require(bitmap.width == INPUT_SIZE && bitmap.height == INPUT_SIZE)
        val input = BitmapTensor.toNchw(
            bitmap,
            INPUT_SIZE,
            BitmapTensor.ChannelOrder.RGB,
            BitmapTensor.Normalization.MINUS_ONE_TO_ONE,
        )
        val raw = model.run(input, longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())) {
            (it[0] as OnnxTensor).toFloatArray()
        }
        require(raw.size == EMBEDDING_SIZE) {
            "Unexpected EdgeFace output size: ${raw.size}"
        }
        return normalize(raw)
    }

    override fun close() {
        model.close()
    }

    private fun normalize(values: FloatArray): FloatArray {
        var sum = 0f
        for (value in values) sum += value * value
        val norm = sqrt(sum).coerceAtLeast(1e-12f)
        return FloatArray(values.size) { values[it] / norm }
    }
}

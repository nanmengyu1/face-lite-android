package com.swu.os.facelite.detection

import ai.onnxruntime.OnnxTensor
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import com.swu.os.facelite.model.BitmapTensor
import com.swu.os.facelite.model.OnnxModelRunner
import com.swu.os.facelite.model.toFloatArray
import kotlin.math.min
import kotlin.math.roundToInt

class ScrfdDetector(
    context: Context,
    modelAssetPath: String = "models/det_500m.onnx",
) : AutoCloseable {
    companion object {
        const val MODEL_NAME = "SCRFD-500M-KPS"
        const val INPUT_SIZE = 640
    }

    private val model = OnnxModelRunner(context, modelAssetPath)

    init {
        require(model.outputCount == 9) {
            "Expected SCRFD with 9 outputs, got ${model.outputCount}"
        }
    }

    fun detect(bitmap: Bitmap): InferenceResult {
        val preprocessStart = SystemClock.elapsedRealtimeNanos()
        val inputBitmap = Bitmap.createBitmap(
            INPUT_SIZE,
            INPUT_SIZE,
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(inputBitmap)
        canvas.drawColor(Color.BLACK)

        val scale = min(
            INPUT_SIZE.toFloat() / bitmap.width,
            INPUT_SIZE.toFloat() / bitmap.height,
        )
        val resizedWidth = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val resizedHeight = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        val resized = Bitmap.createScaledBitmap(bitmap, resizedWidth, resizedHeight, true)
        canvas.drawBitmap(
            resized,
            0f,
            0f,
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
        )
        if (resized !== bitmap) {
            resized.recycle()
        }

        val input = BitmapTensor.toNchw(
            inputBitmap,
            INPUT_SIZE,
            BitmapTensor.ChannelOrder.RGB,
            BitmapTensor.Normalization.SCRFD,
        )
        inputBitmap.recycle()
        val preprocessMs = elapsedMs(preprocessStart)

        val inferenceStart = SystemClock.elapsedRealtimeNanos()
        val outputScores = ArrayList<FloatArray>(3)
        val outputBoxes = ArrayList<FloatArray>(3)
        val outputKeypoints = ArrayList<FloatArray>(3)

        model.run(input, longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())) { outputs ->
            for (index in 0 until 9) {
                val values = (outputs[index] as OnnxTensor).toFloatArray()
                when (index) {
                    in 0..2 -> outputScores += values
                    in 3..5 -> outputBoxes += values
                    else -> outputKeypoints += values
                }
            }
        }
        val inferenceMs = elapsedMs(inferenceStart)

        val postprocessStart = SystemClock.elapsedRealtimeNanos()
        val faces = ScrfdPostProcessor.decode(
            scores = outputScores,
            boxes = outputBoxes,
            keypoints = outputKeypoints,
            modelInputSize = INPUT_SIZE,
            sourceScale = scale,
            sourceWidth = bitmap.width,
            sourceHeight = bitmap.height,
        )
        val postprocessMs = elapsedMs(postprocessStart)

        return InferenceResult(
            faces = faces,
            imageWidth = bitmap.width,
            imageHeight = bitmap.height,
            preprocessMs = preprocessMs,
            inferenceMs = inferenceMs,
            postprocessMs = postprocessMs,
        )
    }

    override fun close() {
        model.close()
    }

    private fun elapsedMs(startNanos: Long): Long =
        (SystemClock.elapsedRealtimeNanos() - startNanos) / 1_000_000L

}

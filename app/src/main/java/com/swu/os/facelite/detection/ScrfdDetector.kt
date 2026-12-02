package com.swu.os.facelite.detection

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import java.io.File
import java.io.FileOutputStream
import java.nio.FloatBuffer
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

    private val environment = OrtEnvironment.getEnvironment()
    private val options = OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(2)
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
    }
    private val modelFile = copyAssetToFiles(context, modelAssetPath)
    private val session = environment.createSession(modelFile.absolutePath, options)
    private val inputName = session.inputNames.first()
    private val outputCount = session.outputNames.size

    init {
        require(outputCount == 9) {
            "Expected SCRFD with 9 outputs, got $outputCount"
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

        val input = bitmapToNchw(inputBitmap)
        inputBitmap.recycle()
        val preprocessMs = elapsedMs(preprocessStart)

        val inferenceStart = SystemClock.elapsedRealtimeNanos()
        val outputScores = ArrayList<FloatArray>(3)
        val outputBoxes = ArrayList<FloatArray>(3)
        val outputKeypoints = ArrayList<FloatArray>(3)

        OnnxTensor.createTensor(
            environment,
            FloatBuffer.wrap(input),
            longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong()),
        ).use { inputTensor ->
            session.run(mapOf(inputName to inputTensor)).use { outputs ->
                for (index in 0 until 9) {
                    val tensor = outputs[index] as OnnxTensor
                    val values = tensor.floatBuffer.toFloatArray()
                    when (index) {
                        in 0..2 -> outputScores += values
                        in 3..5 -> outputBoxes += values
                        else -> outputKeypoints += values
                    }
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
        session.close()
        options.close()
    }

    private fun bitmapToNchw(bitmap: Bitmap): FloatArray {
        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        bitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        val planeSize = INPUT_SIZE * INPUT_SIZE
        val output = FloatArray(3 * planeSize)

        for (position in pixels.indices) {
            val color = pixels[position]
            val red = (color shr 16) and 0xff
            val green = (color shr 8) and 0xff
            val blue = color and 0xff
            output[position] = (red - 127.5f) / 128f
            output[planeSize + position] = (green - 127.5f) / 128f
            output[planeSize * 2 + position] = (blue - 127.5f) / 128f
        }
        return output
    }

    private fun copyAssetToFiles(context: Context, assetPath: String): File {
        val modelName = File(assetPath).name
        val target = File(context.filesDir, modelName)
        context.assets.open(assetPath).use { input ->
            FileOutputStream(target, false).use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        }
        return target
    }

    private fun elapsedMs(startNanos: Long): Long =
        (SystemClock.elapsedRealtimeNanos() - startNanos) / 1_000_000L

    private fun java.nio.FloatBuffer.toFloatArray(): FloatArray {
        rewind()
        return FloatArray(remaining()).also { get(it) }
    }
}

package com.swu.os.facelite.recognition

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream
import java.nio.FloatBuffer
import kotlin.math.sqrt

class EdgeFaceDetector(
    context: Context,
    modelAssetPath: String = "models/edgeface_xxs.onnx",
) : AutoCloseable {
    companion object {
        const val MODEL_NAME = "EdgeFace-XXS"
        const val INPUT_SIZE = 112
        const val EMBEDDING_SIZE = 512
    }

    private val environment = OrtEnvironment.getEnvironment()
    private val options = OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(2)
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
    }
    private val modelFile = copyAssetToFiles(context, modelAssetPath)
    private val session = environment.createSession(modelFile.absolutePath, options)
    private val inputName = session.inputNames.first()

    fun embed(bitmap: Bitmap): FloatArray {
        require(bitmap.width == INPUT_SIZE && bitmap.height == INPUT_SIZE)
        val input = bitmapToNchw(bitmap)
        val raw = OnnxTensor.createTensor(
            environment,
            FloatBuffer.wrap(input),
            longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong()),
        ).use { tensor ->
            session.run(mapOf(inputName to tensor)).use { outputs ->
                (outputs[0] as OnnxTensor).floatBuffer.let { buffer ->
                    buffer.rewind()
                    FloatArray(buffer.remaining()).also { buffer.get(it) }
                }
            }
        }
        require(raw.size == EMBEDDING_SIZE) {
            "Unexpected EdgeFace output size: ${raw.size}"
        }
        return normalize(raw)
    }

    override fun close() {
        session.close()
        options.close()
    }

    private fun bitmapToNchw(bitmap: Bitmap): FloatArray {
        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        bitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        val planeSize = pixels.size
        val output = FloatArray(planeSize * 3)
        for (index in pixels.indices) {
            val color = pixels[index]
            output[index] = (((color shr 16) and 0xff) / 127.5f) - 1f
            output[planeSize + index] = (((color shr 8) and 0xff) / 127.5f) - 1f
            output[planeSize * 2 + index] = ((color and 0xff) / 127.5f) - 1f
        }
        return output
    }

    private fun normalize(values: FloatArray): FloatArray {
        var sum = 0f
        for (value in values) sum += value * value
        val norm = sqrt(sum).coerceAtLeast(1e-12f)
        return FloatArray(values.size) { values[it] / norm }
    }

    private fun copyAssetToFiles(context: Context, assetPath: String): File {
        val target = File(context.filesDir, File(assetPath).name)
        context.assets.open(assetPath).use { input ->
            FileOutputStream(target, false).use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        }
        return target
    }
}

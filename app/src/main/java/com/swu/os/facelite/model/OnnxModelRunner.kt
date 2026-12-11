package com.swu.os.facelite.model

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.nio.FloatBuffer

class OnnxModelRunner(
    context: Context,
    modelAssetPath: String,
    intraOpThreads: Int = 2,
) : AutoCloseable {
    private val environment = OrtEnvironment.getEnvironment()
    private val options = OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(intraOpThreads)
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
    }
    private val session = environment.createSession(
        ModelAssetLoader.ensure(context, modelAssetPath).absolutePath,
        options,
    )

    private val inputName: String = session.inputNames.first()
    val outputCount: Int = session.outputNames.size

    fun <T> run(
        input: FloatArray,
        shape: LongArray,
        block: (OrtSession.Result) -> T,
    ): T = OnnxTensor.createTensor(environment, FloatBuffer.wrap(input), shape).use { tensor ->
        session.run(mapOf(inputName to tensor)).use(block)
    }

    override fun close() {
        session.close()
        options.close()
    }
}

fun OnnxTensor.toFloatArray(): FloatArray {
    val buffer = floatBuffer
    buffer.rewind()
    return FloatArray(buffer.remaining()).also(buffer::get)
}

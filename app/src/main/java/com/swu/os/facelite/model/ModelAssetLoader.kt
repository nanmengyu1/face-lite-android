package com.swu.os.facelite.model

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

object ModelAssetLoader {
    private val locks = ConcurrentHashMap<String, Any>()

    fun ensure(context: Context, assetPath: String): File {
        val modelName = File(assetPath).name
        val target = File(context.filesDir, modelName)
        val lock = locks.getOrPut(modelName) { Any() }
        synchronized(lock) {
            if (target.exists() && target.length() > 0L) return target
            val temp = File(context.filesDir, "$modelName.tmp")
            context.assets.open(assetPath).use { input ->
                FileOutputStream(temp, false).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
            if (target.exists()) {
                check(target.delete()) { "Cannot replace existing model ${target.name}" }
            }
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                check(temp.delete()) { "Cannot remove temporary model ${temp.name}" }
            }
            return target
        }
    }
}

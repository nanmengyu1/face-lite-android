package com.swu.os.facelite.recognition

import android.content.Context
import android.util.Base64
import java.nio.ByteBuffer
import java.nio.ByteOrder

class EmbeddingStore(context: Context) {
    private val preferences = context.getSharedPreferences(
        "face_templates_v1",
        Context.MODE_PRIVATE,
    )

    fun save(name: String, embedding: FloatArray) {
        val buffer = ByteBuffer.allocate(embedding.size * 4)
            .order(ByteOrder.LITTLE_ENDIAN)
        buffer.asFloatBuffer().put(embedding)
        val encoded = Base64.encodeToString(
            buffer.array(),
            Base64.NO_WRAP,
        )
        preferences.edit().putString(name, encoded).apply()
    }

    fun delete(name: String) {
        preferences.edit().remove(name).apply()
    }

    fun names(): List<String> = preferences.all.keys.sorted()

    @Synchronized
    fun all(): Map<String, FloatArray> {
        return preferences.all.mapNotNull { (name, rawValue) ->
            val encoded = rawValue as? String ?: return@mapNotNull null
            val bytes = runCatching {
                Base64.decode(encoded, Base64.NO_WRAP)
            }.getOrNull() ?: return@mapNotNull null
            if (bytes.size % 4 != 0) return@mapNotNull null
            val floats = FloatArray(bytes.size / 4)
            ByteBuffer.wrap(bytes)
                .order(ByteOrder.LITTLE_ENDIAN)
                .asFloatBuffer()
                .get(floats)
            name to floats
        }.toMap()
    }
}

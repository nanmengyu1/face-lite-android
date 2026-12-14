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

    fun save(ownerAccountId: String, name: String, embedding: FloatArray) {
        val buffer = ByteBuffer.allocate(embedding.size * 4)
            .order(ByteOrder.LITTLE_ENDIAN)
        buffer.asFloatBuffer().put(embedding)
        val encoded = Base64.encodeToString(
            buffer.array(),
            Base64.NO_WRAP,
        )
        preferences.edit().putString(scoped(ownerAccountId, name), encoded).apply()
    }

    fun delete(ownerAccountId: String, name: String) {
        preferences.edit().remove(scoped(ownerAccountId, name)).apply()
    }

    fun names(ownerAccountId: String): List<String> = all(ownerAccountId).keys.sorted()

    @Synchronized
    fun all(ownerAccountId: String): Map<String, FloatArray> {
        val prefix = "$ownerAccountId::"
        return preferences.all.mapNotNull { (storedName, rawValue) ->
            if (!storedName.startsWith(prefix)) return@mapNotNull null
            val name = storedName.removePrefix(prefix)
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

    fun clearOwner(ownerAccountId: String) {
        val editor = preferences.edit()
        preferences.all.keys
            .filter { it.startsWith("$ownerAccountId::") }
            .forEach(editor::remove)
        editor.apply()
    }

    private fun scoped(ownerAccountId: String, name: String): String =
        "$ownerAccountId::$name"
}

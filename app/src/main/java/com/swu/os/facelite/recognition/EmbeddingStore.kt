package com.swu.os.facelite.recognition

import android.content.Context
import android.util.Base64
import com.swu.os.facelite.security.LocalCrypto
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class StoredEmbedding(
    val name: String,
    val embedding: FloatArray,
)

class EmbeddingStore(context: Context) {
    private val preferences = context.getSharedPreferences(
        "face_templates_v1",
        Context.MODE_PRIVATE,
    )

    fun save(ownerAccountId: String, name: String, embedding: FloatArray) = synchronized(lock) {
        migrateLegacyLocked(ownerAccountId)
        val prefix = scoped(ownerAccountId, name)
        val keys = preferences.all.keys
            .filter { it == prefix || it.startsWith("$prefix::") }
            .sorted()
            .toMutableList()
        val editor = preferences.edit()
        while (keys.size >= MAX_TEMPLATES_PER_PERSON) {
            editor.remove(keys.removeAt(0))
        }
        editor.putString(encode(embedding, ownerAccountId, name), encode(embedding))
        editor.apply()
    }

    fun delete(ownerAccountId: String, name: String) = synchronized(lock) {
        val prefix = scoped(ownerAccountId, name)
        val editor = preferences.edit()
        preferences.all.keys
            .filter { it == prefix || it.startsWith("$prefix::") }
            .forEach(editor::remove)
        editor.apply()
    }

    fun names(ownerAccountId: String): List<String> =
        all(ownerAccountId).map { it.name }.distinct().sorted()

    fun all(ownerAccountId: String): List<StoredEmbedding> = synchronized(lock) {
        migrateLegacyLocked(ownerAccountId)
        val ownerPrefix = "$ownerAccountId::"
        return preferences.all.mapNotNull { (storedName, rawValue) ->
            if (!storedName.startsWith(ownerPrefix)) return@mapNotNull null
            val remainder = storedName.removePrefix(ownerPrefix)
            val name = remainder.substringBefore("::")
            val encoded = rawValue as? String ?: return@mapNotNull null
            val embedding = decode(encoded) ?: return@mapNotNull null
            StoredEmbedding(name, embedding)
        }
    }

    fun clearOwner(ownerAccountId: String) = synchronized(lock) {
        val editor = preferences.edit()
        preferences.all.keys
            .filter { it.startsWith("$ownerAccountId::") }
            .forEach(editor::remove)
        editor.apply()
    }

    private fun encode(embedding: FloatArray, ownerAccountId: String, name: String): String {
        val templateKey = "$ownerAccountId::${name}::${System.currentTimeMillis()}"
        return templateKey
    }

    private fun encode(embedding: FloatArray): String {
        val buffer = ByteBuffer.allocate(embedding.size * 4)
            .order(ByteOrder.LITTLE_ENDIAN)
        buffer.asFloatBuffer().put(embedding)
        val base64 = Base64.encodeToString(buffer.array(), Base64.NO_WRAP)
        return LocalCrypto.encrypt(base64)
    }

    private fun decode(stored: String): FloatArray? {
        val base64 = LocalCrypto.decryptOrOriginal(stored)
        val bytes = runCatching {
            Base64.decode(base64, Base64.NO_WRAP)
        }.getOrNull() ?: return null
        if (bytes.isEmpty() || bytes.size % 4 != 0) return null
        val floats = FloatArray(bytes.size / 4)
        ByteBuffer.wrap(bytes)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asFloatBuffer()
            .get(floats)
        return floats
    }

    private fun scoped(ownerAccountId: String, name: String): String =
        "$ownerAccountId::$name"

    private fun migrateLegacyLocked(ownerAccountId: String) {
        val allValues = preferences.all
        val legacy = allValues.filterKeys { !it.contains("::") }
        if (legacy.isEmpty()) return
        val editor = preferences.edit()
        legacy.forEach { (name, value) ->
            if (value is String) {
                val migrated = if (LocalCrypto.isEncrypted(value)) {
                    value
                } else {
                    LocalCrypto.encrypt(value)
                }
                val target = scoped(ownerAccountId, name)
                if (!allValues.containsKey(target)) {
                    editor.putString(target, migrated)
                }
            }
            editor.remove(name)
        }
        editor.apply()
    }

    companion object {
        private val lock = Any()
        private const val MAX_TEMPLATES_PER_PERSON = 3
    }
}

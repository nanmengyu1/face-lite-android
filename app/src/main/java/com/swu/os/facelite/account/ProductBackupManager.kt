package com.swu.os.facelite.account

import android.content.Context
import com.swu.os.facelite.security.BackupCrypto
import com.swu.os.facelite.security.LocalCrypto
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object ProductBackupManager {
    private const val SCHEMA_VERSION = 2
    private const val FILE_NAME = "face-lite-backup.json"
    private val PREF_NAMES = listOf(
        "account_store_v1",
        "runtime_settings_v1",
        "face_templates_v1",
        "person_records_v1",
        "recognition_history_v1",
        "face_onboarding_v1",
        "product_settings_v1",
    )

    fun export(context: Context, passphrase: String): File {
        val directory = File(
            context.getExternalFilesDir(null) ?: context.filesDir,
            "backups",
        )
        directory.mkdirs()
        val target = File(directory, FILE_NAME)
        target.writeText(buildJson(context, passphrase))
        return target
    }

    fun buildJson(context: Context, passphrase: String): String {
        val stores = encodeStores(context)
        val protectedPayload = BackupCrypto.encrypt(
            JSONObject().put("stores", stores).toString(),
            passphrase,
        )
        return JSONObject().apply {
            put("schemaVersion", SCHEMA_VERSION)
            put("appVersion", appVersion(context))
            put("exportedAt", System.currentTimeMillis())
            put("protection", "PBKDF2WithHmacSHA1/AES-256-GCM")
            put("salt", protectedPayload.saltHex)
            put("iv", protectedPayload.ivHex)
            put("ciphertext", protectedPayload.ciphertextHex)
        }.toString(2)
    }

    fun restore(context: Context, passphrase: String): Boolean {
        val file = File(
            File(context.getExternalFilesDir(null) ?: context.filesDir, "backups"),
            FILE_NAME,
        )
        if (!file.exists()) return false
        return restoreJson(context, file.readText(), passphrase)
    }

    fun restoreJson(context: Context, json: String, passphrase: String): Boolean =
        runCatching {
            val payload = JSONObject(json)
            val version = payload.getInt("schemaVersion")
            val stores = when (version) {
                2 -> {
                    require(passphrase.isNotEmpty())
                    val encrypted = BackupCrypto.EncryptedPayload(
                        saltHex = payload.getString("salt"),
                        ivHex = payload.getString("iv"),
                        ciphertextHex = payload.getString("ciphertext"),
                    )
                    val inner = JSONObject(BackupCrypto.decrypt(encrypted, passphrase))
                    inner.getJSONObject("stores")
                }
                1 -> payload.getJSONObject("stores")
                else -> error("Unsupported backup version")
            }
            PREF_NAMES.forEach { name ->
                val entries = stores.optJSONObject(name) ?: return@forEach
                applyEntries(context, name, entries)
            }
            true
        }.getOrDefault(false)

    fun backupPath(context: Context): String = File(
        File(context.getExternalFilesDir(null) ?: context.filesDir, "backups"),
        FILE_NAME,
    ).absolutePath

    private fun encodeStores(context: Context): JSONObject = JSONObject().apply {
        PREF_NAMES.forEach { name ->
            val entries = JSONObject()
            context.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (key, value) ->
                if (name == "account_store_v1" && key.isEphemeralAccountState()) {
                    return@forEach
                }
                val exportValue = if (value is String) {
                    LocalCrypto.decryptOrOriginal(value)
                } else {
                    value
                }
                entries.put(key, encodeValue(exportValue))
            }
            put(name, entries)
        }
    }

    private fun encodeValue(value: Any?): JSONObject = when (value) {
        is String -> JSONObject().put("type", "string").put("value", value)
        is Int -> JSONObject().put("type", "int").put("value", value)
        is Long -> JSONObject().put("type", "long").put("value", value)
        is Float -> JSONObject().put("type", "float").put("value", value.toDouble())
        is Boolean -> JSONObject().put("type", "boolean").put("value", value)
        is Set<*> -> JSONObject().put(
            "type",
            "stringSet",
        ).put(
            "value",
            JSONArray(value.map { it.toString() }),
        )
        else -> JSONObject().put("type", "null")
    }

    private fun applyEntries(context: Context, name: String, entries: JSONObject) {
        val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        val editor = prefs.edit().clear()
        entries.keys().forEach { key ->
            val item = entries.getJSONObject(key)
            when (item.optString("type")) {
                "string" -> {
                    val value = item.optString("value")
                    val stored = if (shouldEncrypt(name, key) && !LocalCrypto.isEncrypted(value)) {
                        LocalCrypto.encrypt(value)
                    } else {
                        value
                    }
                    editor.putString(key, stored)
                }
                "int" -> editor.putInt(key, item.optInt("value"))
                "long" -> editor.putLong(key, item.optLong("value"))
                "float" -> editor.putFloat(key, item.optDouble("value").toFloat())
                "boolean" -> editor.putBoolean(key, item.optBoolean("value"))
                "stringSet" -> {
                    val array = item.optJSONArray("value") ?: JSONArray()
                    val values = List(array.length()) { index -> array.getString(index) }.toSet()
                    editor.putStringSet(key, values)
                }
            }
        }
        check(editor.commit()) { "Failed to persist restored data" }
    }

    private fun shouldEncrypt(storeName: String, key: String): Boolean = when (storeName) {
        "account_store_v1" -> key == "accounts"
        "person_records_v1", "recognition_history_v1" -> key == "records"
        "face_templates_v1" -> true
        else -> false
    }

    private fun String.isEphemeralAccountState(): Boolean =
        startsWith("remembered_") || startsWith("failures_") || startsWith("lock_until_")

    private fun appVersion(context: Context): String =
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        }.getOrDefault("")

}

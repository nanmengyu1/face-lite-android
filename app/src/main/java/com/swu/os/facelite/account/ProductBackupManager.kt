package com.swu.os.facelite.account

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object ProductBackupManager {
    private const val SCHEMA_VERSION = 1
    private const val FILE_NAME = "face-lite-backup.json"
    private val PREF_NAMES = listOf(
        "account_store_v1",
        "runtime_settings_v1",
        "face_templates_v1",
        "person_records_v1",
        "recognition_history_v1",
        "face_onboarding_v1",
    )

    fun export(context: Context): File {
        val directory = File(
            context.getExternalFilesDir(null) ?: context.filesDir,
            "backups",
        )
        directory.mkdirs()
        val target = File(directory, FILE_NAME)
        target.writeText(buildJson(context))
        return target
    }

    fun buildJson(context: Context): String {
        val payload = JSONObject().apply {
            put("schemaVersion", SCHEMA_VERSION)
            put("appVersion", appVersion(context))
            put("exportedAt", System.currentTimeMillis())
            put("stores", encodeStores(context))
        }
        return payload.toString(2)
    }

    fun restore(context: Context): Boolean {
        val file = File(
            File(context.getExternalFilesDir(null) ?: context.filesDir, "backups"),
            FILE_NAME,
        )
        if (!file.exists()) return false
        return restoreJson(context, file.readText())
    }

    fun restoreJson(context: Context, json: String): Boolean =
        runCatching {
            val payload = JSONObject(json)
            require(payload.getInt("schemaVersion") == SCHEMA_VERSION)
            val stores = payload.getJSONObject("stores")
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
                entries.put(key, encodeValue(value))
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
                "string" -> editor.putString(key, item.optString("value"))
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
        editor.apply()
    }

    private fun appVersion(context: Context): String =
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        }.getOrDefault("")

}

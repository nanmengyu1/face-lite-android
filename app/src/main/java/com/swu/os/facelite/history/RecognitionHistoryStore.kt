package com.swu.os.facelite.history

import android.content.Context
import com.swu.os.facelite.security.LocalCrypto
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

data class RecognitionRecord(
    val recordId: String,
    val ownerAccountId: String,
    val personName: String,
    val similarity: Float,
    val livenessPassed: Boolean,
    val recognizedAt: Long,
)

object RecognitionHistoryStore {
    private const val PREFS_NAME = "recognition_history_v1"
    private const val KEY_RECORDS = "records"
    private const val MAX_RECORDS = 500

    fun add(
        context: Context,
        ownerAccountId: String,
        personName: String,
        similarity: Float,
        livenessPassed: Boolean,
        recognizedAt: Long = System.currentTimeMillis(),
    ) {
        val records = load(context).toMutableList()
        records += RecognitionRecord(
            recordId = UUID.randomUUID().toString(),
            ownerAccountId = ownerAccountId,
            personName = personName,
            similarity = similarity,
            livenessPassed = livenessPassed,
            recognizedAt = recognizedAt,
        )
        while (records.size > MAX_RECORDS) records.removeAt(0)
        save(context, records)
    }

    fun all(context: Context, ownerAccountId: String): List<RecognitionRecord> =
        load(context)
            .filter { it.ownerAccountId == ownerAccountId }
            .sortedByDescending { it.recognizedAt }

    fun todayCount(context: Context, ownerAccountId: String): Int {
        val start = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return all(context, ownerAccountId).count { it.recognizedAt >= start }
    }

    fun last7DayCounts(context: Context, ownerAccountId: String): List<Int> {
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -6)
        }
        val start = calendar.timeInMillis
        val counts = IntArray(7)
        all(context, ownerAccountId).forEach { record ->
            val day = ((record.recognizedAt - start) / 86_400_000L).toInt()
            if (day in 0..6) counts[day]++
        }
        return counts.toList()
    }

    fun clear(context: Context, ownerAccountId: String) {
        save(context, load(context).filterNot { it.ownerAccountId == ownerAccountId })
    }

    fun exportCsv(context: Context, ownerAccountId: String): File {
        val directory = File(
            context.getExternalFilesDir(null) ?: context.filesDir,
            "exports",
        )
        directory.mkdirs()
        val file = File(directory, "recognition-history.csv")
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val content = buildString {
            appendLine("time,person_name,similarity,liveness_passed")
            all(context, ownerAccountId).forEach { record ->
                append(formatter.format(Date(record.recognizedAt)))
                append(',')
                append(csv(record.personName))
                append(',')
                append("%.4f".format(Locale.US, record.similarity))
                append(',')
                append(record.livenessPassed)
                appendLine()
            }
        }
        file.writeText(content)
        return file
    }

    private fun csv(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' }) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }

    private fun load(context: Context): List<RecognitionRecord> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY_RECORDS, null)
            ?: return emptyList()
        val raw = LocalCrypto.decryptOrOriginal(stored)
        if (!LocalCrypto.isEncrypted(stored)) {
            prefs.edit().putString(KEY_RECORDS, LocalCrypto.encrypt(raw)).apply()
        }
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { index ->
                val item = array.getJSONObject(index)
                RecognitionRecord(
                    recordId = item.getString("recordId"),
                    ownerAccountId = item.getString("ownerAccountId"),
                    personName = item.getString("personName"),
                    similarity = item.optDouble("similarity", 0.0).toFloat(),
                    livenessPassed = item.optBoolean("livenessPassed"),
                    recognizedAt = item.getLong("recognizedAt"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun save(context: Context, records: List<RecognitionRecord>) {
        val array = JSONArray()
        records.forEach { record ->
            array.put(
                JSONObject().apply {
                    put("recordId", record.recordId)
                    put("ownerAccountId", record.ownerAccountId)
                    put("personName", record.personName)
                    put("similarity", record.similarity)
                    put("livenessPassed", record.livenessPassed)
                    put("recognizedAt", record.recognizedAt)
                },
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RECORDS, LocalCrypto.encrypt(array.toString()))
            .apply()
    }
}

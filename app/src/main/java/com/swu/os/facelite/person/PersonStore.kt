package com.swu.os.facelite.person

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class PersonRecord(
    val personId: String,
    val ownerAccountId: String,
    val name: String,
    val gender: String = "",
    val age: Int? = null,
    val label: String = "",
    val phone: String = "",
    val note: String = "",
    val createdAt: Long,
    val updatedAt: Long,
)

object PersonStore {
    private const val PREFS_NAME = "person_records_v1"
    private const val KEY_RECORDS = "records"

    fun personIdFor(ownerAccountId: String, name: String): String =
        UUID.nameUUIDFromBytes("$ownerAccountId|${name.trim()}".toByteArray()).toString()

    fun upsert(context: Context, record: PersonRecord) {
        val records = load(context).toMutableList()
        val index = records.indexOfFirst {
            it.ownerAccountId == record.ownerAccountId && it.personId == record.personId
        }
        if (index >= 0) {
            records[index] = record
        } else {
            records += record
        }
        save(context, records)
    }

    fun all(context: Context, ownerAccountId: String): List<PersonRecord> =
        load(context)
            .filter { it.ownerAccountId == ownerAccountId }
            .sortedByDescending { it.updatedAt }

    fun find(context: Context, ownerAccountId: String, personId: String): PersonRecord? =
        load(context).firstOrNull {
            it.ownerAccountId == ownerAccountId && it.personId == personId
        }

    fun delete(context: Context, ownerAccountId: String, personId: String) {
        save(
            context,
            load(context).filterNot {
                it.ownerAccountId == ownerAccountId && it.personId == personId
            },
        )
    }

    fun clearOwner(context: Context, ownerAccountId: String) {
        save(context, load(context).filterNot { it.ownerAccountId == ownerAccountId })
    }

    private fun load(context: Context): List<PersonRecord> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_RECORDS, null)
            ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { index ->
                val item = array.getJSONObject(index)
                PersonRecord(
                    personId = item.getString("personId"),
                    ownerAccountId = item.getString("ownerAccountId"),
                    name = item.getString("name"),
                    gender = item.optString("gender"),
                    age = if (item.has("age") && !item.isNull("age")) item.getInt("age") else null,
                    label = item.optString("label"),
                    phone = item.optString("phone"),
                    note = item.optString("note"),
                    createdAt = item.optLong("createdAt"),
                    updatedAt = item.optLong("updatedAt"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun save(context: Context, records: List<PersonRecord>) {
        val array = JSONArray()
        records.forEach { record ->
            array.put(
                JSONObject().apply {
                    put("personId", record.personId)
                    put("ownerAccountId", record.ownerAccountId)
                    put("name", record.name)
                    put("gender", record.gender)
                    put("age", record.age ?: JSONObject.NULL)
                    put("label", record.label)
                    put("phone", record.phone)
                    put("note", record.note)
                    put("createdAt", record.createdAt)
                    put("updatedAt", record.updatedAt)
                },
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RECORDS, array.toString())
            .apply()
    }
}

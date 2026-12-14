package com.swu.os.facelite.account

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Account(
    val name: String,
    val idCard: String,
    val phone: String,
)

/**
 * Local account storage for the course demo.
 * Data stays in app-private SharedPreferences and is never uploaded.
 */
object AccountStore {
    const val EXTRA_ACCOUNT_NAME = "account_name"

    private const val PREFS_NAME = "account_store_v1"
    private const val KEY_ACCOUNTS = "accounts"
    private const val KEY_REMEMBERED_NAME = "remembered_name"
    private const val KEY_REMEMBERED_ID = "remembered_id"
    private const val KEY_REMEMBERED_PHONE = "remembered_phone"

    enum class RegisterResult {
        SUCCESS,
        DUPLICATE_ID,
    }

    fun register(
        context: Context,
        name: String,
        idCard: String,
        phone: String,
    ): RegisterResult {
        val account = Account(
            name = name.trim(),
            idCard = normalizeId(idCard),
            phone = phone.trim(),
        )
        val accounts = load(context).toMutableList()
        if (accounts.any { it.idCard == account.idCard }) {
            return RegisterResult.DUPLICATE_ID
        }
        accounts += account
        save(context, accounts)
        return RegisterResult.SUCCESS
    }

    fun login(
        context: Context,
        name: String,
        idCard: String,
        phone: String,
    ): Boolean {
        val normalizedName = name.trim()
        val normalizedId = normalizeId(idCard)
        val normalizedPhone = phone.trim()
        return load(context).any { account ->
            account.name == normalizedName &&
                account.idCard == normalizedId &&
                account.phone == normalizedPhone
        }
    }

    fun count(context: Context): Int = load(context).size

    fun remember(context: Context, name: String, idCard: String, phone: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_REMEMBERED_NAME, name.trim())
            .putString(KEY_REMEMBERED_ID, normalizeId(idCard))
            .putString(KEY_REMEMBERED_PHONE, phone.trim())
            .apply()
    }

    fun rememberedAccount(context: Context): Account? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val name = prefs.getString(KEY_REMEMBERED_NAME, null)?.trim().orEmpty()
        val idCard = prefs.getString(KEY_REMEMBERED_ID, null)?.trim().orEmpty()
        val phone = prefs.getString(KEY_REMEMBERED_PHONE, null)?.trim().orEmpty()
        if (name.isEmpty() || idCard.isEmpty() || phone.isEmpty()) return null
        return if (login(context, name, idCard, phone)) {
            Account(name = name, idCard = normalizeId(idCard), phone = phone)
        } else {
            null
        }
    }

    fun clearRemembered(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_REMEMBERED_NAME)
            .remove(KEY_REMEMBERED_ID)
            .remove(KEY_REMEMBERED_PHONE)
            .apply()
    }

    private fun normalizeId(value: String): String = value.trim().uppercase()

    private fun load(context: Context): List<Account> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ACCOUNTS, null)
            ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { index ->
                val item = array.getJSONObject(index)
                Account(
                    name = item.optString("name"),
                    idCard = item.optString("idCard"),
                    phone = item.optString("phone"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun save(context: Context, accounts: List<Account>) {
        val array = JSONArray()
        accounts.forEach { account ->
            array.put(
                JSONObject().apply {
                    put("name", account.name)
                    put("idCard", account.idCard)
                    put("phone", account.phone)
                },
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACCOUNTS, array.toString())
            .apply()
    }
}

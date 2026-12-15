package com.swu.os.facelite.account

import android.content.Context
import com.swu.os.facelite.security.LocalCrypto
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

data class Account(
    val accountId: String,
    val name: String,
    val idCard: String,
    val phone: String,
    val passwordSalt: String = "",
    val passwordHash: String = "",
    val role: String = "USER",
)

object AccountStore {
    const val EXTRA_ACCOUNT_NAME = "account_name"
    const val EXTRA_ACCOUNT_ID = "account_id"

    private const val PREFS_NAME = "account_store_v1"
    private const val KEY_ACCOUNTS = "accounts"
    private const val KEY_REMEMBERED_NAME = "remembered_name"
    private const val KEY_REMEMBERED_ID = "remembered_id"
    private const val KEY_REMEMBERED_PHONE = "remembered_phone"
    private const val KEY_REMEMBERED_ACCOUNT_ID = "remembered_account_id"
    private const val MIN_PASSWORD_LENGTH = 4
    private const val MAX_LOGIN_FAILURES = 5
    private const val LOGIN_LOCK_MS = 60_000L
    const val ROLE_ADMIN = "ADMIN"
    const val ROLE_USER = "USER"

    enum class RegisterResult {
        SUCCESS,
        DUPLICATE_ID,
        INVALID_PASSWORD,
    }

    fun register(
        context: Context,
        name: String,
        idCard: String,
        phone: String,
        password: String,
    ): RegisterResult {
        if (password.length < MIN_PASSWORD_LENGTH) return RegisterResult.INVALID_PASSWORD
        val normalizedId = normalizeId(idCard)
        val salt = PasswordHasher.newSalt()
        val accounts = load(context).toMutableList()
        val account = Account(
            accountId = accountIdFor(normalizedId),
            name = name.trim(),
            idCard = normalizedId,
            phone = phone.trim(),
            passwordSalt = salt,
            passwordHash = PasswordHasher.hash(password, salt),
            role = if (accounts.isEmpty()) ROLE_ADMIN else ROLE_USER,
        )
        if (accounts.any { it.idCard == account.idCard }) {
            return RegisterResult.DUPLICATE_ID
        }
        accounts += account
        save(context, accounts)
        return RegisterResult.SUCCESS
    }

    fun authenticate(
        context: Context,
        name: String,
        idCard: String,
        phone: String,
        password: String,
    ): Account? {
        if (password.length < MIN_PASSWORD_LENGTH) return null
        val normalizedId = normalizeId(idCard)
        val accounts = load(context).toMutableList()
        val index = accounts.indexOfFirst {
            it.name == name.trim() &&
                it.idCard == normalizedId &&
                it.phone == phone.trim()
        }
        if (index < 0) return null
        val stored = accounts[index]
        if (stored.passwordHash.isEmpty()) {
            val salt = PasswordHasher.newSalt()
            val upgraded = stored.copy(
                passwordSalt = salt,
                passwordHash = PasswordHasher.hash(password, salt),
            )
            accounts[index] = upgraded
            save(context, accounts)
            return upgraded
        }
        return if (
            PasswordHasher.verify(
                password,
                stored.passwordSalt,
                stored.passwordHash,
            )
        ) {
            stored
        } else {
            null
        }
    }

    fun login(
        context: Context,
        name: String,
        idCard: String,
        phone: String,
        password: String,
    ): Boolean = authenticate(context, name, idCard, phone, password) != null

    fun changePassword(
        context: Context,
        accountId: String,
        oldPassword: String,
        newPassword: String,
    ): Boolean {
        if (newPassword.length < MIN_PASSWORD_LENGTH) return false
        val accounts = load(context).toMutableList()
        val index = accounts.indexOfFirst { it.accountId == accountId }
        if (index < 0) return false
        val account = accounts[index]
        val validOld = account.passwordHash.isEmpty() ||
            PasswordHasher.verify(oldPassword, account.passwordSalt, account.passwordHash)
        if (!validOld) return false
        val salt = PasswordHasher.newSalt()
        accounts[index] = account.copy(
            passwordSalt = salt,
            passwordHash = PasswordHasher.hash(newPassword, salt),
        )
        save(context, accounts)
        return true
    }

    fun updateProfile(
        context: Context,
        accountId: String,
        name: String,
        idCard: String,
        phone: String,
    ): Boolean {
        val normalizedId = normalizeId(idCard)
        val accounts = load(context).toMutableList()
        val index = accounts.indexOfFirst { it.accountId == accountId }
        if (index < 0) return false
        if (accounts.any { it.accountId != accountId && it.idCard == normalizedId }) return false
        val updated = accounts[index].copy(
            name = name.trim(),
            idCard = normalizedId,
            phone = phone.trim(),
        )
        accounts[index] = updated
        save(context, accounts)
        val remembered = rememberedAccount(context)
        if (remembered?.accountId == accountId) remember(context, updated)
        return true
    }

    fun count(context: Context): Int = load(context).size

    fun loginLockRemainingMs(
        context: Context,
        name: String,
        idCard: String,
        phone: String,
    ): Long {
        val key = loginAttemptKey(name, idCard, phone)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val until = prefs.getLong("lock_until_$key", 0L)
        return (until - System.currentTimeMillis()).coerceAtLeast(0L)
    }

    fun recordLoginFailure(
        context: Context,
        name: String,
        idCard: String,
        phone: String,
    ): Long {
        val key = loginAttemptKey(name, idCard, phone)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val failures = prefs.getInt("failures_$key", 0) + 1
        val editor = prefs.edit()
        if (failures >= MAX_LOGIN_FAILURES) {
            editor.putInt("failures_$key", 0)
            editor.putLong("lock_until_$key", System.currentTimeMillis() + LOGIN_LOCK_MS)
            editor.apply()
            return LOGIN_LOCK_MS
        }
        editor.putInt("failures_$key", failures)
        editor.apply()
        return 0L
    }

    fun clearLoginFailures(
        context: Context,
        name: String,
        idCard: String,
        phone: String,
    ) {
        val key = loginAttemptKey(name, idCard, phone)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove("failures_$key")
            .remove("lock_until_$key")
            .apply()
    }

    fun findById(context: Context, accountId: String): Account? =
        load(context).firstOrNull { it.accountId == accountId }

    fun remember(context: Context, account: Account) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_REMEMBERED_ACCOUNT_ID, account.accountId)
            .remove(KEY_REMEMBERED_NAME)
            .remove(KEY_REMEMBERED_ID)
            .remove(KEY_REMEMBERED_PHONE)
            .apply()
    }

    fun rememberedAccount(context: Context): Account? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val accountId = prefs.getString(KEY_REMEMBERED_ACCOUNT_ID, null).orEmpty()
        if (accountId.isNotEmpty()) {
            return load(context).firstOrNull { it.accountId == accountId }
        }
        val name = prefs.getString(KEY_REMEMBERED_NAME, null)?.trim().orEmpty()
        val idCard = normalizeId(prefs.getString(KEY_REMEMBERED_ID, null).orEmpty())
        val phone = prefs.getString(KEY_REMEMBERED_PHONE, null)?.trim().orEmpty()
        if (name.isEmpty() || idCard.isEmpty() || phone.isEmpty()) return null
        val legacy = load(context).firstOrNull {
            it.name == name && it.idCard == idCard && it.phone == phone
        } ?: return null
        remember(context, legacy)
        return legacy
    }

    fun clearRemembered(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_REMEMBERED_ACCOUNT_ID)
            .remove(KEY_REMEMBERED_NAME)
            .remove(KEY_REMEMBERED_ID)
            .remove(KEY_REMEMBERED_PHONE)
            .apply()
    }

    fun accountIdForName(name: String): String =
        "demo-" + sha256("name:${name.trim()}")

    private fun accountIdFor(idCard: String): String = sha256("id:$idCard")

    private fun loginAttemptKey(name: String, idCard: String, phone: String): String =
        sha256("${name.trim()}|${normalizeId(idCard)}|${phone.trim()}")

    private fun normalizeId(value: String): String = value.trim().uppercase()

    private fun load(context: Context): List<Account> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY_ACCOUNTS, null)
            ?: return emptyList()
        val raw = LocalCrypto.decryptOrOriginal(stored)
        if (!LocalCrypto.isEncrypted(stored)) {
            prefs.edit().putString(KEY_ACCOUNTS, LocalCrypto.encrypt(raw)).apply()
        }
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { index ->
                val item = array.getJSONObject(index)
                val idCard = normalizeId(item.optString("idCard"))
                Account(
                    accountId = item.optString("accountId").ifEmpty { accountIdFor(idCard) },
                    name = item.optString("name"),
                    idCard = idCard,
                    phone = item.optString("phone"),
                    passwordSalt = item.optString("passwordSalt"),
                    passwordHash = item.optString("passwordHash"),
                    role = item.optString("role").ifEmpty {
                        if (index == 0) ROLE_ADMIN else ROLE_USER
                    },
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun save(context: Context, accounts: List<Account>) {
        val array = JSONArray()
        accounts.forEach { account ->
            array.put(
                JSONObject().apply {
                    put("accountId", account.accountId)
                    put("name", account.name)
                    put("idCard", account.idCard)
                    put("phone", account.phone)
                    put("passwordSalt", account.passwordSalt)
                    put("passwordHash", account.passwordHash)
                    put("role", account.role)
                },
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACCOUNTS, LocalCrypto.encrypt(array.toString()))
            .apply()
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}

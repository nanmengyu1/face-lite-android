package com.swu.os.facelite

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import com.swu.os.facelite.account.AccountStore

class LoginActivity : ComponentActivity() {
    private enum class Mode {
        LOGIN,
        REGISTER,
    }

    private var mode = Mode.LOGIN
    private lateinit var loginTab: Button
    private lateinit var registerTab: Button
    private lateinit var modeTitle: TextView
    private lateinit var hintText: TextView
    private lateinit var actionButton: Button
    private lateinit var nameInput: EditText
    private lateinit var idInput: EditText
    private lateinit var phoneInput: EditText
    private lateinit var passwordInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AccountStore.rememberedAccount(this)?.let { remembered ->
            enter(remembered)
            return
        }
        window.statusBarColor = Color.rgb(7, 19, 35)
        window.navigationBarColor = Color.rgb(7, 19, 35)
        setContentView(R.layout.activity_login)

        loginTab = findViewById(R.id.loginTab)
        registerTab = findViewById(R.id.registerTab)
        modeTitle = findViewById(R.id.modeTitle)
        hintText = findViewById(R.id.hintText)
        actionButton = findViewById(R.id.actionButton)
        nameInput = findViewById(R.id.nameInput)
        idInput = findViewById(R.id.idInput)
        phoneInput = findViewById(R.id.phoneInput)
        passwordInput = findViewById(R.id.passwordInput)

        loginTab.setOnClickListener { switchMode(Mode.LOGIN) }
        registerTab.setOnClickListener { switchMode(Mode.REGISTER) }
        actionButton.setOnClickListener { submit() }
        switchMode(Mode.LOGIN)
    }

    private fun switchMode(next: Mode) {
        mode = next
        val loginSelected = next == Mode.LOGIN
        loginTab.background = ContextCompat.getDrawable(
            this,
            if (loginSelected) R.drawable.bg_action_primary else R.drawable.bg_action_secondary,
        )
        loginTab.setTextColor(
            if (loginSelected) Color.WHITE else Color.rgb(29, 78, 216),
        )
        registerTab.background = ContextCompat.getDrawable(
            this,
            if (loginSelected) R.drawable.bg_action_secondary else R.drawable.bg_action_primary,
        )
        registerTab.setTextColor(
            if (loginSelected) Color.rgb(29, 78, 216) else Color.WHITE,
        )
        modeTitle.setText(
            if (loginSelected) R.string.account_login_title else R.string.account_register_title,
        )
        actionButton.setText(
            if (loginSelected) R.string.account_login_action else R.string.account_register_action,
        )
        hintText.setTextColor(Color.rgb(83, 107, 135))
        hintText.setText(
            if (loginSelected) R.string.account_login_hint else R.string.account_register_hint,
        )
    }

    private fun submit() {
        val name = nameInput.text.toString().trim()
        val idCard = idInput.text.toString().trim()
        val phone = phoneInput.text.toString().trim()
        val password = passwordInput.text.toString()

        if (name.isEmpty()) {
            nameInput.error = getString(R.string.account_error_name)
            return
        }
        if (!ID_PATTERN.matches(idCard)) {
            idInput.error = getString(R.string.account_error_id)
            return
        }
        if (!PHONE_PATTERN.matches(phone)) {
            phoneInput.error = getString(R.string.account_error_phone)
            return
        }
        if (password.length < MIN_PASSWORD_LENGTH) {
            passwordInput.error = getString(R.string.account_error_password)
            return
        }

        when (mode) {
            Mode.REGISTER -> {
                when (AccountStore.register(this, name, idCard, phone, password)) {
                    AccountStore.RegisterResult.SUCCESS -> {
                        val account = AccountStore.authenticate(
                            this,
                            name,
                            idCard,
                            phone,
                            password,
                        ) ?: return
                        AccountStore.remember(this, account)
                        Toast.makeText(
                            this,
                            R.string.account_register_success,
                            Toast.LENGTH_SHORT,
                        ).show()
                        enter(account)
                    }

                    AccountStore.RegisterResult.DUPLICATE_ID -> {
                        idInput.error = getString(R.string.account_duplicate_id)
                    }

                    AccountStore.RegisterResult.INVALID_PASSWORD -> {
                        passwordInput.error = getString(R.string.account_error_password)
                    }
                }
            }

            Mode.LOGIN -> {
                val lockRemaining = AccountStore.loginLockRemainingMs(
                    this,
                    name,
                    idCard,
                    phone,
                )
                if (lockRemaining > 0L) {
                    val seconds = ((lockRemaining + 999L) / 1000L).toInt()
                    hintText.setTextColor(Color.rgb(180, 35, 24))
                    hintText.text = getString(R.string.account_login_lock, seconds)
                    return
                }
                val account = AccountStore.authenticate(this, name, idCard, phone, password)
                if (account != null) {
                    AccountStore.clearLoginFailures(this, name, idCard, phone)
                    AccountStore.remember(this, account)
                    enter(account)
                } else {
                    val lockedFor = AccountStore.recordLoginFailure(
                        this,
                        name,
                        idCard,
                        phone,
                    )
                    hintText.setTextColor(Color.rgb(180, 35, 24))
                    hintText.text = if (lockedFor > 0L) {
                        "登录失败次数过多，请 ${lockedFor / 1000} 秒后重试"
                    } else {
                        getString(R.string.account_error_mismatch)
                    }
                    Toast.makeText(
                        this,
                        hintText.text,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    private fun enter(account: com.swu.os.facelite.account.Account) {
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra(AccountStore.EXTRA_ACCOUNT_NAME, account.name)
                .putExtra(AccountStore.EXTRA_ACCOUNT_ID, account.accountId),
        )
        finish()
    }

    companion object {
        private val ID_PATTERN = Regex("^\\d{17}[\\dXx]$")
        private val PHONE_PATTERN = Regex("^1\\d{10}$")
        private const val MIN_PASSWORD_LENGTH = 4
    }
}

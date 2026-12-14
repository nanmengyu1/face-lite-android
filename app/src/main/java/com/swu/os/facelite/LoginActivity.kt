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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AccountStore.rememberedAccount(this)?.let { remembered ->
            enter(remembered.name)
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

        when (mode) {
            Mode.REGISTER -> {
                when (AccountStore.register(this, name, idCard, phone)) {
                    AccountStore.RegisterResult.SUCCESS -> {
                        AccountStore.remember(this, name, idCard, phone)
                        Toast.makeText(
                            this,
                            R.string.account_register_success,
                            Toast.LENGTH_SHORT,
                        ).show()
                        enter(name)
                    }

                    AccountStore.RegisterResult.DUPLICATE_ID -> {
                        idInput.error = getString(R.string.account_duplicate_id)
                    }
                }
            }

            Mode.LOGIN -> {
                if (AccountStore.login(this, name, idCard, phone)) {
                    AccountStore.remember(this, name, idCard, phone)
                    enter(name)
                } else {
                    hintText.setTextColor(Color.rgb(180, 35, 24))
                    hintText.setText(R.string.account_error_mismatch)
                    Toast.makeText(
                        this,
                        R.string.account_error_mismatch,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    private fun enter(name: String) {
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra(AccountStore.EXTRA_ACCOUNT_NAME, name),
        )
        finish()
    }

    companion object {
        private val ID_PATTERN = Regex("^\\d{17}[\\dXx]$")
        private val PHONE_PATTERN = Regex("^1\\d{10}$")
    }
}

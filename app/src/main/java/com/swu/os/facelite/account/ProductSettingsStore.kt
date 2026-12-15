package com.swu.os.facelite.account

import android.content.Context

data class ProductSettings(
    val autoRelockMinutes: Int = 0,
    val feedbackEnabled: Boolean = true,
    val resultTextScale: Float = 1f,
) {
    fun normalized(): ProductSettings = copy(
        autoRelockMinutes = autoRelockMinutes.takeIf { it in setOf(0, 1, 5, 15, 30) } ?: 0,
        resultTextScale = resultTextScale.coerceIn(1f, 1.5f),
    )
}

object ProductSettingsStore {
    private const val PREFS_NAME = "product_settings_v1"
    private const val KEY_RELOCK = "auto_relock_minutes"
    private const val KEY_FEEDBACK = "feedback_enabled"
    private const val KEY_TEXT_SCALE = "result_text_scale"
    private const val KEY_BACKGROUND_AT = "background_at"

    fun load(context: Context): ProductSettings {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return ProductSettings(
            autoRelockMinutes = prefs.getInt(KEY_RELOCK, 0),
            feedbackEnabled = prefs.getBoolean(KEY_FEEDBACK, true),
            resultTextScale = prefs.getFloat(KEY_TEXT_SCALE, 1f),
        ).normalized()
    }

    fun save(context: Context, settings: ProductSettings) {
        val normalized = settings.normalized()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_RELOCK, normalized.autoRelockMinutes)
            .putBoolean(KEY_FEEDBACK, normalized.feedbackEnabled)
            .putFloat(KEY_TEXT_SCALE, normalized.resultTextScale)
            .apply()
    }

    fun markBackground(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_BACKGROUND_AT, System.currentTimeMillis())
            .apply()
    }

    fun consumeBackgroundElapsedMs(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val startedAt = prefs.getLong(KEY_BACKGROUND_AT, 0L)
        if (startedAt > 0L) {
            prefs.edit().remove(KEY_BACKGROUND_AT).apply()
        }
        return if (startedAt > 0L) {
            (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
        } else {
            0L
        }
    }
}

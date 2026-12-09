package com.swu.os.facelite.runtime

import android.content.Context

enum class RuntimeMode {
    SINGLE_PROCESS,
    DUAL_PROCESS,
}

data class RuntimeSettings(
    val mode: RuntimeMode = RuntimeMode.SINGLE_PROCESS,
    val threadCount: Int = 2,
    val queueCapacity: Int = 2,
    val maxInFlight: Int = 2,
) {
    fun normalized(): RuntimeSettings {
        val normalizedThreads = threadCount.takeIf { it in setOf(1, 2, 4) } ?: 2
        return copy(
            threadCount = normalizedThreads,
            queueCapacity = queueCapacity.coerceIn(1, 32),
            maxInFlight = maxInFlight.coerceIn(1, 8),
        )
    }
}

object RuntimeSettingsStore {
    private const val PREFS_NAME = "runtime_settings_v1"
    private const val KEY_MODE = "mode"
    private const val KEY_THREADS = "threads"
    private const val KEY_QUEUE = "queue"
    private const val KEY_IN_FLIGHT = "in_flight"

    fun load(context: Context): RuntimeSettings {
        val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val mode = runCatching {
            RuntimeMode.valueOf(
                preferences.getString(KEY_MODE, RuntimeMode.SINGLE_PROCESS.name)
                    ?: RuntimeMode.SINGLE_PROCESS.name,
            )
        }.getOrDefault(RuntimeMode.SINGLE_PROCESS)
        return RuntimeSettings(
            mode = mode,
            threadCount = preferences.getInt(KEY_THREADS, 2),
            queueCapacity = preferences.getInt(KEY_QUEUE, 2),
            maxInFlight = preferences.getInt(KEY_IN_FLIGHT, 2),
        ).normalized()
    }

    fun save(context: Context, settings: RuntimeSettings) {
        val normalized = settings.normalized()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MODE, normalized.mode.name)
            .putInt(KEY_THREADS, normalized.threadCount)
            .putInt(KEY_QUEUE, normalized.queueCapacity)
            .putInt(KEY_IN_FLIGHT, normalized.maxInFlight)
            .apply()
    }
}

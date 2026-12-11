package com.swu.os.facelite.runtime

import android.content.Context

enum class RuntimeMode {
    SINGLE_PROCESS,
    DUAL_PROCESS,
}

enum class EdgeFaceModelVariant(val assetPath: String) {
    FP32("models/edgeface_xxs.onnx"),
    FP16("models/edgeface_xxs_fp16.onnx"),
}

enum class BackpressurePolicy {
    BOUNDED_QUEUE,
    LATEST_ONLY,
    ADAPTIVE,
}

data class RuntimeSettings(
    val mode: RuntimeMode = RuntimeMode.SINGLE_PROCESS,
    val threadCount: Int = 2,
    val queueCapacity: Int = 2,
    val maxInFlight: Int = 2,
    val edgeFaceVariant: EdgeFaceModelVariant = EdgeFaceModelVariant.FP32,
    val backpressurePolicy: BackpressurePolicy = BackpressurePolicy.BOUNDED_QUEUE,
    val adaptiveLatencyThresholdMs: Int = 80,
) {
    fun normalized(): RuntimeSettings {
        val normalizedThreads = threadCount.takeIf { it in setOf(1, 2, 4) } ?: 2
        return copy(
            threadCount = normalizedThreads,
            queueCapacity = queueCapacity.coerceIn(1, 32),
            maxInFlight = maxInFlight.coerceIn(1, 8),
            adaptiveLatencyThresholdMs = adaptiveLatencyThresholdMs.coerceIn(10, 1_000),
        )
    }

    fun sameInferenceConfiguration(other: RuntimeSettings): Boolean =
        threadCount == other.threadCount &&
            queueCapacity == other.queueCapacity &&
            maxInFlight == other.maxInFlight &&
            edgeFaceVariant == other.edgeFaceVariant &&
            backpressurePolicy == other.backpressurePolicy &&
            adaptiveLatencyThresholdMs == other.adaptiveLatencyThresholdMs
}

object RuntimeSettingsStore {
    private const val PREFS_NAME = "runtime_settings_v1"
    private const val KEY_MODE = "mode"
    private const val KEY_THREADS = "threads"
    private const val KEY_QUEUE = "queue"
    private const val KEY_IN_FLIGHT = "in_flight"
    private const val KEY_EDGE_FACE = "edge_face"
    private const val KEY_BACKPRESSURE = "backpressure"
    private const val KEY_ADAPTIVE_THRESHOLD = "adaptive_threshold"

    fun load(context: Context): RuntimeSettings {
        val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val mode = runCatching {
            RuntimeMode.valueOf(
                preferences.getString(KEY_MODE, RuntimeMode.SINGLE_PROCESS.name)
                    ?: RuntimeMode.SINGLE_PROCESS.name,
            )
        }.getOrDefault(RuntimeMode.SINGLE_PROCESS)
        val edgeFaceVariant = runCatching {
            EdgeFaceModelVariant.valueOf(
                preferences.getString(KEY_EDGE_FACE, EdgeFaceModelVariant.FP32.name)
                    ?: EdgeFaceModelVariant.FP32.name,
            )
        }.getOrDefault(EdgeFaceModelVariant.FP32)
        val backpressurePolicy = runCatching {
            BackpressurePolicy.valueOf(
                preferences.getString(
                    KEY_BACKPRESSURE,
                    BackpressurePolicy.BOUNDED_QUEUE.name,
                ) ?: BackpressurePolicy.BOUNDED_QUEUE.name,
            )
        }.getOrDefault(BackpressurePolicy.BOUNDED_QUEUE)
        return RuntimeSettings(
            mode = mode,
            threadCount = preferences.getInt(KEY_THREADS, 2),
            queueCapacity = preferences.getInt(KEY_QUEUE, 2),
            maxInFlight = preferences.getInt(KEY_IN_FLIGHT, 2),
            edgeFaceVariant = edgeFaceVariant,
            backpressurePolicy = backpressurePolicy,
            adaptiveLatencyThresholdMs = preferences.getInt(KEY_ADAPTIVE_THRESHOLD, 80),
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
            .putString(KEY_EDGE_FACE, normalized.edgeFaceVariant.name)
            .putString(KEY_BACKPRESSURE, normalized.backpressurePolicy.name)
            .putInt(KEY_ADAPTIVE_THRESHOLD, normalized.adaptiveLatencyThresholdMs)
            .apply()
    }
}

data class Week7Profile(
    val id: String,
    val variant: EdgeFaceModelVariant,
    val policy: BackpressurePolicy,
    val threads: Int,
    val queueCapacity: Int,
    val maxInFlight: Int,
) {
    val label: String
        get() = "$id · ${variant.name} · ${policy.name} · ${threads}线程"

    fun matches(settings: RuntimeSettings): Boolean =
        settings.threadCount == threads &&
            settings.queueCapacity == queueCapacity &&
            settings.maxInFlight == maxInFlight &&
            settings.edgeFaceVariant == variant &&
            settings.backpressurePolicy == policy
}

object Week7Profiles {
    val all = listOf(
        Week7Profile("B0", EdgeFaceModelVariant.FP32, BackpressurePolicy.BOUNDED_QUEUE, 2, 2, 2),
        Week7Profile("M1", EdgeFaceModelVariant.FP16, BackpressurePolicy.BOUNDED_QUEUE, 2, 2, 2),
        Week7Profile("S1", EdgeFaceModelVariant.FP32, BackpressurePolicy.LATEST_ONLY, 2, 2, 1),
        Week7Profile("C1", EdgeFaceModelVariant.FP16, BackpressurePolicy.LATEST_ONLY, 2, 2, 1),
        Week7Profile("A1", EdgeFaceModelVariant.FP16, BackpressurePolicy.ADAPTIVE, 2, 2, 1),
        Week7Profile("T1", EdgeFaceModelVariant.FP32, BackpressurePolicy.LATEST_ONLY, 1, 2, 1),
        Week7Profile("T2", EdgeFaceModelVariant.FP32, BackpressurePolicy.LATEST_ONLY, 2, 2, 1),
        Week7Profile("T4", EdgeFaceModelVariant.FP32, BackpressurePolicy.LATEST_ONLY, 4, 2, 1),
    )

    fun byId(id: String): Week7Profile? = all.firstOrNull { it.id.equals(id, ignoreCase = true) }
}

fun RuntimeSettings.withProfile(profile: Week7Profile): RuntimeSettings = copy(
    threadCount = profile.threads,
    queueCapacity = profile.queueCapacity,
    maxInFlight = profile.maxInFlight,
    edgeFaceVariant = profile.variant,
    backpressurePolicy = profile.policy,
)

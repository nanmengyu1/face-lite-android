package com.swu.os.facelite.diagnostics

import android.content.Context
import android.os.Build
import com.swu.os.facelite.runtime.RuntimeSettings
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DiagnosticsExporter {
    fun export(
        context: Context,
        settings: RuntimeSettings,
        statusJson: String?,
        peopleCount: Int,
        historyCount: Int,
    ): File {
        val directory = File(
            context.getExternalFilesDir(null) ?: context.filesDir,
            "exports",
        )
        directory.mkdirs()
        val version = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        }.getOrDefault("")
        val payload = JSONObject().apply {
            put("generatedAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(Date()))
            put("appVersion", version)
            put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
            put("androidVersion", Build.VERSION.RELEASE)
            put("sdkInt", Build.VERSION.SDK_INT)
            put("runtimeSettings", JSONObject().apply {
                put("mode", settings.mode.name)
                put("threadCount", settings.threadCount)
                put("queueCapacity", settings.queueCapacity)
                put("maxInFlight", settings.maxInFlight)
                put("modelVariant", settings.edgeFaceVariant.name)
                put("backpressurePolicy", settings.backpressurePolicy.name)
                put("adaptiveLatencyThresholdMs", settings.adaptiveLatencyThresholdMs)
            })
            put("inferenceStatus", runCatching {
                JSONObject(statusJson.orEmpty())
            }.getOrDefault(JSONObject()))
            put("personCount", peopleCount)
            put("historyCount", historyCount)
        }
        val target = File(directory, "face-lite-diagnostics.json")
        target.writeText(payload.toString(2))
        return target
    }
}

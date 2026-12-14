package com.swu.os.facelite.telemetry

import android.content.Context
import android.os.Build
import com.swu.os.facelite.ipc.InferenceResponse
import com.swu.os.facelite.runtime.RuntimeSettings
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TelemetryCsvWriter(context: Context) {
    private val lock = Any()
    private val appVersion = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
    }.getOrDefault("")
    private val directory = File(
        context.getExternalFilesDir(null) ?: context.filesDir,
        "telemetry",
    )
    private val file = File(directory, "runs.csv")

    fun record(
        result: InferenceResponse,
        settings: RuntimeSettings,
        displayedNs: Long,
    ) {
        append(
            listOf(
                timestamp(),
                appVersion,
                settings.mode.name,
                settings.threadCount.toString(),
                settings.queueCapacity.toString(),
                settings.maxInFlight.toString(),
                settings.edgeFaceVariant.name,
                result.modelSizeBytes.toString(),
                settings.backpressurePolicy.name,
                result.requestId.toString(),
                "${Build.MANUFACTURER} ${Build.MODEL}",
                Build.VERSION.RELEASE,
                result.frameArrivedNs.toString(),
                result.serviceReceivedNs.toString(),
                result.inferenceStartedNs.toString(),
                result.inferenceFinishedNs.toString(),
                result.resultReceivedNs.toString(),
                displayedNs.toString(),
                result.ipcMs.toString(),
                result.endToEndMs.toString(),
                result.detectionMs.toString(),
                result.livenessMs.toString(),
                result.recognitionMs.toString(),
                result.heavyStageMs.toString(),
                result.faces.size.toString(),
                result.livenessStable?.toString() ?: "",
                result.identityName ?: "",
                result.identitySimilarity?.toString() ?: "",
                result.coalescedFrames.toString(),
                result.pendingFramePresent.toString(),
                result.oldestPendingAgeMs.toString(),
                "success",
                "",
            ),
        )
    }

    fun recordError(
        requestId: Long,
        errorCode: Int,
        message: String,
        settings: RuntimeSettings,
    ) {
        append(
            listOf(
                timestamp(),
                appVersion,
                settings.mode.name,
                settings.threadCount.toString(),
                settings.queueCapacity.toString(),
                settings.maxInFlight.toString(),
                settings.edgeFaceVariant.name,
                "",
                settings.backpressurePolicy.name,
                requestId.toString(),
                "${Build.MANUFACTURER} ${Build.MODEL}",
                Build.VERSION.RELEASE,
                "", "", "", "", "", "", "", "", "", "", "", "", "", "", "", "", "", "", "",
                "error_$errorCode",
                message,
            ),
        )
    }

    private fun append(values: List<String>) {
        synchronized(lock) {
            runCatching {
                directory.mkdirs()
                if (!file.exists() || file.length() == 0L) {
                    file.writeText(HEADER + "\n")
                }
                file.appendText(values.joinToString(",") { escape(it) } + "\n")
            }
        }
    }

    private fun escape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return if (escaped.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"$escaped\""
        } else {
            escaped
        }
    }

    private fun timestamp(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US).format(Date())

    companion object {
        private const val HEADER =
            "timestamp,app_version,mode,thread_count,queue_capacity,in_flight_limit," +
                "model_variant,model_size_bytes,backpressure_policy,request_id," +
                "phone_model,android_version,frame_arrived_ns,service_received_ns," +
                "inference_started_ns,inference_finished_ns,result_received_ns,displayed_ns," +
                "ipc_ms,end_to_end_ms,detection_ms,liveness_ms,recognition_ms,heavy_stage_ms," +
                "faces,liveness_stable,identity_name,similarity,coalesced_frames," +
                "pending_frame_present,oldest_pending_age_ms,status,error"
    }
}

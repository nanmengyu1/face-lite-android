package com.swu.os.facelite

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.os.Trace
import android.util.Size
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.swu.os.facelite.account.AccountStore
import com.swu.os.facelite.camera.RgbaBitmapConverter
import com.swu.os.facelite.ipc.FrameRequest
import com.swu.os.facelite.ipc.InferenceCallback
import com.swu.os.facelite.ipc.InferenceClient
import com.swu.os.facelite.ipc.InferenceErrorCode
import com.swu.os.facelite.ipc.InferenceResponse
import com.swu.os.facelite.ipc.LocalInferenceClient
import com.swu.os.facelite.ipc.RemoteInferenceClient
import com.swu.os.facelite.runtime.FramePolicyInferenceClient
import com.swu.os.facelite.runtime.RuntimeMode
import com.swu.os.facelite.runtime.RuntimeSettings
import com.swu.os.facelite.runtime.RuntimeSettingsStore
import com.swu.os.facelite.runtime.Week7Profiles
import com.swu.os.facelite.runtime.withProfile
import com.swu.os.facelite.telemetry.TelemetryCsvWriter
import com.swu.os.facelite.ui.DetectionOverlayView
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

class MainActivity : ComponentActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var overlayView: DetectionOverlayView
    private lateinit var statusView: TextView
    private lateinit var recognizeButton: Button
    private lateinit var settings: RuntimeSettings
    private lateinit var telemetryWriter: TelemetryCsvWriter
    private var accountName = ""

    private val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor { task ->
        Thread(task, "CameraAnalysis")
    }
    private val controlExecutor: ExecutorService = Executors.newSingleThreadExecutor { task ->
        Thread(task, "ControlCalls")
    }
    private val completedFrames = AtomicLong(0)
    private val requestCounter = AtomicLong(0)
    private val latestDisplayedRequest = AtomicLong(-1)
    private var lastStatsTime = 0L
    private var lastStatsFrames = 0L
    private var lastStatusRenderMs = 0L
    private var lastTransientStatusMs = 0L
    private var statusSuppressedUntilMs = 0L
    private var cameraStarted = false
    private var heavyFrameCounter = 0
    private var lastFaceCount = -1
    private var lastLivenessLabel = "活体：等待"
    private var lastIdentityLabel = "身份：未识别"
    private var lastDetectionMs = 0L
    private var lastLivenessMs = 0L
    private var lastRecognitionMs = 0L
    private var lastHeavyMs = 0L
    private var lastServicePid = 0
    private var lastWorkerTid = 0L
    private var lastEndToEndMs = 0L
    private var lastRequestId = 0L
    private var cameraProvider: ProcessCameraProvider? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var previewUseCase: Preview? = null

    @Volatile
    private var inferenceClient: InferenceClient? = null

    @Volatile
    private var pendingRegistrationName: String? = null

    @Volatile
    private var recognitionEnabled = true

    @Volatile
    private var destroyed = false

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startCamera()
        } else {
            showStatus("没有摄像头权限\n请在系统设置中允许 FaceLite 使用摄像头")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        accountName = intent?.getStringExtra(AccountStore.EXTRA_ACCOUNT_NAME).orEmpty().trim()
        if (accountName.isEmpty()) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }
        settings = loadIntentSettings(intent)
        RuntimeSettingsStore.save(this, settings)
        telemetryWriter = TelemetryCsvWriter(this)
        window.statusBarColor = Color.rgb(7, 19, 35)
        window.navigationBarColor = Color.rgb(7, 19, 35)
        setContentView(R.layout.activity_main)
        bindInterface()
        initializeInferenceClient()
        ensureCameraPermission()
    }

    override fun onDestroy() {
        destroyed = true
        imageAnalysis?.clearAnalyzer()
        runCatching {
            val provider = cameraProvider
            val useCases = listOfNotNull(previewUseCase, imageAnalysis)
            if (provider != null && useCases.isNotEmpty()) {
                provider.unbind(*useCases.toTypedArray())
            }
        }
        previewUseCase = null
        imageAnalysis = null
        cameraProvider = null
        inferenceClient?.close()
        inferenceClient = null
        cameraExecutor.shutdownNow()
        controlExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun bindInterface() {
        previewView = findViewById<PreviewView>(R.id.previewView).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
        overlayView = findViewById(R.id.overlayView)
        statusView = findViewById(R.id.statusView)
        recognizeButton = findViewById(R.id.recognizeButton)
        val registerButton = findViewById<Button>(R.id.registerButton)
        val deleteButton = findViewById<Button>(R.id.deleteButton)
        val statusButton = findViewById<Button>(R.id.statusButton)

        registerButton.setOnClickListener { showRegistrationDialog() }
        recognizeButton.setOnClickListener {
            recognitionEnabled = !recognitionEnabled
            recognizeButton.setText(
                if (recognitionEnabled) {
                    R.string.action_pause_recognition
                } else {
                    R.string.action_start_recognition
                },
            )
            recognizeButton.isSelected = !recognitionEnabled
            if (!recognitionEnabled) {
                lastIdentityLabel = "身份：识别已暂停"
                renderStatus(lastFaceCount)
            }
        }
        deleteButton.setOnClickListener { showDeleteDialog() }
        statusButton.setOnClickListener { showSystemStatusDialog() }
    }

    private fun initializeInferenceClient() {
        val baseClient: InferenceClient = when (settings.mode) {
            RuntimeMode.SINGLE_PROCESS -> LocalInferenceClient(this, settings).also {
                showStatus(
                    "单进程模式\n线程 ${settings.threadCount} · 队列 ${settings.queueCapacity} · 在途 ${settings.maxInFlight}",
                )
            }

            RuntimeMode.DUAL_PROCESS -> RemoteInferenceClient(this, settings) { connected, message ->
                showStatus("双进程模式\n$message\nPID=${Process.myPid()}")
            }
        }
        inferenceClient = FramePolicyInferenceClient(baseClient, settings)
    }

    private fun loadIntentSettings(intent: android.content.Intent?): RuntimeSettings {
        var loaded = RuntimeSettingsStore.load(this)
        val profile = intent?.getStringExtra(EXTRA_WEEK7_PROFILE)
            ?.let(Week7Profiles::byId)
            ?: return loaded
        val mode = intent.getStringExtra(EXTRA_PROCESS_MODE)
            ?.let { runCatching { RuntimeMode.valueOf(it) }.getOrNull() }
            ?: loaded.mode
        loaded = loaded.copy(mode = mode).withProfile(profile)
        return loaded
    }

    private fun ensureCameraPermission() {
        if (
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            startCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun startCamera() {
        if (cameraStarted) return
        cameraStarted = true

        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener(
            {
                try {
                    val provider = providerFuture.get()
                    if (destroyed) {
                        return@addListener
                    }
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    previewUseCase = preview
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .setResolutionSelector(
                            ResolutionSelector.Builder()
                                .setResolutionStrategy(
                                    ResolutionStrategy(
                                        Size(640, 480),
                                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                                    ),
                                )
                                .build(),
                        )
                        .build()
                        .also { imageAnalysis ->
                            imageAnalysis.setAnalyzer(cameraExecutor, ::analyzeFrame)
                            this.imageAnalysis = imageAnalysis
                        }

                    cameraProvider = provider
                    provider.bindToLifecycle(
                        this,
                        CameraSelector.DEFAULT_FRONT_CAMERA,
                        preview,
                        analysis,
                    )
                } catch (error: Throwable) {
                    cameraStarted = false
                    showStatus(
                        "无法启动前置摄像头\n${error.message ?: error.javaClass.simpleName}",
                    )
                }
            },
            ContextCompat.getMainExecutor(this),
        )
    }

    private fun analyzeFrame(image: ImageProxy) {
        if (destroyed) {
            image.close()
            return
        }
        val frameArrivedNs = SystemClock.elapsedRealtimeNanos()
        Trace.beginSection("FaceLite.frame")
        try {
            val bitmap = try {
                Trace.beginSection("FaceLite.convert")
                try {
                    RgbaBitmapConverter.convert(image, mirrorHorizontally = true)
                } finally {
                    Trace.endSection()
                }
            } catch (error: Throwable) {
                showStatus("图像转换失败\n${error.message ?: error.javaClass.simpleName}")
                return
            } finally {
                image.close()
            }

            try {
                val client = inferenceClient
                if (client == null) {
                    showStatus("推理客户端尚未初始化")
                    return
                }
                heavyFrameCounter++
                val request = FrameRequest(
                    requestId = requestCounter.incrementAndGet(),
                    jpegData = encodeJpeg(bitmap),
                    runHeavyStage = heavyFrameCounter % HEAVY_FRAME_INTERVAL == 0,
                    recognize = recognitionEnabled,
                    registrationName = pendingRegistrationName,
                    frameArrivedNs = frameArrivedNs,
                )
                Trace.beginSection("FaceLite.submit")
                try {
                    client.submitFrame(
                        request,
                        InferenceCallback(
                            onResult = { result ->
                                runOnUiThread {
                                    if (!destroyed) {
                                        val displayed = result.requestId
                                        if (displayed > latestDisplayedRequest.get()) {
                                            latestDisplayedRequest.set(displayed)
                                            updateResult(result)
                                        }
                                    }
                                }
                            },
                            onError = { _, code, message ->
                                val label = when (code) {
                                    InferenceErrorCode.CLIENT_DISCONNECTED -> "推理服务未连接"
                                    InferenceErrorCode.CLIENT_BACKPRESSURE -> "客户端在途限制已满"
                                    InferenceErrorCode.SERVICE_REJECTED -> "推理队列已满"
                                    InferenceErrorCode.REQUEST_TIMEOUT -> "推理请求超时"
                                    InferenceErrorCode.FRAME_COALESCED -> "旧帧已被最新帧覆盖"
                                    else -> "推理失败"
                                }
                                val currentRequestId = request.requestId
                                val currentSettings = settings
                                controlExecutor.execute {
                                    telemetryWriter.recordError(
                                        requestId = currentRequestId,
                                        errorCode = code,
                                        message = message,
                                        settings = currentSettings,
                                    )
                                }
                                if (code != InferenceErrorCode.FRAME_COALESCED) {
                                    showInferenceError("$label\n$message")
                                }
                            },
                        ),
                    )
                } finally {
                    Trace.endSection()
                }
            } finally {
                bitmap.recycle()
            }
        } finally {
            Trace.endSection()
        }
    }

    private fun encodeJpeg(bitmap: Bitmap): ByteArray {
        Trace.beginSection("FaceLite.jpegEncode")
        try {
            var compressed = ByteArray(0)
            for (quality in intArrayOf(72, 55, 40, 25)) {
                val output = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)
                compressed = output.toByteArray()
                if (compressed.size <= MAX_JPEG_BYTES) return compressed
            }
            return compressed
        } finally {
            Trace.endSection()
        }
    }

    private fun updateResult(result: InferenceResponse) {
        completedFrames.incrementAndGet()
        val now = System.currentTimeMillis()
        if (lastStatsTime == 0L) {
            lastStatsTime = now
            lastStatsFrames = completedFrames.get()
        }
        val elapsed = now - lastStatsTime
        val fps = if (elapsed >= 500) {
            completedFrames.get().minus(lastStatsFrames) * 1000f / elapsed
        } else {
            null
        }

        lastDetectionMs = result.detectionMs
        lastLivenessMs = result.livenessMs
        lastRecognitionMs = result.recognitionMs
        lastHeavyMs = result.heavyStageMs
        lastServicePid = result.servicePid
        lastWorkerTid = result.workerTid
        lastEndToEndMs = result.endToEndMs
        lastRequestId = result.requestId

        if (result.faces.size != 1) {
            lastLivenessLabel = "活体：等待单张人脸"
            lastIdentityLabel = "身份：未识别"
        }
        val realProbability = result.livenessRealProbability
        if (realProbability != null) {
            lastLivenessLabel = if (result.livenessStable == true) {
                "活体：真人  ${"%.2f".format(realProbability)}"
            } else {
                "活体：验证中  ${"%.2f".format(realProbability)}"
            }
        }
        result.registeredName?.let { registeredName ->
            pendingRegistrationName = null
            lastIdentityLabel = "身份：已注册 $registeredName"
            toastOnUi("已注册或更新：$registeredName")
        }
        if (result.livenessStable == true && result.registeredName == null) {
            lastIdentityLabel = when {
                !recognitionEnabled -> "身份：识别已暂停"
                result.identityName != null ->
                    "身份：${result.identityName}  ${
                        "%.2f".format(result.identitySimilarity ?: 0f)
                    }"

                else -> "身份：未知或未注册"
            }
        }

        if (fps != null) {
            lastStatsTime = now
            lastStatsFrames = completedFrames.get()
        }
        val faceCount = result.faces.size
        Trace.beginSection("FaceLite.display")
        try {
            overlayView.update(result.imageWidth, result.imageHeight, result.faces)
            val nowMs = SystemClock.elapsedRealtime()
            if (
                nowMs >= statusSuppressedUntilMs &&
                (faceCount != lastFaceCount || nowMs - lastStatusRenderMs >= STATUS_TEXT_INTERVAL_MS)
            ) {
                lastFaceCount = faceCount
                lastStatusRenderMs = nowMs
                renderStatus(faceCount, fps)
            }
            val displayedNs = SystemClock.elapsedRealtimeNanos()
            val currentSettings = settings
            controlExecutor.execute {
                telemetryWriter.record(result, currentSettings, displayedNs)
            }
        } finally {
            Trace.endSection()
        }
    }

    private fun renderStatus(faceCount: Int, fps: Float? = null) {
        statusView.text = buildString {
            append("账号：$accountName\n")
            append("${modeLabel(settings.mode)}  |  人脸 $faceCount")
            append("  |  #$lastRequestId")
            append("  |  ${settings.edgeFaceVariant.name}/${settings.backpressurePolicy.name}")
            append("  |  PID ${Process.myPid()}")
            if (lastServicePid > 0 && lastServicePid != Process.myPid()) {
                append(" → $lastServicePid")
            }
            append("\n$lastLivenessLabel\n$lastIdentityLabel\n")
            append("检测 $lastDetectionMs ms")
            if (lastLivenessMs > 0) append("  |  活体 $lastLivenessMs ms")
            if (lastRecognitionMs > 0) append("  |  识别 $lastRecognitionMs ms")
            if (lastEndToEndMs > 0) append("  |  端到端 $lastEndToEndMs ms")
            if (lastWorkerTid > 0) append("  |  TID $lastWorkerTid")
            fps?.let { append("  |  ${"%.1f".format(it)} FPS") }
        }
    }

    private fun showRegistrationDialog() {
        val input = EditText(this).apply {
            hint = "姓名或身份标签"
            setSingleLine()
            setTextColor(Color.rgb(24, 51, 84))
            setHintTextColor(Color.rgb(100, 122, 146))
            backgroundTintList = ColorStateList.valueOf(Color.rgb(37, 99, 235))
        }
        val dialog = createDialogBuilder()
            .setTitle("注册人脸")
            .setView(input)
            .setNegativeButton("取消", null)
            .setPositiveButton("继续", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = input.text.toString().trim()
                if (name.isEmpty()) {
                    input.error = "请输入名称"
                    return@setOnClickListener
                }
                pendingRegistrationName = name
                showStatus("准备注册：$name\n请保持单张人脸并正对摄像头")
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun showDeleteDialog() {
        showStatus("正在读取人脸模板…")
        controlExecutor.execute {
            val names = runCatching { inferenceClient?.templateNames().orEmpty() }
                .getOrDefault(emptyList())
            runOnUiThread {
                if (destroyed) return@runOnUiThread
                if (names.isEmpty()) {
                    toastOnUi("还没有已注册的人脸模板，或推理服务尚未连接")
                    return@runOnUiThread
                }
                createDialogBuilder()
                    .setTitle("删除人脸模板")
                    .setItems(names.toTypedArray()) { _, index ->
                        val name = names[index]
                        controlExecutor.execute {
                            val deleted = runCatching {
                                inferenceClient?.deleteTemplate(name) == true
                            }.getOrDefault(false)
                            runOnUiThread {
                                if (destroyed) return@runOnUiThread
                                lastIdentityLabel = if (deleted) {
                                    "身份：已删除 $name"
                                } else {
                                    "身份：删除 $name 失败"
                                }
                                renderStatus(lastFaceCount)
                                toastOnUi(if (deleted) "已删除：$name" else "删除失败：$name")
                            }
                        }
                    }
                    .setNegativeButton("取消", null)
                    .show()
            }
        }
    }

    private fun showSystemStatusDialog() {
        val content = TextView(this).apply {
            setPadding(dp(18), dp(12), dp(18), dp(8))
            textSize = 13f
            setTextColor(Color.rgb(24, 51, 84))
            setTextIsSelectable(true)
            text = "正在读取状态…"
        }
        val handler = Handler(Looper.getMainLooper())
        var dialog: AlertDialog? = null
        val refresh = object : Runnable {
            override fun run() {
                if (destroyed || dialog?.isShowing != true) return
                controlExecutor.execute {
                    val status = runCatching { inferenceClient?.statusJson() }
                        .getOrNull()
                    runOnUiThread {
                        if (!destroyed && dialog?.isShowing == true) {
                            content.text = formatStatus(status)
                            handler.postDelayed(this, STATUS_REFRESH_MS)
                        }
                    }
                }
            }
        }
        dialog = createDialogBuilder()
            .setTitle("系统运行状态")
            .setView(content)
            .setNegativeButton("切换账号") { _, _ ->
                AccountStore.clearRemembered(this)
                startActivity(Intent(this, LoginActivity::class.java))
                finish()
            }
            .setNeutralButton("运行配置") { _, _ ->
                showRuntimeConfigDialog()
            }
            .setPositiveButton("关闭", null)
            .create()
        dialog.setOnDismissListener {
            handler.removeCallbacks(refresh)
        }
        dialog.show()
        handler.post(refresh)
    }

    private fun showRuntimeConfigDialog() {
        val configurations = RuntimeMode.entries.flatMap { mode ->
            Week7Profiles.all.map { profile -> mode to profile }
        }
        val labels = configurations.map { (mode, profile) ->
            "${modeLabel(mode)} · ${profile.label}"
        }.toTypedArray()
        var selected = configurations.indexOfFirst { (mode, profile) ->
            mode == settings.mode && profile.matches(settings)
        }.coerceAtLeast(0)

        createDialogBuilder()
            .setTitle("运行配置")
            .setSingleChoiceItems(labels, selected) { _, index ->
                selected = index
            }
            .setPositiveButton("应用并重启") { _, _ ->
                val (mode, profile) = configurations[selected]
                settings = settings.copy(mode = mode).withProfile(profile)
                RuntimeSettingsStore.save(this, settings)
                toastOnUi("配置已保存，正在重启…")
                recreate()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun formatStatus(json: String?): String {
        if (json.isNullOrBlank()) return "无法读取推理客户端状态"
        return runCatching {
            val value = JSONObject(json)
            buildString {
                append("模式：${modeLabel(settings.mode)}\n")
                append("模型/背压：${value.optString("modelVariant", settings.edgeFaceVariant.name)} / ${value.optString("backpressurePolicy", settings.backpressurePolicy.name)}\n")
                append("主进程 PID：${Process.myPid()}\n")
                append("推理进程 PID：${value.optInt("servicePid", 0).takeIf { it > 0 } ?: "-"}\n")
                append("服务连接：${if (value.optBoolean("serviceConnected", false)) "正常" else "断开/重连中"}\n")
                append("线程池：${value.optInt("threadCount", settings.threadCount)} 线程\n")
                append("队列容量/长度：${value.optInt("queueCapacity", settings.queueCapacity)} / ${value.optInt("queueSize", 0)}\n")
                append("在途任务限制/数量：${value.optInt("inFlightLimit", settings.maxInFlight)} / ${value.optInt("clientInFlight", 0)}\n")
                append("服务可用许可：${value.optInt("availablePermits", 0)}\n")
                append("活动推理线程：${value.optInt("activeWorkers", 0)}\n")
                append("覆盖/等待帧：${value.optLong("coalescedFrames", 0)} / ${if (value.optBoolean("pendingFramePresent", false)) "有" else "无"}（${value.optLong("oldestPendingAgeMs", 0)} ms）\n")
                append("已处理/丢弃/失败：${value.optLong("processedFrames", 0)} / ${value.optLong("droppedTasks", 0)} / ${value.optLong("failedTasks", 0)}\n")
                append("IPC 平均/P50/P95：${value.optLong("ipcAverageMs", 0)} / ${value.optLong("ipcP50Ms", 0)} / ${value.optLong("ipcP95Ms", 0)} ms\n")
                append("推理平均/P50/P95：${value.optLong("inferenceAverageMs", 0)} / ${value.optLong("inferenceP50Ms", 0)} / ${value.optLong("inferenceP95Ms", 0)} ms\n")
                append("最近阶段：检测 $lastDetectionMs ms，活体 $lastLivenessMs ms，识别 $lastRecognitionMs ms\n")
                append("端到端：$lastEndToEndMs ms")
            }
        }.getOrElse { "状态解析失败：${it.message}" }
    }

    private fun modeLabel(mode: RuntimeMode): String = when (mode) {
        RuntimeMode.SINGLE_PROCESS -> "单进程"
        RuntimeMode.DUAL_PROCESS -> "双进程"
    }

    private fun createDialogBuilder(): AlertDialog.Builder =
        AlertDialog.Builder(this, R.style.Theme_FaceLite_Dialog)

    private fun showStatus(message: String) {
        if (destroyed) return
        runOnUiThread {
            if (destroyed) return@runOnUiThread
            statusSuppressedUntilMs = SystemClock.elapsedRealtime() + TRANSIENT_STATUS_VISIBLE_MS
            statusView.text = message
        }
    }

    private fun showInferenceError(message: String) {
        if (destroyed) return
        runOnUiThread {
            if (destroyed) return@runOnUiThread
            val nowMs = SystemClock.elapsedRealtime()
            if (nowMs - lastTransientStatusMs < TRANSIENT_STATUS_INTERVAL_MS) return@runOnUiThread
            lastTransientStatusMs = nowMs
            statusSuppressedUntilMs = nowMs + TRANSIENT_STATUS_VISIBLE_MS
            statusView.text = message
        }
    }

    private fun toastOnUi(message: String) {
        if (destroyed) return
        runOnUiThread {
            if (destroyed) return@runOnUiThread
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val HEAVY_FRAME_INTERVAL = 3
        private const val MAX_JPEG_BYTES = 900 * 1024
        private const val STATUS_REFRESH_MS = 500L
        private const val STATUS_TEXT_INTERVAL_MS = 1_000L
        private const val TRANSIENT_STATUS_INTERVAL_MS = 5_000L
        private const val TRANSIENT_STATUS_VISIBLE_MS = 2_000L
        private const val EXTRA_WEEK7_PROFILE = "week7_profile"
        private const val EXTRA_PROCESS_MODE = "process_mode"
    }
}

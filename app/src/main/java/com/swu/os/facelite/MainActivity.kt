package com.swu.os.facelite

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.os.Trace
import android.text.InputType
import android.util.TypedValue
import android.util.Size
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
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
import com.swu.os.facelite.account.AppOnboardingStore
import com.swu.os.facelite.account.ProductBackupManager
import com.swu.os.facelite.account.ProductSettings
import com.swu.os.facelite.account.ProductSettingsStore
import com.swu.os.facelite.account.SensitiveData
import com.swu.os.facelite.camera.RgbaBitmapConverter
import com.swu.os.facelite.diagnostics.DiagnosticsExporter
import com.swu.os.facelite.history.RecognitionHistoryStore
import com.swu.os.facelite.history.RecognitionRecord
import com.swu.os.facelite.ipc.FrameRequest
import com.swu.os.facelite.ipc.InferenceCallback
import com.swu.os.facelite.ipc.InferenceClient
import com.swu.os.facelite.ipc.InferenceErrorCode
import com.swu.os.facelite.ipc.InferenceResponse
import com.swu.os.facelite.ipc.LocalInferenceClient
import com.swu.os.facelite.ipc.RemoteInferenceClient
import com.swu.os.facelite.person.PersonRecord
import com.swu.os.facelite.person.PersonStore
import com.swu.os.facelite.runtime.FramePolicyInferenceClient
import com.swu.os.facelite.runtime.RuntimeMode
import com.swu.os.facelite.runtime.RuntimeSettings
import com.swu.os.facelite.runtime.RuntimeSettingsStore
import com.swu.os.facelite.runtime.Week7Profiles
import com.swu.os.facelite.runtime.withProfile
import com.swu.os.facelite.telemetry.TelemetryCsvWriter
import com.swu.os.facelite.ui.DetectionOverlayView
import com.swu.os.facelite.ui.RecognitionTrendView
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

class MainActivity : ComponentActivity() {
    private enum class Screen {
        HOME,
        ENTRY,
        DETECT,
        PROFILE,
    }

    private data class PendingPerson(
        val name: String,
        val gender: String,
        val age: Int?,
        val label: String,
        val phone: String,
        val note: String,
    )

    private lateinit var previewView: PreviewView
    private lateinit var overlayView: DetectionOverlayView
    private lateinit var statusView: TextView
    private lateinit var hintView: TextView
    private lateinit var controls: View
    private lateinit var homePanel: View
    private lateinit var profilePanel: View
    private lateinit var homeAccountLabel: TextView
    private lateinit var homeRoleBadge: TextView
    private lateinit var homePeopleCount: TextView
    private lateinit var homeQualityValue: TextView
    private lateinit var homeTodayCount: TextView
    private lateinit var homePeopleSummary: TextView
    private lateinit var homeQualitySummary: TextView
    private lateinit var homeTrendChart: RecognitionTrendView
    private lateinit var homeTrendSummary: TextView
    private lateinit var profileAvatar: TextView
    private lateinit var profileName: TextView
    private lateinit var profilePhone: TextView
    private lateinit var profilePeopleCount: TextView
    private lateinit var profileHistoryCount: TextView
    private lateinit var profileTodayCount: TextView
    private lateinit var profileVersion: TextView
    private lateinit var recognizeButton: Button
    private lateinit var settings: RuntimeSettings
    private lateinit var productSettings: ProductSettings
    private lateinit var telemetryWriter: TelemetryCsvWriter
    private var accountName = ""
    private var accountId = ""
    private var accountPhone = ""
    private var screen = Screen.HOME

    private val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor { task ->
        Thread(task, "CameraAnalysis")
    }
    private val controlExecutor: ExecutorService = Executors.newSingleThreadExecutor { task ->
        Thread(task, "ControlCalls")
    }
    private val completedFrames = AtomicLong(0)
    private val requestCounter = AtomicLong(0)
    private val latestDisplayedRequest = AtomicLong(-1)
    private val lastHistoryAt = mutableMapOf<String, Long>()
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
    private var pendingBackupPassphrase: String? = null

    @Volatile
    private var inferenceClient: InferenceClient? = null

    @Volatile
    private var pendingPerson: PendingPerson? = null

    @Volatile
    private var recognitionEnabled = true

    @Volatile
    private var destroyed = false

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startCamera()
        } else if (screen == Screen.ENTRY) {
            showStatus("没有摄像头权限\n请在系统设置中允许 FaceLite 使用摄像头")
        } else if (screen == Screen.DETECT) {
            toastOnUi("需要摄像头权限才能检测")
        }
    }

    private val createBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        val passphrase = pendingBackupPassphrase.orEmpty()
        pendingBackupPassphrase = null
        if (uri == null) return@registerForActivityResult
        controlExecutor.execute {
            val result = runCatching {
                val output = contentResolver.openOutputStream(uri)
                    ?: error("无法打开目标文件")
                output.bufferedWriter().use { writer ->
                    writer.write(ProductBackupManager.buildJson(this, passphrase))
                }
            }
            runOnUiThread {
                if (!destroyed) {
                    result.onSuccess { toastOnUi("备份已保存") }
                        .onFailure { toastOnUi("备份失败：${it.message}") }
                }
            }
        }
    }

    private val restoreBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        val passphrase = pendingBackupPassphrase.orEmpty()
        pendingBackupPassphrase = null
        if (uri == null) return@registerForActivityResult
        controlExecutor.execute {
            val restored = runCatching {
                val text = contentResolver.openInputStream(uri)
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    ?: return@runCatching false
                ProductBackupManager.restoreJson(this, text, passphrase)
            }.getOrDefault(false)
            runOnUiThread {
                if (!destroyed) {
                    if (restored) {
                        AccountStore.clearRemembered(this)
                        toastOnUi("恢复成功，请重新登录")
                        startActivity(Intent(this, LoginActivity::class.java))
                        finish()
                    } else {
                        toastOnUi("备份文件无效或版本不兼容")
                    }
                }
            }
        }
    }

    private val importPeopleLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        controlExecutor.execute {
            val imported = runCatching {
                val text = contentResolver.openInputStream(uri)
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    ?: return@runCatching 0
                PersonStore.importCsv(this, accountId, text)
            }.getOrDefault(0)
            runOnUiThread {
                if (!destroyed) {
                    updateProfileUi()
                    toastOnUi(
                        if (imported > 0) {
                            "已导入 $imported 条人员资料，请按需录入人脸"
                        } else {
                            "未找到可导入的人员数据"
                        },
                    )
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        accountName = intent?.getStringExtra(AccountStore.EXTRA_ACCOUNT_NAME).orEmpty().trim()
        accountId = intent?.getStringExtra(AccountStore.EXTRA_ACCOUNT_ID).orEmpty().trim()
        val remembered = AccountStore.rememberedAccount(this)
        val providedAccount = accountId.takeIf { it.isNotEmpty() }
            ?.let { AccountStore.findById(this, it) }
        val debuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!debuggable && accountName.isNotEmpty() && providedAccount == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }
        if (accountName.isEmpty()) {
            if (remembered == null) {
                startActivity(Intent(this, LoginActivity::class.java))
                finish()
                return
            }
            accountName = remembered.name
            accountId = remembered.accountId
        }
        if (accountId.isEmpty()) {
            accountId = remembered?.accountId ?: AccountStore.accountIdForName(accountName)
        }
        if (providedAccount != null) accountName = providedAccount.name
        accountPhone = AccountStore.findById(this, accountId)?.phone
            ?: remembered?.phone
            ?: ""

        settings = loadIntentSettings(intent)
        productSettings = ProductSettingsStore.load(this)
        RuntimeSettingsStore.save(this, settings)
        telemetryWriter = TelemetryCsvWriter(this)
        window.statusBarColor = Color.rgb(7, 19, 35)
        window.navigationBarColor = Color.rgb(7, 19, 35)
        setContentView(R.layout.activity_main)
        bindInterface()
        applyProductDisplaySettings()
        initializeInferenceClient()
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (screen == Screen.HOME) {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    } else {
                        showScreen(Screen.HOME)
                    }
                }
            },
        )
        showScreen(Screen.HOME)
        showOnboardingIfNeeded()
    }

    override fun onStart() {
        super.onStart()
        if (accountId.isEmpty()) return
        val elapsedMs = ProductSettingsStore.consumeBackgroundElapsedMs(this)
        val lockMinutes = productSettings.autoRelockMinutes
        if (lockMinutes > 0 && elapsedMs >= lockMinutes * 60_000L) {
            AccountStore.clearRemembered(this)
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }
    }

    override fun onStop() {
        if (accountId.isNotEmpty() && !isFinishing) {
            ProductSettingsStore.markBackground(this)
        }
        super.onStop()
    }

    override fun onDestroy() {
        destroyed = true
        stopCamera()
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
        hintView = findViewById(R.id.hintView)
        controls = findViewById(R.id.controls)
        homePanel = findViewById(R.id.homePanel)
        profilePanel = findViewById(R.id.profilePanel)
        homeAccountLabel = findViewById(R.id.homeAccountLabel)
        profileAvatar = findViewById(R.id.profileAvatar)
        profileName = findViewById(R.id.profileName)
        profilePhone = findViewById(R.id.profilePhone)
        profilePeopleCount = findViewById(R.id.profilePeopleCount)
        profileHistoryCount = findViewById(R.id.profileHistoryCount)
        profileTodayCount = findViewById(R.id.profileTodayCount)
        profileVersion = findViewById(R.id.profileVersion)
        recognizeButton = findViewById(R.id.recognizeButton)
        homeRoleBadge = findViewById(R.id.homeRoleBadge)
        homePeopleCount = findViewById(R.id.homePeopleCount)
        homeQualityValue = findViewById(R.id.homeQualityValue)
        homeTodayCount = findViewById(R.id.homeTodayCount)
        homePeopleSummary = findViewById(R.id.homePeopleSummary)
        homeQualitySummary = findViewById(R.id.homeQualitySummary)
        homeTrendChart = findViewById(R.id.homeTrendChart)
        homeTrendSummary = findViewById(R.id.homeTrendSummary)

        val registerButton = findViewById<Button>(R.id.registerButton)
        val deleteButton = findViewById<Button>(R.id.deleteButton)
        val statusButton = findViewById<Button>(R.id.statusButton)

        findViewById<View>(R.id.homePeopleButton).setOnClickListener { showPeopleDialog() }
        findViewById<View>(R.id.homeQualityButton).setOnClickListener { showQualityDialog() }
        findViewById<View>(R.id.homeTrendCard).setOnClickListener { showHistoryDialog() }
        findViewById<View>(R.id.homeImportButton).setOnClickListener {
            if (ensureAdmin("批量导入人员")) {
                importPeopleLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain"))
            }
        }
        findViewById<View>(R.id.homeBackupButton).setOnClickListener {
            if (ensureAdmin("备份与恢复")) showBackupDialog()
        }
        findViewById<View>(R.id.navHome).setOnClickListener { showScreen(Screen.HOME) }
        findViewById<View>(R.id.navEntry).setOnClickListener { showScreen(Screen.ENTRY) }
        findViewById<View>(R.id.navDetect).setOnClickListener { showScreen(Screen.DETECT) }
        findViewById<View>(R.id.navProfile).setOnClickListener { showScreen(Screen.PROFILE) }
        findViewById<View>(R.id.profileBackButton).setOnClickListener {
            showScreen(Screen.HOME)
        }
        statusButton.setOnClickListener { showScreen(Screen.HOME) }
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

        findViewById<View>(R.id.profileAccountCard).setOnClickListener {
            showPersonalInfoDialog()
        }
        findViewById<View>(R.id.profilePeopleRow).setOnClickListener {
            showPeopleDialog()
        }
        findViewById<View>(R.id.profileHistoryRow).setOnClickListener {
            showHistoryDialog()
        }
        findViewById<View>(R.id.profileStatusRow).setOnClickListener {
            showSystemStatusDialog()
        }
        findViewById<View>(R.id.profileSettingsRow).setOnClickListener {
            showSettingsDialog()
        }
        findViewById<View>(R.id.profileBackupRow).setOnClickListener {
            showBackupDialog()
        }
        findViewById<View>(R.id.profileHelpRow).setOnClickListener {
            showHelpDialog()
        }
        findViewById<View>(R.id.profileLogoutRow).setOnClickListener {
            showLogoutDialog()
        }
    }

    private fun showScreen(next: Screen) {
        if (screen != next) stopCamera()
        screen = next
        val cameraVisible = next == Screen.ENTRY || next == Screen.DETECT
        val entryVisible = next == Screen.ENTRY
        homePanel.visibility = if (next == Screen.HOME) View.VISIBLE else View.GONE
        profilePanel.visibility = if (next == Screen.PROFILE) View.VISIBLE else View.GONE
        previewView.visibility = if (cameraVisible) View.VISIBLE else View.GONE
        overlayView.visibility = if (cameraVisible) View.VISIBLE else View.GONE
        statusView.visibility = if (entryVisible) View.VISIBLE else View.GONE
        hintView.visibility = if (entryVisible) View.VISIBLE else View.GONE
        controls.visibility = if (entryVisible) View.VISIBLE else View.GONE
        if (next != Screen.ENTRY) {
            pendingPerson = null
        }
        if (next == Screen.PROFILE || next == Screen.HOME) {
            updateProfileUi()
            syncLegacyTemplateRecords()
        }
        updateNavSelection()
        if (cameraVisible) {
            lastFaceCount = -1
            overlayView.update(0, 0, emptyList(), emptyList())
            ensureCameraPermission()
        }
    }

    private fun applyProductDisplaySettings() {
        val scale = productSettings.resultTextScale
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * scale)
        overlayView.setLabelScale(scale)
    }

    private fun updateNavSelection() {
        findViewById<View>(R.id.navHome).isSelected = screen == Screen.HOME
        findViewById<View>(R.id.navEntry).isSelected = screen == Screen.ENTRY
        findViewById<View>(R.id.navDetect).isSelected = screen == Screen.DETECT
        findViewById<View>(R.id.navProfile).isSelected = screen == Screen.PROFILE
    }

    private fun ensureAdmin(action: String): Boolean {
        val account = AccountStore.findById(this, accountId)
        if (account?.role == AccountStore.ROLE_ADMIN) return true
        createDialogBuilder()
            .setTitle("需要管理员权限")
            .setMessage("“$action”仅管理员账号可以操作。")
            .setPositiveButton("知道了", null)
            .show()
        return false
    }

    private fun initializeInferenceClient() {
        val baseClient: InferenceClient = when (settings.mode) {
            RuntimeMode.SINGLE_PROCESS -> LocalInferenceClient(this, settings)
            RuntimeMode.DUAL_PROCESS -> RemoteInferenceClient(this, settings) { _, _ -> }
        }
        inferenceClient = FramePolicyInferenceClient(baseClient, settings)
    }

    private fun loadIntentSettings(intent: Intent?): RuntimeSettings {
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
        if (cameraStarted || destroyed) return
        cameraStarted = true
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener(
            {
                try {
                    val provider = providerFuture.get()
                    if (destroyed) return@addListener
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
                        .also { analyzer ->
                            analyzer.setAnalyzer(cameraExecutor, ::analyzeFrame)
                            imageAnalysis = analyzer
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
                    if (screen == Screen.ENTRY) {
                        showStatus(
                            "无法启动前置摄像头\n${error.message ?: error.javaClass.simpleName}",
                        )
                    } else if (screen == Screen.DETECT) {
                        toastOnUi("无法启动前置摄像头")
                    }
                }
            },
            ContextCompat.getMainExecutor(this),
        )
    }

    private fun stopCamera() {
        imageAnalysis?.clearAnalyzer()
        val provider = cameraProvider
        val useCases = listOfNotNull(previewUseCase, imageAnalysis)
        if (provider != null && useCases.isNotEmpty()) {
            runCatching { provider.unbind(*useCases.toTypedArray()) }
        }
        previewUseCase = null
        imageAnalysis = null
        cameraProvider = null
        cameraStarted = false
    }

    private fun analyzeFrame(image: ImageProxy) {
        if (destroyed || (screen != Screen.ENTRY && screen != Screen.DETECT)) {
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
                if (screen == Screen.ENTRY) {
                    showStatus("图像转换失败\n${error.message ?: error.javaClass.simpleName}")
                }
                return
            } finally {
                image.close()
            }

            try {
                val client = inferenceClient
                if (client == null) {
                    if (screen == Screen.ENTRY) showStatus("推理客户端尚未初始化")
                    return
                }
                heavyFrameCounter++
                val detecting = screen == Screen.DETECT
                val draft = if (screen == Screen.ENTRY) pendingPerson else null
                val request = FrameRequest(
                    requestId = requestCounter.incrementAndGet(),
                    jpegData = encodeJpeg(bitmap),
                    runHeavyStage = detecting || heavyFrameCounter % HEAVY_FRAME_INTERVAL == 0,
                    recognize = detecting || recognitionEnabled,
                    registrationName = draft?.name,
                    ownerAccountId = accountId,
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
                                if (
                                    screen == Screen.ENTRY &&
                                    code != InferenceErrorCode.FRAME_COALESCED
                                ) {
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

        result.registeredName?.let { registeredName ->
            finishRegistration(registeredName, result.enrollmentQualityScore)
            lastIdentityLabel = "身份：已注册 $registeredName"
            val quality = result.enrollmentQualityScore?.let { " · $it 分" }.orEmpty()
            toastOnUi("已注册或更新：$registeredName$quality")
        }
        if (result.registrationRejected) {
            val quality = result.enrollmentQualityScore ?: 0
            lastIdentityLabel = "身份：录入质量不足 $quality/100"
            toastOnUi("录入质量不足（$quality/100）\n请靠近、正对屏幕并保证光线充足")
        }
        if (result.livenessStable == true && result.registeredName == null) {
            lastLivenessLabel = "活体：真人  ${"%.2f".format(result.livenessRealProbability ?: 0f)}"
            lastIdentityLabel = when {
                !recognitionEnabled && screen == Screen.ENTRY -> "身份：识别已暂停"
                result.identityName != null ->
                    "身份：${result.identityName}  ${"%.2f".format(result.identitySimilarity ?: 0f)}"
                else -> "身份：未知或未注册"
            }
        } else if (result.faces.size != 1) {
            lastLivenessLabel = "活体：等待单张人脸"
            lastIdentityLabel = "身份：未识别"
        }
        recordRecognitions(result)
        if (fps != null) {
            lastStatsTime = now
            lastStatsFrames = completedFrames.get()
        }

        val faceCount = result.faces.size
        Trace.beginSection("FaceLite.display")
        try {
            overlayView.update(
                result.imageWidth,
                result.imageHeight,
                result.faces,
                result.faceLabels,
            )
            if (screen == Screen.ENTRY) {
                val nowMs = SystemClock.elapsedRealtime()
                if (
                    nowMs >= statusSuppressedUntilMs &&
                    (faceCount != lastFaceCount || nowMs - lastStatusRenderMs >= STATUS_TEXT_INTERVAL_MS)
                ) {
                    lastFaceCount = faceCount
                    lastStatusRenderMs = nowMs
                    renderStatus(faceCount, fps)
                }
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

    private fun finishRegistration(ownerVisibleName: String, qualityScore: Int?) {
        val draft = pendingPerson ?: return
        val now = System.currentTimeMillis()
        val personId = PersonStore.personIdFor(accountId, draft.name)
        val existing = PersonStore.find(this, accountId, personId)
        PersonStore.upsert(
            this,
            PersonRecord(
                personId = personId,
                ownerAccountId = accountId,
                name = draft.name,
                gender = draft.gender,
                age = draft.age,
                label = draft.label,
                phone = draft.phone,
                note = draft.note,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
                qualityScore = qualityScore,
            ),
        )
        pendingPerson = null
        updateProfileUi()
        feedbackSuccess()
    }

    private fun recordRecognitions(result: InferenceResponse) {
        val names = buildSet {
            result.identityName?.let(::add)
            result.faceLabels
                .filter { it.startsWith("已识别：") }
                .forEach { add(it.removePrefix("已识别：")) }
        }
        if (names.isEmpty()) return
        val now = SystemClock.elapsedRealtime()
        names.forEach { name ->
            val previous = lastHistoryAt[name] ?: 0L
            val similarity = if (result.identityName == name) {
                result.identitySimilarity ?: 0f
            } else {
                0f
            }
            if (now - previous >= HISTORY_DEBOUNCE_MS) {
                lastHistoryAt[name] = now
                controlExecutor.execute {
                    RecognitionHistoryStore.add(
                        context = this,
                        ownerAccountId = accountId,
                        personName = name,
                        similarity = similarity,
                        livenessPassed = result.livenessStable == true ||
                            result.faceLabels.any { it == "已识别：$name" },
                    )
                }
                feedbackSuccess()
            }
        }
    }

    private fun feedbackSuccess() {
        if (!productSettings.feedbackEnabled || destroyed) return
        runOnUiThread {
            if (destroyed) return@runOnUiThread
            window.decorView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            runCatching {
                val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 35)
                tone.startTone(ToneGenerator.TONE_PROP_BEEP, 80)
                Handler(Looper.getMainLooper()).postDelayed({ tone.release() }, 140)
            }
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
            fps?.let { append("  |  ${"%.1f".format(it)} FPS") }
        }
    }

    private fun showRegistrationDialog() {
        val nameInput = dialogInput(getString(R.string.register_name_label), InputType.TYPE_CLASS_TEXT)
        val genderInput = dialogInput(getString(R.string.register_gender_label), InputType.TYPE_CLASS_TEXT)
        val ageInput = dialogInput(getString(R.string.register_age_label), InputType.TYPE_CLASS_NUMBER)
        val labelInput = dialogInput(getString(R.string.register_code_label), InputType.TYPE_CLASS_TEXT)
        val phoneInput = dialogInput(getString(R.string.register_phone_label), InputType.TYPE_CLASS_PHONE)
        val noteInput = dialogInput(getString(R.string.register_note_label), InputType.TYPE_CLASS_TEXT)
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(nameInput)
            addView(genderInput)
            addView(ageInput)
            addView(labelInput)
            addView(phoneInput)
            addView(noteInput)
        }
        val scroll = ScrollView(this).apply { addView(form) }
        val dialog = createDialogBuilder()
            .setTitle("录入人员信息")
            .setView(scroll)
            .setNegativeButton("取消", null)
            .setPositiveButton("开始录入", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = nameInput.text.toString().trim()
                val ageText = ageInput.text.toString().trim()
                val phone = phoneInput.text.toString().trim()
                if (name.isEmpty()) {
                    nameInput.error = "请输入姓名"
                    return@setOnClickListener
                }
                val age = ageText.takeIf { it.isNotEmpty() }?.toIntOrNull()
                if (ageText.isNotEmpty() && (age == null || age !in 1..120)) {
                    ageInput.error = "请输入 1-120 的年龄"
                    return@setOnClickListener
                }
                if (phone.isNotEmpty() && !PHONE_PATTERN.matches(phone)) {
                    phoneInput.error = "请输入 11 位手机号"
                    return@setOnClickListener
                }
                pendingPerson = PendingPerson(
                    name = name,
                    gender = genderInput.text.toString().trim(),
                    age = age,
                    label = labelInput.text.toString().trim(),
                    phone = phone,
                    note = noteInput.text.toString().trim(),
                )
                showStatus("准备录入：$name\n请保持单张真人脸并正对摄像头")
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun dialogInput(hintText: String, inputType: Int): EditText = EditText(this).apply {
        hint = hintText
        this.inputType = inputType
        setSingleLine()
        setTextColor(Color.rgb(24, 51, 84))
        setHintTextColor(Color.rgb(100, 122, 146))
        backgroundTintList = ColorStateList.valueOf(Color.rgb(37, 99, 235))
    }

    private fun showDeleteDialog() {
        if (!ensureAdmin("删除人脸模板")) return
        showStatus("正在读取人脸模板…")
        controlExecutor.execute {
            val names = runCatching { inferenceClient?.templateNames(accountId).orEmpty() }
                .getOrDefault(emptyList())
            runOnUiThread {
                if (destroyed) return@runOnUiThread
                if (names.isEmpty()) {
                    toastOnUi("当前账号还没有已录入的人脸模板")
                    return@runOnUiThread
                }
                createDialogBuilder()
                    .setTitle("删除人脸模板")
                    .setItems(names.toTypedArray()) { _, index ->
                        val name = names[index]
                        controlExecutor.execute {
                            val deleted = runCatching {
                                inferenceClient?.deleteTemplate(accountId, name) == true
                            }.getOrDefault(false)
                            if (deleted) {
                                PersonStore.all(this, accountId)
                                    .firstOrNull { it.name == name }
                                    ?.let { PersonStore.delete(this, accountId, it.personId) }
                            }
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

    private fun updateProfileUi() {
        val people = PersonStore.all(this, accountId)
        val history = RecognitionHistoryStore.all(this, accountId)
        val account = AccountStore.findById(this, accountId)
        val isAdmin = account?.role == AccountStore.ROLE_ADMIN
        homeRoleBadge.text = getString(
            if (isAdmin) R.string.home_role_admin else R.string.home_role_user,
        )
        homeRoleBadge.contentDescription = getString(
            if (isAdmin) R.string.role_admin_description else R.string.role_user_description,
        )
        homeAccountLabel.text = if (accountPhone.isEmpty()) {
            getString(R.string.home_account_no_phone, accountName)
        } else {
            getString(
                R.string.home_account_format,
                accountName,
                SensitiveData.maskPhone(accountPhone),
            )
        }
        val numberFormat = NumberFormat.getIntegerInstance()
        homePeopleCount.text = numberFormat.format(people.size)
        val scored = people.filter { it.qualityScore != null }
        homeQualityValue.text = if (scored.isEmpty()) {
            "--"
        } else {
            numberFormat.format(scored.sumOf { it.qualityScore ?: 0 } / scored.size)
        }
        val todayCount = RecognitionHistoryStore.todayCount(this, accountId)
        homeTodayCount.text = numberFormat.format(todayCount)
        homePeopleSummary.text = if (people.isEmpty()) {
            getString(R.string.home_people_empty)
        } else {
            getString(R.string.home_people_count, people.size)
        }
        val latest = scored.maxByOrNull { it.updatedAt }
        homeQualitySummary.text = latest?.qualityScore?.let { score ->
            getString(R.string.home_quality_latest, latest.name, score)
        } ?: getString(R.string.home_quality_empty)
        val last7Days = RecognitionHistoryStore.last7DayCounts(this, accountId)
        homeTrendChart.setData(last7Days)
        homeTrendSummary.text = if (last7Days.sum() == 0) {
            getString(R.string.home_trend_empty)
        } else {
            getString(R.string.home_trend_summary, last7Days.sum())
        }
        profileAvatar.text = SensitiveData.avatarText(accountName)
        profileName.text = accountName
        val maskedPhone = if (accountPhone.isEmpty()) {
            "未绑定手机号"
        } else {
            SensitiveData.maskPhone(accountPhone)
        }
        val roleLabel = getString(if (isAdmin) R.string.home_role_admin else R.string.home_role_user)
        profilePhone.text = getString(R.string.profile_identity_format, maskedPhone, roleLabel)
        profilePeopleCount.text = numberFormat.format(people.size)
        profileHistoryCount.text = numberFormat.format(history.size)
        profileTodayCount.text = numberFormat.format(RecognitionHistoryStore.todayCount(this, accountId))
        val version = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        }.getOrDefault("")
        profileVersion.text = getString(R.string.profile_version_format, version)
    }

    private fun syncLegacyTemplateRecords() {
        controlExecutor.execute {
            val names = runCatching {
                inferenceClient?.templateNames(accountId).orEmpty()
            }.getOrDefault(emptyList())
            if (names.isEmpty()) return@execute
            val existingNames = PersonStore.all(this, accountId).map { it.name }.toSet()
            val now = System.currentTimeMillis()
            names.filterNot { it in existingNames }.forEach { name ->
                PersonStore.upsert(
                    this,
                    PersonRecord(
                        personId = PersonStore.personIdFor(accountId, name),
                        ownerAccountId = accountId,
                        name = name,
                        label = "已迁移模板",
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            }
            runOnUiThread {
                if (!destroyed) updateProfileUi()
            }
        }
    }

    private fun showPersonalInfoDialog() {
        val account = AccountStore.findById(this, accountId)
        val message = buildString {
            append("姓名：${account?.name ?: accountName}\n")
            append("身份证号：${SensitiveData.maskIdCard(account?.idCard.orEmpty())}\n")
            append("手机号：${SensitiveData.maskPhone(account?.phone ?: accountPhone)}")
        }
        createDialogBuilder()
            .setTitle("个人信息")
            .setMessage(message)
            .setNeutralButton("修改资料") { _, _ -> showEditProfileDialog() }
            .setPositiveButton("关闭", null)
            .show()
    }

    private fun showEditProfileDialog() {
        val account = AccountStore.findById(this, accountId) ?: return
        val nameInput = dialogInput("姓名", InputType.TYPE_CLASS_TEXT).apply {
            setText(account.name)
        }
        val idInput = dialogInput("身份证号", InputType.TYPE_CLASS_TEXT).apply {
            setText(account.idCard)
        }
        val phoneInput = dialogInput("手机号", InputType.TYPE_CLASS_PHONE).apply {
            setText(account.phone)
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(nameInput)
            addView(idInput)
            addView(phoneInput)
        }
        val dialog = createDialogBuilder()
            .setTitle("修改个人信息")
            .setView(ScrollView(this).apply { addView(form) })
            .setNegativeButton("取消", null)
            .setPositiveButton("保存", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = nameInput.text.toString().trim()
                val idCard = idInput.text.toString().trim()
                val phone = phoneInput.text.toString().trim()
                if (name.isEmpty()) {
                    nameInput.error = "请输入姓名"
                    return@setOnClickListener
                }
                if (!ID_PATTERN.matches(idCard)) {
                    idInput.error = "请输入 18 位身份证号"
                    return@setOnClickListener
                }
                if (!PHONE_PATTERN.matches(phone)) {
                    phoneInput.error = "请输入 11 位手机号"
                    return@setOnClickListener
                }
                if (!AccountStore.updateProfile(this, accountId, name, idCard, phone)) {
                    idInput.error = "该身份证号已被其他账号使用"
                    return@setOnClickListener
                }
                accountName = name
                accountPhone = phone
                homeAccountLabel.text = buildString {
                    append(accountName)
                    append(" · ${SensitiveData.maskPhone(accountPhone)}")
                }
                updateProfileUi()
                toastOnUi("个人信息已更新")
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun showSettingsDialog() {
        val items = arrayOf(
            "自动重新验证（${productSettings.autoRelockMinutes} 分钟）",
            "声音与震动反馈：${if (productSettings.feedbackEnabled) "开" else "关"}",
            "识别文字大小",
            "修改密码",
            "隐私说明",
            "清空识别记录",
            "清空当前账号人员库",
            "高级运行配置",
            "恢复默认设置",
        )
        createDialogBuilder()
            .setTitle("设置")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> showAutoRelockDialog()
                    1 -> showFeedbackDialog()
                    2 -> showTextScaleDialog()
                    3 -> showChangePasswordDialog()
                    4 -> showPrivacyDialog()
                    5 -> confirmClearHistory()
                    6 -> confirmClearPeople()
                    7 -> confirmAdvancedRuntimeConfig()
                    8 -> confirmResetSettings()
                }
            }
            .setNegativeButton("关闭", null)
            .show()
    }

    private fun showAutoRelockDialog() {
        val minutes = intArrayOf(0, 1, 5, 15, 30)
        val labels = arrayOf("关闭", "1 分钟", "5 分钟", "15 分钟", "30 分钟")
        var selected = minutes.indexOf(productSettings.autoRelockMinutes).coerceAtLeast(0)
        createDialogBuilder()
            .setTitle("自动重新验证")
            .setSingleChoiceItems(labels, selected) { _, index -> selected = index }
            .setNegativeButton("取消", null)
            .setPositiveButton("保存") { _, _ ->
                productSettings = productSettings.copy(
                    autoRelockMinutes = minutes[selected],
                ).normalized()
                ProductSettingsStore.save(this, productSettings)
                toastOnUi("自动重新验证已更新")
            }
            .show()
    }

    private fun showFeedbackDialog() {
        val labels = arrayOf("开启", "关闭")
        val selected = if (productSettings.feedbackEnabled) 0 else 1
        createDialogBuilder()
            .setTitle("声音与震动反馈")
            .setSingleChoiceItems(labels, selected) { _, index ->
                productSettings = productSettings.copy(feedbackEnabled = index == 0)
                ProductSettingsStore.save(this, productSettings)
                toastOnUi("反馈设置已更新")
            }
            .setPositiveButton("关闭", null)
            .show()
    }

    private fun showTextScaleDialog() {
        val scales = floatArrayOf(1f, 1.2f, 1.4f)
        val labels = arrayOf("标准", "大", "特大")
        var selected = scales.indexOfFirst {
            kotlin.math.abs(it - productSettings.resultTextScale) < 0.05f
        }.coerceAtLeast(0)
        createDialogBuilder()
            .setTitle("识别文字大小")
            .setSingleChoiceItems(labels, selected) { _, index -> selected = index }
            .setNegativeButton("取消", null)
            .setPositiveButton("保存") { _, _ ->
                productSettings = productSettings.copy(resultTextScale = scales[selected])
                ProductSettingsStore.save(this, productSettings)
                applyProductDisplaySettings()
                toastOnUi("文字大小已更新")
            }
            .show()
    }

    private fun showPrivacyDialog() {
        createDialogBuilder()
            .setTitle("隐私说明")
            .setMessage(
                "FaceLite 在本机离线运行。\n\n" +
                    "• 账号密码使用加盐哈希保存，不保存明文。\n" +
                    "• 人脸只保存 512 维特征，不保存注册照片。\n" +
                    "• 人员资料和识别记录归属于当前账号。\n" +
                    "• 不请求网络，不上传任何数据。\n" +
                    "• 可在设置中清空记录、人员库或恢复默认设置。\n" +
                    "• 备份文件由用户自行选择保存位置。",
            )
            .setPositiveButton("关闭", null)
            .show()
    }

    private fun showChangePasswordDialog() {
        val oldInput = dialogInput("当前密码", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        val newInput = dialogInput("新密码（至少 4 位）", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(oldInput)
            addView(newInput)
        }
        val dialog = createDialogBuilder()
            .setTitle("修改密码")
            .setView(form)
            .setNegativeButton("取消", null)
            .setPositiveButton("保存", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val oldPassword = oldInput.text.toString()
                val newPassword = newInput.text.toString()
                if (newPassword.length < 4) {
                    newInput.error = "新密码至少需要 4 位"
                    return@setOnClickListener
                }
                if (!AccountStore.changePassword(this, accountId, oldPassword, newPassword)) {
                    oldInput.error = "当前密码不正确"
                    return@setOnClickListener
                }
                toastOnUi("密码已修改")
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun confirmClearHistory() {
        if (!ensureAdmin("清空识别记录")) return
        createDialogBuilder()
            .setTitle("清空识别记录")
            .setMessage("将删除当前账号的全部识别记录，且无法恢复。")
            .setNegativeButton("取消", null)
            .setPositiveButton("确认清空") { _, _ ->
                RecognitionHistoryStore.clear(this, accountId)
                updateProfileUi()
                toastOnUi("识别记录已清空")
            }
            .show()
    }

    private fun confirmClearPeople() {
        if (!ensureAdmin("清空当前账号人员库")) return
        createDialogBuilder()
            .setTitle("清空人员库")
            .setMessage("将删除当前账号的全部人员资料和人脸模板，且无法恢复。")
            .setNegativeButton("取消", null)
            .setPositiveButton("确认清空") { _, _ ->
                controlExecutor.execute {
                    inferenceClient?.templateNames(accountId).orEmpty().forEach { name ->
                        inferenceClient?.deleteTemplate(accountId, name)
                    }
                    PersonStore.clearOwner(this, accountId)
                    runOnUiThread {
                        if (!destroyed) {
                            updateProfileUi()
                            toastOnUi("人员库已清空")
                        }
                    }
                }
            }
            .show()
    }

    private fun confirmAdvancedRuntimeConfig() {
        if (!ensureAdmin("高级运行配置")) return
        createDialogBuilder()
            .setTitle("高级运行配置")
            .setMessage("高级设置会改变进程模式、线程、队列、背压和模型变体，仅建议实验或维护人员修改。")
            .setNegativeButton("取消", null)
            .setPositiveButton("继续进入") { _, _ -> showRuntimeConfigDialog() }
            .show()
    }

    private fun confirmResetSettings() {
        createDialogBuilder()
            .setTitle("恢复默认设置")
            .setMessage("将恢复普通设置和运行配置，不删除账号、人员库和识别记录。")
            .setNegativeButton("取消", null)
            .setPositiveButton("恢复默认") { _, _ ->
                productSettings = ProductSettings()
                ProductSettingsStore.save(this, productSettings)
                RuntimeSettingsStore.save(this, RuntimeSettings())
                toastOnUi("已恢复默认配置")
                recreate()
            }
            .show()
    }

    private fun showPeopleDialog() {
        val people = PersonStore.all(this, accountId)
        if (people.isEmpty()) {
            toastOnUi("当前账号还未录入人员")
            return
        }
        val labels = people.map { person ->
            person.label.takeIf { it.isNotEmpty() }?.let { "${person.name} · $it" } ?: person.name
        }.toTypedArray()
        createDialogBuilder()
            .setTitle("已录入人员（${people.size}）")
            .setItems(labels) { _, index -> showPersonDetail(people[index]) }
            .setNeutralButton("搜索人员") { _, _ -> showPeopleSearchDialog(people) }
            .setNegativeButton("关闭", null)
            .show()
    }

    private fun showPeopleSearchDialog(people: List<PersonRecord>) {
        val input = dialogInput("输入姓名或编号", InputType.TYPE_CLASS_TEXT)
        val dialog = createDialogBuilder()
            .setTitle("搜索人员")
            .setView(input)
            .setNegativeButton("取消", null)
            .setPositiveButton("查找", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val query = input.text.toString().trim()
                if (query.isEmpty()) {
                    input.error = "请输入搜索内容"
                    return@setOnClickListener
                }
                val matches = people.filter {
                    it.name.contains(query, ignoreCase = true) ||
                        it.label.contains(query, ignoreCase = true)
                }
                dialog.dismiss()
                when (matches.size) {
                    0 -> toastOnUi("没有找到匹配人员")
                    1 -> showPersonDetail(matches.first())
                    else -> showPeopleDialogForList(matches)
                }
            }
        }
        dialog.show()
    }

    private fun showPeopleDialogForList(people: List<PersonRecord>) {
        val labels = people.map { person ->
            person.label.takeIf { it.isNotEmpty() }?.let { "${person.name} · $it" } ?: person.name
        }.toTypedArray()
        createDialogBuilder()
            .setTitle("搜索结果（${people.size}）")
            .setItems(labels) { _, index -> showPersonDetail(people[index]) }
            .setNegativeButton("关闭", null)
            .show()
    }

    private fun showPersonDetail(person: PersonRecord) {
        val message = buildString {
            append("姓名：${person.name}\n")
            if (person.gender.isNotEmpty()) append("性别：${person.gender}\n")
            person.age?.let { append("年龄：$it\n") }
            if (person.label.isNotEmpty()) append("编号/标签：${person.label}\n")
            if (person.phone.isNotEmpty()) append("手机号：${SensitiveData.maskPhone(person.phone)}\n")
            if (person.note.isNotEmpty()) append("备注：${person.note}\n")
            person.qualityScore?.let { append("最近录入质量：$it/100\n") }
            append("每人最多保留 3 张模板，重新录入会新增模板。\n")
            append("更新时间：${formatTime(person.updatedAt)}")
        }
        createDialogBuilder()
            .setTitle(person.name)
            .setMessage(message)
            .setNeutralButton("删除人员") { _, _ ->
                if (ensureAdmin("删除人员")) {
                    controlExecutor.execute {
                        inferenceClient?.deleteTemplate(accountId, person.name)
                        PersonStore.delete(this, accountId, person.personId)
                        runOnUiThread {
                            if (!destroyed) {
                                updateProfileUi()
                                toastOnUi("已删除：${person.name}")
                            }
                        }
                    }
                }
            }
            .setPositiveButton("关闭", null)
            .show()
    }

    private fun showHistoryDialog() {
        val records = RecognitionHistoryStore.all(this, accountId)
        if (records.isEmpty()) {
            toastOnUi("还没有识别记录")
            return
        }
        val message = records.take(30).joinToString("\n") { record ->
            "${formatTime(record.recognizedAt)}  ${record.personName}" +
                if (record.similarity > 0f) "  ${"%.2f".format(record.similarity)}" else ""
        }
        val chart = RecognitionTrendView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(180),
            )
            setData(RecognitionHistoryStore.last7DayCounts(this@MainActivity, accountId))
        }
        val historyText = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.rgb(24, 51, 84))
            setPadding(dp(4), dp(16), dp(4), dp(4))
            text = message
        }
        val historyContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(4))
            addView(chart)
            addView(historyText)
        }
        createDialogBuilder()
            .setTitle("识别记录（最近 ${minOf(records.size, 30)} 条）")
            .setView(ScrollView(this).apply { addView(historyContent) })
            .setNeutralButton("导出 CSV") { _, _ ->
                controlExecutor.execute {
                    val result = runCatching {
                        RecognitionHistoryStore.exportCsv(this, accountId)
                    }
                    runOnUiThread {
                        if (destroyed) return@runOnUiThread
                        result.onSuccess { file ->
                            toastOnUi("已导出：${file.absolutePath}")
                        }.onFailure {
                            toastOnUi("导出失败：${it.message}")
                        }
                    }
                }
            }
            .setNegativeButton("清空记录") { _, _ ->
                confirmClearHistory()
            }
            .setPositiveButton("关闭", null)
            .show()
    }

    private fun showQualityDialog() {
        val people = PersonStore.all(this, accountId)
        val scored = people.filter { it.qualityScore != null }.take(12)
        val recent = if (scored.isEmpty()) {
            "当前还没有质量评分记录。"
        } else {
            scored.joinToString("\n") { "${it.name}：${it.qualityScore}/100" }
        }
        createDialogBuilder()
            .setTitle("录入质量评分")
            .setMessage(
                "评分包含：人脸大小 30、检测置信度 20、关键点尺度 20、" +
                    "双眼水平度 15、光照亮度 15。低于 60 分不会保存。\n\n" +
                    "建议：靠近镜头、正对屏幕、避免逆光和侧脸。\n\n" +
                    "最近评分：\n$recent",
            )
            .setPositiveButton("知道了", null)
            .show()
    }

    private fun showBackupDialog() {
        if (!ensureAdmin("备份与恢复")) return
        createDialogBuilder()
            .setTitle("备份与恢复")
            .setItems(arrayOf("导出备份文件", "从备份文件恢复")) { _, which ->
                if (which == 0) {
                    showCreateBackupPasswordDialog()
                } else {
                    showRestoreBackupPasswordDialog()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showCreateBackupPasswordDialog() {
        val passwordInput = dialogInput(
            "备份密码（至少 6 位）",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
        )
        val confirmInput = dialogInput(
            "再次输入备份密码",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
        )
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(passwordInput)
            addView(confirmInput)
        }
        val dialog = createDialogBuilder()
            .setTitle("加密备份")
            .setMessage("备份文件将使用此密码加密，换机恢复时需要输入同一密码。密码不会保存，请妥善保管。")
            .setView(form)
            .setNegativeButton("取消", null)
            .setPositiveButton("选择保存位置", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val password = passwordInput.text.toString()
                if (password.length < 6) {
                    passwordInput.error = "备份密码至少需要 6 位"
                    return@setOnClickListener
                }
                if (password != confirmInput.text.toString()) {
                    confirmInput.error = "两次输入的密码不一致"
                    return@setOnClickListener
                }
                pendingBackupPassphrase = password
                dialog.dismiss()
                createBackupLauncher.launch("face-lite-backup.json")
            }
        }
        dialog.show()
    }

    private fun showRestoreBackupPasswordDialog() {
        val passwordInput = dialogInput(
            "备份密码（旧版备份可留空）",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
        )
        val dialog = createDialogBuilder()
            .setTitle("恢复备份")
            .setMessage("选择备份文件后，将覆盖当前本机账号、人员、模板、设置和识别记录。")
            .setView(passwordInput)
            .setNegativeButton("取消", null)
            .setPositiveButton("选择备份文件", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                pendingBackupPassphrase = passwordInput.text.toString()
                dialog.dismiss()
                restoreBackupLauncher.launch(arrayOf("application/json", "text/plain"))
            }
        }
        dialog.show()
    }

    private fun showHelpDialog() {
        createDialogBuilder()
            .setTitle("帮助与关于")
            .setMessage(
                "信息录入：点击注册后填写人员资料，再保持单张真人脸完成采集。\n\n" +
                    "检测：打开摄像头后自动标记画面中的人脸。\n\n" +
                    "识别提示：无脸时请正对屏幕；多人时请保持单人；活体失败时请避免照片或屏幕翻拍。\n\n" +
                    "所有账号、人员资料和人脸特征均保存在本机，不上传网络。",
            )
            .setPositiveButton("知道了", null)
            .show()
    }

    private fun showLogoutDialog() {
        createDialogBuilder()
            .setTitle("切换账号")
            .setMessage("将退出当前账号并返回登录页。")
            .setNegativeButton("取消", null)
            .setPositiveButton("退出登录") { _, _ ->
                AccountStore.clearRemembered(this)
                startActivity(Intent(this, LoginActivity::class.java))
                finish()
            }
            .show()
    }

    private fun showOnboardingIfNeeded() {
        if (!AppOnboardingStore.shouldShow(this, accountId)) return
        createDialogBuilder()
            .setTitle("欢迎使用")
            .setMessage(
                "主界面提供三个入口：\n\n" +
                    "1. 信息录入：填写资料并采集人脸。\n" +
                    "2. 检测：只显示摄像头和识别框。\n" +
                    "3. 我的：查看人员、记录、备份和设置。",
            )
            .setPositiveButton("开始使用") { _, _ ->
                AppOnboardingStore.markSeen(this, accountId)
            }
            .setOnDismissListener {
                AppOnboardingStore.markSeen(this, accountId)
            }
            .show()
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
                    val status = runCatching { inferenceClient?.statusJson() }.getOrNull()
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
            .setNegativeButton("导出诊断") { _, _ ->
                val currentSettings = settings
                controlExecutor.execute {
                    val result = runCatching {
                        DiagnosticsExporter.export(
                            context = this,
                            settings = currentSettings,
                            statusJson = inferenceClient?.statusJson(),
                            peopleCount = PersonStore.all(this, accountId).size,
                            historyCount = RecognitionHistoryStore.all(this, accountId).size,
                        )
                    }
                    runOnUiThread {
                        if (destroyed) return@runOnUiThread
                        result.onSuccess { file ->
                            toastOnUi("诊断已导出：${file.absolutePath}")
                        }.onFailure {
                            toastOnUi("诊断导出失败：${it.message}")
                        }
                    }
                }
            }
            .setNeutralButton("运行配置") { _, _ -> showRuntimeConfigDialog() }
            .setPositiveButton("关闭", null)
            .create()
        dialog.setOnDismissListener { handler.removeCallbacks(refresh) }
        dialog.show()
        handler.post(refresh)
    }

    private fun showRuntimeConfigDialog() {
        if (!ensureAdmin("高级运行配置")) return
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
            .setSingleChoiceItems(labels, selected) { _, index -> selected = index }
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

    private fun formatTime(value: Long): String =
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(value))

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val HEAVY_FRAME_INTERVAL = 3
        private const val MAX_JPEG_BYTES = 900 * 1024
        private const val STATUS_REFRESH_MS = 500L
        private const val STATUS_TEXT_INTERVAL_MS = 1_000L
        private const val TRANSIENT_STATUS_INTERVAL_MS = 5_000L
        private const val TRANSIENT_STATUS_VISIBLE_MS = 2_000L
        private const val HISTORY_DEBOUNCE_MS = 5_000L
        private const val EXTRA_WEEK7_PROFILE = "week7_profile"
        private const val EXTRA_PROCESS_MODE = "process_mode"
        private val ID_PATTERN = Regex("^\\d{17}[\\dXx]$")
        private val PHONE_PATTERN = Regex("^1\\d{10}$")
    }
}

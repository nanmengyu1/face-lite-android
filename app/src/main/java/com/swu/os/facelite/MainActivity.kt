package com.swu.os.facelite

import android.Manifest
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.Process
import android.util.Size
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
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
import com.swu.os.facelite.camera.RgbaBitmapConverter
import com.swu.os.facelite.pipeline.FacePipeline
import com.swu.os.facelite.pipeline.PipelineResult
import com.swu.os.facelite.ui.DetectionOverlayView
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

class MainActivity : ComponentActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var overlayView: DetectionOverlayView
    private lateinit var statusView: TextView
    private lateinit var recognizeButton: Button
    private val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor { task ->
        Thread(task, "CameraAnalysis")
    }
    private val completedFrames = AtomicLong(0)
    private var lastStatsTime = 0L
    private var lastStatsFrames = 0L
    private var cameraStarted = false
    private var heavyFrameCounter = 0
    private var lastFaceCount = -1
    private var lastLivenessLabel = "活体：等待"
    private var lastIdentityLabel = "身份：未识别"
    private var lastDetectionMs = 0L
    private var lastHeavyMs = 0L
    private var cameraProvider: ProcessCameraProvider? = null
    private var imageAnalysis: ImageAnalysis? = null

    @Volatile
    private var pipeline: FacePipeline? = null

    @Volatile
    private var destroyed = false

    @Volatile
    private var pendingRegistrationName: String? = null

    @Volatile
    private var recognitionEnabled = true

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
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        setContentView(buildInterface())
        loadModels()
        ensureCameraPermission()
    }

    override fun onDestroy() {
        destroyed = true
        imageAnalysis?.clearAnalyzer()
        imageAnalysis = null
        try {
            cameraProvider?.unbindAll()
        } catch (_: Throwable) {
            // Lifecycle teardown must continue even if CameraX is already released.
        }
        cameraProvider = null
        cameraExecutor.execute {
            pipeline?.close()
            pipeline = null
        }
        cameraExecutor.shutdown()
        super.onDestroy()
    }

    private fun buildInterface(): ViewGroup {
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }
        previewView = PreviewView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
        overlayView = DetectionOverlayView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        statusView = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 12.5f
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setBackgroundColor(Color.argb(215, 10, 16, 22))
            text = "正在加载 SCRFD、EdgeFace 与 MiniFASNetV2…"
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP,
            ).apply {
                setMargins(dp(12), dp(18), dp(12), 0)
            }
        }
        val hint = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundColor(Color.argb(165, 10, 16, 22))
            text = "检测 → 活体 → 身份识别"
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
            ).apply {
                bottomMargin = dp(82)
            }
        }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(8), dp(10), dp(12))
            setBackgroundColor(Color.argb(225, 8, 13, 18))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM,
            )
        }

        val registerButton = actionButton("注册")
        recognizeButton = actionButton(if (recognitionEnabled) "暂停识别" else "开始识别")
        val deleteButton = actionButton("删除")
        controls.addView(registerButton, weightedButtonParams())
        controls.addView(recognizeButton, weightedButtonParams())
        controls.addView(deleteButton, weightedButtonParams())

        registerButton.setOnClickListener { showRegistrationDialog() }
        recognizeButton.setOnClickListener {
            recognitionEnabled = !recognitionEnabled
            recognizeButton.text = if (recognitionEnabled) "暂停识别" else "开始识别"
            if (!recognitionEnabled) {
                lastIdentityLabel = "身份：识别已暂停"
                renderStatus(lastFaceCount)
            }
        }
        deleteButton.setOnClickListener { showDeleteDialog() }

        root.addView(previewView)
        root.addView(overlayView)
        root.addView(statusView)
        root.addView(hint)
        root.addView(controls)
        return root
    }

    private fun actionButton(text: String): Button = Button(this).apply {
        this.text = text
        textSize = 13f
        isAllCaps = false
    }

    private fun weightedButtonParams(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(5)
            marginEnd = dp(5)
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

    private fun loadModels() {
        cameraExecutor.execute {
            try {
                pipeline = FacePipeline(this)
                showStatus("三个模型已加载\nPID=${Process.myPid()}  |  线程=CameraAnalysis")
            } catch (error: Throwable) {
                showStatus(
                    "模型加载失败\n${error.message ?: error.javaClass.simpleName}",
                )
            }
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
                        provider.unbindAll()
                        return@addListener
                    }
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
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
                        }

                    cameraProvider = provider
                    imageAnalysis = analysis
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        this,
                        CameraSelector.DEFAULT_FRONT_CAMERA,
                        preview,
                        analysis,
                    )
                } catch (error: Throwable) {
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
        val bitmap = try {
            RgbaBitmapConverter.convert(image, mirrorHorizontally = true)
        } catch (error: Throwable) {
            image.close()
            showStatus("图像转换失败\n${error.message ?: error.javaClass.simpleName}")
            return
        } finally {
            image.close()
        }

        try {
            val currentPipeline = pipeline ?: return
            heavyFrameCounter++
            val runHeavyStage = heavyFrameCounter % 3 == 0
            val result = currentPipeline.process(
                bitmap = bitmap,
                runHeavyStage = runHeavyStage,
                recognize = recognitionEnabled,
                registrationName = pendingRegistrationName,
            )
            updateResult(result)
        } catch (error: Throwable) {
            showStatus("推理流水线失败\n${error.message ?: error.javaClass.simpleName}")
        } finally {
            bitmap.recycle()
        }
    }

    private fun updateResult(result: PipelineResult) {
        val now = System.currentTimeMillis()
        completedFrames.incrementAndGet()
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
        lastHeavyMs = result.heavyStageMs

        if (result.faces.size != 1) {
            lastLivenessLabel = "活体：等待单张人脸"
            lastIdentityLabel = "身份：未识别"
        }
        result.liveness?.let { liveness ->
            lastLivenessLabel = if (result.livenessStable == true) {
                "活体：真人  ${"%.2f".format(liveness.realProbability)}"
            } else {
                "活体：验证中  ${"%.2f".format(liveness.realProbability)}"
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
                result.match != null ->
                    "身份：${result.match.name}  ${"%.2f".format(result.match.similarity)}"
                else -> "身份：未知或未注册"
            }
        }

        if (fps != null) {
            lastStatsTime = now
            lastStatsFrames = completedFrames.get()
        }
        if (destroyed) return
        val faceCount = result.faces.size
        runOnUiThread {
            if (destroyed) return@runOnUiThread
            overlayView.update(result.imageWidth, result.imageHeight, result.faces)
            if (fps != null || result.liveness != null || faceCount != lastFaceCount) {
                lastFaceCount = faceCount
                renderStatus(faceCount, fps)
            }
        }
    }

    private fun renderStatus(faceCount: Int, fps: Float? = null) {
        statusView.text = buildString {
            append("SCRFD + EdgeFace + MiniFASNetV2  |  人脸 $faceCount\n")
            append("$lastLivenessLabel\n")
            append("$lastIdentityLabel\n")
            append("检测 $lastDetectionMs ms")
            if (lastHeavyMs > 0) append("  |  全流程 $lastHeavyMs ms")
            fps?.let { append("  |  ${"%.1f".format(it)} FPS") }
        }
    }

    private fun showRegistrationDialog() {
        val input = EditText(this).apply {
            hint = "姓名或身份标签"
            setSingleLine()
        }
        val dialog = AlertDialog.Builder(this)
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
        val names = pipeline?.templateNames().orEmpty()
        if (names.isEmpty()) {
            toastOnUi("还没有已注册的人脸模板")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("删除人脸模板")
            .setItems(names.toTypedArray()) { _, index ->
                val name = names[index]
                pipeline?.deleteTemplate(name)
                lastIdentityLabel = "身份：已删除 $name"
                renderStatus(lastFaceCount)
                toastOnUi("已删除：$name")
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showStatus(message: String) {
        if (destroyed) return
        runOnUiThread {
            if (destroyed) return@runOnUiThread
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
}

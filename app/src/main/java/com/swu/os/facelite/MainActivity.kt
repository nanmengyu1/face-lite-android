package com.swu.os.facelite

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.Process
import android.util.Size
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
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
import com.swu.os.facelite.detection.InferenceResult
import com.swu.os.facelite.detection.ScrfdDetector
import com.swu.os.facelite.ui.DetectionOverlayView
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

class MainActivity : ComponentActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var overlayView: DetectionOverlayView
    private lateinit var statusView: TextView
    private val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor { task ->
        Thread(task, "CameraAnalysis")
    }
    private val completedFrames = AtomicLong(0)
    private var lastStatsTime = 0L
    private var lastStatsFrames = 0L
    private var detector: ScrfdDetector? = null
    private var cameraStarted = false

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
        loadModel()
        ensureCameraPermission()
    }

    override fun onDestroy() {
        detector?.close()
        detector = null
        cameraExecutor.shutdownNow()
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
            textSize = 13f
            setPadding(dp(14), dp(11), dp(14), dp(11))
            setBackgroundColor(Color.argb(205, 10, 16, 22))
            text = "正在准备 SCRFD 模型…"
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
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(9), dp(12), dp(9))
            setBackgroundColor(Color.argb(165, 10, 16, 22))
            text = "请正对前置摄像头"
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
            ).apply {
                bottomMargin = dp(26)
            }
        }

        root.addView(previewView)
        root.addView(overlayView)
        root.addView(statusView)
        root.addView(hint)
        return root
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

    private fun loadModel() {
        cameraExecutor.execute {
            try {
                detector = ScrfdDetector(this, "models/det_500m.onnx")
                showStatus(
                    "${ScrfdDetector.MODEL_NAME}\n模型已加载，PID=${Process.myPid()}",
                )
            } catch (error: Throwable) {
                showStatus(
                    "SCRFD 模型加载失败\n${error.message ?: error.javaClass.simpleName}",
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
            val currentDetector = detector ?: return
            val result = currentDetector.detect(bitmap)
            updateResult(result)
        } catch (error: Throwable) {
            showStatus("SCRFD 推理失败\n${error.message ?: error.javaClass.simpleName}")
        } finally {
            bitmap.recycle()
        }
    }

    private fun updateResult(result: InferenceResult) {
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

        runOnUiThread {
            overlayView.update(result.imageWidth, result.imageHeight, result.faces)
            if (fps != null) {
                lastStatsTime = now
                lastStatsFrames = completedFrames.get()
                statusView.text = buildString {
                    append("${ScrfdDetector.MODEL_NAME}  |  人脸 ${result.faces.size}\n")
                    append("检测 ${result.totalMs} ms  ")
                    append("(pre ${result.preprocessMs}/inf ${result.inferenceMs}/post ${result.postprocessMs})\n")
                    append("有效分析 ${"%.1f".format(fps)} FPS  |  PID ${Process.myPid()}  |  CameraAnalysis")
                }
            }
        }
    }

    private fun showStatus(message: String) {
        runOnUiThread {
            statusView.text = message
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}

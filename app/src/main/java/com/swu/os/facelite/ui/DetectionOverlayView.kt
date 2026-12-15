package com.swu.os.facelite.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.swu.os.facelite.detection.FaceDetection
import kotlin.math.max

class DetectionOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {
    private var imageWidth = 0
    private var imageHeight = 0
    private var faces: List<FaceDetection> = emptyList()
    private var faceLabels: List<String> = emptyList()

    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = dp(2.8f)
        setShadowLayer(dp(3f), 0f, 0f, Color.argb(180, 0, 23, 58))
    }
    private val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(56, 189, 248)
        style = Paint.Style.FILL
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = dp(15f)
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        setShadowLayer(dp(5f), 0f, dp(2f), Color.BLACK)
    }

    fun update(
        frameWidth: Int,
        frameHeight: Int,
        detections: List<FaceDetection>,
        labels: List<String> = emptyList(),
    ) {
        imageWidth = frameWidth
        imageHeight = frameHeight
        faces = detections
        faceLabels = labels
        invalidate()
    }

    fun setLabelScale(scale: Float) {
        labelPaint.textSize = dp(15f * scale.coerceIn(1f, 1.5f))
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (imageWidth <= 0 || imageHeight <= 0) return

        val scale = max(
            width.toFloat() / imageWidth,
            height.toFloat() / imageHeight,
        )
        val offsetX = (width - imageWidth * scale) / 2f
        val offsetY = (height - imageHeight * scale) / 2f

        for ((index, face) in faces.withIndex()) {
            val box = RectF(
                offsetX + face.left * scale,
                offsetY + face.top * scale,
                offsetX + face.right * scale,
                offsetY + face.bottom * scale,
            )
            canvas.drawRect(box, boxPaint)

            val label = faceLabels.getOrNull(index)?.takeIf { it.isNotBlank() }
                ?: "%.3f".format(face.score)
            val labelBaseline = (box.top - dp(7f)).coerceAtLeast(labelPaint.textSize)
            canvas.drawText(
                label,
                box.left,
                labelBaseline,
                labelPaint,
            )

            for (point in face.landmarks.indices step 2) {
                val x = offsetX + face.landmarks[point] * scale
                val y = offsetY + face.landmarks[point + 1] * scale
                canvas.drawCircle(x, y, dp(3.5f), pointPaint)
            }
        }
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}

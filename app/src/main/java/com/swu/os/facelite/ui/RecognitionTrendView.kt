package com.swu.os.facelite.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.max

class RecognitionTrendView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private var counts: List<Int> = List(7) { 0 }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(37, 99, 235)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(96, 117, 141)
        textAlign = Paint.Align.CENTER
        textSize = dp(10f)
    }
    private val countPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(24, 51, 84)
        textAlign = Paint.Align.CENTER
        textSize = dp(10f)
    }

    fun setData(values: List<Int>) {
        counts = values.takeLast(7).let { List(7 - it.size) { 0 } + it }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val labelHeight = dp(24f)
        val chartTop = dp(16f)
        val chartBottom = height - labelHeight
        val chartHeight = (chartBottom - chartTop).coerceAtLeast(1f)
        val maxCount = max(1, counts.maxOrNull() ?: 1)
        val slotWidth = width / 7f
        val barWidth = slotWidth * 0.48f
        val formatter = SimpleDateFormat("E", Locale.getDefault())
        val calendar = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -6) }
        counts.forEachIndexed { index, value ->
            val centerX = slotWidth * (index + 0.5f)
            val barHeight = chartHeight * value / maxCount
            val rect = RectF(
                centerX - barWidth / 2f,
                chartBottom - barHeight,
                centerX + barWidth / 2f,
                chartBottom,
            )
            canvas.drawRoundRect(rect, dp(6f), dp(6f), barPaint)
            if (value > 0) {
                canvas.drawText(value.toString(), centerX, rect.top - dp(4f), countPaint)
            }
            canvas.drawText(
                formatter.format(calendar.time),
                centerX,
                height - dp(4f),
                labelPaint,
            )
            calendar.add(Calendar.DAY_OF_YEAR, 1)
        }
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}

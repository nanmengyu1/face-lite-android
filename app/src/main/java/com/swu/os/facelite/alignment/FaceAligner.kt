package com.swu.os.facelite.alignment

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.sqrt

object FaceAligner {
    const val OUTPUT_SIZE = 112

    // Standard ArcFace five-point template.
    private val reference = floatArrayOf(
        38.2946f,
        51.6963f,
        73.5318f,
        51.5014f,
        56.0252f,
        71.7366f,
        41.5493f,
        92.3655f,
        70.7299f,
        92.2041f,
    )

    fun align(source: Bitmap, landmarks: FloatArray): Bitmap? {
        if (landmarks.size != 10) return null

        var sourceMeanX = 0f
        var sourceMeanY = 0f
        var targetMeanX = 0f
        var targetMeanY = 0f
        for (index in 0 until 5) {
            sourceMeanX += landmarks[index * 2]
            sourceMeanY += landmarks[index * 2 + 1]
            targetMeanX += reference[index * 2]
            targetMeanY += reference[index * 2 + 1]
        }
        sourceMeanX /= 5f
        sourceMeanY /= 5f
        targetMeanX /= 5f
        targetMeanY /= 5f

        var sourceVariance = 0f
        var aNumerator = 0f
        var bNumerator = 0f
        for (index in 0 until 5) {
            val sourceX = landmarks[index * 2] - sourceMeanX
            val sourceY = landmarks[index * 2 + 1] - sourceMeanY
            val targetX = reference[index * 2] - targetMeanX
            val targetY = reference[index * 2 + 1] - targetMeanY
            sourceVariance += sourceX * sourceX + sourceY * sourceY
            aNumerator += targetX * sourceX + targetY * sourceY
            bNumerator += targetY * sourceX - targetX * sourceY
        }
        if (sourceVariance < 1e-6f) return null

        val a = aNumerator / sourceVariance
        val b = bNumerator / sourceVariance
        if (!a.isFinite() || !b.isFinite() || sqrt(a * a + b * b) < 1e-4f) {
            return null
        }

        val translateX = targetMeanX - (a * sourceMeanX - b * sourceMeanY)
        val translateY = targetMeanY - (b * sourceMeanX + a * sourceMeanY)
        val transform = Matrix().apply {
            setValues(
                floatArrayOf(
                    a,
                    -b,
                    translateX,
                    b,
                    a,
                    translateY,
                    0f,
                    0f,
                    1f,
                ),
            )
        }

        val result = Bitmap.createBitmap(
            OUTPUT_SIZE,
            OUTPUT_SIZE,
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(result)
        canvas.drawColor(Color.BLACK)
        canvas.drawBitmap(
            source,
            transform,
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
        )
        return result
    }
}

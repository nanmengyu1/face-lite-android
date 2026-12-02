package com.swu.os.facelite.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageProxy
import java.nio.ByteBuffer

object RgbaBitmapConverter {
    fun convert(image: ImageProxy, mirrorHorizontally: Boolean): Bitmap {
        require(image.format == android.graphics.PixelFormat.RGBA_8888) {
            "ImageAnalysis must output RGBA_8888"
        }

        val plane = image.planes[0]
        val width = image.width
        val height = image.height
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowBytes = width * pixelStride
        val buffer = plane.buffer
        buffer.rewind()

        val bytes = if (rowStride == rowBytes && buffer.remaining() >= rowBytes * height) {
            ByteArray(rowBytes * height).also { buffer.get(it) }
        } else {
            ByteArray(rowBytes * height).also { target ->
                val row = ByteArray(rowBytes)
                for (y in 0 until height) {
                    buffer.position(y * rowStride)
                    buffer.get(row, 0, rowBytes)
                    row.copyInto(target, destinationOffset = y * rowBytes)
                }
            }
        }

        val source = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        source.copyPixelsFromBuffer(ByteBuffer.wrap(bytes))
        return orientAndMirror(source, image.imageInfo.rotationDegrees, mirrorHorizontally)
    }

    private fun orientAndMirror(
        source: Bitmap,
        rotationDegrees: Int,
        mirrorHorizontally: Boolean,
    ): Bitmap {
        var current = source

        if (rotationDegrees != 0) {
            val matrix = Matrix().apply {
                postRotate(rotationDegrees.toFloat())
            }
            val rotated = Bitmap.createBitmap(
                current,
                0,
                0,
                current.width,
                current.height,
                matrix,
                true,
            )
            if (rotated !== current) {
                current.recycle()
                current = rotated
            }
        }

        if (mirrorHorizontally) {
            val matrix = Matrix().apply {
                postScale(
                    -1f,
                    1f,
                    current.width / 2f,
                    current.height / 2f,
                )
            }
            val mirrored = Bitmap.createBitmap(
                current,
                0,
                0,
                current.width,
                current.height,
                matrix,
                true,
            )
            if (mirrored !== current) {
                current.recycle()
                current = mirrored
            }
        }
        return current
    }
}

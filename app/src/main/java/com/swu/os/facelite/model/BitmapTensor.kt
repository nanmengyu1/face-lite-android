package com.swu.os.facelite.model

import android.graphics.Bitmap

object BitmapTensor {
    enum class ChannelOrder { RGB, BGR }
    enum class Normalization { SCRFD, MINUS_ONE_TO_ONE, RAW }

    fun toNchw(
        bitmap: Bitmap,
        size: Int,
        channelOrder: ChannelOrder,
        normalization: Normalization,
    ): FloatArray {
        require(bitmap.width == size && bitmap.height == size)
        val pixels = IntArray(size * size)
        bitmap.getPixels(pixels, 0, size, 0, 0, size, size)
        val planeSize = pixels.size
        val output = FloatArray(planeSize * 3)
        for (index in pixels.indices) {
            val color = pixels[index]
            val red = normalize((color shr 16) and 0xff, normalization)
            val green = normalize((color shr 8) and 0xff, normalization)
            val blue = normalize(color and 0xff, normalization)
            when (channelOrder) {
                ChannelOrder.RGB -> {
                    output[index] = red
                    output[planeSize + index] = green
                    output[planeSize * 2 + index] = blue
                }

                ChannelOrder.BGR -> {
                    output[index] = blue
                    output[planeSize + index] = green
                    output[planeSize * 2 + index] = red
                }
            }
        }
        return output
    }

    private fun normalize(value: Int, normalization: Normalization): Float = when (normalization) {
        Normalization.SCRFD -> (value - 127.5f) / 128f
        Normalization.MINUS_ONE_TO_ONE -> value / 127.5f - 1f
        Normalization.RAW -> value.toFloat()
    }
}

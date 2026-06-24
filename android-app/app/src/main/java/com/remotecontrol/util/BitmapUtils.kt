package com.remotecontrol.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.Image
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

object BitmapUtils {

    fun imageToJpegBytes(image: Image, quality: Int = 60): ByteArray? {
        return when (image.format) {
            ImageFormat.JPEG -> {
                val buffer = image.planes[0].buffer
                val bytes = ByteArray(buffer.remaining())
                buffer.get(bytes)
                bytes
            }
            ImageFormat.YUV_420_888 -> {
                yuv420ToJpeg(image, quality)
            }
            else -> {
                val bitmap = imageToBitmap(image)
                bitmap?.let { bitmapToJpegBytes(it, quality) }
            }
        }
    }

    private fun yuv420ToJpeg(image: Image, quality: Int): ByteArray? {
        try {
            val yuvImage = imageToYuv(image)
            if (yuvImage != null) {
                val out = ByteArrayOutputStream()
                yuvImage.compressToJpeg(Rect(0, 0, yuvImage.width, yuvImage.height), quality, out)
                return out.toByteArray()
            }
        } catch (e: Exception) {
            val bitmap = imageToBitmap(image)
            return bitmap?.let { bitmapToJpegBytes(it, quality) }
        }
        return null
    }

    private fun imageToYuv(image: Image): YuvImage? {
        val planes = image.planes
        val yPlane = planes[0]
        val uPlane = planes[1]
        val vPlane = planes[2]

        val ySize = yPlane.buffer.remaining()
        val uSize = uPlane.buffer.remaining()
        val vSize = vPlane.buffer.remaining()

        val nv21 = ByteArray(ySize + uSize + vSize)

        val yBuffer = yPlane.buffer
        yBuffer.get(nv21, 0, ySize)

        val vBuffer = vPlane.buffer
        val uBuffer = uPlane.buffer
        vBuffer.get(nv21, ySize, vSize)
        uBuffer.get(nv21, ySize + vSize, uSize)

        return try {
            YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
        } catch (e: Exception) {
            null
        }
    }

    private fun imageToBitmap(image: Image): Bitmap? {
        val buffer = image.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    fun bitmapToJpegBytes(bitmap: Bitmap, quality: Int = 60): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }
}

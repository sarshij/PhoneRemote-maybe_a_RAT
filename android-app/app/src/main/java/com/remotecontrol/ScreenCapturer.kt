package com.remotecontrol

import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.view.WindowManager
import com.remotecontrol.util.BitmapUtils
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class ScreenCapturer(
    private val mediaProjection: MediaProjection,
    private val windowManager: WindowManager,
    private val onFrame: (ByteArray, Int, Int) -> Unit,
) {
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var handlerThread: HandlerThread? = null
    private var handler: Handler? = null
    private var isRunning = false
    private var quality = 60
    private var targetFps = 15
    private var lastFrameTime = 0L
    private var displayWidth = 1080
    private var displayHeight = 1920
    private var displayDensity = 320

    init {
        val metrics = DisplayMetrics()
        windowManager.defaultDisplay.getRealMetrics(metrics)
        displayWidth = metrics.widthPixels
        displayHeight = metrics.heightPixels
        displayDensity = metrics.densityDpi
    }

    fun start() {
        if (isRunning) return
        isRunning = true

        handlerThread = HandlerThread("ScreenCapture").apply { start() }
        handler = Handler(handlerThread!!.looper)

        imageReader = ImageReader.newInstance(
            displayWidth, displayHeight, PixelFormat.RGBA_8888, 2
        )

        imageReader!!.setOnImageAvailableListener({ reader ->
            if (!isRunning) return@setOnImageAvailableListener
            val now = System.currentTimeMillis()
            if (now - lastFrameTime < 1000 / targetFps) {
                reader.acquireLatestImage()?.close()
                return@setOnImageAvailableListener
            }
            lastFrameTime = now

            val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                val jpegBytes = BitmapUtils.imageToJpegBytes(image, quality)
                if (jpegBytes != null) {
                    onFrame(jpegBytes, displayWidth, displayHeight)
                }
            } catch (e: Exception) {
                // Skip frame on error
            } finally {
                image.close()
            }
        }, handler)

        virtualDisplay = mediaProjection.createVirtualDisplay(
            "ScreenCapture",
            displayWidth, displayHeight, displayDensity,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader!!.surface, null, handler
        )
    }

    fun stop() {
        isRunning = false
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.setOnImageAvailableListener(null, null)
        imageReader?.close()
        imageReader = null
        handlerThread?.quitSafely()
        handlerThread = null
        handler = null
    }

    fun setQuality(q: Int) {
        quality = q.coerceIn(1, 100)
    }

    fun setTargetFps(fps: Int) {
        targetFps = fps.coerceIn(1, 30)
    }

    fun getDisplayWidth() = displayWidth
    fun getDisplayHeight() = displayHeight

    fun isActive() = isRunning
}

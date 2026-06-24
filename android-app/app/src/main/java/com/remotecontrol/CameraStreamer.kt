package com.remotecontrol

import android.content.Context
import android.util.Log
import android.util.Size
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.remotecontrol.util.BitmapUtils
import java.util.concurrent.Executors

class CameraStreamer(private val context: Context) {

    companion object {
        private const val TAG = "CameraStreamer"
    }

    private var cameraProvider: ProcessCameraProvider? = null
    private var isStreaming = false
    private var currentCamera = CameraSelector.DEFAULT_BACK_CAMERA
    private var onFrame: ((ByteArray, Int, Int) -> Unit)? = null
    private val executor = Executors.newSingleThreadExecutor()

    private val lifecycleOwner = object : LifecycleOwner {
        val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry
    }

    fun start(
        useFrontCamera: Boolean = false,
        onFrameCallback: (ByteArray, Int, Int) -> Unit,
    ) {
        stop()
        onFrame = onFrameCallback
        currentCamera = if (useFrontCamera) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }
        isStreaming = true
        lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED
        startCamera()
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            try {
                cameraProvider = cameraProviderFuture.get()
                bindCamera()
            } catch (e: Exception) {
                Log.e(TAG, "Camera init failed", e)
                isStreaming = false
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun bindCamera() {
        val provider = cameraProvider ?: return
        provider.unbindAll()

        val imageAnalysis = ImageAnalysis.Builder()
            .setTargetResolution(Size(640, 480))
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()

        imageAnalysis.setAnalyzer(executor) { imageProxy ->
            if (!isStreaming) {
                imageProxy.close()
                return@setAnalyzer
            }
            try {
                val image = imageProxy.image ?: return@setAnalyzer
                val jpegBytes = BitmapUtils.imageToJpegBytes(image, 60)
                if (jpegBytes != null) {
                    onFrame?.invoke(jpegBytes, imageProxy.width, imageProxy.height)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Camera frame error", e)
            } finally {
                imageProxy.close()
            }
        }

        try {
            provider.bindToLifecycle(
                lifecycleOwner,
                currentCamera,
                imageAnalysis,
            )
        } catch (e: Exception) {
            Log.e(TAG, "Bind camera failed", e)
            isStreaming = false
        }
    }

    fun stop() {
        isStreaming = false
        lifecycleOwner.registry.currentState = Lifecycle.State.DESTROYED
        cameraProvider?.unbindAll()
        cameraProvider = null
        onFrame = null
    }

    fun isActive() = isStreaming
}

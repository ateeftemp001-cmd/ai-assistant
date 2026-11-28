package com.example.engine

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.DisplayMetrics
import android.view.WindowManager
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

object ScreenCaptureManager {

    private var projectionResultCode: Int = Activity.RESULT_CANCELED
    private var projectionData: Intent? = null
    private var activeProjection: MediaProjection? = null

    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    val isPermissionGranted: Boolean
        get() = projectionResultCode == Activity.RESULT_OK && projectionData != null

    fun storePermissionResult(resultCode: Int, data: Intent?) {
        projectionResultCode = resultCode
        projectionData = data?.let { Intent(it) }
        if (resultCode != Activity.RESULT_OK || data == null) {
            release()
        }
    }

    fun release() {
        runCatching { activeProjection?.stop() }
        activeProjection = null
    }

    private fun ensureProjection(context: Context): MediaProjection? {
        if (activeProjection != null) return activeProjection
        val data = projectionData ?: return null
        if (projectionResultCode != Activity.RESULT_OK) return null
        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
            ?: return null
        return runCatching {
            manager.getMediaProjection(projectionResultCode, Intent(data))?.also { projection ->
                projection.registerCallback(
                    object : MediaProjection.Callback() {
                        override fun onStop() {
                            activeProjection = null
                        }
                    },
                    Handler(Looper.getMainLooper())
                )
                activeProjection = projection
            }
        }.getOrNull()
    }

    suspend fun captureScreenBitmap(context: Context): Bitmap? = withContext(Dispatchers.Default) {
        val projection = ensureProjection(context) ?: return@withContext null
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)

        val width = (metrics.widthPixels / 2).coerceAtLeast(360)
        val height = (metrics.heightPixels / 2).coerceAtLeast(640)
        val density = metrics.densityDpi

        var imageReader: ImageReader? = null
        var virtualDisplay: VirtualDisplay? = null

        try {
            imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            virtualDisplay = projection.createVirtualDisplay(
                "NovaVoiceScreenCapture",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.surface,
                null,
                Handler(Looper.getMainLooper())
            )

            // Allow one frame to render into the virtual display surface
            var capturedBitmap: Bitmap? = null
            repeat(6) {
                delay(110)
                val image = imageReader.acquireLatestImage()
                if (image != null) {
                    try {
                        val plane = image.planes[0]
                        val buffer = plane.buffer
                        val pixelStride = plane.pixelStride
                        val rowStride = plane.rowStride
                        val rowPadding = rowStride - pixelStride * width
                        val rawBitmap = Bitmap.createBitmap(
                            width + rowPadding / pixelStride,
                            height,
                            Bitmap.Config.ARGB_8888
                        )
                        rawBitmap.copyPixelsFromBuffer(buffer)
                        capturedBitmap = Bitmap.createBitmap(rawBitmap, 0, 0, width, height)
                        if (rawBitmap != capturedBitmap) rawBitmap.recycle()
                    } finally {
                        image.close()
                    }
                    return@withContext capturedBitmap
                }
            }
            capturedBitmap
        } catch (_: Exception) {
            null
        } finally {
            runCatching { virtualDisplay?.release() }
            runCatching { imageReader?.close() }
        }
    }

    suspend fun recognizeTextFromBitmap(bitmap: Bitmap): String = suspendCancellableCoroutine { cont ->
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        textRecognizer.process(inputImage)
            .addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result.text.trim())
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume("")
            }
    }

    fun bitmapToJpegBase64(bitmap: Bitmap, quality: Int = 78): String {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
        return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }
}

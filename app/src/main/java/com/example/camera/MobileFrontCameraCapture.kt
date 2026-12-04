package com.example.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "MobileFrontCamera"

@Composable
fun MobileFrontCameraEffect(
    enabled: Boolean,
    onFrameCaptured: (ImageBitmap, String) -> Unit,
    onStopped: () -> Unit = {},
    onError: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnFrame by rememberUpdatedState(onFrameCaptured)
    val currentOnStopped by rememberUpdatedState(onStopped)
    val currentOnError by rememberUpdatedState(onError)

    DisposableEffect(enabled, lifecycleOwner) {
        if (!enabled) {
            currentOnStopped()
            onDispose {}
        } else {
            val disposed = AtomicBoolean(false)
            val mainHandler = Handler(Looper.getMainLooper())
            val analyzerExecutor = Executors.newSingleThreadExecutor()
            val providerFuture = ProcessCameraProvider.getInstance(context)
            var boundProvider: ProcessCameraProvider? = null

            providerFuture.addListener({
                if (disposed.get()) return@addListener
                runCatching {
                    val provider = providerFuture.get()
                    boundProvider = provider

                    val useFront = runCatching {
                        provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                    }.getOrDefault(false)
                    val selector = if (useFront) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }

                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .build()

                    var lastSentMs = 0L
                    val outStream = ByteArrayOutputStream(8192)

                    analysis.setAnalyzer(analyzerExecutor) { imageProxy ->
                        try {
                            if (disposed.get()) return@setAnalyzer
                            val now = System.currentTimeMillis()
                            if (now - lastSentMs < 95L) return@setAnalyzer
                            lastSentMs = now

                            val rawBmp = imageProxy.toBitmap()
                            val rot = imageProxy.imageInfo.rotationDegrees.toFloat()
                            val processed = processSquareMirrorBitmap(
                                source = rawBmp,
                                rotationDegrees = rot,
                                mirrorHorizontal = useFront,
                                targetSize = 144
                            )
                            if (processed !== rawBmp) {
                                rawBmp.recycle()
                            }

                            outStream.reset()
                            processed.compress(Bitmap.CompressFormat.JPEG, 56, outStream)
                            val b64 = Base64.encodeToString(outStream.toByteArray(), Base64.NO_WRAP)
                            val imgBmp = processed.asImageBitmap()

                            mainHandler.post {
                                if (!disposed.get()) {
                                    currentOnFrame(imgBmp, b64)
                                }
                            }
                        } catch (t: Throwable) {
                            Log.w(TAG, "Frame analyze warning", t)
                        } finally {
                            imageProxy.close()
                        }
                    }

                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, selector, analysis)
                }.onFailure { err ->
                    Log.e(TAG, "Unable to start CameraX front capture", err)
                    mainHandler.post {
                        if (!disposed.get()) {
                            currentOnError(err.localizedMessage ?: "No se pudo abrir la cámara")
                        }
                    }
                }
            }, ContextCompat.getMainExecutor(context))

            onDispose {
                disposed.set(true)
                runCatching { boundProvider?.unbindAll() }
                runCatching { analyzerExecutor.shutdownNow() }
                currentOnStopped()
            }
        }
    }
}

private fun processSquareMirrorBitmap(
    source: Bitmap,
    rotationDegrees: Float,
    mirrorHorizontal: Boolean,
    targetSize: Int
): Bitmap {
    val matrix = Matrix()
    if (rotationDegrees != 0f) {
        matrix.postRotate(rotationDegrees)
    }
    val rotated = if (rotationDegrees != 0f) {
        Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    } else {
        source
    }

    val side = minOf(rotated.width, rotated.height).coerceAtLeast(1)
    val startX = ((rotated.width - side) / 2).coerceAtLeast(0)
    val startY = ((rotated.height - side) / 2).coerceAtLeast(0)

    val cropMatrix = Matrix().apply {
        val scale = targetSize.toFloat() / side.toFloat()
        postScale(if (mirrorHorizontal) -scale else scale, scale)
    }

    val result = Bitmap.createBitmap(rotated, startX, startY, side, side, cropMatrix, true)
    if (rotated !== source && rotated !== result) {
        rotated.recycle()
    }
    return result
}

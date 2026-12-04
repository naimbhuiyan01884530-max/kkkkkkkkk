package com.example.ui.scanner

import android.annotation.SuppressLint
import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.service.DetectedBarcodeResult
import com.example.service.OfflineImageBarcodeScanner
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.delay
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@SuppressLint("ClickableViewAccessibility")
@OptIn(ExperimentalGetImage::class)
@Composable
fun CameraPreviewBox(
    isTorchOn: Boolean,
    useFrontCamera: Boolean,
    isScanningPaused: Boolean,
    isMultiScanMode: Boolean,
    zoomRatioRequest: Float?,
    captureTrigger: Int,
    onZoomRatioChanged: (Float) -> Unit,
    onCapturedImageUri: (Uri) -> Unit,
    onCaptureFailed: () -> Unit,
    onBarcodesDetected: (List<DetectedBarcodeResult>) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Prevent Compose stale closures inside CameraX ImageAnalysis callbacks
    val currentPaused by rememberUpdatedState(isScanningPaused)
    val currentMultiMode by rememberUpdatedState(isMultiScanMode)
    val currentOnDetected by rememberUpdatedState(onBarcodesDetected)
    val currentOnCaptured by rememberUpdatedState(onCapturedImageUri)
    val currentOnCaptureFailed by rememberUpdatedState(onCaptureFailed)

    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }
    var captureExecutorRef by remember { mutableStateOf<ExecutorService?>(null) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var currentZoom by remember { mutableFloatStateOf(1f) }

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
    }

    // Apply torch state
    LaunchedEffect(cameraRef, isTorchOn, useFrontCamera) {
        val cam = cameraRef ?: return@LaunchedEffect
        if (cam.cameraInfo.hasFlashUnit()) {
            cam.cameraControl.enableTorch(isTorchOn && !useFrontCamera)
        }
    }

    // Apply requested preset zoom ratio (1x / 2x pill tap)
    LaunchedEffect(cameraRef, zoomRatioRequest) {
        val cam = cameraRef ?: return@LaunchedEffect
        val target = zoomRatioRequest ?: return@LaunchedEffect
        val zoomState = cam.cameraInfo.zoomState.value
        val minZ = zoomState?.minZoomRatio ?: 1f
        val maxZ = zoomState?.maxZoomRatio ?: 4f
        val clamped = target.coerceIn(minZ, maxZ)
        cam.cameraControl.setZoomRatio(clamped)
        currentZoom = clamped
        onZoomRatioChanged(clamped)
    }

    // Trigger still-photo capture and pass saved cache file URI to offline scanner
    LaunchedEffect(captureTrigger) {
        if (captureTrigger <= 0) return@LaunchedEffect
        val imageCapture = imageCaptureRef
        val executor = captureExecutorRef
        if (imageCapture == null || executor == null) {
            currentOnCaptureFailed()
            return@LaunchedEffect
        }

        val captureDir = File(context.cacheDir, "captures").apply {
            if (exists()) {
                listFiles()?.forEach { it.delete() }
            } else {
                mkdirs()
            }
        }
        val outFile = File(captureDir, "capture_${System.currentTimeMillis()}.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()

        imageCapture.takePicture(
            outputOptions,
            executor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    val savedUri = outputFileResults.savedUri ?: Uri.fromFile(outFile)
                    ContextCompat.getMainExecutor(context).execute {
                        currentOnCaptured(savedUri)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    ContextCompat.getMainExecutor(context).execute {
                        currentOnCaptureFailed()
                    }
                }
            }
        )
    }

    // Auto-clear tap-to-focus indicator
    LaunchedEffect(focusPoint) {
        if (focusPoint != null) {
            delay(900L)
            focusPoint = null
        }
    }

    DisposableEffect(lifecycleOwner, useFrontCamera) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        // Dedicated single-thread background executors — NEVER MainExecutor
        val analysisExecutor = Executors.newSingleThreadExecutor()
        val captureExecutor = Executors.newSingleThreadExecutor()
        captureExecutorRef = captureExecutor
        val barcodeScanner = OfflineImageBarcodeScanner.createScanner()
        var boundProvider: ProcessCameraProvider? = null
        var isDisposed = false

        cameraProviderFuture.addListener(
            {
                if (isDisposed) return@addListener
                runCatching {
                    val cameraProvider = cameraProviderFuture.get()
                    boundProvider = cameraProvider

                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }

                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()

                    val imageCapture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()

                    imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                        if (isDisposed || currentPaused) {
                            imageProxy.close()
                            return@setAnalyzer
                        }

                        val mediaImage = imageProxy.image
                        if (mediaImage == null) {
                            imageProxy.close()
                            return@setAnalyzer
                        }

                        try {
                            val inputImage = InputImage.fromMediaImage(
                                mediaImage,
                                imageProxy.imageInfo.rotationDegrees
                            )
                            barcodeScanner.process(inputImage)
                                .addOnSuccessListener { barcodes ->
                                    if (!isDisposed && !currentPaused && barcodes.isNotEmpty()) {
                                        val results = barcodes.mapNotNull { b ->
                                            val raw = b.rawValue?.trim()
                                            if (raw.isNullOrEmpty()) null else DetectedBarcodeResult(raw, b.format)
                                        }.distinctBy { it.rawValue }
                                        if (results.isNotEmpty()) {
                                            val emitted = if (currentMultiMode) results else listOf(results.first())
                                            currentOnDetected(emitted)
                                        }
                                    }
                                }
                                .addOnCompleteListener {
                                    imageProxy.close()
                                }
                        } catch (_: Throwable) {
                            imageProxy.close()
                        }
                    }

                    val selector = if (useFrontCamera) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }

                    cameraProvider.unbindAll()
                    val cam = try {
                        imageCaptureRef = imageCapture
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            preview,
                            imageAnalysis,
                            imageCapture
                        )
                    } catch (_: IllegalArgumentException) {
                        // Fallback if hardware level doesn't support 3 simultaneous use cases
                        imageCaptureRef = null
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            preview,
                            imageAnalysis
                        )
                    }
                    cameraRef = cam
                    currentZoom = cam.cameraInfo.zoomState.value?.zoomRatio ?: 1f
                    onZoomRatioChanged(currentZoom)
                }
            },
            ContextCompat.getMainExecutor(context)
        )

        onDispose {
            isDisposed = true
            cameraRef = null
            imageCaptureRef = null
            captureExecutorRef = null
            runCatching { boundProvider?.unbindAll() }
            runCatching { barcodeScanner.close() }
            analysisExecutor.shutdown()
            captureExecutor.shutdown()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTransformGestures { _, _, zoomChange, _ ->
                    val cam = cameraRef ?: return@detectTransformGestures
                    val zoomState = cam.cameraInfo.zoomState.value ?: return@detectTransformGestures
                    val next = (zoomState.zoomRatio * zoomChange)
                        .coerceIn(zoomState.minZoomRatio, zoomState.maxZoomRatio)
                    cam.cameraControl.setZoomRatio(next)
                    currentZoom = next
                    onZoomRatioChanged(next)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val cam = cameraRef ?: return@detectTapGestures
                    focusPoint = offset
                    val factory = previewView.meteringPointFactory
                    val point = factory.createPoint(offset.x, offset.y)
                    val action = FocusMeteringAction.Builder(
                        point,
                        FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                    )
                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                        .build()
                    cam.cameraControl.startFocusAndMetering(action)
                }
            }
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )
        ScannerReticleOverlay(
            accentColor = MaterialTheme.colorScheme.primary,
            isPaused = isScanningPaused,
            focusPoint = focusPoint
        )
    }
}

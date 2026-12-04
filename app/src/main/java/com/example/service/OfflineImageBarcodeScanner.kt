package com.example.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.roundToInt

data class DetectedBarcodeResult(
    val rawValue: String,
    val format: Int
)

object OfflineImageBarcodeScanner {

    private const val MAX_LONGEST_EDGE = 1800
    private val scanMutex = Mutex()

    private val scannerOptions: BarcodeScannerOptions by lazy {
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
    }

    fun createScanner(): BarcodeScanner = BarcodeScanning.getClient(scannerOptions)

    /**
     * Sequential, mutex-guarded image decoding strictly off the main thread.
     * Decodes bounds first, downsamples to <= 1800px longest edge with RGB_565,
     * respects EXIF orientation, recycles every bitmap in finally, and runs
     * one high-contrast grayscale fallback pass if the initial pass finds nothing.
     */
    suspend fun scanUri(
        context: Context,
        uri: Uri,
        normalizedCropRect: RectF? = null
    ): List<DetectedBarcodeResult> = scanMutex.withLock {
        val decoded = withContext(Dispatchers.IO) {
            decodeSampledBitmap(context, uri, MAX_LONGEST_EDGE)
        } ?: return@withLock emptyList()

        withContext(Dispatchers.Default) {
            var workingBitmap: Bitmap = decoded
            val scanner = createScanner()
            try {
                if (normalizedCropRect != null) {
                    val cropped = cropBitmapNormalized(workingBitmap, normalizedCropRect)
                    if (cropped !== workingBitmap) {
                        workingBitmap.recycle()
                        workingBitmap = cropped
                    }
                }

                // Pass 1: Standard downsampled decode
                val primaryResults = awaitMlKit(scanner, workingBitmap)
                if (primaryResults.isNotEmpty()) {
                    return@withContext primaryResults
                }

                // Pass 2: High-contrast grayscale fallback
                var contrastBitmap: Bitmap? = null
                try {
                    contrastBitmap = toHighContrastGrayscale(workingBitmap)
                    val fallbackResults = awaitMlKit(scanner, contrastBitmap)
                    if (fallbackResults.isNotEmpty()) {
                        return@withContext fallbackResults
                    }
                } finally {
                    contrastBitmap?.let {
                        if (!it.isRecycled) it.recycle()
                    }
                }

                // Pass 3: Center crop assist (useful when QR sits small in center of tall screenshot)
                if (normalizedCropRect == null && workingBitmap.width >= 300 && workingBitmap.height >= 300) {
                    var centerBitmap: Bitmap? = null
                    try {
                        centerBitmap = cropBitmapNormalized(
                            workingBitmap,
                            RectF(0.15f, 0.15f, 0.85f, 0.85f)
                        )
                        if (centerBitmap !== workingBitmap) {
                            val centerResults = awaitMlKit(scanner, centerBitmap)
                            if (centerResults.isNotEmpty()) {
                                return@withContext centerResults
                            }
                        }
                    } finally {
                        centerBitmap?.let {
                            if (it !== workingBitmap && !it.isRecycled) it.recycle()
                        }
                    }
                }

                emptyList()
            } finally {
                if (!workingBitmap.isRecycled) {
                    workingBitmap.recycle()
                }
                scanner.close()
            }
        }
    }

    suspend fun loadPreviewBitmap(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        decodeSampledBitmap(context, uri, 1280)
    }

    private fun decodeSampledBitmap(context: Context, uri: Uri, maxEdge: Int): Bitmap? {
        val resolver = context.contentResolver

        // 1. Read EXIF orientation safely
        val rotationDegrees = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        }.getOrDefault(0)

        // 2. Decode bounds only
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        } ?: return null

        val rawW = boundsOptions.outWidth
        val rawH = boundsOptions.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        // 3. Calculate power-of-two sample size capping longest edge
        var sampleSize = 1
        var longest = max(rawW, rawH)
        while (longest / sampleSize > maxEdge) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }

        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: return null

        if (rotationDegrees == 0) {
            return decoded
        }

        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        return try {
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated !== decoded && !decoded.isRecycled) {
                decoded.recycle()
            }
            rotated
        } catch (_: OutOfMemoryError) {
            decoded
        }
    }

    private fun cropBitmapNormalized(source: Bitmap, rect: RectF): Bitmap {
        val left = (rect.left.coerceIn(0f, 0.95f) * source.width).roundToInt()
        val top = (rect.top.coerceIn(0f, 0.95f) * source.height).roundToInt()
        val right = (rect.right.coerceIn(0.05f, 1f) * source.width).roundToInt()
        val bottom = (rect.bottom.coerceIn(0.05f, 1f) * source.height).roundToInt()
        val cropW = (right - left).coerceAtLeast(16)
        val cropH = (bottom - top).coerceAtLeast(16)
        if (left == 0 && top == 0 && cropW == source.width && cropH == source.height) {
            return source
        }
        return Bitmap.createBitmap(source, left, top, cropW, cropH)
    }

    private fun toHighContrastGrayscale(source: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint()
        val contrast = 1.6f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val matrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val gray = ColorMatrix().apply { setSaturation(0f) }
        matrix.postConcat(gray)
        paint.colorFilter = ColorMatrixColorFilter(matrix)
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    private suspend fun awaitMlKit(
        scanner: BarcodeScanner,
        bitmap: Bitmap
    ): List<DetectedBarcodeResult> = suspendCancellableCoroutine { cont ->
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        scanner.process(inputImage)
            .addOnSuccessListener { barcodes ->
                if (cont.isActive) {
                    val mapped = barcodes.mapNotNull { b ->
                        val raw = b.rawValue?.trim()
                        if (raw.isNullOrEmpty()) null else DetectedBarcodeResult(raw, b.format)
                    }.distinctBy { it.rawValue }
                    cont.resume(mapped)
                }
            }
            .addOnFailureListener { e ->
                if (cont.isActive) cont.resumeWithException(e)
            }
    }
}

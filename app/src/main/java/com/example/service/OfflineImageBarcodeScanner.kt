package com.example.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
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
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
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

    private const val MAX_LONGEST_EDGE = 1600
    private val scanMutex = Mutex()

    private val scannerOptions: BarcodeScannerOptions by lazy {
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
    }

    fun createScanner(): BarcodeScanner = BarcodeScanning.getClient(scannerOptions)

    /**
     * Sequential, mutex-guarded image decoding strictly off the main thread.
     * Uses ARGB_8888 (required by ML Kit Barhopper), adds white quiet-zone padding,
     * falls back to ZXing TRY_HARDER + ALSO_INVERTED, high-contrast grayscale,
     * and InputImage.fromFilePath before reporting empty, while recycling every bitmap.
     */
    suspend fun scanUri(
        context: Context,
        uri: Uri,
        normalizedCropRect: RectF? = null
    ): List<DetectedBarcodeResult> = scanMutex.withLock {
        val decoded = withContext(Dispatchers.IO) {
            decodeSampledBitmap(context, uri, MAX_LONGEST_EDGE)
        }

        if (decoded == null) {
            // Fallback directly via ML Kit URI reader if stream decoding failed
            return@withLock withContext(Dispatchers.IO) {
                val scanner = createScanner()
                try {
                    val image = InputImage.fromFilePath(context, uri)
                    awaitMlKitInputImage(scanner, image)
                } catch (_: Throwable) {
                    emptyList()
                } finally {
                    scanner.close()
                }
            }
        }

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

                // Pass 1: Standard ARGB_8888 ML Kit decode
                val primaryResults = awaitMlKit(scanner, workingBitmap)
                if (primaryResults.isNotEmpty()) {
                    return@withContext primaryResults
                }

                // Pass 2: Add white quiet-zone border (fixes tightly cropped QR screenshots)
                var paddedBitmap: Bitmap? = null
                try {
                    paddedBitmap = addWhiteQuietZone(workingBitmap, paddingPx = 48)
                    val paddedResults = awaitMlKit(scanner, paddedBitmap)
                    if (paddedResults.isNotEmpty()) {
                        return@withContext paddedResults
                    }

                    // Pass 3: ZXing MultiFormatReader with TRY_HARDER + ALSO_INVERTED on padded bitmap
                    val zxingResults = decodeWithZxing(paddedBitmap)
                    if (zxingResults.isNotEmpty()) {
                        return@withContext zxingResults
                    }
                } finally {
                    paddedBitmap?.let { if (!it.isRecycled) it.recycle() }
                }

                // Pass 4: High-contrast grayscale ML Kit fallback
                var contrastBitmap: Bitmap? = null
                try {
                    contrastBitmap = toHighContrastGrayscale(workingBitmap)
                    val fallbackResults = awaitMlKit(scanner, contrastBitmap)
                    if (fallbackResults.isNotEmpty()) {
                        return@withContext fallbackResults
                    }
                } finally {
                    contrastBitmap?.let { if (!it.isRecycled) it.recycle() }
                }

                // Pass 5: Direct ML Kit InputImage.fromFilePath fallback (when no custom crop)
                if (normalizedCropRect == null) {
                    val uriResults = withContext(Dispatchers.IO) {
                        runCatching {
                            val directImage = InputImage.fromFilePath(context, uri)
                            awaitMlKitInputImage(scanner, directImage)
                        }.getOrDefault(emptyList())
                    }
                    if (uriResults.isNotEmpty()) {
                        return@withContext uriResults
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

        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        } ?: return null

        val rawW = boundsOptions.outWidth
        val rawH = boundsOptions.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var sampleSize = 1
        val longest = max(rawW, rawH)
        while (longest / sampleSize > maxEdge) {
            sampleSize *= 2
        }

        // ARGB_8888 is mandatory for reliable ML Kit InputImage.fromBitmap decoding
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: return null

        val argbBitmap = if (decoded.config != Bitmap.Config.ARGB_8888) {
            decoded.copy(Bitmap.Config.ARGB_8888, false).also {
                if (it !== decoded && !decoded.isRecycled) decoded.recycle()
            }
        } else {
            decoded
        }

        if (rotationDegrees == 0) {
            return argbBitmap
        }

        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        return try {
            val rotated = Bitmap.createBitmap(argbBitmap, 0, 0, argbBitmap.width, argbBitmap.height, matrix, true)
            if (rotated !== argbBitmap && !argbBitmap.isRecycled) {
                argbBitmap.recycle()
            }
            rotated
        } catch (_: OutOfMemoryError) {
            argbBitmap
        }
    }

    private fun addWhiteQuietZone(source: Bitmap, paddingPx: Int): Bitmap {
        val out = Bitmap.createBitmap(
            source.width + paddingPx * 2,
            source.height + paddingPx * 2,
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(source, paddingPx.toFloat(), paddingPx.toFloat(), null)
        return out
    }

    private fun decodeWithZxing(bitmap: Bitmap): List<DetectedBarcodeResult> {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val source = RGBLuminanceSource(width, height, pixels)
        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.ALSO_INVERTED to true
        )
        val reader = MultiFormatReader()

        val result = runCatching {
            reader.decode(BinaryBitmap(HybridBinarizer(source)), hints)
        }.getOrNull() ?: runCatching {
            reader.decode(BinaryBitmap(GlobalHistogramBinarizer(source)), hints)
        }.getOrNull() ?: return emptyList()

        val text = result.text?.trim().orEmpty()
        if (text.isEmpty()) return emptyList()
        val mlFormat = BarcodeGeneratorService.mlKitFormatFromZxing(result.barcodeFormat)
        return listOf(DetectedBarcodeResult(text, mlFormat))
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
        val contrast = 1.5f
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
    ): List<DetectedBarcodeResult> = awaitMlKitInputImage(scanner, InputImage.fromBitmap(bitmap, 0))

    private suspend fun awaitMlKitInputImage(
        scanner: BarcodeScanner,
        inputImage: InputImage
    ): List<DetectedBarcodeResult> = suspendCancellableCoroutine { cont ->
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

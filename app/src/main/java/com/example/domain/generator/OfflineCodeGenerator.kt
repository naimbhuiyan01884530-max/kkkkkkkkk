package com.example.domain.generator

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

enum class CodeContrastPreset(
    val label: String,
    val foregroundArgb: Int,
    val backgroundArgb: Int
) {
    CLASSIC("Classic", Color.BLACK, Color.WHITE),
    OBSIDIAN("Obsidian", Color.WHITE, 0xFF0F172A.toInt()),
    TEAL_INK("Teal Ink", 0xFF0F766E.toInt(), Color.WHITE),
    WARM_PAPER("Warm Paper", 0xFF1C1917.toInt(), 0xFFFAF8F5.toInt())
}

enum class QrEcLevel(val zxingLevel: ErrorCorrectionLevel, val label: String) {
    L(ErrorCorrectionLevel.L, "L · 7%"),
    M(ErrorCorrectionLevel.M, "M · 15%"),
    Q(ErrorCorrectionLevel.Q, "Q · 25%"),
    H(ErrorCorrectionLevel.H, "H · 30%")
}

object OfflineCodeGenerator {

    fun generateBitmap(
        content: String,
        format: BarcodeFormat = BarcodeFormat.QR_CODE,
        widthPx: Int = 900,
        heightPx: Int = if (format == BarcodeFormat.QR_CODE) 900 else 360,
        ecLevel: QrEcLevel = QrEcLevel.M,
        contrast: CodeContrastPreset = CodeContrastPreset.CLASSIC
    ): Result<Bitmap> = runCatching {
        val trimmed = content.trim()
        require(trimmed.isNotEmpty()) { "Content is empty" }

        val hints = mutableMapOf<EncodeHintType, Any>(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to if (format == BarcodeFormat.QR_CODE) 2 else 12
        )
        if (format == BarcodeFormat.QR_CODE) {
            hints[EncodeHintType.ERROR_CORRECTION] = ecLevel.zxingLevel
        }

        val matrix = MultiFormatWriter().encode(trimmed, format, widthPx, heightPx, hints)
        val w = matrix.width
        val h = matrix.height
        val pixels = IntArray(w * h)
        val fg = contrast.foregroundArgb
        val bg = contrast.backgroundArgb

        for (y in 0 until h) {
            val offset = y * w
            for (x in 0 until w) {
                pixels[offset + x] = if (matrix.get(x, y)) fg else bg
            }
        }

        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }

    fun isValidEan13(digits: String): Boolean {
        if (!digits.all { it.isDigit() }) return false
        return digits.length == 12 || digits.length == 13
    }
}

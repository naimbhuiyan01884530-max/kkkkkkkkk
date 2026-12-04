package com.example.domain.generator

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

enum class CodeContrastPreset(
    val label: String,
    val foregroundArgb: Int,
    val backgroundArgb: Int
) {
    WHITE_GOLD("Gold & White", 0xFF7A5310.toInt(), 0xFFFCFBF7.toInt()),
    CLASSIC("Classic", 0xFF1C1917.toInt(), Color.WHITE),
    GOLD_INK("Champagne", 0xFF946B1E.toInt(), Color.WHITE),
    OBSIDIAN_GOLD("Obsidian", 0xFFE3B958.toInt(), 0xFF14110D.toInt())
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
        contrast: CodeContrastPreset = CodeContrastPreset.WHITE_GOLD
    ): Result<Bitmap> = runCatching {
        val trimmed = content.trim()
        require(trimmed.isNotEmpty()) { "Content is empty" }

        if (format == BarcodeFormat.QR_CODE) {
            return@runCatching renderStyledQr(trimmed, widthPx, ecLevel, contrast)
        }

        val hints = mutableMapOf<EncodeHintType, Any>(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to 12
        )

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

    private fun renderStyledQr(
        content: String,
        sizePx: Int,
        ecLevel: QrEcLevel,
        contrast: CodeContrastPreset
    ): Bitmap {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ecLevel.zxingLevel,
            EncodeHintType.MARGIN to 4
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
        val modules = matrix.width
        val moduleSize = sizePx.toFloat() / modules.toFloat()

        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(contrast.backgroundArgb)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = contrast.foregroundArgb
            style = Paint.Style.FILL
        }

        val margin = findQuietMargin(matrix)
        val finderOrigins = listOf(
            margin to margin,
            (modules - margin - 7) to margin,
            margin to (modules - margin - 7)
        )

        fun isInsideFinder(mx: Int, my: Int): Boolean {
            return finderOrigins.any { (fx, fy) ->
                mx in fx until (fx + 7) && my in fy until (fy + 7)
            }
        }

        val inset = moduleSize * 0.04f
        val cornerRadius = moduleSize * 0.28f
        val rect = RectF()
        for (my in 0 until modules) {
            for (mx in 0 until modules) {
                if (!matrix.get(mx, my) || isInsideFinder(mx, my)) continue
                val l = mx * moduleSize + inset
                val t = my * moduleSize + inset
                val r = (mx + 1) * moduleSize - inset
                val b = (my + 1) * moduleSize - inset
                rect.set(l, t, r, b)
                canvas.drawRoundRect(rect, cornerRadius, cornerRadius, paint)
            }
        }

        // Crisp 1:1:3:1:1 rounded finder eyes for instant recognition
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = contrast.foregroundArgb
            style = Paint.Style.STROKE
            strokeWidth = moduleSize
        }
        finderOrigins.forEach { (fx, fy) ->
            val left = fx * moduleSize
            val top = fy * moduleSize
            val outerSize = 7f * moduleSize
            val halfStroke = moduleSize / 2f
            rect.set(
                left + halfStroke,
                top + halfStroke,
                left + outerSize - halfStroke,
                top + outerSize - halfStroke
            )
            canvas.drawRoundRect(rect, moduleSize * 0.85f, moduleSize * 0.85f, strokePaint)

            val innerLeft = (fx + 2) * moduleSize
            val innerTop = (fy + 2) * moduleSize
            val innerSize = 3f * moduleSize
            rect.set(innerLeft, innerTop, innerLeft + innerSize, innerTop + innerSize)
            canvas.drawRoundRect(rect, moduleSize * 0.55f, moduleSize * 0.55f, paint)
        }

        return bitmap
    }

    private fun findQuietMargin(matrix: com.google.zxing.common.BitMatrix): Int {
        for (i in 0 until matrix.width) {
            if (matrix.get(i, i)) return i
        }
        return 4
    }

    fun isValidEan13(digits: String): Boolean {
        if (!digits.all { it.isDigit() }) return false
        return digits.length == 12 || digits.length == 13
    }
}

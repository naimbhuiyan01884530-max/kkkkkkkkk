package com.example.service

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.local.ScanRecordEntity
import com.example.domain.generator.CodeContrastPreset
import com.example.domain.generator.OfflineCodeGenerator
import com.example.domain.generator.QrEcLevel
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.zxing.BarcodeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object BarcodeGeneratorService {

    fun zxingFormatFromMlKit(mlKitFormat: Int): BarcodeFormat = when (mlKitFormat) {
        Barcode.FORMAT_EAN_13 -> BarcodeFormat.EAN_13
        Barcode.FORMAT_EAN_8 -> BarcodeFormat.EAN_8
        Barcode.FORMAT_UPC_A -> BarcodeFormat.UPC_A
        Barcode.FORMAT_UPC_E -> BarcodeFormat.UPC_E
        Barcode.FORMAT_CODE_128 -> BarcodeFormat.CODE_128
        Barcode.FORMAT_CODE_39 -> BarcodeFormat.CODE_39
        Barcode.FORMAT_CODE_93 -> BarcodeFormat.CODE_93
        Barcode.FORMAT_ITF -> BarcodeFormat.ITF
        Barcode.FORMAT_CODABAR -> BarcodeFormat.CODABAR
        Barcode.FORMAT_AZTEC -> BarcodeFormat.AZTEC
        Barcode.FORMAT_DATA_MATRIX -> BarcodeFormat.DATA_MATRIX
        Barcode.FORMAT_PDF417 -> BarcodeFormat.PDF_417
        else -> BarcodeFormat.QR_CODE
    }

    fun mlKitFormatFromZxing(format: BarcodeFormat): Int = when (format) {
        BarcodeFormat.EAN_13 -> Barcode.FORMAT_EAN_13
        BarcodeFormat.EAN_8 -> Barcode.FORMAT_EAN_8
        BarcodeFormat.UPC_A -> Barcode.FORMAT_UPC_A
        BarcodeFormat.UPC_E -> Barcode.FORMAT_UPC_E
        BarcodeFormat.CODE_128 -> Barcode.FORMAT_CODE_128
        BarcodeFormat.CODE_39 -> Barcode.FORMAT_CODE_39
        BarcodeFormat.CODE_93 -> Barcode.FORMAT_CODE_93
        BarcodeFormat.ITF -> Barcode.FORMAT_ITF
        BarcodeFormat.CODABAR -> Barcode.FORMAT_CODABAR
        BarcodeFormat.AZTEC -> Barcode.FORMAT_AZTEC
        BarcodeFormat.DATA_MATRIX -> Barcode.FORMAT_DATA_MATRIX
        BarcodeFormat.PDF_417 -> Barcode.FORMAT_PDF417
        else -> Barcode.FORMAT_QR_CODE
    }

    suspend fun generateForDisplay(
        rawValue: String,
        mlKitFormat: Int,
        sizePx: Int = 900,
        ecLevel: QrEcLevel = QrEcLevel.M,
        contrast: CodeContrastPreset = CodeContrastPreset.CLASSIC
    ): Bitmap? = withContext(Dispatchers.Default) {
        val zxingFormat = zxingFormatFromMlKit(mlKitFormat)
        val isSquare = zxingFormat == BarcodeFormat.QR_CODE ||
            zxingFormat == BarcodeFormat.AZTEC ||
            zxingFormat == BarcodeFormat.DATA_MATRIX
        OfflineCodeGenerator.generateBitmap(
            content = rawValue,
            format = zxingFormat,
            widthPx = sizePx,
            heightPx = if (isSquare) sizePx else (sizePx * 0.42f).toInt(),
            ecLevel = ecLevel,
            contrast = contrast
        ).getOrNull()
    }

    suspend fun savePngToGallery(
        context: Context,
        bitmap: Bitmap,
        fileNamePrefix: String = "NaimQR"
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = "${fileNamePrefix}_${System.currentTimeMillis()}.png"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/NaimQR")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Failed to create MediaStore entry")
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                } ?: error("Failed to open output stream")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } else {
                val dir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                    "NaimQR"
                ).apply { mkdirs() }
                val file = File(dir, fileName)
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
        }
    }

    suspend fun shareBitmap(
        context: Context,
        bitmap: Bitmap,
        chooserTitle: String
    ) = withContext(Dispatchers.IO) {
        val shareDir = File(context.cacheDir, "qr_share").apply { mkdirs() }
        val file = File(shareDir, "naim_qr_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        withContext(Dispatchers.Main) {
            context.startActivity(Intent.createChooser(intent, chooserTitle))
        }
    }
}

object LocalExportHelper {

    suspend fun shareVaultExport(
        context: Context,
        records: List<ScanRecordEntity>,
        asCsv: Boolean,
        chooserTitle: String
    ) = withContext(Dispatchers.IO) {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val ext = if (asCsv) "csv" else "txt"
        val mime = if (asCsv) "text/csv" else "text/plain"
        val file = File(exportDir, "naim_qr_vault_${System.currentTimeMillis()}.$ext")

        val content = buildString {
            if (asCsv) {
                appendLine("Title,Category,Format,Pinned,Note,RawValue,CreatedAt")
                records.forEach { rec ->
                    appendLine(
                        listOf(
                            csvEscape(rec.displayTitle),
                            csvEscape(rec.category),
                            csvEscape(rec.formatName),
                            rec.isPinned.toString(),
                            csvEscape(rec.note),
                            csvEscape(rec.rawValue),
                            rec.createdAt.toString()
                        ).joinToString(",")
                    )
                }
            } else {
                records.forEachIndexed { index, rec ->
                    appendLine("[${index + 1}] ${rec.displayTitle} (${rec.category} · ${rec.formatName})")
                    appendLine("Value: ${rec.rawValue}")
                    if (rec.note.isNotBlank()) appendLine("Note: ${rec.note}")
                    appendLine("---")
                }
            }
        }

        file.writeText(content, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        withContext(Dispatchers.Main) {
            context.startActivity(Intent.createChooser(intent, chooserTitle))
        }
    }

    private fun csvEscape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}

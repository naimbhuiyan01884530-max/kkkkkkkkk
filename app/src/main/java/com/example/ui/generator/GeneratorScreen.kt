package com.example.ui.generator

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.i18n.AppStrings
import com.example.core.i18n.LocalAppStrings
import com.example.domain.generator.CodeContrastPreset
import com.example.domain.generator.OfflineCodeGenerator
import com.example.domain.generator.QrEcLevel
import com.example.service.BarcodeGeneratorService
import com.google.zxing.BarcodeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class GeneratorType {
    TEXT, URL, WIFI, CONTACT, PHONE, SMS, EMAIL, WHATSAPP, CODE_128, EAN_13
}

@Composable
fun GeneratorScreen(
    hapticsEnabled: Boolean,
    onSaveToVault: (rawValue: String, mlKitFormat: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedType by remember { mutableStateOf(GeneratorType.URL) }
    var ecLevel by remember { mutableStateOf(QrEcLevel.M) }
    var contrastPreset by remember { mutableStateOf(CodeContrastPreset.WHITE_GOLD) }

    // Form fields
    var primaryText by remember { mutableStateOf("") }
    var secondaryText by remember { mutableStateOf("") }
    var tertiaryText by remember { mutableStateOf("") }
    var wifiSecurity by remember { mutableStateOf("WPA") }

    val payloadAndFormat = remember(
        selectedType, primaryText, secondaryText, tertiaryText, wifiSecurity
    ) {
        buildPayload(selectedType, primaryText, secondaryText, tertiaryText, wifiSecurity)
    }

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var formatError by remember { mutableStateOf(false) }

    LaunchedEffect(payloadAndFormat, ecLevel, contrastPreset) {
        val (payload, zxingFormat) = payloadAndFormat
        if (payload.isBlank()) {
            previewBitmap = null
            formatError = false
            return@LaunchedEffect
        }
        val result = withContext(Dispatchers.Default) {
            val isSquare = zxingFormat == BarcodeFormat.QR_CODE
            OfflineCodeGenerator.generateBitmap(
                content = payload,
                format = zxingFormat,
                widthPx = 900,
                heightPx = if (isSquare) 900 else 360,
                ecLevel = ecLevel,
                contrast = contrastPreset
            )
        }
        previewBitmap = result.getOrNull()
        formatError = result.isFailure
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Text(
                text = strings.generatorTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Type selector chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GeneratorType.entries.forEach { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = {
                            if (selectedType != type) {
                                selectedType = type
                                primaryText = ""
                                secondaryText = ""
                                tertiaryText = ""
                            }
                        },
                        label = { Text(typeLabel(type, strings)) },
                        modifier = Modifier.testTag("gen_type_${type.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Live Code Preview Card
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        MaterialTheme.shapes.large
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(216.dp)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = previewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = strings.generatorTitle,
                            modifier = Modifier
                                .size(if (payloadAndFormat.second == BarcodeFormat.QR_CODE) 184.dp else 220.dp)
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.size(48.dp)
                            )
                            if (formatError) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = strings.invalidBarcodeInput,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Form Inputs per Type
            when (selectedType) {
                GeneratorType.TEXT -> {
                    OutlinedTextField(
                        value = primaryText,
                        onValueChange = { primaryText = it },
                        label = { Text(strings.inputContent) },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("gen_input_primary")
                    )
                }
                GeneratorType.URL -> {
                    OutlinedTextField(
                        value = primaryText,
                        onValueChange = { primaryText = it },
                        label = { Text(strings.typeUrl) },
                        placeholder = { Text(strings.inputUrlHint) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth().testTag("gen_input_primary")
                    )
                }
                GeneratorType.WIFI -> {
                    OutlinedTextField(
                        value = primaryText,
                        onValueChange = { primaryText = it },
                        label = { Text(strings.ssidLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("gen_input_primary")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("WPA", "WEP", "nopass").forEach { sec ->
                            FilterChip(
                                selected = wifiSecurity == sec,
                                onClick = { wifiSecurity = sec },
                                label = { Text(if (sec == "nopass") "Open" else sec) }
                            )
                        }
                    }
                    if (wifiSecurity != "nopass") {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = secondaryText,
                            onValueChange = { secondaryText = it },
                            label = { Text(strings.passwordLabel) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("gen_input_secondary")
                        )
                    }
                }
                GeneratorType.CONTACT -> {
                    OutlinedTextField(
                        value = primaryText,
                        onValueChange = { primaryText = it },
                        label = { Text(strings.inputName) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("gen_input_primary")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = secondaryText,
                        onValueChange = { secondaryText = it },
                        label = { Text(strings.inputPhone) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth().testTag("gen_input_secondary")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = tertiaryText,
                        onValueChange = { tertiaryText = it },
                        label = { Text(strings.inputEmail) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth().testTag("gen_input_tertiary")
                    )
                }
                GeneratorType.PHONE, GeneratorType.WHATSAPP -> {
                    OutlinedTextField(
                        value = primaryText,
                        onValueChange = { primaryText = it },
                        label = { Text(strings.inputPhone) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth().testTag("gen_input_primary")
                    )
                }
                GeneratorType.SMS -> {
                    OutlinedTextField(
                        value = primaryText,
                        onValueChange = { primaryText = it },
                        label = { Text(strings.inputPhone) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth().testTag("gen_input_primary")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = secondaryText,
                        onValueChange = { secondaryText = it },
                        label = { Text(strings.inputMessage) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("gen_input_secondary")
                    )
                }
                GeneratorType.EMAIL -> {
                    OutlinedTextField(
                        value = primaryText,
                        onValueChange = { primaryText = it },
                        label = { Text(strings.inputEmail) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth().testTag("gen_input_primary")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = secondaryText,
                        onValueChange = { secondaryText = it },
                        label = { Text(strings.inputSubject) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("gen_input_secondary")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = tertiaryText,
                        onValueChange = { tertiaryText = it },
                        label = { Text(strings.inputMessage) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("gen_input_tertiary")
                    )
                }
                GeneratorType.CODE_128 -> {
                    OutlinedTextField(
                        value = primaryText,
                        onValueChange = { primaryText = it },
                        label = { Text(strings.typeCode128) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("gen_input_primary")
                    )
                }
                GeneratorType.EAN_13 -> {
                    OutlinedTextField(
                        value = primaryText,
                        onValueChange = { if (it.length <= 13 && it.all { c -> c.isDigit() }) primaryText = it },
                        label = { Text(strings.typeEan13) },
                        placeholder = { Text(strings.inputDigitsHint) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().testTag("gen_input_primary")
                    )
                }
            }

            // QR Customization (EC level & Contrast presets)
            if (payloadAndFormat.second == BarcodeFormat.QR_CODE) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = strings.errorCorrection,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QrEcLevel.entries.forEach { level ->
                        FilterChip(
                            selected = ecLevel == level,
                            onClick = { ecLevel = level },
                            label = { Text(level.label) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = strings.contrastPreset,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CodeContrastPreset.entries.forEach { preset ->
                    val selected = contrastPreset == preset
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(99.dp)
                            )
                            .clickable { contrastPreset = preset }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Color(preset.foregroundArgb))
                                .border(1.dp, Color(preset.backgroundArgb), CircleShape)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Save / Share / Vault Action Row
            val canAct = previewBitmap != null && payloadAndFormat.first.isNotBlank()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        val bmp = previewBitmap ?: return@Button
                        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        scope.launch {
                            val res = BarcodeGeneratorService.savePngToGallery(context, bmp)
                            if (res.isSuccess) {
                                snackbarHostState.showSnackbar(strings.savedToGallery)
                            }
                        }
                    },
                    enabled = canAct,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("gen_save_png_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.savePng)
                }

                FilledTonalButton(
                    onClick = {
                        val bmp = previewBitmap ?: return@FilledTonalButton
                        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        scope.launch {
                            BarcodeGeneratorService.shareBitmap(context, bmp, strings.share)
                        }
                    },
                    enabled = canAct,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("gen_share_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.share)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedButton(
                onClick = {
                    val (payload, zxingFormat) = payloadAndFormat
                    if (payload.isNotBlank()) {
                        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSaveToVault(
                            payload,
                            BarcodeGeneratorService.mlKitFormatFromZxing(zxingFormat)
                        )
                    }
                },
                enabled = canAct,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gen_save_vault_button")
            ) {
                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.saveToVault)
            }

            Spacer(modifier = Modifier.height(24.dp))
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

private fun typeLabel(type: GeneratorType, s: AppStrings): String = when (type) {
    GeneratorType.TEXT -> s.typeText
    GeneratorType.URL -> s.typeUrl
    GeneratorType.WIFI -> s.typeWifi
    GeneratorType.CONTACT -> s.typeContact
    GeneratorType.PHONE -> s.typePhone
    GeneratorType.SMS -> s.typeSms
    GeneratorType.EMAIL -> s.typeEmail
    GeneratorType.WHATSAPP -> s.typeWhatsapp
    GeneratorType.CODE_128 -> s.typeCode128
    GeneratorType.EAN_13 -> s.typeEan13
}

private fun buildPayload(
    type: GeneratorType,
    p1: String,
    p2: String,
    p3: String,
    wifiSec: String
): Pair<String, BarcodeFormat> {
    val a = p1.trim()
    val b = p2.trim()
    val c = p3.trim()
    return when (type) {
        GeneratorType.TEXT -> a to BarcodeFormat.QR_CODE
        GeneratorType.URL -> {
            val url = if (a.isNotEmpty() && !a.startsWith("http://", true) && !a.startsWith("https://", true)) {
                "https://$a"
            } else a
            url to BarcodeFormat.QR_CODE
        }
        GeneratorType.WIFI -> {
            if (a.isEmpty()) "" to BarcodeFormat.QR_CODE
            else "WIFI:T:$wifiSec;S:${escapeWifi(a)};P:${escapeWifi(b)};;" to BarcodeFormat.QR_CODE
        }
        GeneratorType.CONTACT -> {
            if (a.isEmpty() && b.isEmpty() && c.isEmpty()) "" to BarcodeFormat.QR_CODE
            else buildString {
                appendLine("BEGIN:VCARD")
                appendLine("VERSION:3.0")
                if (a.isNotEmpty()) appendLine("FN:$a")
                if (b.isNotEmpty()) appendLine("TEL:$b")
                if (c.isNotEmpty()) appendLine("EMAIL:$c")
                append("END:VCARD")
            } to BarcodeFormat.QR_CODE
        }
        GeneratorType.PHONE -> {
            if (a.isEmpty()) "" to BarcodeFormat.QR_CODE else "tel:$a" to BarcodeFormat.QR_CODE
        }
        GeneratorType.SMS -> {
            if (a.isEmpty()) "" to BarcodeFormat.QR_CODE else "smsto:$a:$b" to BarcodeFormat.QR_CODE
        }
        GeneratorType.EMAIL -> {
            if (a.isEmpty()) "" to BarcodeFormat.QR_CODE
            else "MATMSG:TO:${escapeWifi(a)};SUB:${escapeWifi(b)};BODY:${escapeWifi(c)};;" to BarcodeFormat.QR_CODE
        }
        GeneratorType.WHATSAPP -> {
            val digits = a.filter { it.isDigit() }
            if (digits.isEmpty()) "" to BarcodeFormat.QR_CODE
            else "https://wa.me/$digits" to BarcodeFormat.QR_CODE
        }
        GeneratorType.CODE_128 -> a to BarcodeFormat.CODE_128
        GeneratorType.EAN_13 -> {
            if (OfflineCodeGenerator.isValidEan13(a)) a to BarcodeFormat.EAN_13 else "" to BarcodeFormat.EAN_13
        }
    }
}

private fun escapeWifi(value: String): String =
    value.replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(":", "\\:")
        .replace(",", "\\,")

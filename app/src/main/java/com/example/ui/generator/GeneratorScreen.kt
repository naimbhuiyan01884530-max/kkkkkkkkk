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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    var contrastPreset by remember { mutableStateOf(CodeContrastPreset.CLASSIC) }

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
                .padding(horizontal = 16.dp, vertical = 18.dp)
        ) {
            Text(
                text = strings.generatorTitle,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Smooth monochrome pill type selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GeneratorType.entries.forEach { type ->
                    val selected = selectedType == type
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                if (selectedType != type) {
                                    selectedType = type
                                    primaryText = ""
                                    secondaryText = ""
                                    tertiaryText = ""
                                }
                            }
                            .testTag("gen_type_${type.name.lowercase()}")
                    ) {
                        Text(
                            text = typeLabel(type, strings),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 15.dp, vertical = 9.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Clean rounded preview card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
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
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(contrastPreset.backgroundArgb),
                            modifier = Modifier.padding(4.dp)
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = strings.generatorTitle,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(if (payloadAndFormat.second == BarcodeFormat.QR_CODE) 172.dp else 210.dp)
                            )
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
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

            Spacer(modifier = Modifier.height(14.dp))

            // Grouped form input card with borderless soft fields
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    when (selectedType) {
                        GeneratorType.TEXT -> {
                            SoftField(
                                value = primaryText,
                                onValueChange = { primaryText = it },
                                label = strings.inputContent,
                                minLines = 2,
                                maxLines = 4,
                                testTag = "gen_input_primary"
                            )
                        }
                        GeneratorType.URL -> {
                            SoftField(
                                value = primaryText,
                                onValueChange = { primaryText = it },
                                label = strings.typeUrl,
                                placeholder = strings.inputUrlHint,
                                keyboardType = KeyboardType.Uri,
                                testTag = "gen_input_primary"
                            )
                        }
                        GeneratorType.WIFI -> {
                            SoftField(
                                value = primaryText,
                                onValueChange = { primaryText = it },
                                label = strings.ssidLabel,
                                testTag = "gen_input_primary"
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("WPA", "WEP", "nopass").forEach { sec ->
                                    val selected = wifiSecurity == sec
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { wifiSecurity = sec }
                                    ) {
                                        Text(
                                            text = if (sec == "nopass") "Open" else sec,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                            if (wifiSecurity != "nopass") {
                                Spacer(modifier = Modifier.height(10.dp))
                                SoftField(
                                    value = secondaryText,
                                    onValueChange = { secondaryText = it },
                                    label = strings.passwordLabel,
                                    testTag = "gen_input_secondary"
                                )
                            }
                        }
                        GeneratorType.CONTACT -> {
                            SoftField(
                                value = primaryText,
                                onValueChange = { primaryText = it },
                                label = strings.inputName,
                                testTag = "gen_input_primary"
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            SoftField(
                                value = secondaryText,
                                onValueChange = { secondaryText = it },
                                label = strings.inputPhone,
                                keyboardType = KeyboardType.Phone,
                                testTag = "gen_input_secondary"
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            SoftField(
                                value = tertiaryText,
                                onValueChange = { tertiaryText = it },
                                label = strings.inputEmail,
                                keyboardType = KeyboardType.Email,
                                testTag = "gen_input_tertiary"
                            )
                        }
                        GeneratorType.PHONE, GeneratorType.WHATSAPP -> {
                            SoftField(
                                value = primaryText,
                                onValueChange = { primaryText = it },
                                label = strings.inputPhone,
                                keyboardType = KeyboardType.Phone,
                                testTag = "gen_input_primary"
                            )
                        }
                        GeneratorType.SMS -> {
                            SoftField(
                                value = primaryText,
                                onValueChange = { primaryText = it },
                                label = strings.inputPhone,
                                keyboardType = KeyboardType.Phone,
                                testTag = "gen_input_primary"
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            SoftField(
                                value = secondaryText,
                                onValueChange = { secondaryText = it },
                                label = strings.inputMessage,
                                minLines = 2,
                                maxLines = 3,
                                testTag = "gen_input_secondary"
                            )
                        }
                        GeneratorType.EMAIL -> {
                            SoftField(
                                value = primaryText,
                                onValueChange = { primaryText = it },
                                label = strings.inputEmail,
                                keyboardType = KeyboardType.Email,
                                testTag = "gen_input_primary"
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            SoftField(
                                value = secondaryText,
                                onValueChange = { secondaryText = it },
                                label = strings.inputSubject,
                                testTag = "gen_input_secondary"
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            SoftField(
                                value = tertiaryText,
                                onValueChange = { tertiaryText = it },
                                label = strings.inputMessage,
                                minLines = 2,
                                maxLines = 3,
                                testTag = "gen_input_tertiary"
                            )
                        }
                        GeneratorType.CODE_128 -> {
                            SoftField(
                                value = primaryText,
                                onValueChange = { primaryText = it },
                                label = strings.typeCode128,
                                testTag = "gen_input_primary"
                            )
                        }
                        GeneratorType.EAN_13 -> {
                            SoftField(
                                value = primaryText,
                                onValueChange = { if (it.length <= 13 && it.all { c -> c.isDigit() }) primaryText = it },
                                label = strings.typeEan13,
                                placeholder = strings.inputDigitsHint,
                                keyboardType = KeyboardType.Number,
                                testTag = "gen_input_primary"
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Grouped options card (EC & Contrast)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    if (payloadAndFormat.second == BarcodeFormat.QR_CODE) {
                        Text(
                            text = strings.errorCorrection,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QrEcLevel.entries.forEach { level ->
                                val selected = ecLevel == level
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { ecLevel = level }
                                ) {
                                    Text(
                                        text = level.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    Text(
                        text = strings.contrastPreset,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CodeContrastPreset.entries.forEach { preset ->
                            val selected = contrastPreset == preset
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .clickable { contrastPreset = preset }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(Color(preset.foregroundArgb))
                                            .border(1.dp, Color(preset.backgroundArgb), CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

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
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("gen_save_png_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.savePng)
                }

                Button(
                    onClick = {
                        val bmp = previewBitmap ?: return@Button
                        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        scope.launch {
                            BarcodeGeneratorService.shareBitmap(context, bmp, strings.share)
                        }
                    },
                    enabled = canAct,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("gen_share_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.share)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Button(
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
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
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

@Composable
private fun SoftField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String? = null,
    minLines: Int = 1,
    maxLines: Int = 1,
    keyboardType: KeyboardType = KeyboardType.Text,
    testTag: String
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = maxLines == 1,
        minLines = minLines,
        maxLines = maxLines,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(14.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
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

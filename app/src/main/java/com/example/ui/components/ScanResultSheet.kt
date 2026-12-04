package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.i18n.AppStrings
import com.example.core.i18n.LocalAppStrings
import com.example.data.local.ScanRecordEntity
import com.example.domain.model.ParsedScanContent
import com.example.domain.parser.OfflineBarcodeParser
import com.example.domain.security.LinkFlagReason
import com.example.domain.security.LinkRiskLevel
import com.example.domain.security.LinkSafetyAnalyzer
import com.example.domain.totp.TotpEngine
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSemanticColors
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScanResultSheet(
    record: ScanRecordEntity,
    canCropRescan: Boolean,
    hapticsEnabled: Boolean,
    onTogglePin: (Long, Boolean) -> Unit,
    onToggleMyCard: (Long, Boolean) -> Unit,
    onSaveNote: (Long, String) -> Unit,
    onCropRescan: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val parsed = remember(record.rawValue, record.format) {
        OfflineBarcodeParser.parse(record.rawValue, record.format)
    }

    var noteText by remember(record.id, record.note) { mutableStateOf(record.note) }
    var showRawPayload by remember { mutableStateOf(false) }
    var copiedFeedback by remember { mutableStateOf(false) }
    var activeCleanUrl by remember(record.rawValue) { mutableStateOf<String?>(null) }

    LaunchedEffect(copiedFeedback) {
        if (copiedFeedback) {
            delay(1500L)
            copiedFeedback = false
        }
    }

    fun copyText(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(strings.appName, text))
        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        copiedFeedback = true
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            // Top Metadata Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CategoryBadge(category = parsed.category)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Text(
                            text = record.formatName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Row {
                    IconButton(
                        onClick = {
                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleMyCard(record.id, !record.isMyCard)
                        },
                        modifier = Modifier.testTag("toggle_card_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CreditCard,
                            contentDescription = strings.addToCards,
                            tint = if (record.isMyCard) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    IconButton(
                        onClick = {
                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onTogglePin(record.id, !record.isPinned)
                        },
                        modifier = Modifier.testTag("toggle_pin_button")
                    ) {
                        Icon(
                            imageVector = if (record.isPinned) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = strings.pin,
                            tint = if (record.isPinned) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = parsed.title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Structured Content Renderer
            when (parsed) {
                is ParsedScanContent.Url -> {
                    UrlShieldCard(
                        rawUrl = parsed.url,
                        cleanedOverride = activeCleanUrl,
                        onCleanUrl = { cleaned -> activeCleanUrl = cleaned },
                        strings = strings
                    )
                }

                is ParsedScanContent.Wifi -> {
                    StructuredCard {
                        DetailRow(strings.ssidLabel, parsed.ssid, mono = true)
                        DetailRow(strings.securityLabel, parsed.security)
                        if (parsed.password.isNotBlank()) {
                            DetailRow(strings.passwordLabel, parsed.password, mono = true)
                        }
                        if (parsed.isHidden) {
                            DetailRow(strings.securityLabel, strings.hiddenNetwork)
                        }
                    }
                }

                is ParsedScanContent.Totp -> {
                    TotpLiveCard(
                        totp = parsed,
                        strings = strings,
                        onCopyCode = { copyText(it) }
                    )
                }

                is ParsedScanContent.Contact -> {
                    StructuredCard {
                        if (parsed.name.isNotBlank()) DetailRow(strings.inputName, parsed.name)
                        if (parsed.phone.isNotBlank()) DetailRow(strings.inputPhone, parsed.phone, mono = true)
                        if (parsed.email.isNotBlank()) DetailRow(strings.inputEmail, parsed.email, mono = true)
                        if (parsed.organization.isNotBlank()) DetailRow(strings.inputOrg, parsed.organization)
                        if (parsed.address.isNotBlank()) DetailRow("Address", parsed.address)
                    }
                }

                is ParsedScanContent.Email -> {
                    StructuredCard {
                        if (parsed.address.isNotBlank()) DetailRow(strings.inputEmail, parsed.address, mono = true)
                        if (parsed.subject.isNotBlank()) DetailRow(strings.inputSubject, parsed.subject)
                        if (parsed.body.isNotBlank()) DetailRow(strings.inputMessage, parsed.body)
                    }
                }

                is ParsedScanContent.Sms -> {
                    StructuredCard {
                        if (parsed.number.isNotBlank()) DetailRow(strings.inputPhone, parsed.number, mono = true)
                        if (parsed.message.isNotBlank()) DetailRow(strings.inputMessage, parsed.message)
                    }
                }

                is ParsedScanContent.CalendarEvent -> {
                    StructuredCard {
                        if (parsed.summary.isNotBlank()) DetailRow("Event", parsed.summary)
                        if (parsed.location.isNotBlank()) DetailRow("Location", parsed.location)
                        if (parsed.start.isNotBlank()) DetailRow("Start", parsed.start, mono = true)
                    }
                }

                else -> {
                    StructuredCard {
                        Text(
                            text = parsed.raw,
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Primary Context Action + Copy + Share
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val effectiveCopyText = when (parsed) {
                    is ParsedScanContent.Url -> activeCleanUrl ?: parsed.url
                    is ParsedScanContent.Wifi -> parsed.password.ifBlank { parsed.ssid }
                    is ParsedScanContent.Phone -> parsed.number
                    else -> record.rawValue
                }

                Button(
                    onClick = { copyText(effectiveCopyText) },
                    modifier = Modifier.testTag("result_copy_button")
                ) {
                    Icon(
                        imageVector = if (copiedFeedback) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (copiedFeedback) strings.copied
                        else if (parsed is ParsedScanContent.Wifi && parsed.password.isNotBlank()) strings.copyPassword
                        else strings.copy
                    )
                }

                val openIntent = remember(parsed, activeCleanUrl) {
                    buildActionIntent(parsed, activeCleanUrl)
                }
                if (openIntent != null) {
                    FilledTonalButton(
                        onClick = { runCatching { context.startActivity(openIntent) } },
                        modifier = Modifier.testTag("result_open_button")
                    ) {
                        Icon(
                            imageVector = if (parsed is ParsedScanContent.Wifi) Icons.Rounded.Wifi else Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (parsed is ParsedScanContent.Wifi) strings.connectWifi else strings.open)
                    }
                }

                OutlinedButton(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, activeCleanUrl ?: record.rawValue)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, strings.share))
                    },
                    modifier = Modifier.testTag("result_share_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.share)
                }

                if (canCropRescan) {
                    OutlinedButton(
                        onClick = onCropRescan,
                        modifier = Modifier.testTag("result_crop_rescan_button")
                    ) {
                        Icon(Icons.Rounded.CropFree, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.cropRescan)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Personal Note field
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    placeholder = { Text(strings.notePlaceholder) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("result_note_input")
                )
                if (noteText.trim() != record.note) {
                    Button(
                        onClick = { onSaveNote(record.id, noteText) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("result_save_note_button")
                    ) {
                        Text(strings.saveNote)
                    }
                }
            }

            // Expandable Raw Payload (cleanly tucked away for EMVCo / vCard / long URLs)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showRawPayload = !showRawPayload }
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.rawPayload,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    imageVector = if (showRawPayload) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(visible = showRawPayload) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = record.rawValue,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun UrlShieldCard(
    rawUrl: String,
    cleanedOverride: String?,
    onCleanUrl: (String) -> Unit,
    strings: AppStrings
) {
    val report = remember(rawUrl) { LinkSafetyAnalyzer.analyze(rawUrl) }
    val semantic = LocalSemanticColors.current
    val shownUrl = cleanedOverride ?: rawUrl

    val (badgeColor, badgeBg, badgeIcon, badgeLabel) = when (report.riskLevel) {
        LinkRiskLevel.SAFE -> Quad(semantic.safe, semantic.safeContainer, Icons.Rounded.GppGood, strings.linkSafe)
        LinkRiskLevel.CAUTION -> Quad(semantic.warn, semantic.warnContainer, Icons.Rounded.Shield, strings.linkCaution)
        LinkRiskLevel.WARNING -> Quad(
            MaterialTheme.colorScheme.error,
            MaterialTheme.colorScheme.errorContainer,
            Icons.Rounded.GppMaybe,
            strings.linkWarning
        )
    }

    StructuredCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(shape = RoundedCornerShape(8.dp), color = badgeBg) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(badgeIcon, contentDescription = null, tint = badgeColor, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(badgeLabel, style = MaterialTheme.typography.labelMedium, color = badgeColor)
                }
            }

            if (report.strippedTrackersCount > 0 && cleanedOverride == null) {
                TextButton(
                    onClick = { onCleanUrl(report.cleanedUrl) },
                    modifier = Modifier.testTag("clean_url_button")
                ) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("${strings.cleanUrlAction} (${report.strippedTrackersCount})")
                }
            } else if (cleanedOverride != null) {
                Text(
                    text = strings.cleanedBadge,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (report.reasons.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            report.reasons.forEach { reason ->
                val text = when (reason) {
                    LinkFlagReason.INSECURE_HTTP -> strings.reasonHttp
                    LinkFlagReason.RAW_IP_HOST -> strings.reasonIpAddress
                    LinkFlagReason.PUNYCODE_IDN -> strings.reasonPunycode
                    LinkFlagReason.URL_SHORTENER -> strings.reasonShortener
                    LinkFlagReason.SUSPICIOUS_TLD -> strings.reasonSuspiciousTld
                    LinkFlagReason.AUTHORITY_AT_TRICK -> strings.reasonAtTrick
                }
                Text(
                    text = "• $text",
                    style = MaterialTheme.typography.bodySmall,
                    color = badgeColor
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "${strings.domainPreview}: ${report.host}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = shownUrl,
            fontFamily = JetBrainsMonoFontFamily,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun TotpLiveCard(
    totp: ParsedScanContent.Totp,
    strings: AppStrings,
    onCopyCode: (String) -> Unit
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(500L)
        }
    }

    val state = TotpEngine.compute(
        secretBase32 = totp.secret,
        algorithm = totp.algorithm,
        digits = totp.digits,
        periodSeconds = totp.period,
        nowMillis = nowMillis
    )

    StructuredCard {
        if (totp.issuer.isNotBlank()) DetailRow(strings.issuerLabel, totp.issuer)
        if (totp.account.isNotBlank()) DetailRow(strings.accountNameLabel, totp.account, mono = true)

        if (state != null) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onCopyCode(state.code) }
                    .testTag("totp_code_row"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = strings.totpLiveTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val formattedCode = if (state.code.length == 6) {
                        "${state.code.substring(0, 3)} ${state.code.substring(3)}"
                    } else {
                        state.code
                    }
                    Text(
                        text = formattedCode,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(44.dp)) {
                    CircularProgressIndicator(
                        progress = { state.progress },
                        strokeWidth = 3.5.dp,
                        color = if (state.remainingSeconds <= 5) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    Text(
                        text = "${state.remainingSeconds}",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun StructuredCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            content()
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, mono: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(88.dp)
        )
        Text(
            text = value,
            fontFamily = if (mono) JetBrainsMonoFontFamily else null,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

private fun buildActionIntent(parsed: ParsedScanContent, cleanUrl: String?): Intent? = when (parsed) {
    is ParsedScanContent.Url -> Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl ?: parsed.url))
    is ParsedScanContent.WhatsApp -> Intent(Intent.ACTION_VIEW, Uri.parse(parsed.url))
    is ParsedScanContent.Telegram -> Intent(Intent.ACTION_VIEW, Uri.parse(parsed.url))
    is ParsedScanContent.Phone -> Intent(Intent.ACTION_DIAL, Uri.parse("tel:${parsed.number}"))
    is ParsedScanContent.Sms -> Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${parsed.number}")).apply {
        if (parsed.message.isNotBlank()) putExtra("sms_body", parsed.message)
    }
    is ParsedScanContent.Email -> Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${parsed.address}")).apply {
        if (parsed.subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, parsed.subject)
        if (parsed.body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, parsed.body)
    }
    is ParsedScanContent.Geo -> Intent(Intent.ACTION_VIEW, Uri.parse(parsed.raw))
    is ParsedScanContent.Wifi -> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_WIFI)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }
    }
    is ParsedScanContent.Contact -> Intent(ContactsContract.Intents.Insert.ACTION).apply {
        type = ContactsContract.RawContacts.CONTENT_TYPE
        if (parsed.name.isNotBlank()) putExtra(ContactsContract.Intents.Insert.NAME, parsed.name)
        if (parsed.phone.isNotBlank()) putExtra(ContactsContract.Intents.Insert.PHONE, parsed.phone)
        if (parsed.email.isNotBlank()) putExtra(ContactsContract.Intents.Insert.EMAIL, parsed.email)
        if (parsed.organization.isNotBlank()) putExtra(ContactsContract.Intents.Insert.COMPANY, parsed.organization)
    }
    else -> null
}

package com.example.ui.history

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.core.i18n.LocalAppStrings
import com.example.data.local.ScanRecordEntity
import com.example.domain.model.ParsedScanContent
import com.example.domain.model.ScanCategory
import com.example.domain.parser.OfflineBarcodeParser
import com.example.domain.totp.TotpEngine
import com.example.service.BiometricAuthHelper
import com.example.service.LocalExportHelper
import com.example.ui.components.CategoryBadge
import com.example.ui.components.localizedLabel
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HistoryScreen(
    records: List<ScanRecordEntity>,
    isVaultLocked: Boolean,
    hapticsEnabled: Boolean,
    onUnlockVault: () -> Unit,
    onSelectRecord: (ScanRecordEntity) -> Unit,
    onDeleteRecord: (Long) -> Unit,
    onOpenMyCards: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    if (isVaultLocked) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = strings.unlockVaultTitle,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = strings.vaultLockedHint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = {
                    val activity = context as? FragmentActivity
                    if (activity != null) {
                        BiometricAuthHelper.authenticate(
                            activity = activity,
                            title = strings.unlockVaultTitle,
                            subtitle = strings.vaultLockedHint,
                            onSuccess = onUnlockVault
                        )
                    } else {
                        onUnlockVault()
                    }
                },
                modifier = Modifier.testTag("unlock_vault_button")
            ) {
                Text(strings.unlockVaultAction)
            }
        }
        return
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<ScanCategory?>(null) }

    val hasTotp = remember(records) { records.any { it.category == ScanCategory.TOTP.name } }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(hasTotp) {
        if (hasTotp) {
            while (true) {
                nowMillis = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    val filtered = remember(records, searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        records.filter { rec ->
            val catOk = selectedCategory == null || rec.category == selectedCategory?.name
            val queryOk = q.isEmpty() ||
                rec.displayTitle.lowercase().contains(q) ||
                rec.rawValue.lowercase().contains(q) ||
                rec.note.lowercase().contains(q)
            catOk && queryOk
        }
    }

    val pinnedItems = remember(filtered) { filtered.filter { it.isPinned } }
    val recentItems = remember(filtered) { filtered.filter { !it.isPinned } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        // Header + Quick Exports + My Cards
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = strings.vaultTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenMyCards) {
                    Icon(Icons.Rounded.CreditCard, contentDescription = strings.myCards)
                }
                if (records.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            scope.launch {
                                LocalExportHelper.shareVaultExport(
                                    context = context,
                                    records = filtered.ifEmpty { records },
                                    asCsv = true,
                                    chooserTitle = strings.exportCsv
                                )
                            }
                        }
                    ) {
                        Text(strings.exportCsv)
                    }
                    TextButton(
                        onClick = {
                            scope.launch {
                                LocalExportHelper.shareVaultExport(
                                    context = context,
                                    records = filtered.ifEmpty { records },
                                    asCsv = false,
                                    chooserTitle = strings.exportTxt
                                )
                            }
                        }
                    ) {
                        Text(strings.exportTxt)
                    }
                }
            }
        }

        // Search input
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(strings.searchHint) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = strings.clearAll)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("vault_search_input")
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Category Filter Strip
        val presentCategories = remember(records) {
            val cats = records.mapNotNull { runCatching { ScanCategory.valueOf(it.category) }.getOrNull() }.distinct()
            cats
        }
        if (presentCategories.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text(strings.allFilter) }
                )
                presentCategories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        label = { Text(cat.localizedLabel(strings)) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.QrCode2,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.size(56.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = strings.emptyVaultTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = strings.emptyVaultHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (pinnedItems.isNotEmpty()) {
                    item(key = "pinned_header") {
                        Text(
                            text = strings.pinnedSection,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    items(pinnedItems, key = { "pinned_${it.id}" }) { rec ->
                        VaultRecordCard(
                            record = rec,
                            nowMillis = nowMillis,
                            onClick = { onSelectRecord(rec) },
                            onCopyTotp = { code ->
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText(strings.appName, code))
                                if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            onDelete = { onDeleteRecord(rec.id) }
                        )
                    }
                }

                if (recentItems.isNotEmpty()) {
                    item(key = "recent_header") {
                        Text(
                            text = strings.recentSection,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                        )
                    }
                    items(recentItems, key = { "recent_${it.id}" }) { rec ->
                        VaultRecordCard(
                            record = rec,
                            nowMillis = nowMillis,
                            onClick = { onSelectRecord(rec) },
                            onCopyTotp = { code ->
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText(strings.appName, code))
                                if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            onDelete = { onDeleteRecord(rec.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultRecordCard(
    record: ScanRecordEntity,
    nowMillis: Long,
    onClick: () -> Unit,
    onCopyTotp: (String) -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalAppStrings.current
    val category = remember(record.category) {
        runCatching { ScanCategory.valueOf(record.category) }.getOrDefault(ScanCategory.TEXT)
    }

    val totpParsed = remember(record.rawValue, category) {
        if (category == ScanCategory.TOTP) {
            OfflineBarcodeParser.parse(record.rawValue, record.format) as? ParsedScanContent.Totp
        } else null
    }
    val totpState = totpParsed?.let {
        TotpEngine.compute(
            secretBase32 = it.secret,
            algorithm = it.algorithm,
            digits = it.digits,
            periodSeconds = it.period,
            nowMillis = nowMillis
        )
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("vault_item_${record.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CategoryBadge(category = category)
                    if (record.isPinned) {
                        Icon(
                            imageVector = Icons.Rounded.Bookmark,
                            contentDescription = strings.pinned,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    if (record.isMyCard) {
                        Icon(
                            imageVector = Icons.Rounded.CreditCard,
                            contentDescription = strings.myCards,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = record.displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (totpState != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                            .clickable { onCopyTotp(totpState.code) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val codeFormatted = if (totpState.code.length == 6) {
                            "${totpState.code.substring(0, 3)} ${totpState.code.substring(3)}"
                        } else totpState.code
                        Text(
                            text = codeFormatted,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${totpState.remainingSeconds}s",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Text(
                        text = record.rawValue,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (record.note.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = record.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("vault_delete_${record.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = strings.delete,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

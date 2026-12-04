package com.example.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.LocalAppStrings
import com.example.data.preferences.UserSettings
import com.example.service.BiometricAuthHelper
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    settings: UserSettings,
    onSetTheme: (ThemeMode) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetIgnoreDuplicates: (Boolean) -> Unit,
    onSetAutoCopy: (Boolean) -> Unit,
    onSetHaptics: (Boolean) -> Unit,
    onSetBiometricLock: (Boolean) -> Unit,
    onExportJsonToUri: suspend (Uri) -> Boolean,
    onImportJsonFromUri: suspend (Uri) -> Int,
    onClearUnpinned: suspend () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { onExportJsonToUri(uri) }
                if (ok) snackbarHostState.showSnackbar(strings.backupExported)
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val count = withContext(Dispatchers.IO) { onImportJsonFromUri(uri) }
                snackbarHostState.showSnackbar(String.format(strings.backupRestoredFormat, count))
            }
        }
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
                text = strings.settingsTitle,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Group 1: Appearance & Language
            GroupedSettingsCard {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SettingsCircleIcon(icon = Icons.Rounded.DarkMode)
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = strings.appearance,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            val label = when (mode) {
                                ThemeMode.SYSTEM -> strings.themeSystem
                                ThemeMode.LIGHT -> strings.themeLight
                                ThemeMode.DARK -> strings.themeDark
                            }
                            val selected = settings.themeMode == mode
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.surfaceHighOrCard()
                                        else Color.Transparent
                                    )
                                    .clickable { onSetTheme(mode) }
                                    .padding(vertical = 8.dp)
                                    .testTag("theme_${mode.name.lowercase()}")
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                SettingsRowDivider()

                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SettingsCircleIcon(icon = Icons.Rounded.Language)
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = strings.languageLabel,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AppLanguage.entries.forEach { lang ->
                            val selected = settings.language == lang
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.surfaceHighOrCard()
                                        else Color.Transparent
                                    )
                                    .clickable { onSetLanguage(lang) }
                                    .padding(vertical = 8.dp)
                                    .testTag("lang_${lang.code}")
                            ) {
                                Text(
                                    text = lang.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Group 2: Scanner Behavior
            GroupedSettingsCard {
                SettingToggleRow(
                    icon = Icons.Rounded.FilterNone,
                    label = strings.ignoreDuplicates,
                    checked = settings.ignoreDuplicates,
                    testTag = "toggle_ignore_duplicates",
                    onCheckedChange = onSetIgnoreDuplicates
                )
                SettingsRowDivider()
                SettingToggleRow(
                    icon = Icons.Rounded.ContentCopy,
                    label = strings.autoCopy,
                    checked = settings.autoCopyOnScan,
                    testTag = "toggle_auto_copy",
                    onCheckedChange = onSetAutoCopy
                )
                SettingsRowDivider()
                SettingToggleRow(
                    icon = Icons.Rounded.Vibration,
                    label = strings.haptics,
                    checked = settings.hapticFeedback,
                    testTag = "toggle_haptics",
                    onCheckedChange = onSetHaptics
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Group 3: Biometric / Security
            GroupedSettingsCard {
                SettingToggleRow(
                    icon = Icons.Rounded.Fingerprint,
                    label = strings.biometricLock,
                    checked = settings.biometricLockEnabled,
                    testTag = "toggle_biometric_lock",
                    onCheckedChange = { wantEnable ->
                        val activity = context as? FragmentActivity
                        if (wantEnable && activity != null && BiometricAuthHelper.canAuthenticate(activity)) {
                            BiometricAuthHelper.authenticate(
                                activity = activity,
                                title = strings.biometricLock,
                                subtitle = strings.vaultLockedHint,
                                onSuccess = { onSetBiometricLock(true) }
                            )
                        } else {
                            onSetBiometricLock(wantEnable)
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Group 4: Offline Backup & History Cleanup
            GroupedSettingsCard {
                SettingNavRow(
                    icon = Icons.Rounded.Upload,
                    label = strings.exportJson,
                    testTag = "export_json_button",
                    onClick = {
                        exportLauncher.launch("naim_qr_backup_${System.currentTimeMillis()}.json")
                    }
                )
                SettingsRowDivider()
                SettingNavRow(
                    icon = Icons.Rounded.Download,
                    label = strings.importJson,
                    testTag = "import_json_button",
                    onClick = {
                        importLauncher.launch(arrayOf("application/json", "*/*"))
                    }
                )
                SettingsRowDivider()
                SettingNavRow(
                    icon = Icons.Rounded.DeleteSweep,
                    iconBg = MaterialTheme.colorScheme.error,
                    label = strings.clearHistory,
                    labelColor = MaterialTheme.colorScheme.error,
                    testTag = "clear_unpinned_button",
                    onClick = {
                        scope.launch {
                            onClearUnpinned()
                            snackbarHostState.showSnackbar(strings.historyCleared)
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(28.dp))
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun androidx.compose.material3.ColorScheme.surfaceHighOrCard(): Color = surfaceContainerHigh

@Composable
private fun GroupedSettingsCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 62.dp, end = 16.dp),
        thickness = 0.6.dp,
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

@Composable
private fun SettingsCircleIcon(
    icon: ImageVector,
    tintBg: Color = MaterialTheme.colorScheme.primary
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(tintBg)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsCircleIcon(icon = icon)
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = MaterialTheme.colorScheme.outline,
                uncheckedBorderColor = Color.Transparent
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingNavRow(
    icon: ImageVector,
    label: String,
    testTag: String,
    iconBg: Color = MaterialTheme.colorScheme.primary,
    labelColor: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsCircleIcon(icon = icon, tintBg = iconBg)
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = labelColor,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

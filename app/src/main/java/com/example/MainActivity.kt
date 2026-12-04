package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.i18n.LocalAppStrings
import com.example.core.i18n.stringsFor
import com.example.ui.MainViewModel
import com.example.ui.components.MultiScanSheet
import com.example.ui.components.MyCardsSheet
import com.example.ui.components.ScanResultSheet
import com.example.ui.generator.GeneratorScreen
import com.example.ui.history.HistoryScreen
import com.example.ui.scanner.ImageCropScanSheet
import com.example.ui.scanner.ScannerScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.NaimQrTheme

private const val ROUTE_SCANNER = "scanner"
private const val ROUTE_GENERATOR = "generator"
private const val ROUTE_VAULT = "vault"
private const val ROUTE_SETTINGS = "settings"

class MainActivity : FragmentActivity() {

    companion object {
        const val ACTION_SCAN_CAMERA = "com.example.ACTION_SCAN_CAMERA"
        const val ACTION_SCAN_IMAGE = "com.example.ACTION_SCAN_IMAGE"
        const val ACTION_MY_CARDS = "com.example.ACTION_MY_CARDS"
    }

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val records by viewModel.vaultRecords.collectAsStateWithLifecycle()
            val myCards by viewModel.myCards.collectAsStateWithLifecycle()

            val strings = stringsFor(settings.language)

            NaimQrTheme(themeMode = settings.themeMode) {
                CompositionLocalProvider(LocalAppStrings provides strings) {
                    NaimQrAppRoot(
                        viewModel = viewModel,
                        uiState = uiState,
                        records = records,
                        myCards = myCards,
                        ignoreDuplicates = settings.ignoreDuplicates,
                        hapticsEnabled = settings.hapticFeedback,
                        biometricLockEnabled = settings.biometricLockEnabled,
                        settings = settings
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                if (intent.type?.startsWith("image/") == true) {
                    val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                        ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                    if (uri != null) {
                        viewModel.scanSingleImageUri(uri)
                    }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                if (intent.type?.startsWith("image/") == true) {
                    val streamUris = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    val uris = if (!streamUris.isNullOrEmpty()) {
                        streamUris
                    } else {
                        buildList {
                            val clip = intent.clipData
                            if (clip != null) {
                                for (i in 0 until clip.itemCount) {
                                    clip.getItemAt(i).uri?.let { add(it) }
                                }
                            }
                        }
                    }
                    if (uris.isNotEmpty()) {
                        viewModel.scanSharedImageUris(uris)
                    }
                }
            }
            ACTION_SCAN_IMAGE -> {
                viewModel.triggerImagePicker()
            }
            ACTION_MY_CARDS -> {
                viewModel.openMyCards()
            }
            ACTION_SCAN_CAMERA -> {
                // Scanner is start destination; ensure modals are closed
                viewModel.dismissResult()
                viewModel.dismissBatchSheet()
                viewModel.dismissMyCards()
            }
        }
    }
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
private fun NaimQrAppRoot(
    viewModel: MainViewModel,
    uiState: com.example.ui.MainUiState,
    records: List<com.example.data.local.ScanRecordEntity>,
    myCards: List<com.example.data.local.ScanRecordEntity>,
    ignoreDuplicates: Boolean,
    hapticsEnabled: Boolean,
    biometricLockEnabled: Boolean,
    settings: com.example.data.preferences.UserSettings
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_SCANNER

    // If Share-to-Scan or tile brings in an image while on another tab, switch to Scanner
    LaunchedEffect(uiState.isDecodingImage, uiState.launchImagePickerSignal) {
        if ((uiState.isDecodingImage || uiState.launchImagePickerSignal > 0) && currentRoute != ROUTE_SCANNER) {
            navController.navigate(ROUTE_SCANNER) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val tabs = listOf(
        NavTab(ROUTE_SCANNER, strings.tabScan, Icons.Rounded.QrCodeScanner, Icons.Outlined.QrCodeScanner, "nav_scan"),
        NavTab(ROUTE_GENERATOR, strings.tabCreate, Icons.Rounded.AddBox, Icons.Outlined.AddBox, "nav_create"),
        NavTab(ROUTE_VAULT, strings.tabVault, Icons.Rounded.Lock, Icons.Outlined.Lock, "nav_vault"),
        NavTab(ROUTE_SETTINGS, strings.tabSettings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
    )

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            Column {
                HorizontalDivider(
                    thickness = 0.6.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 0.dp
                ) {
                    tabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = Color.Transparent,
                                selectedIconColor = MaterialTheme.colorScheme.onSurface,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label, maxLines = 1) },
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = ROUTE_SCANNER,
                enterTransition = { fadeIn(tween(180)) },
                exitTransition = { fadeOut(tween(140)) },
                popEnterTransition = { fadeIn(tween(180)) },
                popExitTransition = { fadeOut(tween(140)) }
            ) {
                composable(ROUTE_SCANNER) {
                    val isScanningPaused = currentRoute != ROUTE_SCANNER ||
                        uiState.activeResult != null ||
                        uiState.showBatchSheet ||
                        uiState.showMyCardsSheet ||
                        uiState.showCropSheetForUri != null

                    ScannerScreen(
                        isScanningPaused = isScanningPaused,
                        isMultiScanMode = uiState.isMultiScanMode,
                        batchCount = uiState.batchItems.size,
                        isDecodingImage = uiState.isDecodingImage,
                        hasLastImportedImage = uiState.lastImageUri != null,
                        lastImageNoCodeMessage = uiState.lastImageNoCodeFound,
                        launchImagePickerSignal = uiState.launchImagePickerSignal,
                        onToggleMultiScan = {
                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.toggleMultiScanMode()
                        },
                        onOpenBatchSheet = { viewModel.openBatchSheet() },
                        onOpenMyCards = { viewModel.openMyCards() },
                        onOpenCropRescan = { viewModel.openCropForLastImage() },
                        onPickImageUri = { uri -> viewModel.scanSingleImageUri(uri) },
                        onBarcodesDetected = { results ->
                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.onLiveBarcodesDetected(results)
                        }
                    )
                }

                composable(ROUTE_GENERATOR) {
                    GeneratorScreen(
                        hapticsEnabled = hapticsEnabled,
                        onSaveToVault = { raw, format ->
                            viewModel.saveGeneratedCode(raw, format)
                        }
                    )
                }

                composable(ROUTE_VAULT) {
                    val isLocked = biometricLockEnabled && !uiState.isVaultUnlockedThisSession
                    HistoryScreen(
                        records = records,
                        isVaultLocked = isLocked,
                        hapticsEnabled = hapticsEnabled,
                        onUnlockVault = { viewModel.unlockVaultSession() },
                        onSelectRecord = { rec -> viewModel.openRecord(rec) },
                        onDeleteRecord = { id -> viewModel.deleteRecord(id) },
                        onOpenMyCards = { viewModel.openMyCards() }
                    )
                }

                composable(ROUTE_SETTINGS) {
                    SettingsScreen(
                        settings = settings,
                        onSetTheme = { viewModel.setThemeMode(it) },
                        onSetLanguage = { viewModel.setLanguage(it) },
                        onSetIgnoreDuplicates = { viewModel.setIgnoreDuplicates(it) },
                        onSetAutoCopy = { viewModel.setAutoCopyOnScan(it) },
                        onSetHaptics = { viewModel.setHapticFeedback(it) },
                        onSetBiometricLock = { viewModel.setBiometricLock(it) },
                        onExportJsonToUri = { uri -> viewModel.exportBackupToUri(uri) },
                        onImportJsonFromUri = { uri -> viewModel.importBackupFromUri(uri) },
                        onClearUnpinned = { viewModel.clearUnpinned() }
                    )
                }
            }
        }
    }

    // Active Scan Result Modal Sheet
    val activeRecord = uiState.activeResult
    if (activeRecord != null) {
        ScanResultSheet(
            record = activeRecord,
            canCropRescan = uiState.lastImageUri != null,
            hapticsEnabled = hapticsEnabled,
            onTogglePin = { id, pinned -> viewModel.togglePin(id, pinned) },
            onToggleMyCard = { id, isCard -> viewModel.toggleMyCard(id, isCard) },
            onSaveNote = { id, note -> viewModel.saveNote(id, note) },
            onCropRescan = { viewModel.openCropForLastImage() },
            onDismiss = { viewModel.dismissResult() }
        )
    }

    // Multi-QR Batch Modal Sheet
    if (uiState.showBatchSheet) {
        MultiScanSheet(
            items = uiState.batchItems,
            onSelectItem = { viewModel.selectBatchItem(it) },
            onSaveAll = { viewModel.saveAllBatchItems() },
            onClearAll = { viewModel.clearBatchItems() },
            onDismiss = { viewModel.dismissBatchSheet() }
        )
    }

    // My Quick QR Cards Modal Sheet (with max brightness)
    if (uiState.showMyCardsSheet) {
        MyCardsSheet(
            cards = myCards,
            onRemoveFromCards = { id -> viewModel.toggleMyCard(id, false) },
            onDismiss = { viewModel.dismissMyCards() }
        )
    }

    // Lightweight Crop & Re-scan Sheet for imported/shared images
    val cropUri = uiState.showCropSheetForUri
    if (cropUri != null) {
        ImageCropScanSheet(
            imageUri = cropUri,
            onCropAndScan = { rect -> viewModel.scanSingleImageUri(cropUri, rect) },
            onDismiss = { viewModel.dismissCropSheet() }
        )
    }
}

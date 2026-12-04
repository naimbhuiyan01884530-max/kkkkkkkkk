package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.RectF
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.i18n.AppLanguage
import com.example.data.local.AppDatabase
import com.example.data.local.ScanRecordEntity
import com.example.data.preferences.SettingsRepository
import com.example.data.preferences.UserSettings
import com.example.data.repository.VaultRepository
import com.example.service.DetectedBarcodeResult
import com.example.service.OfflineImageBarcodeScanner
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MainUiState(
    val activeResult: ScanRecordEntity? = null,
    val isMultiScanMode: Boolean = false,
    val batchItems: List<DetectedBarcodeResult> = emptyList(),
    val showBatchSheet: Boolean = false,
    val showMyCardsSheet: Boolean = false,
    val isDecodingImage: Boolean = false,
    val lastImageUri: Uri? = null,
    val lastImageNoCodeFound: Boolean = false,
    val showCropSheetForUri: Uri? = null,
    val isVaultUnlockedThisSession: Boolean = false,
    val launchImagePickerSignal: Int = 0
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    private val vaultRepo = VaultRepository(database.scanRecordDao())
    private val settingsRepo = SettingsRepository(application)

    val settings: StateFlow<UserSettings> = settingsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UserSettings()
    )

    val vaultRecords: StateFlow<List<ScanRecordEntity>> = vaultRepo.allRecords.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val myCards: StateFlow<List<ScanRecordEntity>> = vaultRepo.myCards.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var lastLiveScanRaw: String? = null
    private var lastLiveScanTimeMs: Long = 0L

    fun onLiveBarcodesDetected(results: List<DetectedBarcodeResult>) {
        if (results.isEmpty()) return
        val state = _uiState.value
        if (state.activeResult != null || state.showBatchSheet || state.showCropSheetForUri != null) {
            return
        }

        if (state.isMultiScanMode) {
            val existingSet = state.batchItems.map { it.rawValue }.toHashSet()
            val newItems = results.filter { it.rawValue !in existingSet }
            if (newItems.isNotEmpty()) {
                _uiState.update { it.copy(batchItems = (newItems + it.batchItems).distinctBy { b -> b.rawValue }) }
            }
            return
        }

        val first = results.first()
        val now = System.currentTimeMillis()
        if (first.rawValue == lastLiveScanRaw && (now - lastLiveScanTimeMs) < 1800L) {
            return
        }
        lastLiveScanRaw = first.rawValue
        lastLiveScanTimeMs = now

        viewModelScope.launch {
            val currentSettings = settings.value
            val saved = vaultRepo.saveScan(
                rawValue = first.rawValue,
                format = first.format,
                ignoreDuplicates = currentSettings.ignoreDuplicates,
                isGenerated = false
            )
            if (currentSettings.autoCopyOnScan) {
                copyToClipboard(saved.rawValue)
            }
            _uiState.update {
                it.copy(
                    activeResult = saved,
                    lastImageUri = null,
                    lastImageNoCodeFound = false
                )
            }
        }
    }

    fun scanSingleImageUri(uri: Uri, cropRect: RectF? = null) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDecodingImage = true,
                    activeResult = null,
                    showBatchSheet = false,
                    showMyCardsSheet = false,
                    lastImageUri = uri,
                    lastImageNoCodeFound = false,
                    showCropSheetForUri = null
                )
            }

            val detected = runCatching {
                OfflineImageBarcodeScanner.scanUri(getApplication(), uri, cropRect)
            }.getOrDefault(emptyList())

            if (detected.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isDecodingImage = false,
                        lastImageNoCodeFound = true
                    )
                }
                return@launch
            }

            if (detected.size == 1) {
                val item = detected.first()
                val currentSettings = settings.value
                val saved = vaultRepo.saveScan(
                    rawValue = item.rawValue,
                    format = item.format,
                    ignoreDuplicates = currentSettings.ignoreDuplicates
                )
                if (currentSettings.autoCopyOnScan) {
                    copyToClipboard(saved.rawValue)
                }
                _uiState.update {
                    it.copy(
                        isDecodingImage = false,
                        activeResult = saved,
                        lastImageNoCodeFound = false
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isDecodingImage = false,
                        batchItems = (detected + it.batchItems).distinctBy { b -> b.rawValue },
                        showBatchSheet = true,
                        lastImageNoCodeFound = false
                    )
                }
            }
        }
    }

    fun scanSharedImageUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (uris.size == 1) {
            scanSingleImageUri(uris.first())
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDecodingImage = true,
                    activeResult = null,
                    showBatchSheet = false,
                    showMyCardsSheet = false,
                    showCropSheetForUri = null,
                    lastImageUri = uris.first(),
                    lastImageNoCodeFound = false
                )
            }
            val collected = mutableListOf<DetectedBarcodeResult>()
            for (uri in uris) {
                val found = runCatching {
                    OfflineImageBarcodeScanner.scanUri(getApplication(), uri)
                }.getOrDefault(emptyList())
                collected.addAll(found)
            }
            val unique = collected.distinctBy { it.rawValue }
            when {
                unique.isEmpty() -> {
                    _uiState.update { it.copy(isDecodingImage = false, lastImageNoCodeFound = true) }
                }
                unique.size == 1 -> {
                    val item = unique.first()
                    val saved = vaultRepo.saveScan(
                        rawValue = item.rawValue,
                        format = item.format,
                        ignoreDuplicates = settings.value.ignoreDuplicates
                    )
                    _uiState.update {
                        it.copy(isDecodingImage = false, activeResult = saved)
                    }
                }
                else -> {
                    _uiState.update {
                        it.copy(
                            isDecodingImage = false,
                            batchItems = unique,
                            showBatchSheet = true
                        )
                    }
                }
            }
        }
    }

    fun openCropForLastImage() {
        val uri = _uiState.value.lastImageUri ?: return
        _uiState.update {
            it.copy(
                activeResult = null,
                lastImageNoCodeFound = false,
                showCropSheetForUri = uri
            )
        }
    }

    fun dismissCropSheet() {
        _uiState.update { it.copy(showCropSheetForUri = null) }
    }

    fun openRecord(record: ScanRecordEntity) {
        _uiState.update { it.copy(activeResult = record, lastImageUri = null) }
    }

    fun dismissResult() {
        _uiState.update { it.copy(activeResult = null) }
    }

    fun toggleMultiScanMode() {
        _uiState.update { it.copy(isMultiScanMode = !it.isMultiScanMode) }
    }

    fun openBatchSheet() {
        _uiState.update { it.copy(showBatchSheet = true) }
    }

    fun dismissBatchSheet() {
        _uiState.update { it.copy(showBatchSheet = false) }
    }

    fun selectBatchItem(item: DetectedBarcodeResult) {
        viewModelScope.launch {
            val saved = vaultRepo.saveScan(
                rawValue = item.rawValue,
                format = item.format,
                ignoreDuplicates = settings.value.ignoreDuplicates
            )
            _uiState.update { it.copy(showBatchSheet = false, activeResult = saved) }
        }
    }

    fun saveAllBatchItems() {
        val items = _uiState.value.batchItems
        if (items.isEmpty()) return
        viewModelScope.launch {
            val ignoreDup = settings.value.ignoreDuplicates
            for (item in items) {
                vaultRepo.saveScan(item.rawValue, item.format, ignoreDup)
            }
            _uiState.update { it.copy(batchItems = emptyList(), showBatchSheet = false) }
        }
    }

    fun clearBatchItems() {
        _uiState.update { it.copy(batchItems = emptyList(), showBatchSheet = false) }
    }

    fun openMyCards() {
        _uiState.update { it.copy(showMyCardsSheet = true) }
    }

    fun dismissMyCards() {
        _uiState.update { it.copy(showMyCardsSheet = false) }
    }

    fun triggerImagePicker() {
        _uiState.update { it.copy(launchImagePickerSignal = it.launchImagePickerSignal + 1) }
    }

    fun togglePin(id: Long, pinned: Boolean) {
        viewModelScope.launch {
            vaultRepo.setPinned(id, pinned)
            refreshActiveRecord(id)
        }
    }

    fun toggleMyCard(id: Long, isCard: Boolean) {
        viewModelScope.launch {
            vaultRepo.setMyCard(id, isCard)
            refreshActiveRecord(id)
        }
    }

    fun saveNote(id: Long, note: String) {
        viewModelScope.launch {
            vaultRepo.updateNote(id, note)
            refreshActiveRecord(id)
        }
    }

    fun saveGeneratedCode(rawValue: String, mlKitFormat: Int) {
        viewModelScope.launch {
            val saved = vaultRepo.saveScan(
                rawValue = rawValue,
                format = mlKitFormat,
                ignoreDuplicates = settings.value.ignoreDuplicates,
                isGenerated = true
            )
            _uiState.update { it.copy(activeResult = saved) }
        }
    }

    fun deleteRecord(id: Long) {
        viewModelScope.launch {
            vaultRepo.deleteById(id)
            if (_uiState.value.activeResult?.id == id) {
                _uiState.update { it.copy(activeResult = null) }
            }
        }
    }

    fun unlockVaultSession() {
        _uiState.update { it.copy(isVaultUnlockedThisSession = true) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsRepo.setLanguage(language) }
    }

    fun setIgnoreDuplicates(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setIgnoreDuplicates(enabled) }
    }

    fun setAutoCopyOnScan(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setAutoCopyOnScan(enabled) }
    }

    fun setHapticFeedback(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setHapticFeedback(enabled) }
    }

    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setBiometricLock(enabled)
            if (!enabled) {
                _uiState.update { it.copy(isVaultUnlockedThisSession = true) }
            }
        }
    }

    suspend fun exportBackupToUri(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val json = vaultRepo.exportBackupJson()
            getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            } ?: return@withContext false
            true
        }.getOrDefault(false)
    }

    suspend fun importBackupFromUri(uri: Uri): Int = withContext(Dispatchers.IO) {
        runCatching {
            val json = getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText()
            } ?: return@withContext 0
            vaultRepo.importBackupJson(json)
        }.getOrDefault(0)
    }

    suspend fun clearUnpinned() {
        vaultRepo.clearUnpinned()
    }

    private suspend fun refreshActiveRecord(id: Long) {
        val current = _uiState.value.activeResult
        if (current?.id == id) {
            val updated = vaultRepo.getById(id)
            _uiState.update { it.copy(activeResult = updated) }
        }
    }

    private fun copyToClipboard(text: String) {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Naim QR", text))
    }
}

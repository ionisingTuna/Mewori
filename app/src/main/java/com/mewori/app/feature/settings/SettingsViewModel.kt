package com.mewori.app.feature.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mewori.app.core.alarm.AlarmScheduler
import com.mewori.app.core.util.AppLocaleManager
import com.mewori.app.core.util.AutoBackupSyncManager
import com.mewori.app.core.util.BackupExportError
import com.mewori.app.core.util.BackupImportError
import com.mewori.app.core.util.BackupManager
import com.mewori.app.core.util.LocalPhotoStorage
import com.mewori.app.core.util.LocalStorageSummary
import com.mewori.app.core.util.ThemePrefsCache
import com.mewori.app.data.local.datastore.AppColorTheme
import com.mewori.app.data.local.datastore.AppLanguage
import com.mewori.app.data.local.datastore.CalendarSystem
import com.mewori.app.data.local.datastore.PageTurnStyle
import com.mewori.app.data.local.datastore.PaperToneMode
import com.mewori.app.data.local.datastore.ThemeMode
import com.mewori.app.data.local.datastore.UserPreferences
import com.mewori.app.data.local.datastore.UserPreferencesDataStore
import com.mewori.app.data.local.db.MeworiDatabase
import com.mewori.app.domain.model.PageTemplate
import com.mewori.app.domain.repository.CycleLogRepository
import com.mewori.app.feature.widget.MeworiWidgetProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

enum class BackupUiStatus {
    IDLE,
    BUSY,
    EXPORT_SUCCESS,
    IMPORT_SUCCESS,
    TOO_LARGE,
    STORAGE_FULL,
    PERMISSION_DENIED,
    IO_ERROR,
    EXPORT_PASSWORD_LOST,
    FAILED,
}

enum class CacheClearStatus {
    IDLE,
    CLEARED,
    ALREADY_EMPTY,
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val userPreferencesDataStore: UserPreferencesDataStore,
    private val database: MeworiDatabase,
    private val alarmScheduler: AlarmScheduler,
    private val cycleLogRepository: CycleLogRepository,
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = userPreferencesDataStore.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ThemePrefsCache.read(appContext).let { cached ->
                UserPreferences(
                    themeMode = cached.themeMode,
                    colorTheme = cached.colorTheme,
                    paperToneMode = cached.paperToneMode,
                    appLockEnabled = cached.appLockEnabled,
                    showCornerCat = cached.showCornerCat,
                    appIconShowCat = cached.appIconShowCat,
                    alarmSnoozeMinutes = ThemePrefsCache.readSnoozeMinutes(appContext),
                    calendarSystem = ThemePrefsCache.readCalendarSystem(appContext),
                    use24HourTime = ThemePrefsCache.readUse24HourTime(appContext),
                )
            },
        )

    private val _backupStatus = MutableStateFlow(BackupUiStatus.IDLE)
    val backupStatus: StateFlow<BackupUiStatus> = _backupStatus.asStateFlow()

    private val _storageSummary = MutableStateFlow(LocalStorageSummary())
    val storageSummary: StateFlow<LocalStorageSummary> = _storageSummary.asStateFlow()

    private val _cacheClearStatus = MutableStateFlow(CacheClearStatus.IDLE)
    val cacheClearStatus: StateFlow<CacheClearStatus> = _cacheClearStatus.asStateFlow()

    private val _pendingEncryptedImportUri = MutableStateFlow<Uri?>(null)
    val pendingEncryptedImportUri: StateFlow<Uri?> = _pendingEncryptedImportUri.asStateFlow()

    private val _importPasswordError = MutableStateFlow(false)
    val importPasswordError: StateFlow<Boolean> = _importPasswordError.asStateFlow()

    private var pendingExportPassword: String? = null
    private var pendingImportSyncSignature: String? = null
    private var pendingImportSyncExportedAtMillis: Long? = null

    init {
        refreshStorageSummary()
    }

    fun refreshStorageSummary() {
        viewModelScope.launch {
            _storageSummary.value = withContext(Dispatchers.IO) {
                LocalPhotoStorage.inspectStorageUsage(appContext)
            }
        }
    }

    fun onClearTemporaryCache() {
        if (_backupStatus.value == BackupUiStatus.BUSY || BackupManager.isOperationInFlight) {
            return
        }
        viewModelScope.launch {
            val (freedBytes, updatedSummary) = withContext(Dispatchers.IO) {
                val freed = LocalPhotoStorage.clearTemporaryCache(appContext)
                freed to LocalPhotoStorage.inspectStorageUsage(appContext)
            }
            _storageSummary.value = updatedSummary
            _cacheClearStatus.value = if (freedBytes > 0L) {
                CacheClearStatus.CLEARED
            } else {
                CacheClearStatus.ALREADY_EMPTY
            }
        }
    }

    fun onThemeModeChange(mode: ThemeMode) {
        viewModelScope.launch {
            userPreferencesDataStore.setThemeMode(mode)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onColorThemeChange(colorTheme: AppColorTheme) {
        viewModelScope.launch {
            userPreferencesDataStore.setColorTheme(colorTheme)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onAppIconShowCatChange(showCat: Boolean) {
        viewModelScope.launch {
            userPreferencesDataStore.setAppIconShowCat(showCat)
        }
    }

    fun onPaperToneModeChange(paperToneMode: PaperToneMode) {
        viewModelScope.launch {
            userPreferencesDataStore.setPaperToneMode(paperToneMode)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onDynamicColorChange(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesDataStore.setDynamicColorEnabled(enabled)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onAppLanguageChange(language: AppLanguage) {
        viewModelScope.launch {
            userPreferencesDataStore.setAppLanguage(language)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onSyncSystemLanguage(language: AppLanguage) {
        viewModelScope.launch {
            val current = userPreferencesDataStore.preferencesFlow.first().appLanguage
            if (current != language) {
                userPreferencesDataStore.setAppLanguage(language)
                AppLocaleManager.saveLanguageTag(appContext, language.tag)
                MeworiWidgetProvider.requestUpdate(appContext)
            }
        }
    }

    fun onDefaultFontChange(fontAssetName: String?) {
        viewModelScope.launch {
            userPreferencesDataStore.setDefaultFontAssetName(fontAssetName)
        }
    }

    fun onDefaultTemplateChange(template: PageTemplate) {
        viewModelScope.launch {
            userPreferencesDataStore.setDefaultTemplateId(template.id)
        }
    }

    fun onShowCornerCatChange(show: Boolean) {
        viewModelScope.launch {
            userPreferencesDataStore.setShowCornerCat(show)
        }
    }

    fun onCornerCatStickerChange(stickerId: String) {
        viewModelScope.launch {
            userPreferencesDataStore.setCornerCatStickerId(stickerId)
        }
    }

    fun onDefaultAlarmSoundSelected(soundUri: String?, soundTitle: String?) {
        viewModelScope.launch {
            val previousUri = userPreferencesDataStore.preferencesFlow.first().defaultAlarmSoundUri
            userPreferencesDataStore.setDefaultAlarmSound(soundUri, soundTitle)
            if (previousUri != null &&
                previousUri != soundUri &&
                LocalPhotoStorage.isOwnedAlarmSoundPath(appContext, previousUri)
            ) {
                if (database.taskDao().countTasksUsingSound(previousUri, excludeTaskId = -1L) == 0) {
                    LocalPhotoStorage.deleteLocalFiles(appContext, previousUri)
                }
            }
        }
    }

    fun onLinkPreviewsChange(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesDataStore.setLinkPreviewsEnabled(enabled)
        }
    }

    fun onAppLockChange(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesDataStore.setAppLockEnabled(enabled)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onCycleTrackingChange(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesDataStore.setCycleTrackingEnabled(enabled)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onLastPeriodStartChange(epochDay: Long) {
        viewModelScope.launch {
            cycleLogRepository.setLatestPeriodStart(
                startEpochDay = epochDay,
                durationDays = preferences.value.periodDurationDays,
            )
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onCycleLengthChange(days: Int) {
        viewModelScope.launch {
            userPreferencesDataStore.setCycleLengthDays(days)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onCycleColorChange(colorArgb: Long) {
        viewModelScope.launch {
            userPreferencesDataStore.setCycleColorArgb(colorArgb)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onFertileColorChange(colorArgb: Long) {
        viewModelScope.launch {
            userPreferencesDataStore.setFertileColorArgb(colorArgb)
        }
    }

    fun onPeriodDurationChange(days: Int) {
        viewModelScope.launch {
            cycleLogRepository.updateLatestOrDefaultDuration(days)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onWeekStartsOnMondayChange(startsOnMonday: Boolean) {
        viewModelScope.launch {
            userPreferencesDataStore.setWeekStartsOnMonday(startsOnMonday)
        }
    }

    fun onCalendarSystemChange(calendarSystem: CalendarSystem) {
        viewModelScope.launch {
            userPreferencesDataStore.setCalendarSystem(calendarSystem)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onUse24HourTimeChange(use24Hour: Boolean) {
        viewModelScope.launch {
            userPreferencesDataStore.setUse24HourTime(use24Hour)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onPageTurnStyleChange(style: PageTurnStyle) {
        viewModelScope.launch {
            userPreferencesDataStore.setPageTurnStyle(style)
        }
    }

    fun onPageTurnSoundChange(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesDataStore.setPageTurnSoundEnabled(enabled)
        }
    }

    fun onAlarmSnoozeMinutesChange(minutes: Int) {
        viewModelScope.launch {
            userPreferencesDataStore.setAlarmSnoozeMinutes(minutes)
        }
    }

    fun prepareBackupExport(password: String?) {
        pendingExportPassword = password?.takeIf { BackupManager.isValidBackupPassword(it) }
    }

    fun clearPendingExportPassword() {
        pendingExportPassword = null
    }

    fun onExportBackupToUri(destinationUri: Uri, requiresEncryption: Boolean): Boolean {
        val password = pendingExportPassword
        pendingExportPassword = null
        if (requiresEncryption && password.isNullOrEmpty()) {
            _backupStatus.value = BackupUiStatus.EXPORT_PASSWORD_LOST
            return false
        }
        onExportBackup(appContext, destinationUri, password)
        return true
    }

    fun onExportBackup(
        @Suppress("UNUSED_PARAMETER") context: Context,
        destinationUri: Uri,
        password: String? = null,
    ) {
        if (_backupStatus.value == BackupUiStatus.BUSY || BackupManager.isOperationInFlight) return
        _backupStatus.value = BackupUiStatus.BUSY
        viewModelScope.launch {
            val previousLastBackup = userPreferencesDataStore.preferencesFlow.first().lastBackupAtMillis
            userPreferencesDataStore.setLastBackupAtMillis(System.currentTimeMillis())
            val result = BackupManager.exportBackupWithResult(appContext, database, destinationUri, password)
            if (!result.success) {
                userPreferencesDataStore.setLastBackupAtMillis(previousLastBackup)
            }
            _backupStatus.value = if (result.success) {
                BackupUiStatus.EXPORT_SUCCESS
            } else {
                mapExportErrorToUiStatus(result.error)
            }
            refreshStorageSummary()
        }
    }

    fun onSelectBackupForImport(
        sourceUri: Uri,
        syncSignature: String? = null,
        syncExportedAtMillis: Long? = null,
    ) {
        if (_backupStatus.value == BackupUiStatus.BUSY || BackupManager.isOperationInFlight) return
        _backupStatus.value = BackupUiStatus.BUSY
        pendingImportSyncSignature = syncSignature
        pendingImportSyncExportedAtMillis = syncExportedAtMillis
        viewModelScope.launch {
            _importPasswordError.value = false
            val encrypted = BackupManager.isBackupEncrypted(appContext, sourceUri)
            if (encrypted) {
                _pendingEncryptedImportUri.value = sourceUri
                _backupStatus.value = BackupUiStatus.IDLE
            } else {
                importBackupInternal(
                    sourceUri = sourceUri,
                    password = null,
                    syncSignature = syncSignature,
                    syncExportedAtMillis = syncExportedAtMillis,
                )
            }
        }
    }

    fun onClearImportPasswordError() {
        _importPasswordError.value = false
    }

    fun onConfirmEncryptedImport(password: String) {
        if (_backupStatus.value == BackupUiStatus.BUSY || BackupManager.isOperationInFlight) return
        val sourceUri = _pendingEncryptedImportUri.value ?: return
        _backupStatus.value = BackupUiStatus.BUSY
        _importPasswordError.value = false
        viewModelScope.launch {
            importBackupInternal(
                sourceUri = sourceUri,
                password = password,
                syncSignature = pendingImportSyncSignature,
                syncExportedAtMillis = pendingImportSyncExportedAtMillis,
            )
        }
    }

    fun onDismissEncryptedImport() {
        if (_backupStatus.value == BackupUiStatus.BUSY) return
        _pendingEncryptedImportUri.value = null
        _importPasswordError.value = false
        pendingImportSyncSignature = null
        pendingImportSyncExportedAtMillis = null
    }

    fun onImportBackup(@Suppress("UNUSED_PARAMETER") context: Context, sourceUri: Uri) {
        onSelectBackupForImport(sourceUri)
    }

    private suspend fun importBackupInternal(
        sourceUri: Uri,
        password: String?,
        syncSignature: String? = null,
        syncExportedAtMillis: Long? = null,
    ) {
        _backupStatus.value = BackupUiStatus.BUSY
        val result = withContext(NonCancellable) {
            val importResult = BackupManager.importBackupWithResult(
                context = appContext,
                database = database,
                sourceUri = sourceUri,
                alarmScheduler = alarmScheduler,
                password = password,
                acknowledgedSyncSignature = syncSignature,
                acknowledgedExportedAtMillis = syncExportedAtMillis,
            )
            if (importResult.requiresRestart) {
                if (importResult.success) {
                    _pendingEncryptedImportUri.value = null
                    _importPasswordError.value = false
                    pendingImportSyncSignature = null
                    pendingImportSyncExportedAtMillis = null
                    _backupStatus.value = BackupUiStatus.IMPORT_SUCCESS
                } else {
                    _backupStatus.value = BackupUiStatus.FAILED
                }
                delay(RESTORE_RESTART_DELAY_MS)
                BackupManager.restartApp(appContext)
            }
            importResult
        }
        if (result.requiresRestart) return
        if (result.success) {
            _pendingEncryptedImportUri.value = null
            _importPasswordError.value = false
            pendingImportSyncSignature = null
            pendingImportSyncExportedAtMillis = null
            _backupStatus.value = BackupUiStatus.IMPORT_SUCCESS
        } else if (result.error == BackupImportError.WRONG_PASSWORD ||
            result.error == BackupImportError.PASSWORD_REQUIRED
        ) {
            _pendingEncryptedImportUri.value = sourceUri
            _importPasswordError.value = true
            _backupStatus.value = BackupUiStatus.IDLE
        } else if (result.error == BackupImportError.TOO_LARGE) {
            _pendingEncryptedImportUri.value = null
            _importPasswordError.value = false
            pendingImportSyncSignature = null
            pendingImportSyncExportedAtMillis = null
            _backupStatus.value = BackupUiStatus.TOO_LARGE
        } else {
            _pendingEncryptedImportUri.value = null
            _importPasswordError.value = false
            pendingImportSyncSignature = null
            pendingImportSyncExportedAtMillis = null
            _backupStatus.value = BackupUiStatus.FAILED
        }
        refreshStorageSummary()
        if (result.success) {
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onAutoBackupFolderSelected(treeUri: Uri) {
        val granted = AutoBackupSyncManager.takePersistableFolderPermission(appContext, treeUri)
        if (!granted) {
            _backupStatus.value = BackupUiStatus.PERMISSION_DENIED
            return
        }
        val previousUri = preferences.value.autoBackupFolderUri
        val newUriString = treeUri.toString()
        if (!previousUri.isNullOrBlank() && previousUri != newUriString) {
            AutoBackupSyncManager.releasePersistableFolderPermission(appContext, previousUri)
        }
        viewModelScope.launch {
            userPreferencesDataStore.setAutoBackupFolderUri(newUriString)
            userPreferencesDataStore.setAutoBackupEnabled(true)
        }
    }

    fun onAutoBackupEnabledChange(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesDataStore.setAutoBackupEnabled(enabled)
        }
    }

    fun onClearAutoBackupFolder() {
        val previousUri = preferences.value.autoBackupFolderUri
        if (!previousUri.isNullOrBlank()) {
            AutoBackupSyncManager.releasePersistableFolderPermission(appContext, previousUri)
        }
        viewModelScope.launch {
            userPreferencesDataStore.setAutoBackupFolderUri(null)
        }
    }

    fun onAutoBackupExportNow() {
        if (_backupStatus.value == BackupUiStatus.BUSY || BackupManager.isOperationInFlight) return
        val folderUri = preferences.value.autoBackupFolderUri ?: return
        _backupStatus.value = BackupUiStatus.BUSY
        viewModelScope.launch {
            val result = AutoBackupSyncManager.exportToSyncFolder(appContext, database, folderUri)
            if (result.success) {
                userPreferencesDataStore.recordAutoBackupSync(result.exportedAtMillis, result.signature)
            }
            _backupStatus.value = if (result.success) {
                BackupUiStatus.EXPORT_SUCCESS
            } else {
                mapExportErrorToUiStatus(result.error)
            }
            refreshStorageSummary()
        }
    }

    private fun mapExportErrorToUiStatus(error: BackupExportError): BackupUiStatus = when (error) {
        BackupExportError.NONE -> BackupUiStatus.EXPORT_SUCCESS
        BackupExportError.TOO_LARGE -> BackupUiStatus.TOO_LARGE
        BackupExportError.INSUFFICIENT_STORAGE -> BackupUiStatus.STORAGE_FULL
        BackupExportError.PERMISSION_DENIED -> BackupUiStatus.PERMISSION_DENIED
        BackupExportError.IO_ERROR -> BackupUiStatus.IO_ERROR
        BackupExportError.FAILED -> BackupUiStatus.FAILED
    }

    fun onAutoBackupImportFromFolder() {
        if (_backupStatus.value == BackupUiStatus.BUSY || BackupManager.isOperationInFlight) return
        val folderUri = preferences.value.autoBackupFolderUri ?: return
        _backupStatus.value = BackupUiStatus.BUSY
        viewModelScope.launch {
            val remote = AutoBackupSyncManager.findSyncBackupInFolder(appContext, folderUri)
            if (remote == null) {
                _backupStatus.value = BackupUiStatus.FAILED
                return@launch
            }
            _backupStatus.value = BackupUiStatus.IDLE
            onSelectBackupForImport(
                sourceUri = remote.documentUri,
                syncSignature = remote.signature,
                syncExportedAtMillis = remote.lastModifiedMillis,
            )
        }
    }

    companion object {
        internal const val RESTORE_RESTART_DELAY_MS = 1_200L
    }
}

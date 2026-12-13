package com.mewori.app.feature.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mewori.app.core.alarm.AlarmScheduler
import com.mewori.app.core.util.AppLocaleManager
import com.mewori.app.core.util.BackupManager
import com.mewori.app.core.util.LocalPhotoStorage
import com.mewori.app.core.util.LocalStorageSummary
import com.mewori.app.data.local.datastore.AppColorTheme
import com.mewori.app.data.local.datastore.AppLanguage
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
            initialValue = UserPreferences(),
        )

    private val _backupStatus = MutableStateFlow(BackupUiStatus.IDLE)
    val backupStatus: StateFlow<BackupUiStatus> = _backupStatus.asStateFlow()

    private val _storageSummary = MutableStateFlow(LocalStorageSummary())
    val storageSummary: StateFlow<LocalStorageSummary> = _storageSummary.asStateFlow()

    private val _cacheClearStatus = MutableStateFlow(CacheClearStatus.IDLE)
    val cacheClearStatus: StateFlow<CacheClearStatus> = _cacheClearStatus.asStateFlow()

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

    fun onLinkPreviewsChange(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesDataStore.setLinkPreviewsEnabled(enabled)
        }
    }

    fun onAppLockChange(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesDataStore.setAppLockEnabled(enabled)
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
            cycleLogRepository.logPeriodStart(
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
            userPreferencesDataStore.setPeriodDurationDays(days)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onWeekStartsOnMondayChange(startsOnMonday: Boolean) {
        viewModelScope.launch {
            userPreferencesDataStore.setWeekStartsOnMonday(startsOnMonday)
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

    fun onExportBackup(@Suppress("UNUSED_PARAMETER") context: Context, destinationUri: Uri) {
        viewModelScope.launch {
            _backupStatus.value = BackupUiStatus.BUSY
            val ok = BackupManager.exportBackup(appContext, database, destinationUri)
            _backupStatus.value = if (ok) BackupUiStatus.EXPORT_SUCCESS else BackupUiStatus.FAILED
            refreshStorageSummary()
        }
    }

    fun onImportBackup(@Suppress("UNUSED_PARAMETER") context: Context, sourceUri: Uri) {
        viewModelScope.launch {
            _backupStatus.value = BackupUiStatus.BUSY
            val result = BackupManager.importBackupWithResult(appContext, database, sourceUri, alarmScheduler)
            _backupStatus.value = if (result.success) BackupUiStatus.IMPORT_SUCCESS else BackupUiStatus.FAILED
            refreshStorageSummary()
            if (result.requiresRestart) {
                BackupManager.restartApp(appContext)
            } else if (result.success) {
                MeworiWidgetProvider.requestUpdate(appContext)
            }
        }
    }
}

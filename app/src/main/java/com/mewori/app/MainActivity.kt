package com.mewori.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.mewori.app.core.alarm.AlarmScheduler
import com.mewori.app.core.util.AutoBackupSyncManager
import com.mewori.app.core.util.BackupManager
import com.mewori.app.core.util.LocalCalendarSystem
import com.mewori.app.core.util.LocalIsAppLocked
import com.mewori.app.core.util.LocalUse24HourTime
import com.mewori.app.core.util.MeworiDateFormatter
import com.mewori.app.core.util.RemoteSyncBackupInfo
import com.mewori.app.data.local.db.MeworiDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mewori.app.core.navigation.MeworiNavHost
import com.mewori.app.core.util.AppIconManager
import com.mewori.app.core.util.AppLocaleManager
import com.mewori.app.core.util.AppLockHelper
import com.mewori.app.core.util.ThemePrefsCache
import com.mewori.app.data.local.datastore.AppIconVariant
import com.mewori.app.data.local.datastore.ThemeMode
import com.mewori.app.data.local.datastore.UserPreferences
import com.mewori.app.data.local.datastore.UserPreferencesDataStore
import com.mewori.app.feature.dailypage.components.BlackCatCornerSticker
import com.mewori.app.feature.widget.MeworiWidgetRouter
import com.mewori.app.ui.components.AppIconPreview
import com.mewori.app.ui.theme.MeworiTheme
import com.mewori.app.ui.theme.MeworiThemeTokens
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var userPreferencesDataStore: UserPreferencesDataStore

    @Inject
    lateinit var database: MeworiDatabase

    @Inject
    lateinit var alarmScheduler: AlarmScheduler

    private var isUnlocked by mutableStateOf(false)
    private var isDeviceSecure by mutableStateOf(false)
    private var pendingWidgetRequest by mutableStateOf<WidgetNavRequest?>(null)
    private var authCancellationSignal: CancellationSignal? = null
    private var pendingAutoImportBackup by mutableStateOf<RemoteSyncBackupInfo?>(null)
    private var detectedDowngradeSchemaVersion by mutableStateOf<Int?>(null)
    private var emergencyBackupStatusRes by mutableStateOf<Int?>(null)
    private var emergencyBackupBusy by mutableStateOf(false)

    private val emergencyExportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument(BackupManager.BACKUP_MIME_TYPE),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        emergencyBackupBusy = true
        emergencyBackupStatusRes = R.string.settings_backup_busy
        lifecycleScope.launch {
            val result = BackupManager.exportEmergencyRawBackup(applicationContext, uri)
            emergencyBackupBusy = false
            emergencyBackupStatusRes = if (result.success) {
                R.string.settings_backup_export_ok
            } else {
                R.string.settings_backup_failed
            }
        }
    }

    private val legacyCredentialLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            isUnlocked = true
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrapContext(newBase))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // Persist unlock state only across configuration changes so API 26-27 backgrounding
        // (where onSaveInstanceState runs before onStop) can never bypass AppLock on recreation.
        outState.putBoolean(STATE_IS_UNLOCKED, isUnlocked && isChangingConfigurations)
        pendingWidgetRequest?.let { req ->
            outState.putString(STATE_WIDGET_DESTINATION, req.destination)
            outState.putLong(STATE_WIDGET_NONCE, req.nonce)
        }
    }

    override fun onResume() {
        super.onResume()
        isDeviceSecure = AppLockHelper.isDeviceSecure(this)
        if (detectedDowngradeSchemaVersion != null) return
        MeworiWidgetRouter.requestUpdateAll(this)
        MeworiWidgetRouter.scheduleMidnightRefresh(this)
    }

    override fun onStop() {
        super.onStop()
        authCancellationSignal?.cancel()
        authCancellationSignal = null
        if (!isChangingConfigurations) {
            isUnlocked = false
            AppIconManager.applyIcon(this, ThemePrefsCache.read(this).resolvedAppIconVariant)
            if (detectedDowngradeSchemaVersion == null) {
                MeworiWidgetRouter.requestUpdateAll(this)
                triggerAutoBackupExportIfNeeded()
            }
        }
    }

    private fun triggerAutoBackupExportIfNeeded() {
        AutoBackupSyncManager.triggerAutoBackupIfNeeded(
            context = applicationContext,
            database = database,
            userPreferencesDataStore = userPreferencesDataStore,
        )
    }

    private fun triggerAppLockAuth() {
        authCancellationSignal?.cancel()
        authCancellationSignal = AppLockHelper.authenticate(
            context = this@MainActivity,
            onSuccess = {
                authCancellationSignal = null
                isUnlocked = true
            },
            onFailure = {
                authCancellationSignal = null
            },
            onLegacyCredentialRequired = { intent ->
                runCatching { legacyCredentialLauncher.launch(intent) }
            },
        )
    }

    private fun updateWindowPrivacyFlag(lockedFeatureEnabled: Boolean) {
        if (lockedFeatureEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(!lockedFeatureEnabled)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(MeworiWidgetRouter.EXTRA_WIDGET_DESTINATION)?.let { dest ->
            pendingWidgetRequest = WidgetNavRequest(dest, System.nanoTime())
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        detectedDowngradeSchemaVersion = BackupManager.detectInstalledDatabaseDowngradeVersion(this)
        isUnlocked = savedInstanceState?.getBoolean(STATE_IS_UNLOCKED, false) ?: false
        isDeviceSecure = AppLockHelper.isDeviceSecure(this)
        volumeControlStream = AudioManager.STREAM_MUSIC
        val restoredWidgetDest = savedInstanceState?.getString(STATE_WIDGET_DESTINATION)
        if (!restoredWidgetDest.isNullOrBlank()) {
            pendingWidgetRequest = WidgetNavRequest(
                destination = restoredWidgetDest,
                nonce = savedInstanceState.getLong(STATE_WIDGET_NONCE, System.nanoTime()),
            )
        } else if (savedInstanceState == null) {
            intent?.getStringExtra(MeworiWidgetRouter.EXTRA_WIDGET_DESTINATION)?.let { dest ->
                pendingWidgetRequest = WidgetNavRequest(dest, System.nanoTime())
            }
        }
        val cachedTheme = ThemePrefsCache.read(this)
        updateWindowPrivacyFlag(cachedTheme.appLockEnabled)
        AppIconManager.applyTaskDescription(this, cachedTheme.resolvedAppIconVariant)
        val initialPrefs = UserPreferences(
            themeMode = cachedTheme.themeMode,
            colorTheme = cachedTheme.colorTheme,
            paperToneMode = cachedTheme.paperToneMode,
            appLockEnabled = cachedTheme.appLockEnabled,
            showCornerCat = cachedTheme.showCornerCat,
            cornerCatStickerId = cachedTheme.cornerCatStickerId,
            appIconShowCat = cachedTheme.appIconShowCat,
            calendarSystem = ThemePrefsCache.readCalendarSystem(this),
            use24HourTime = ThemePrefsCache.readUse24HourTime(this),
        )
        val systemDarkNow = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val initialDark = when (cachedTheme.themeMode) {
            ThemeMode.SYSTEM -> systemDarkNow
            ThemeMode.LIGHT -> false
            ThemeMode.DARK,
            ThemeMode.AMOLED,
            -> true
        }
        val initialBarStyle = if (initialDark) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = initialBarStyle,
            navigationBarStyle = initialBarStyle,
        )
        setContent {
            val prefs by userPreferencesDataStore.preferencesFlow
                .collectAsStateWithLifecycle(initialValue = initialPrefs)
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (prefs.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK,
                ThemeMode.AMOLED,
                -> true
            }
            val amoledBlack = prefs.themeMode == ThemeMode.AMOLED

            LaunchedEffect(darkTheme) {
                val barStyle = if (darkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle,
                )
            }

            LaunchedEffect(prefs.appLockEnabled) {
                updateWindowPrivacyFlag(prefs.appLockEnabled)
            }

            val resolvedIconVariant = prefs.resolvedAppIconVariant
            LaunchedEffect(resolvedIconVariant) {
                AppIconManager.applyTaskDescription(this@MainActivity, resolvedIconVariant)
            }

            val needsLock = prefs.appLockEnabled && !isUnlocked && isDeviceSecure

            LaunchedEffect(needsLock) {
                if (needsLock) {
                    triggerAppLockAuth()
                }
            }

            val autoImportBusy by autoImportBusyFlow.collectAsStateWithLifecycle()
            val autoImportErrorRes by autoImportErrorResFlow.collectAsStateWithLifecycle()

            LaunchedEffect(
                needsLock,
                detectedDowngradeSchemaVersion,
                autoImportBusy,
                prefs.autoBackupEnabled,
                prefs.autoBackupFolderUri,
            ) {
                if (!needsLock &&
                    detectedDowngradeSchemaVersion == null &&
                    !autoImportBusy &&
                    !BackupManager.isOperationInFlight &&
                    prefs.autoBackupEnabled &&
                    !prefs.autoBackupFolderUri.isNullOrBlank() &&
                    autoImportCheckedSession.compareAndSet(false, true)
                ) {
                    val newer = AutoBackupSyncManager.findNewerRemoteBackup(
                        context = applicationContext,
                        treeUriString = prefs.autoBackupFolderUri,
                        lastExportedAtMillis = prefs.autoBackupLastExportedAtMillis,
                        lastSyncSignature = prefs.autoBackupLastSyncSignature,
                    )
                    if (newer != null) {
                        pendingAutoImportBackup = newer
                    }
                }
            }

            CompositionLocalProvider(
                LocalCalendarSystem provides prefs.calendarSystem,
                LocalUse24HourTime provides prefs.use24HourTime,
                LocalIsAppLocked provides needsLock,
            ) {
            MeworiTheme(
                darkTheme = darkTheme,
                amoledBlack = amoledBlack,
                colorTheme = prefs.colorTheme,
                paperToneMode = prefs.paperToneMode,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val downgradeVer = detectedDowngradeSchemaVersion
                    if (downgradeVer != null) {
                        DatabaseDowngradeRecoveryScreen(
                            foundVersion = downgradeVer,
                            supportedVersion = MeworiDatabase.SCHEMA_VERSION,
                            isExportBusy = emergencyBackupBusy,
                            statusResId = emergencyBackupStatusRes,
                            onExportBackup = {
                                val fileName = "mewori_emergency_backup_${java.time.LocalDate.now()}.${BackupManager.BACKUP_EXTENSION}"
                                runCatching { emergencyExportLauncher.launch(fileName) }.onFailure {
                                    emergencyBackupStatusRes = R.string.settings_backup_failed
                                }
                            },
                        )
                    } else {
                        MeworiNavHost(
                            pendingWidgetDestination = if (needsLock) null else pendingWidgetRequest?.destination,
                            pendingWidgetNonce = if (needsLock) 0L else (pendingWidgetRequest?.nonce ?: 0L),
                            onConsumeWidgetDestination = {
                                pendingWidgetRequest = null
                                intent?.removeExtra(MeworiWidgetRouter.EXTRA_WIDGET_DESTINATION)
                            },
                            onAppLockSessionUnlocked = { isUnlocked = true },
                            isAppLocked = needsLock,
                        )
                    }
                    if (needsLock) {
                        AppLockOverlay(
                            showCornerCat = prefs.showCornerCat,
                            cornerCatStickerId = prefs.cornerCatStickerId,
                            appIconVariant = resolvedIconVariant,
                            onUnlockClick = { triggerAppLockAuth() },
                            onBackPressed = { moveTaskToBack(true) },
                        )
                    }
                }

                if (!needsLock) {
                    pendingAutoImportBackup?.let { remoteBackup ->
                        val dialogColors = MeworiThemeTokens.colors
                        val currentLocale = androidx.compose.ui.text.intl.Locale.current.platformLocale
                        val formattedTime = remember(
                            remoteBackup.lastModifiedMillis,
                            currentLocale,
                            prefs.calendarSystem,
                            prefs.use24HourTime,
                        ) {
                            MeworiDateFormatter.formatDateTime(
                                instant = Instant.ofEpochMilli(remoteBackup.lastModifiedMillis),
                                zoneId = ZoneId.systemDefault(),
                                calendarSystem = prefs.calendarSystem,
                                locale = currentLocale,
                                use24Hour = prefs.use24HourTime,
                            )
                        }
                        AlertDialog(
                            onDismissRequest = { pendingAutoImportBackup = null },
                            containerColor = dialogColors.paperSurface,
                            title = {
                                Text(
                                    text = stringResource(id = R.string.auto_import_prompt_title),
                                    color = dialogColors.inkPrimary,
                                )
                            },
                            text = {
                                Text(
                                    text = stringResource(id = R.string.auto_import_prompt_message, formattedTime),
                                    color = dialogColors.inkSecondary,
                                )
                            },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        if (autoImportBusyFlow.value || BackupManager.isOperationInFlight) return@TextButton
                                        pendingAutoImportBackup = null
                                        autoImportBusyFlow.value = true
                                        autoImportErrorResFlow.value = null
                                        val appContext = applicationContext
                                        val db = database
                                        val scheduler = alarmScheduler
                                        autoImportScope.launch {
                                            val result = withContext(NonCancellable) {
                                                BackupManager.importBackupWithResult(
                                                    context = appContext,
                                                    database = db,
                                                    sourceUri = remoteBackup.documentUri,
                                                    alarmScheduler = scheduler,
                                                    password = null,
                                                    acknowledgedSyncSignature = remoteBackup.signature,
                                                    acknowledgedExportedAtMillis = remoteBackup.lastModifiedMillis,
                                                )
                                            }
                                            if (result.requiresRestart) {
                                                withContext(NonCancellable) {
                                                    BackupManager.restartApp(appContext)
                                                }
                                            } else {
                                                autoImportBusyFlow.value = false
                                                if (!result.success) {
                                                    autoImportErrorResFlow.value = when (result.error) {
                                                        com.mewori.app.core.util.BackupImportError.TOO_LARGE ->
                                                            R.string.settings_backup_too_large
                                                        else -> R.string.settings_backup_failed
                                                    }
                                                }
                                            }
                                        }
                                    },
                                ) {
                                    Text(
                                        text = stringResource(id = R.string.auto_import_action_restore),
                                        color = dialogColors.sakuraDeep,
                                    )
                                }
                            },
                            dismissButton = {
                                TextButton(
                                    onClick = {
                                        pendingAutoImportBackup = null
                                        lifecycleScope.launch {
                                            userPreferencesDataStore.acknowledgeAutoImportSignature(remoteBackup.signature)
                                        }
                                    },
                                ) {
                                    Text(
                                        text = stringResource(id = R.string.auto_import_action_ignore),
                                        color = dialogColors.inkSecondary,
                                    )
                                }
                            },
                        )
                    }
                    if (autoImportBusy) {
                        val busyColors = MeworiThemeTokens.colors
                        Dialog(
                            onDismissRequest = {},
                            properties = DialogProperties(
                                dismissOnBackPress = false,
                                dismissOnClickOutside = false,
                            ),
                        ) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = busyColors.paperSurface,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.5.dp,
                                        color = busyColors.sakuraDeep,
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Text(
                                        text = stringResource(id = R.string.settings_backup_busy),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = busyColors.inkPrimary,
                                    )
                                }
                            }
                        }
                    }
                    autoImportErrorRes?.let { errorRes ->
                        val errColors = MeworiThemeTokens.colors
                        AlertDialog(
                            onDismissRequest = { autoImportErrorResFlow.value = null },
                            containerColor = errColors.paperSurface,
                            title = {
                                Text(
                                    text = stringResource(id = R.string.auto_import_prompt_title),
                                    color = errColors.inkPrimary,
                                )
                            },
                            text = {
                                Text(
                                    text = stringResource(id = errorRes),
                                    color = errColors.inkSecondary,
                                )
                            },
                            confirmButton = {
                                TextButton(onClick = { autoImportErrorResFlow.value = null }) {
                                    Text(
                                        text = stringResource(id = R.string.action_ok),
                                        color = errColors.sakuraDeep,
                                    )
                                }
                            },
                        )
                    }
                }
            }
            }
        }
    }

    private data class WidgetNavRequest(
        val destination: String,
        val nonce: Long,
    )

    companion object {
        private val autoImportScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val autoImportBusyFlow = MutableStateFlow(false)
        private val autoImportErrorResFlow = MutableStateFlow<Int?>(null)
        private val autoImportCheckedSession = AtomicBoolean(false)
        private const val STATE_IS_UNLOCKED = "mewori_is_unlocked"
        private const val STATE_WIDGET_DESTINATION = "mewori_widget_dest"
        private const val STATE_WIDGET_NONCE = "mewori_widget_nonce"
    }
}

@Composable
private fun DatabaseDowngradeRecoveryScreen(
    foundVersion: Int,
    supportedVersion: Int,
    isExportBusy: Boolean,
    statusResId: Int?,
    onExportBackup: () -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.paperSurface)
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(id = R.string.db_downgrade_title),
                style = MaterialTheme.typography.headlineSmall,
                color = colors.inkPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(id = R.string.db_downgrade_desc, foundVersion, supportedVersion),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSecondary,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onExportBackup,
                enabled = !isExportBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.sakuraDeep,
                    contentColor = colors.paperElevated,
                ),
            ) {
                Text(text = stringResource(id = R.string.db_downgrade_export_action))
            }
            if (statusResId != null) {
                Text(
                    text = stringResource(id = statusResId),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.sakuraDeep,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun AppLockOverlay(
    showCornerCat: Boolean,
    cornerCatStickerId: String,
    appIconVariant: AppIconVariant,
    onUnlockClick: () -> Unit,
    onBackPressed: () -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    Dialog(
        onDismissRequest = onBackPressed,
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            securePolicy = SecureFlagPolicy.SecureOn,
        ),
    ) {
        BackHandler(enabled = true) {
            onBackPressed()
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.paperCream)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (showCornerCat) {
                    BlackCatCornerSticker(stickerId = cornerCatStickerId)
                } else {
                    AppIconPreview(
                        variant = appIconVariant,
                        size = 88.dp,
                        cornerRadius = 22.dp,
                    )
                }
                Text(
                    text = stringResource(id = R.string.app_lock_screen_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.inkPrimary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(id = R.string.app_lock_screen_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSecondary,
                    textAlign = TextAlign.Center,
                )
                Button(
                    onClick = onUnlockClick,
                    shape = MaterialTheme.shapes.large,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.sakuraDeep,
                        contentColor = colors.paperElevated,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                    Text(text = stringResource(id = R.string.app_lock_unlock_button))
                }
            }
        }
    }
}

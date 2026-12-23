package com.mewori.app.feature.notifications

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.mewori.app.R
import com.mewori.app.core.util.LocalCalendarSystem
import com.mewori.app.core.util.LocalIsAppLocked
import com.mewori.app.core.util.LocalUse24HourTime
import com.mewori.app.core.util.MeworiDateFormatter
import com.mewori.app.data.local.datastore.CalendarSystem
import com.mewori.app.domain.model.AlarmHistoryItem
import com.mewori.app.domain.model.AlarmHistoryStatus
import com.mewori.app.ui.components.ConfirmDeleteDialog
import com.mewori.app.ui.theme.MeworiThemeTokens
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    onBackClick: () -> Unit,
    onOpenDayClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NotificationsViewModel = hiltViewModel(),
) {
    val items by viewModel.historyItems.collectAsStateWithLifecycle()
    val colors = MeworiThemeTokens.colors
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }
    var showClearAllConfirm by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val isAppLocked = LocalIsAppLocked.current
    val hasUnread = items.any { !it.isRead }
    LaunchedEffect(lifecycleOwner, hasUnread, isAppLocked) {
        if (!hasUnread || isAppLocked) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.markAllAsRead()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.paperCream,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(id = R.string.notifications_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.inkPrimary,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(id = R.string.cd_back),
                            tint = colors.inkPrimary,
                        )
                    }
                },
                actions = {
                    if (items.isNotEmpty()) {
                        TextButton(onClick = { showClearAllConfirm = true }) {
                            Text(
                                text = stringResource(id = R.string.notifications_clear_all),
                                color = colors.sakuraDeep,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.paperCream,
                ),
            )
        },
    ) { innerPadding ->
        if (items.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(id = R.string.notifications_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSecondary,
                )
            }
        } else {
            val currentLocale = androidx.compose.ui.text.intl.Locale.current.platformLocale
            val calendarSystem = LocalCalendarSystem.current
            val use24HourTime = LocalUse24HourTime.current
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(
                    items = items,
                    key = { it.id },
                ) { entry ->
                    NotificationHistoryCard(
                        item = entry,
                        calendarSystem = calendarSystem,
                        use24HourTime = use24HourTime,
                        locale = currentLocale,
                        onOpenDay = { onOpenDayClick(entry.epochDay) },
                        onDelete = { pendingDeleteId = entry.id },
                    )
                }
            }
        }
    }

    pendingDeleteId?.let { id ->
        ConfirmDeleteDialog(
            message = stringResource(id = R.string.confirm_delete_notification_message),
            onConfirm = {
                viewModel.onDeleteItem(id)
                pendingDeleteId = null
            },
            onDismiss = { pendingDeleteId = null },
        )
    }

    if (showClearAllConfirm) {
        ConfirmDeleteDialog(
            message = stringResource(id = R.string.confirm_clear_all_notifications_message),
            confirmLabel = stringResource(id = R.string.notifications_clear_all),
            onConfirm = {
                viewModel.onClearAll()
                showClearAllConfirm = false
            },
            onDismiss = { showClearAllConfirm = false },
        )
    }
}

@Composable
private fun NotificationHistoryCard(
    item: AlarmHistoryItem,
    calendarSystem: CalendarSystem,
    use24HourTime: Boolean,
    locale: java.util.Locale,
    onOpenDay: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    val formattedTimestamp = remember(item.triggeredAtMillis, calendarSystem, use24HourTime, locale) {
        MeworiDateFormatter.formatDateTime(
            instant = Instant.ofEpochMilli(item.triggeredAtMillis),
            zoneId = ZoneId.systemDefault(),
            calendarSystem = calendarSystem,
            locale = locale,
            use24Hour = use24HourTime,
        )
    }

    val (statusTextRes, badgeBackground, badgeTextColor) = when (item.status) {
        AlarmHistoryStatus.MISSED -> Triple(
            R.string.notification_status_missed,
            colors.sakuraSoft,
            colors.alarmCoral,
        )
        AlarmHistoryStatus.DISMISSED -> Triple(
            R.string.notification_status_dismissed,
            colors.softMint,
            colors.inkSecondary,
        )
        AlarmHistoryStatus.SNOOZED -> Triple(
            R.string.notification_status_snoozed,
            colors.softLavender,
            colors.inkPrimary,
        )
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = colors.paperSurface,
        border = BorderStroke(1.dp, colors.paperLine),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDay),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(id = statusTextRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeTextColor,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(badgeBackground)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                    Text(
                        text = formattedTimestamp,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkMuted,
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.inkPrimary,
                )

                if (item.notes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary,
                    )
                }
            }

            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(id = R.string.action_delete),
                    tint = colors.inkMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

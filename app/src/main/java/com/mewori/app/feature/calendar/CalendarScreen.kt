package com.mewori.app.feature.calendar

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import com.mewori.app.core.util.LocalIsAppLocked
import com.mewori.app.ui.components.ObserveMidnightDateChange
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mewori.app.R
import com.mewori.app.core.media.PageTurnSoundPlayer
import com.mewori.app.core.permission.AlarmPermissionHelper
import com.mewori.app.core.permission.BatteryOptimizationHelper
import com.mewori.app.core.util.LocalUse24HourTime
import com.mewori.app.domain.model.PlanItemType
import com.mewori.app.feature.calendar.components.CalendarDayAgendaCard
import com.mewori.app.feature.calendar.components.CalendarDayCell
import com.mewori.app.feature.calendar.components.CalendarMonthHeader
import com.mewori.app.ui.theme.MeworiThemeTokens

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CalendarScreen(
    onDayClick: (Long) -> Unit,
    onSearchClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onUpcomingClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenDiaryDay: (Long) -> Unit = onDayClick,
    viewModel: CalendarViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = MeworiThemeTokens.colors
    val context = LocalContext.current
    val cycleColor = Color(uiState.cycleColorArgb)
    val fertileColor = Color(uiState.fertileColorArgb)

    val pageTurnSoundPlayer = remember(context) { PageTurnSoundPlayer.get(context) }
    val isAppLocked = LocalIsAppLocked.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onRefreshToday()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    ObserveMidnightDateChange(onDateChanged = viewModel::onRefreshToday)

    fun switchMonthPrevious() {
        if (uiState.pageTurnSoundEnabled) pageTurnSoundPlayer.play()
        viewModel.onPreviousMonth()
    }

    fun switchMonthNext() {
        if (uiState.pageTurnSoundEnabled) pageTurnSoundPlayer.play()
        viewModel.onNextMonth()
    }

    val currentLocale = androidx.compose.ui.text.intl.Locale.current.platformLocale
    val weekdayLabels = remember(uiState.weekStartsOnMonday, currentLocale) {
        val order = if (uiState.weekStartsOnMonday) {
            listOf(
                java.time.DayOfWeek.MONDAY,
                java.time.DayOfWeek.TUESDAY,
                java.time.DayOfWeek.WEDNESDAY,
                java.time.DayOfWeek.THURSDAY,
                java.time.DayOfWeek.FRIDAY,
                java.time.DayOfWeek.SATURDAY,
                java.time.DayOfWeek.SUNDAY,
            )
        } else {
            listOf(
                java.time.DayOfWeek.SUNDAY,
                java.time.DayOfWeek.MONDAY,
                java.time.DayOfWeek.TUESDAY,
                java.time.DayOfWeek.WEDNESDAY,
                java.time.DayOfWeek.THURSDAY,
                java.time.DayOfWeek.FRIDAY,
                java.time.DayOfWeek.SATURDAY,
            )
        }
        order.map { it.getDisplayName(java.time.format.TextStyle.SHORT, currentLocale) }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.paperCream,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(id = R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.inkPrimary,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.paperCream,
                    titleContentColor = colors.inkPrimary,
                ),
                actions = {
                    IconButton(onClick = onGalleryClick) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = stringResource(id = R.string.cd_media_gallery),
                            tint = colors.inkPrimary,
                        )
                    }
                    IconButton(onClick = onSearchClick) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = stringResource(id = R.string.cd_search),
                            tint = colors.inkPrimary,
                        )
                    }
                    IconButton(onClick = onNotificationsClick) {
                        BadgedBox(
                            badge = {
                                if (uiState.unreadNotificationCount > 0) {
                                    Badge(
                                        containerColor = colors.alarmCoral,
                                        contentColor = colors.paperElevated,
                                    ) {
                                        Text(
                                            text = if (uiState.unreadNotificationCount > 9) {
                                                "9+"
                                            } else {
                                                uiState.unreadNotificationCount.toString()
                                            },
                                        )
                                    }
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = stringResource(id = R.string.cd_notifications),
                                tint = colors.inkPrimary,
                            )
                        }
                    }
                    IconButton(onClick = onSettingsClick) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(id = R.string.cd_settings),
                            tint = colors.inkPrimary,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CalendarMonthHeader(
                displayedMonth = uiState.displayedMonth,
                showJumpToToday = !uiState.isCurrentMonthDisplayed ||
                    uiState.selectedEpochDay != uiState.today.toEpochDay(),
                onPreviousMonth = ::switchMonthPrevious,
                onNextMonth = ::switchMonthNext,
                onJumpToToday = {
                    if (uiState.pageTurnSoundEnabled) pageTurnSoundPlayer.play()
                    viewModel.onJumpToToday()
                },
            )

            var dragTotalX by remember { mutableFloatStateOf(0f) }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(uiState.displayedMonth, uiState.pageTurnSoundEnabled) {
                        val swipeThresholdPx = 48.dp.toPx()
                        detectHorizontalDragGestures(
                            onDragStart = { dragTotalX = 0f },
                            onHorizontalDrag = { _, dragAmount -> dragTotalX += dragAmount },
                            onDragEnd = {
                                if (dragTotalX < -swipeThresholdPx) {
                                    switchMonthNext()
                                } else if (dragTotalX > swipeThresholdPx) {
                                    switchMonthPrevious()
                                }
                                dragTotalX = 0f
                            },
                            onDragCancel = { dragTotalX = 0f },
                        )
                    },
                shape = MaterialTheme.shapes.large,
                color = colors.paperSurface,
                border = BorderStroke(1.dp, colors.paperLine),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 14.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                    ) {
                        weekdayLabels.forEach { label ->
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    AnimatedContent(
                        targetState = uiState.displayedMonth,
                        transitionSpec = {
                            val forward = targetState.year > initialState.year ||
                                (targetState.year == initialState.year && targetState.month > initialState.month)
                            if (forward) {
                                (slideInHorizontally { it / 4 } + fadeIn()) togetherWith
                                    (slideOutHorizontally { -it / 4 } + fadeOut())
                            } else {
                                (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith
                                    (slideOutHorizontally { it / 4 } + fadeOut())
                            }
                        },
                        label = "calendar_month_swipe",
                    ) { targetMonth ->
                        var cachedDays by remember(targetMonth) { mutableStateOf(uiState.days) }
                        if (targetMonth == uiState.displayedMonth) {
                            cachedDays = uiState.days
                        }
                        val weeks = remember(cachedDays) { cachedDays.chunked(7) }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            weeks.forEach { week ->
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    week.forEach { day ->
                                        val epochDay = day.date.toEpochDay()
                                        val isSelected = epochDay == uiState.selectedEpochDay
                                        CalendarDayCell(
                                            day = day,
                                            isSelected = isSelected,
                                            onClick = {
                                                if (isSelected) {
                                                    onDayClick(epochDay)
                                                } else {
                                                    if (uiState.pageTurnSoundEnabled) {
                                                        pageTurnSoundPlayer.playSoftPop()
                                                    }
                                                    viewModel.onSelectDay(epochDay)
                                                }
                                            },
                                            cycleColor = cycleColor,
                                            fertileColor = fertileColor,
                                            calendarSystem = targetMonth.calendarSystem,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (uiState.monthlyMoodCounts.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp, start = 6.dp, end = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            uiState.monthlyMoodCounts.forEach { (mood, count) ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .clip(MaterialTheme.shapes.extraSmall)
                                        .background(Color(mood.colorArgb).copy(alpha = 0.25f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Text(text = mood.emoji, style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        text = count.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.inkPrimary,
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.cycleTrackingEnabled) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp, start = 6.dp, end = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            CalendarLegendItem(
                                color = cycleColor,
                                label = stringResource(id = R.string.cycle_legend_logged),
                            )
                            CalendarLegendItem(
                                color = cycleColor.copy(alpha = 0.55f),
                                label = stringResource(id = R.string.cycle_legend_predicted),
                            )
                            CalendarLegendItem(
                                color = fertileColor,
                                label = stringResource(id = R.string.cycle_legend_fertile),
                            )
                        }
                    }
                }
            }

            CalendarDayAgendaCard(
                selectedEpochDay = uiState.selectedEpochDay,
                agenda = uiState.selectedDayAgenda,
                todayEpochDay = uiState.today.toEpochDay(),
                onToggleTask = { epochDay, task ->
                    if (uiState.pageTurnSoundEnabled) {
                        if (!task.isCompleted) {
                            pageTurnSoundPlayer.playCheckComplete()
                        } else {
                            pageTurnSoundPlayer.playSoftPop()
                        }
                    }
                    viewModel.onToggleTaskCompleted(epochDay, task)
                },
                onQuickAddTask = { epochDay, title ->
                    if (uiState.pageTurnSoundEnabled) {
                        pageTurnSoundPlayer.playSoftPop()
                    }
                    viewModel.onQuickAddTask(epochDay, title)
                },
                onOpenDailyPage = onDayClick,
                onOpenDiaryDay = onOpenDiaryDay,
            )

            if (uiState.upcomingItems.isNotEmpty() || uiState.nextPredictedCycle != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = colors.paperSurface,
                    border = BorderStroke(1.dp, colors.paperLine),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(id = R.string.calendar_upcoming_special_days),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.inkPrimary,
                            )
                            TextButton(onClick = onUpcomingClick) {
                                Text(
                                    text = stringResource(id = R.string.upcoming_see_all),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.sakuraDeep,
                                )
                            }
                        }

                        uiState.nextPredictedCycle?.let { window ->
                            val rawDaysLeft = window.daysRemainingFrom(uiState.today)
                            val badgeText = when {
                                rawDaysLeft < 0L -> stringResource(id = R.string.cycle_predicted_in_progress)
                                rawDaysLeft == 0L -> stringResource(id = R.string.special_day_today)
                                rawDaysLeft == 1L -> stringResource(id = R.string.special_day_tomorrow)
                                else -> pluralStringResource(
                                    R.plurals.special_day_days_left,
                                    rawDaysLeft.toInt(),
                                    rawDaysLeft,
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.small)
                                    .background(cycleColor.copy(alpha = 0.14f))
                                    .clickable(onClick = onUpcomingClick)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FavoriteBorder,
                                        contentDescription = null,
                                        tint = cycleColor,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Column {
                                        Text(
                                            text = stringResource(id = R.string.cycle_predicted_title),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.inkPrimary,
                                        )
                                        uiState.cycleStatus?.let { st ->
                                            Text(
                                                text = stringResource(
                                                    id = R.string.cycle_day_progress_short,
                                                    st.cycleDay,
                                                    st.cycleLengthDays,
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.inkSecondary,
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cycleColor,
                                    modifier = Modifier
                                        .clip(MaterialTheme.shapes.extraSmall)
                                        .background(colors.paperElevated)
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }

                        uiState.upcomingItems.forEach { item ->
                            val daysLeft = (item.sortEpochDay - uiState.today.toEpochDay()).coerceAtLeast(0L)
                            val badgeText = when (daysLeft) {
                                0L -> stringResource(id = R.string.special_day_today)
                                1L -> stringResource(id = R.string.special_day_tomorrow)
                                else -> pluralStringResource(
                                    R.plurals.special_day_days_left,
                                    daysLeft.toInt(),
                                    daysLeft,
                                )
                            }
                            val titleText: String
                            val subtitleText: String?
                            val iconVector: androidx.compose.ui.graphics.vector.ImageVector
                            val iconTint: Color

                            when (item) {
                                is CalendarUpcomingItem.PlannedEvent -> {
                                    titleText = item.specialDay.title
                                    subtitleText = item.specialDay.categoryLabel.takeIf { it.isNotBlank() }
                                    iconVector = Icons.Rounded.Star
                                    iconTint = item.specialDay.colorArgb?.let { Color(it) } ?: colors.sparkleGold
                                }
                                is CalendarUpcomingItem.PlannedTask -> {
                                    titleText = item.task.title
                                    subtitleText = item.task.formattedAlarmTime(LocalUse24HourTime.current)
                                    iconVector = if (item.task.itemType == PlanItemType.REMINDER) {
                                        Icons.Outlined.NotificationsActive
                                    } else {
                                        Icons.Outlined.CheckBox
                                    }
                                    iconTint = item.task.colorArgb?.let { Color(it) } ?: colors.sakuraDeep
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.small)
                                    .background(colors.paperElevated)
                                    .clickable { onDayClick(item.sortEpochDay) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = iconVector,
                                        contentDescription = null,
                                        tint = iconTint,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = titleText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.inkPrimary,
                                        )
                                        if (subtitleText != null) {
                                            Text(
                                                text = subtitleText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.inkSecondary,
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.sakuraDeep,
                                    modifier = Modifier
                                        .clip(MaterialTheme.shapes.extraSmall)
                                        .background(colors.sakuraSoft)
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (uiState.showOnboarding && !isAppLocked) {
        WelcomeProfileDialog(
            onComplete = { enableCycleTracking ->
                viewModel.onCompleteOnboarding(enableCycleTracking = enableCycleTracking)
            },
        )
    }
}

@Composable
private fun CalendarLegendItem(
    color: Color,
    label: String,
) {
    val colors = MeworiThemeTokens.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.inkSecondary,
        )
    }
}

@Composable
private fun WelcomeProfileDialog(
    onComplete: (enableCycleTracking: Boolean) -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var step by rememberSaveable { mutableIntStateOf(0) }
    var selectedCycleTracking by rememberSaveable { mutableStateOf(false) }
    var alarmStatus by remember { mutableStateOf(AlarmPermissionHelper.checkStatus(context)) }
    var isBatteryUnrestricted by remember {
        mutableStateOf(BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context))
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        alarmStatus = AlarmPermissionHelper.checkStatus(context)
        if (!granted && !AlarmPermissionHelper.shouldShowNotificationRationale(context)) {
            AlarmPermissionHelper.openAppNotificationSettings(context)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                alarmStatus = AlarmPermissionHelper.checkStatus(context)
                isBatteryUnrestricted = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun proceedFromProfile(enableCycle: Boolean) {
        selectedCycleTracking = enableCycle
        val latestAlarm = AlarmPermissionHelper.checkStatus(context)
        val latestBattery = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)
        alarmStatus = latestAlarm
        isBatteryUnrestricted = latestBattery
        if (latestAlarm.allGranted && latestBattery) {
            onComplete(enableCycle)
        } else {
            step = 1
        }
    }

    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
        containerColor = colors.paperSurface,
        shape = MaterialTheme.shapes.extraLarge,
        title = {
            Text(
                text = stringResource(
                    id = if (step == 0) R.string.onboarding_title else R.string.onboarding_permissions_title,
                ),
                style = MaterialTheme.typography.titleLarge,
                color = colors.inkPrimary,
            )
        },
        text = {
            if (step == 0) {
                var enableCycleToggle by remember { mutableStateOf(false) }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(id = R.string.onboarding_cycle_explanation),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary,
                    )

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = colors.paperElevated,
                        border = BorderStroke(1.dp, colors.paperLine),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = stringResource(id = R.string.onboarding_cycle_toggle_title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.inkPrimary,
                                )
                                Text(
                                    text = stringResource(id = R.string.onboarding_cycle_toggle_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkSecondary,
                                )
                            }
                            androidx.compose.material3.Switch(
                                checked = enableCycleToggle,
                                onCheckedChange = { enableCycleToggle = it },
                                colors = androidx.compose.material3.SwitchDefaults.colors(
                                    checkedThumbColor = colors.paperElevated,
                                    checkedTrackColor = colors.sakuraDeep,
                                ),
                            )
                        }
                    }

                    Button(
                        onClick = { proceedFromProfile(enableCycle = enableCycleToggle) },
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.sakuraDeep,
                            contentColor = colors.paperElevated,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = stringResource(id = R.string.onboarding_option_continue))
                    }
                }
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(id = R.string.onboarding_permissions_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary,
                    )

                    if (!alarmStatus.hasNotificationPermission || Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        OnboardingPermissionRow(
                            title = stringResource(id = R.string.permission_notifications_title),
                            reason = stringResource(id = R.string.permission_notifications_reason),
                            granted = alarmStatus.hasNotificationPermission,
                            actionLabel = stringResource(id = R.string.permission_action_allow),
                            onAction = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !AlarmPermissionHelper.hasRuntimeNotificationPermission(context)
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    AlarmPermissionHelper.openAppNotificationSettings(context)
                                }
                            },
                        )
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        OnboardingPermissionRow(
                            title = stringResource(id = R.string.permission_exact_alarm_title),
                            reason = stringResource(id = R.string.permission_exact_alarm_reason),
                            granted = alarmStatus.canScheduleExactAlarms,
                            actionLabel = stringResource(id = R.string.permission_action_settings),
                            onAction = {
                                AlarmPermissionHelper.openExactAlarmSettings(context)
                            },
                        )
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        OnboardingPermissionRow(
                            title = stringResource(id = R.string.permission_fullscreen_title),
                            reason = stringResource(id = R.string.permission_fullscreen_reason),
                            granted = alarmStatus.canUseFullScreenIntent,
                            actionLabel = stringResource(id = R.string.permission_action_settings),
                            onAction = {
                                AlarmPermissionHelper.openFullScreenIntentSettings(context)
                            },
                        )
                    }

                    OnboardingPermissionRow(
                        title = stringResource(id = R.string.onboarding_battery_title),
                        reason = stringResource(id = R.string.onboarding_battery_reason),
                        granted = isBatteryUnrestricted,
                        actionLabel = stringResource(id = R.string.permission_action_settings),
                        onAction = {
                            BatteryOptimizationHelper.openBatteryOptimizationSettings(context)
                        },
                    )
                }
            }
        },
        confirmButton = {
            if (step == 0) {
                TextButton(onClick = { proceedFromProfile(enableCycle = false) }) {
                    Text(
                        text = stringResource(id = R.string.onboarding_option_skip),
                        color = colors.inkSecondary,
                    )
                }
            } else {
                Button(
                    onClick = { onComplete(selectedCycleTracking) },
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.sakuraDeep,
                        contentColor = colors.paperElevated,
                    ),
                ) {
                    Text(text = stringResource(id = R.string.onboarding_permissions_finish))
                }
            }
        },
    )
}

@Composable
private fun OnboardingPermissionRow(
    title: String,
    reason: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = colors.paperElevated,
        border = BorderStroke(1.dp, if (granted) colors.softMint else colors.paperLine),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.inkPrimary,
                )
                Text(
                    text = reason,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkSecondary,
                )
            }
            if (granted) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = colors.sakuraDeep,
                    modifier = Modifier.size(22.dp),
                )
            } else {
                TextButton(onClick = onAction) {
                    Text(
                        text = actionLabel,
                        color = colors.sakuraDeep,
                    )
                }
            }
        }
    }
}

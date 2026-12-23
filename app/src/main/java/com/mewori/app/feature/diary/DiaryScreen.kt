package com.mewori.app.feature.diary

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mewori.app.R
import com.mewori.app.core.util.LocalCalendarSystem
import com.mewori.app.core.util.LunarHijriDate
import com.mewori.app.core.util.MeworiDateFormatter
import com.mewori.app.core.util.SolarHijriDate
import com.mewori.app.data.local.datastore.CalendarSystem
import com.mewori.app.domain.model.DailyMood
import com.mewori.app.domain.model.DiaryEntry
import com.mewori.app.ui.theme.MeworiThemeTokens
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiaryScreen(
    onOpenEntry: (Long) -> Unit,
    onSearchClick: () -> Unit,
    onGalleryClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DiaryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = MeworiThemeTokens.colors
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
    com.mewori.app.ui.components.ObserveMidnightDateChange(onDateChanged = viewModel::onRefreshToday)
    val currentLocale = androidx.compose.ui.text.intl.Locale.current.platformLocale
    val calendarSystem = LocalCalendarSystem.current

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.paperCream,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(id = R.string.diary_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.inkPrimary,
                    )
                },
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
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.paperCream,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onOpenEntry(uiState.todayEpochDay) },
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                    )
                },
                text = { Text(text = stringResource(id = R.string.diary_write_today)) },
                containerColor = colors.sakuraDeep,
                contentColor = colors.paperElevated,
                shape = MaterialTheme.shapes.large,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (uiState.totalEntries > 0) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = colors.paperSurface,
                    border = BorderStroke(1.dp, colors.paperLine),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DiaryStatPill(
                            value = uiState.totalEntries.toString(),
                            label = stringResource(id = R.string.diary_stat_total),
                            modifier = Modifier.weight(1f),
                        )
                        DiaryStatPill(
                            value = uiState.thisMonthEntries.toString(),
                            label = stringResource(id = R.string.diary_stat_this_month),
                            modifier = Modifier.weight(1f),
                        )
                        DiaryStatPill(
                            value = uiState.topMood?.emoji ?: "✨",
                            label = uiState.topMood?.let { stringResource(id = it.labelRes) }
                                ?: stringResource(id = R.string.diary_stat_top_mood),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "all_moods") {
                    FilterChip(
                        selected = uiState.selectedMoodFilter == null,
                        onClick = { viewModel.onToggleMoodFilter(null) },
                        label = { Text(text = stringResource(id = R.string.diary_filter_all)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.sakuraSoft,
                            selectedLabelColor = colors.sakuraDeep,
                        ),
                    )
                }
                items(
                    items = DailyMood.entries,
                    key = { it.id },
                ) { mood ->
                    val count = uiState.moodCounts[mood] ?: 0
                    val label = if (count > 0) {
                        "${mood.emoji} ${stringResource(id = mood.labelRes)} ($count)"
                    } else {
                        "${mood.emoji} ${stringResource(id = mood.labelRes)}"
                    }
                    FilterChip(
                        selected = uiState.selectedMoodFilter == mood,
                        onClick = { viewModel.onToggleMoodFilter(mood) },
                        label = { Text(text = label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(mood.colorArgb).copy(alpha = 0.35f),
                            selectedLabelColor = colors.inkPrimary,
                        ),
                    )
                }
            }

            if (uiState.entries.isEmpty()) {
                val isFilteredEmpty = uiState.selectedMoodFilter != null && uiState.totalEntries > 0
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = colors.paperSurface,
                    border = BorderStroke(1.dp, colors.paperLine),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(
                                id = if (isFilteredEmpty) {
                                    R.string.diary_empty_filter_title
                                } else {
                                    R.string.diary_empty_title
                                },
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.inkPrimary,
                        )
                        Text(
                            text = stringResource(
                                id = if (isFilteredEmpty) {
                                    R.string.diary_empty_filter_desc
                                } else {
                                    R.string.diary_empty_desc
                                },
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSecondary,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (uiState.onThisDayEntries.isNotEmpty() && uiState.selectedMoodFilter == null) {
                        item(key = "on_this_day_memories") {
                            OnThisDayMemoriesCard(
                                entries = uiState.onThisDayEntries,
                                todayEpochDay = uiState.todayEpochDay,
                                calendarSystem = calendarSystem,
                                locale = currentLocale,
                                onOpenEntry = onOpenEntry,
                            )
                        }
                    }

                    items(
                        items = uiState.entries,
                        key = { it.epochDay },
                    ) { entry ->
                        DiaryFeedCard(
                            entry = entry,
                            dateLabel = MeworiDateFormatter.formatFullDateWithWeekday(
                                LocalDate.ofEpochDay(entry.epochDay),
                                calendarSystem,
                                currentLocale,
                            ),
                            onClick = { onOpenEntry(entry.epochDay) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiaryStatPill(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    val colors = MeworiThemeTokens.colors
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.sakuraDeep,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DiaryFeedCard(
    entry: DiaryEntry,
    dateLabel: String,
    onClick: () -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    val mood = entry.mood
    val borderTint = mood?.let { Color(it.colorArgb).copy(alpha = 0.7f) } ?: colors.paperLine

    Surface(
        shape = MaterialTheme.shapes.large,
        color = colors.paperSurface,
        border = BorderStroke(1.2.dp, borderTint),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.sakuraDeep,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                )

                if (mood != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(mood.colorArgb).copy(alpha = 0.3f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(text = mood.emoji, style = MaterialTheme.typography.labelSmall)
                        Text(
                            text = stringResource(id = mood.labelRes),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.inkPrimary,
                        )
                    }
                }
            }

            if (entry.title.isNotBlank()) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (entry.content.isNotBlank()) {
                Text(
                    text = entry.content.trim(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun OnThisDayMemoriesCard(
    entries: List<DiaryEntry>,
    todayEpochDay: Long,
    calendarSystem: CalendarSystem,
    locale: Locale,
    onOpenEntry: (Long) -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    val today = remember(todayEpochDay) { LocalDate.ofEpochDay(todayEpochDay) }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = colors.sakuraSoft.copy(alpha = 0.34f),
        border = BorderStroke(1.dp, colors.sakuraPink.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(text = "✨", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = stringResource(id = R.string.diary_on_this_day_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.sakuraDeep,
                )
            }

            entries.forEach { entry ->
                val entryDate = LocalDate.ofEpochDay(entry.epochDay)
                val yearsAgo = when (calendarSystem) {
                    CalendarSystem.GREGORIAN -> (today.year - entryDate.year).coerceAtLeast(1)
                    CalendarSystem.SOLAR_HIJRI -> (
                        SolarHijriDate.fromLocalDate(today).year -
                            SolarHijriDate.fromLocalDate(entryDate).year
                        ).coerceAtLeast(1)
                    CalendarSystem.LUNAR_HIJRI -> (
                        LunarHijriDate.fromLocalDate(today).year -
                            LunarHijriDate.fromLocalDate(entryDate).year
                        ).coerceAtLeast(1)
                }
                val yearLabel = pluralStringResource(R.plurals.diary_years_ago, yearsAgo, yearsAgo)
                val dateLabel = MeworiDateFormatter.formatFullDateWithWeekday(
                    entryDate,
                    calendarSystem,
                    locale,
                )
                val snippet = entry.title.trim().ifBlank { entry.content.trim() }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.paperSurface,
                    border = BorderStroke(1.dp, colors.paperLine),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenEntry(entry.epochDay) },
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "$yearLabel • $dateLabel",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.sakuraDeep,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                            )
                            entry.mood?.let { mood ->
                                Text(text = mood.emoji, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        if (snippet.isNotBlank()) {
                            Text(
                                text = snippet,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

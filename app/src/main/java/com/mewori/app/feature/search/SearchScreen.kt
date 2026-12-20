package com.mewori.app.feature.search

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayCircleFilled
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mewori.app.R
import com.mewori.app.core.util.LocalBitmapCache
import com.mewori.app.core.util.LocalCalendarSystem
import com.mewori.app.core.util.MeworiDateFormatter
import com.mewori.app.ui.theme.MeworiThemeTokens
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    onBackClick: () -> Unit,
    onOpenDayClick: (Long) -> Unit,
    onOpenDiaryClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = MeworiThemeTokens.colors
    val currentLocale = androidx.compose.ui.text.intl.Locale.current.platformLocale
    val calendarSystem = LocalCalendarSystem.current

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.paperCream,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(id = R.string.search_title),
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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.paperCream,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = uiState.query,
                onValueChange = viewModel::onQueryChange,
                placeholder = { Text(text = stringResource(id = R.string.search_hint)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = colors.sakuraDeep,
                    )
                },
                trailingIcon = if (uiState.query.isNotEmpty()) {
                    {
                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(id = R.string.action_close),
                                tint = colors.inkMuted,
                            )
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.sakuraDeep,
                    unfocusedBorderColor = colors.paperLine,
                    focusedContainerColor = colors.paperSurface,
                    unfocusedContainerColor = colors.paperSurface,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    items = SearchCategoryFilter.entries,
                    key = { it.name },
                ) { cat ->
                    FilterChip(
                        selected = uiState.selectedCategory == cat,
                        onClick = { viewModel.onSelectCategory(cat) },
                        label = { Text(text = stringResource(id = cat.labelRes)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.sakuraSoft,
                            selectedLabelColor = colors.sakuraDeep,
                        ),
                    )
                }
            }

            if (uiState.availableTags.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(uiState.availableTags, key = { it }) { tag ->
                        FilterChip(
                            selected = uiState.selectedTag == tag,
                            onClick = { viewModel.onToggleTag(tag) },
                            label = { Text(text = tag) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.sakuraSoft,
                                selectedLabelColor = colors.sakuraDeep,
                            ),
                        )
                    }
                }
            }

            val hasCriteria = uiState.query.isNotBlank() ||
                uiState.selectedTag != null ||
                uiState.selectedCategory != SearchCategoryFilter.ALL

            if (!hasCriteria) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = colors.paperSurface,
                    border = BorderStroke(1.dp, colors.paperLine),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(id = R.string.search_empty_prompt),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else if (uiState.results.isEmpty() && !uiState.isSearching) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = colors.paperSurface,
                    border = BorderStroke(1.dp, colors.paperLine),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(id = R.string.search_no_results),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    items(
                        items = uiState.results,
                        key = { it.key },
                    ) { item ->
                        SearchResultCard(
                            item = item,
                            dateText = MeworiDateFormatter.formatFullDateWithWeekday(
                                LocalDate.ofEpochDay(item.epochDay),
                                calendarSystem,
                                currentLocale,
                            ),
                            onClick = {
                                if (item.openInDiary) {
                                    onOpenDiaryClick(item.epochDay)
                                } else {
                                    onOpenDayClick(item.epochDay)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultCard(
    item: SearchResultItem,
    dateText: String,
    onClick: () -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    val icon = when (item.type) {
        SearchResultType.DIARY -> Icons.Outlined.Book
        SearchResultType.NOTE -> Icons.Outlined.Description
        SearchResultType.TASK -> Icons.Outlined.CheckCircle
        SearchResultType.EVENT -> Icons.Rounded.Star
        SearchResultType.MEDIA -> if (item.isVideo) Icons.Outlined.Videocam else Icons.Outlined.PhotoLibrary
        SearchResultType.VOICE -> Icons.Outlined.Mic
    }
    val tint = when (item.type) {
        SearchResultType.DIARY -> colors.sakuraDeep
        SearchResultType.NOTE -> colors.sakuraPink
        SearchResultType.TASK -> colors.inkSecondary
        SearchResultType.EVENT -> colors.sparkleGold
        SearchResultType.MEDIA -> colors.sakuraDeep
        SearchResultType.VOICE -> colors.sakuraDeep
    }

    val displayTitle = when (item.type) {
        SearchResultType.MEDIA -> item.title.ifBlank {
            stringResource(
                id = if (item.isVideo) R.string.search_media_video_label else R.string.search_media_photo_label,
            )
        }
        SearchResultType.VOICE -> item.title.ifBlank {
            stringResource(id = R.string.search_voice_label)
        }
        else -> item.title
    }

    val subtitleLabel = if (item.type == SearchResultType.MEDIA) {
        stringResource(
            id = if (item.openInDiary) R.string.gallery_source_diary else R.string.gallery_source_notebook,
        )
    } else {
        item.snippet
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = colors.paperSurface,
        border = BorderStroke(1.dp, colors.paperLine),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (item.type == SearchResultType.MEDIA && !item.thumbnailPath.isNullOrBlank()) {
                val thumb by produceState<Bitmap?>(initialValue = null, item.thumbnailPath) {
                    value = LocalBitmapCache.loadSampled(item.thumbnailPath, 180)
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.sakuraSoft.copy(alpha = 0.4f)),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = thumb
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    if (item.isVideo) {
                        Icon(
                            imageVector = Icons.Rounded.PlayCircleFilled,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.sakuraDeep,
                )
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitleLabel.isNotBlank() && subtitleLabel != displayTitle) {
                    Text(
                        text = subtitleLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

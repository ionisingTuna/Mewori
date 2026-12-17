package com.mewori.app.feature.calendar.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mewori.app.R
import com.mewori.app.ui.theme.MeworiThemeTokens
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun CalendarMonthHeader(
    displayedMonth: YearMonth,
    showJumpToToday: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToToday: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MeworiThemeTokens.colors
    val currentLocale = androidx.compose.ui.text.intl.Locale.current.platformLocale
    val monthTitle = remember(displayedMonth, currentLocale) {
        val formatter = DateTimeFormatter.ofPattern("MMMM yyyy", currentLocale)
        displayedMonth.format(formatter).replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(currentLocale) else ch.toString()
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(
            onClick = onPreviousMonth,
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.paperSurface),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = stringResource(id = R.string.cd_previous_month),
                tint = colors.inkPrimary,
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            Text(
                text = monthTitle,
                style = MaterialTheme.typography.titleLarge,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (showJumpToToday) {
                Text(
                    text = stringResource(id = R.string.calendar_today_pill),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.sakuraDeep,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.small)
                        .background(colors.sakuraSoft)
                        .clickable(onClick = onJumpToToday)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        IconButton(
            onClick = onNextMonth,
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.paperSurface),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = stringResource(id = R.string.cd_next_month),
                tint = colors.inkPrimary,
            )
        }
    }
}

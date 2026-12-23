package com.mewori.app.feature.calendar.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mewori.app.core.util.LocalCalendarSystem
import com.mewori.app.core.util.MeworiDateFormatter
import com.mewori.app.data.local.datastore.CalendarSystem
import com.mewori.app.domain.model.CalendarDay
import com.mewori.app.ui.theme.MeworiThemeTokens

@Composable
fun CalendarDayCell(
    day: CalendarDay,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    showMoodColors: Boolean = true,
    cycleColor: Color? = null,
    fertileColor: Color? = null,
    calendarSystem: CalendarSystem = LocalCalendarSystem.current,
) {
    val colors = MeworiThemeTokens.colors
    val onSelectedColor = MaterialTheme.colorScheme.onPrimary
    val shape = MaterialTheme.shapes.small
    val moodTint = day.mood?.let { Color(it.colorArgb).copy(alpha = 0.28f) }
    val activeCycleColor = cycleColor ?: colors.alarmCoral
    val activeFertileColor = fertileColor ?: colors.templateLavenderMargin

    val backgroundColor = when {
        isSelected -> colors.sakuraDeep
        showMoodColors && moodTint != null -> moodTint
        day.isPeriodDay -> activeCycleColor.copy(alpha = 0.22f)
        day.isPredictedPeriodDay -> activeCycleColor.copy(alpha = 0.11f)
        day.isFertileDay -> activeFertileColor.copy(alpha = 0.14f)
        else -> Color.Transparent
    }

    val textColor = when {
        isSelected -> onSelectedColor
        day.isToday -> colors.sakuraDeep
        day.isPeriodDay -> activeCycleColor
        day.isCurrentMonth -> colors.inkPrimary
        else -> colors.inkMuted.copy(alpha = 0.55f)
    }

    val borderModifier = when {
        isSelected -> Modifier
        day.isToday -> Modifier.border(
            width = 1.25.dp,
            color = colors.sakuraDeep.copy(alpha = 0.7f),
            shape = shape,
        )
        day.isPredictedPeriodDay && !day.isPeriodDay -> Modifier.border(
            width = 1.dp,
            color = activeCycleColor.copy(alpha = 0.6f),
            shape = shape,
        )
        else -> Modifier
    }

    val hasAnyIndicator = day.hasContent ||
        day.hasSpecialDay ||
        day.isPeriodDay ||
        day.isPredictedPeriodDay ||
        day.isFertileDay

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .padding(2.dp)
            .clip(shape)
            .background(backgroundColor)
            .then(borderModifier)
            .semantics { selected = isSelected }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val density = LocalDensity.current
        val fontScale = density.fontScale.coerceAtLeast(1f)
        val clampedScale = fontScale.coerceAtMost(1.35f)
        val dayNumber = MeworiDateFormatter.dayOfMonth(day.date, calendarSystem)
        Text(
            text = dayNumber.toString(),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = (14f * clampedScale / fontScale).sp,
                fontWeight = if (day.isToday || isSelected || day.isPeriodDay) FontWeight.Bold else FontWeight.Medium,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
            color = textColor,
        )

        if (hasAnyIndicator) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp),
            ) {
                if (day.hasContent) {
                    Box(
                        modifier = Modifier
                            .size(4.5.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isSelected -> onSelectedColor
                                    day.isCurrentMonth -> colors.sakuraDeep
                                    else -> colors.sakuraPink.copy(alpha = 0.5f)
                                },
                            ),
                    )
                }
                if (day.hasSpecialDay) {
                    Box(
                        modifier = Modifier
                            .size(4.5.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) onSelectedColor.copy(alpha = 0.9f) else colors.sparkleGold),
                    )
                }
                if (day.isPeriodDay || day.isPredictedPeriodDay) {
                    Box(
                        modifier = Modifier
                            .size(4.5.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isSelected -> onSelectedColor.copy(alpha = 0.85f)
                                    day.isPeriodDay -> activeCycleColor
                                    else -> activeCycleColor.copy(alpha = 0.55f)
                                },
                            ),
                    )
                } else if (day.isFertileDay) {
                    Box(
                        modifier = Modifier
                            .size(4.5.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) onSelectedColor.copy(alpha = 0.85f) else activeFertileColor),
                    )
                }
            }
        }
    }
}

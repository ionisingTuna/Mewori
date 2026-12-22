package com.mewori.app.feature.dailypage.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mewori.app.R
import com.mewori.app.core.util.LocalUse24HourTime
import com.mewori.app.domain.model.PlanItemType
import com.mewori.app.domain.model.TaskItem
import com.mewori.app.ui.theme.MeworiThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskRowItem(
    task: TaskItem,
    onToggleCompleted: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
    startPadding: Dp = 48.dp,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
    onMoveToTomorrow: (() -> Unit)? = null,
    moveToNextDayLabel: Boolean = false,
) {
    val colors = MeworiThemeTokens.colors
    var showActionsMenu by remember { mutableStateOf(false) }
    val isDarkTheme = MeworiThemeTokens.isDarkTheme
    val customAccent = task.colorArgb?.let {
        ensureLegibleAccent(
            accent = Color(it),
            surface = colors.paperSurface,
            elevated = colors.paperElevated,
            isDarkTheme = isDarkTheme,
        )
    }
    val effectiveAccent = customAccent ?: colors.sakuraDeep
    val effectiveSoft = customAccent?.copy(alpha = if (isDarkTheme) 0.22f else 0.16f) ?: colors.sakuraSoft
    val isDone = task.effectiveCheckable && task.isCompleted
    val repeatText = repeatDisplayLabel(task.repeatRule, task.selectedWeekdays)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onEditClick)
            .padding(start = startPadding, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (customAccent != null) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(28.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(customAccent),
            )
            Spacer(modifier = Modifier.width(8.dp))
        }

        if (task.effectiveCheckable) {
            NotebookCheckBox(
                checked = isDone,
                accentColor = effectiveAccent,
                accentSoftColor = effectiveSoft,
                onToggle = onToggleCompleted,
            )
        } else {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(effectiveSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.NotificationsActive,
                    contentDescription = stringResource(id = R.string.plan_type_reminder),
                    tint = effectiveAccent,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        Spacer(modifier = Modifier.width(if (task.effectiveCheckable) 4.dp else 12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = task.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                ),
                color = if (isDone) colors.inkMuted else colors.inkPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (task.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = task.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary.copy(alpha = if (isDone) 0.6f else 1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val formattedAlarm = task.formattedAlarmTime(LocalUse24HourTime.current)
            if (formattedAlarm != null || repeatText.isNotEmpty() || task.itemType == PlanItemType.REMINDER) {
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (task.itemType == PlanItemType.REMINDER) {
                        Text(
                            text = stringResource(id = R.string.plan_type_reminder),
                            style = MaterialTheme.typography.labelSmall,
                            color = effectiveAccent,
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.extraSmall)
                                .background(effectiveSoft)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                    formattedAlarm?.let { alarmTime ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.extraSmall)
                                .background(effectiveSoft)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Alarm,
                                contentDescription = null,
                                tint = effectiveAccent,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = alarmTime,
                                style = MaterialTheme.typography.labelSmall,
                                color = effectiveAccent,
                            )
                        }
                    }
                    if (repeatText.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.extraSmall)
                                .background(colors.paperElevated)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Repeat,
                                contentDescription = null,
                                tint = colors.inkSecondary,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = repeatText,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.inkSecondary,
                            )
                        }
                    }
                }
            }
        }

        Box {
            IconButton(onClick = { showActionsMenu = true }) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = stringResource(id = R.string.cd_task_actions),
                    tint = colors.inkMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
            DropdownMenu(
                expanded = showActionsMenu,
                onDismissRequest = { showActionsMenu = false },
                containerColor = colors.paperSurface,
            ) {
                if (canMoveUp && onMoveUp != null) {
                    DropdownMenuItem(
                        text = { Text(text = stringResource(id = R.string.task_action_move_up)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            showActionsMenu = false
                            onMoveUp()
                        },
                    )
                }
                if (canMoveDown && onMoveDown != null) {
                    DropdownMenuItem(
                        text = { Text(text = stringResource(id = R.string.task_action_move_down)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            showActionsMenu = false
                            onMoveDown()
                        },
                    )
                }
                if (onMoveToTomorrow != null && !task.isRepeating && !isDone) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(
                                    id = if (moveToNextDayLabel) {
                                        R.string.task_action_move_to_next_day
                                    } else {
                                        R.string.task_action_move_to_tomorrow
                                    },
                                ),
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            showActionsMenu = false
                            onMoveToTomorrow()
                        },
                    )
                }
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(id = R.string.action_delete),
                            color = colors.alarmCoral,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = colors.alarmCoral,
                        )
                    },
                    onClick = {
                        showActionsMenu = false
                        onDeleteClick()
                    },
                )
            }
        }
    }
}

@Composable
private fun NotebookCheckBox(
    checked: Boolean,
    accentColor: Color,
    accentSoftColor: Color,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MeworiThemeTokens.colors

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(MaterialTheme.shapes.small)
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                onValueChange = { onToggle() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .size(24.dp)
                .padding(2.dp),
        ) {
            val boxTop = size.height * 0.14f
            val boxSize = size.minDimension * 0.82f
            val strokeWidth = 2.dp.toPx()

            if (checked) {
                drawRoundRect(
                    color = accentSoftColor,
                    topLeft = Offset(0f, boxTop),
                    size = Size(boxSize, boxSize),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )
            }

            drawRoundRect(
                color = if (checked) accentColor else colors.inkPrimary,
                topLeft = Offset(0f, boxTop),
                size = Size(boxSize, boxSize),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                style = Stroke(width = strokeWidth),
            )

            if (checked) {
                val checkPath = Path().apply {
                    moveTo(boxSize * 0.22f, boxTop + boxSize * 0.50f)
                    lineTo(boxSize * 0.46f, boxTop + boxSize * 0.76f)
                    lineTo(size.width * 0.96f, size.height * 0.06f)
                }
                drawPath(
                    path = checkPath,
                    color = colors.inkPrimary,
                    style = Stroke(
                        width = 2.4.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }
        }
    }
}

private fun contrastRatio(a: Color, b: Color): Float {
    val l1 = maxOf(a.luminance(), b.luminance())
    val l2 = minOf(a.luminance(), b.luminance())
    return (l1 + 0.05f) / (l2 + 0.05f)
}

private fun ensureLegibleAccent(
    accent: Color,
    surface: Color,
    elevated: Color,
    isDarkTheme: Boolean,
): Color {
    val minTargetContrast = 4.5f
    if (minOf(contrastRatio(accent, surface), contrastRatio(accent, elevated)) >= minTargetContrast) {
        return accent
    }
    val target = if (isDarkTheme) Color.White else Color.Black
    var low = 0f
    var high = 1f
    var best = target
    repeat(8) {
        val mid = (low + high) * 0.5f
        val candidate = lerp(accent, target, mid)
        val ratio = minOf(contrastRatio(candidate, surface), contrastRatio(candidate, elevated))
        if (ratio >= minTargetContrast) {
            best = candidate
            high = mid
        } else {
            low = mid
        }
    }
    return best
}

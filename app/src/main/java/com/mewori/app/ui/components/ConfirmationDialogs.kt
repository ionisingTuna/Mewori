package com.mewori.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mewori.app.R
import com.mewori.app.ui.theme.MeworiThemeTokens

@Composable
fun ConfirmDeleteDialog(
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    title: String = stringResource(id = R.string.confirm_delete_title),
    confirmLabel: String = stringResource(id = R.string.action_delete),
) {
    val colors = MeworiThemeTokens.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.paperSurface,
        shape = MaterialTheme.shapes.large,
        title = {
            Text(
                text = title,
                color = colors.inkPrimary,
            )
        },
        text = {
            Text(
                text = message,
                color = colors.inkSecondary,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = confirmLabel,
                    color = colors.alarmCoral,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(id = R.string.action_cancel),
                    color = colors.inkSecondary,
                )
            }
        },
    )
}

@Composable
fun ConfirmDiscardDraftDialog(
    onDiscard: () -> Unit,
    onKeepEditing: () -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    AlertDialog(
        onDismissRequest = onKeepEditing,
        containerColor = colors.paperSurface,
        shape = MaterialTheme.shapes.large,
        title = {
            Text(
                text = stringResource(id = R.string.confirm_discard_draft_title),
                color = colors.inkPrimary,
            )
        },
        text = {
            Text(
                text = stringResource(id = R.string.confirm_discard_draft_message),
                color = colors.inkSecondary,
            )
        },
        confirmButton = {
            TextButton(onClick = onDiscard) {
                Text(
                    text = stringResource(id = R.string.action_discard),
                    color = colors.alarmCoral,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onKeepEditing) {
                Text(
                    text = stringResource(id = R.string.action_keep_editing),
                    color = colors.sakuraDeep,
                )
            }
        },
    )
}

@Composable
fun RepeatingTaskDeleteDialog(
    onDeleteOnlyThis: () -> Unit,
    onDeleteThisAndFuture: () -> Unit,
    onDeleteEntireSeries: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.paperSurface,
        shape = MaterialTheme.shapes.large,
        title = {
            Text(
                text = stringResource(id = R.string.repeat_delete_dialog_title),
                color = colors.inkPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(id = R.string.repeat_delete_dialog_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
                OutlinedButton(
                    onClick = onDeleteOnlyThis,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(
                        text = stringResource(id = R.string.repeat_delete_only_this),
                        color = colors.inkPrimary,
                    )
                }
                OutlinedButton(
                    onClick = onDeleteThisAndFuture,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(
                        text = stringResource(id = R.string.repeat_delete_this_and_future),
                        color = colors.sakuraDeep,
                    )
                }
                OutlinedButton(
                    onClick = onDeleteEntireSeries,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(
                        text = stringResource(id = R.string.repeat_delete_entire_series),
                        color = colors.alarmCoral,
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(id = R.string.action_cancel),
                    color = colors.inkSecondary,
                )
            }
        },
    )
}

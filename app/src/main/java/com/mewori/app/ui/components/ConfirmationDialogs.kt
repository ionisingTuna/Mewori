package com.mewori.app.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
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

// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.R
import ui.clipboard.ClipboardImportMode
import ui.icons.AsteriskIcons as Icons

@Composable
internal fun ImportModeDialog(
    show: Boolean,
    title: String,
    message: String,
    onDismissRequest: () -> Unit,
    onModeSelected: (ClipboardImportMode) -> Unit,
) {
    if (!show) return
    AsteriskAlertDialog(
        onDismissRequest = onDismissRequest,
        title = title,
        text = { Text(message) },
        alternativeButton = {
            AsteriskActionButton(
                text = stringResource(R.string.common_replace),
                icon = Icons.Rounded.Sync,
                onClick = { onModeSelected(ClipboardImportMode.Replace) },
            )
        },
        dismissButton = { AsteriskCancelButton(onClick = onDismissRequest) },
        confirmButton = {
            AsteriskActionButton(
                text = stringResource(R.string.common_merge),
                icon = Icons.Rounded.Add,
                onClick = { onModeSelected(ClipboardImportMode.Merge) },
            )
        },
    )
}

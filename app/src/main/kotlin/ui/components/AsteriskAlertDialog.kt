// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

@Composable
internal fun AsteriskAlertDialog(
    onDismissRequest: () -> Unit,
    title: String,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    alternativeButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    dismissible: Boolean = true,
) {
    val window = LocalWindowInfo.current.containerDpSize
    val landscape = window.width > window.height
    val compact = landscape && window.height < 480.dp
    AlertDialog(
        onDismissRequest = onDismissRequest,
        modifier = if (landscape) Modifier.padding(horizontal = 16.dp) else Modifier,
        properties = DialogProperties(
            dismissOnBackPress = dismissible,
            dismissOnClickOutside = dismissible,
            usePlatformDefaultWidth = !landscape,
        ),
        text = { AsteriskDialogContent(title, icon, compact, text) },
        confirmButton = { AsteriskDialogActions(alternativeButton, dismissButton, confirmButton) },
    )
}

// Keep the whole message scrollable when a tall header would consume the body.
@Composable
private fun AsteriskDialogContent(
    title: String,
    icon: (@Composable () -> Unit)?,
    compact: Boolean,
    text: @Composable () -> Unit,
) {
    val scroll = key(title) { rememberScrollState() }
    Row(
        modifier = Modifier.fillMaxWidth().verticalScroll(scroll),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (compact) icon?.invoke()
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 16.dp),
        ) {
            val header = if (compact || icon == null) Modifier else Modifier.align(Alignment.CenterHorizontally)
            if (!compact && icon != null) Box(header) { icon() }
            Text(
                text = title,
                modifier = header,
                style = MaterialTheme.typography.headlineSmall,
                color = AlertDialogDefaults.titleContentColor,
            )
            text()
        }
    }
}

@Composable
private fun AsteriskDialogActions(
    alternativeButton: (@Composable () -> Unit)?,
    dismissButton: (@Composable () -> Unit)?,
    confirmButton: @Composable () -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (alternativeButton != null) {
            alternativeButton()
            Spacer(Modifier.weight(1f))
        }
        // Move the pair to the next line together before wrapping individual actions.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            dismissButton?.invoke()
            confirmButton()
        }
    }
}

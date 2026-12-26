// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.settings.sheets

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import app.R
import ui.components.AsteriskCancelButton
import ui.components.AsteriskSaveButton
import ui.components.StringListEditor
import utils.toTrimmedNonEmptyDistinctList

@Composable
internal fun IgnoredInterfacesBottomSheet(
    show: Boolean,
    selectedInterfaces: List<String>,
    onSelectedInterfacesChange: (List<String>) -> Unit,
    onDismissRequest: () -> Unit,
    onSave: (List<String>) -> Unit,
) {
    var editorPending by remember(show) { mutableStateOf(false) }
    val invalidMessage = stringResource(R.string.settings_ignored_interfaces_invalid)

    SettingsModalBottomSheet(
        show = show,
        title = stringResource(R.string.settings_ignored_interfaces),
        startAction = {
            AsteriskCancelButton(
                onClick = onDismissRequest,
            )
        },
        endAction = {
            AsteriskSaveButton(
                onClick = { onSave(selectedInterfaces) },
                enabled = !editorPending && selectedInterfaces.all(::isIgnoredInterfaceSelector),
            )
        },
        onDismissRequest = onDismissRequest,
    ) {
        SettingsSheetContent {
            StringListEditor(
                editorKey = "ignored-interfaces:$show",
                title = stringResource(R.string.settings_ignored_interfaces_input),
                description = stringResource(R.string.settings_ignored_interfaces_summary),
                values = selectedInterfaces,
                onValuesChange = onSelectedInterfacesChange,
                validateInput = { value ->
                    if (isIgnoredInterfaceSelector(value)) null else invalidMessage
                },
                onPendingChange = { editorPending = it },
            )
        }
    }
}

// The xtables limit includes the optional prefix marker. Count UTF-8 bytes, not UTF-16 units.
private const val MaxIgnoredInterfaceSelectorBytes = 15
private const val MaxIgnoredInterfaceSelectors = 64

private fun isIgnoredInterfaceSelector(value: String): Boolean =
    value.isNotEmpty() && value != "." && value != ".." && value != "+" &&
        value.encodeToByteArray().size <= MaxIgnoredInterfaceSelectorBytes &&
        value.none { it <= ' ' || it == '\u007f' || it in "/\"'\\" }

internal fun List<String>.sanitizeIgnoredInterfaceSelectors(): List<String> =
    toTrimmedNonEmptyDistinctList().take(MaxIgnoredInterfaceSelectors)

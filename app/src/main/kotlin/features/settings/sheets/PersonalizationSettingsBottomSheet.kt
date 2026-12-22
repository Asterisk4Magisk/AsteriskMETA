// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.settings.sheets

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.res.stringResource
import app.R
import features.settings.LocalSettingsSearchQuery
import ui.components.AsteriskModalBottomSheet

// Show all controls even when the settings page is filtered by a search.
@Composable
internal fun PersonalizationSettingsBottomSheet(
    show: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    AsteriskModalBottomSheet(
        show = show,
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.settings_personalization),
    ) {
        CompositionLocalProvider(LocalSettingsSearchQuery provides "") {
            SettingsSheetContent(content = content)
        }
    }
}

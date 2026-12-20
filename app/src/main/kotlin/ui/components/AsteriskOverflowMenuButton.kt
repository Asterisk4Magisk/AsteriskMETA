// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import ui.theme.AsteriskShapeTokens
import ui.icons.AsteriskIcons as Icons

internal val OverflowMenuButtonSlotSize = 48.dp

@Composable
internal fun AsteriskOverflowMenuButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    // Keep the menu anchor stable without extending the circular hit area into the slot's corners.
    val configuration = LocalViewConfiguration.current
    val menuConfiguration = remember(configuration) {
        object : ViewConfiguration by configuration {
            override val minimumTouchTargetSize = DpSize.Zero
        }
    }
    CompositionLocalProvider(LocalViewConfiguration provides menuConfiguration) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier
                .size(OverflowMenuButtonSlotSize)
                .wrapContentSize()
                .size(if (compact) 32.dp else 40.dp),
            shape = AsteriskShapeTokens.Pill,
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = contentDescription,
                modifier = Modifier.size(if (compact) 20.dp else 24.dp),
            )
        }
    }
}

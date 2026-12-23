// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ui.theme.ExpressiveShapeRole
import ui.theme.expressiveShape

@Composable
internal fun AsteriskExpressiveCard(
    modifier: Modifier = Modifier,
    role: ExpressiveShapeRole = ExpressiveShapeRole.ContentCard,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    hapticFeedbackEnabled: Boolean = true,
    highlightTrigger: Long? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    selectedContainerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    border: BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val shape = expressiveShape(role)
    val cardModifier = if (onClick == null && onLongClick == null) modifier else modifier.heightIn(min = 48.dp)
    val colors = CardDefaults.cardColors(
        containerColor = if (selected) selectedContainerColor else containerColor,
    )
    // The container ramp is only one or two tones wide in dark and light
    // schemes alike, so selection also gets an explicit outline.
    val resolvedBorder = border ?: if (selected) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
    } else {
        null
    }

    if (onLongClick != null || highlightTrigger != null) {
        val resolvedContainerColor = if (enabled) colors.containerColor else colors.disabledContainerColor
        val resolvedContentColor = if (enabled) colors.contentColor else colors.disabledContentColor
        val clickModifier = when {
            onLongClick != null && onClick != null && enabled -> Modifier.combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = true,
                role = Role.Button,
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick,
                hapticFeedbackEnabled = hapticFeedbackEnabled,
                onClick = onClick,
            )
            onLongClick != null -> {
                val currentOnLongClick = rememberUpdatedState(onLongClick)
                val haptic = if (hapticFeedbackEnabled) LocalHapticFeedback.current else null
                Modifier.asteriskLongPressOnly(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onLongClickLabel = onLongClickLabel,
                    hapticFeedback = haptic,
                    onLongClickState = currentOnLongClick,
                )
            }
            onClick != null -> Modifier.clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            else -> Modifier
        }
        CompositionLocalProvider(LocalContentColor provides resolvedContentColor) {
            Column(
                modifier = cardModifier
                    .clip(shape)
                    .background(color = resolvedContainerColor, shape = shape)
                    .then(clickModifier)
                    .asteriskCardHighlight(highlightTrigger, resolvedContainerColor)
                    .then(if (resolvedBorder != null) Modifier.border(resolvedBorder, shape) else Modifier),
                content = content,
            )
        }
    } else if (onClick == null) {
        Card(
            modifier = cardModifier,
            shape = shape,
            colors = colors,
            border = resolvedBorder,
            content = content,
        )
    } else {
        Card(
            onClick = onClick,
            modifier = cardModifier,
            enabled = enabled,
            shape = shape,
            colors = colors,
            border = resolvedBorder,
            interactionSource = interactionSource,
            content = content,
        )
    }
}

internal fun Modifier.asteriskLongPressOnly(
    interactionSource: MutableInteractionSource,
    indication: Indication?,
    onLongClickLabel: String?,
    hapticFeedback: HapticFeedback?,
    onLongClickState: State<() -> Unit>,
): Modifier = this
    .indication(interactionSource = interactionSource, indication = indication)
    .semantics(mergeDescendants = true) {
        onLongClick(label = onLongClickLabel) {
            onLongClickState.value()
            true
        }
    }
    .pointerInput(interactionSource, hapticFeedback) {
        detectTapGestures(
            onPress = { offset ->
                val press = PressInteraction.Press(offset)
                interactionSource.emit(press)
                var settled = false
                try {
                    val released = tryAwaitRelease()
                    settled = true
                    interactionSource.emit(
                        if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press),
                    )
                } finally {
                    if (!settled) {
                        interactionSource.tryEmit(PressInteraction.Cancel(press))
                    }
                }
            },
            onTap = {},
            onLongPress = {
                hapticFeedback?.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongClickState.value()
            },
        )
    }

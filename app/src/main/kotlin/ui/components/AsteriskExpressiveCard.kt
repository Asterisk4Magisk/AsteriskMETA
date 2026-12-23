// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.coroutines.delay
import ui.theme.ExpressiveShapeRole
import ui.theme.LocalReduceMotion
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
        val highlightModifier = if (highlightTrigger != null) {
            val reducedMotion = LocalReduceMotion.current
            val primaryColor = MaterialTheme.colorScheme.primary
            val isLightSurface = resolvedContainerColor.luminance() > 0.55f
            val palette = remember(primaryColor, isLightSurface) {
                buildMonetIridescentPalette(primaryColor, isLightSurface)
            }
            val silkProgress = rememberMonetDiagonalSilkProgress(
                triggerId = highlightTrigger,
                reducedMotion = reducedMotion,
            )
            Modifier.drawMonetDiagonalSilkHighlight(
                progressState = silkProgress,
                palette = palette,
                reducedMotion = reducedMotion,
            )
        } else {
            Modifier
        }
        CompositionLocalProvider(LocalContentColor provides resolvedContentColor) {
            Column(
                modifier = cardModifier
                    .clip(shape)
                    .background(color = resolvedContainerColor, shape = shape)
                    .then(clickModifier)
                    .then(highlightModifier)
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

private const val MonetSilkDurationMillis = 1_000
private const val MonetSilkOpacity = 0.10f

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

@Composable
private fun rememberMonetDiagonalSilkProgress(
    triggerId: Long,
    reducedMotion: Boolean,
): State<Float> {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(triggerId, reducedMotion) {
        if (triggerId == 0L) {
            progress.snapTo(0f)
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        if (reducedMotion) {
            progress.snapTo(0.5f)
            delay(650L)
            progress.snapTo(0f)
        } else {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = MonetSilkDurationMillis,
                    easing = LinearEasing,
                ),
            )
            progress.snapTo(0f)
        }
    }
    return progress.asState()
}

private fun Modifier.drawMonetDiagonalSilkHighlight(
    progressState: State<Float>,
    palette: List<Color>,
    reducedMotion: Boolean,
): Modifier = drawBehind {
    val currentProgress = progressState.value
    if (currentProgress <= 0f || currentProgress >= 1f || size.width <= 0f || size.height <= 0f) {
        return@drawBehind
    }
    val eased = if (reducedMotion) 0.5f else smoothSilkEase(currentProgress)
    val envelope = if (reducedMotion) 0.85f else silkBreathEnvelope(currentProgress)
    val alpha = MonetSilkOpacity * 1.05f * envelope
    val w = size.width
    val h = size.height
    val cx = (-0.10f + eased * 1.20f) * w
    val cy = (-0.15f + eased * 1.30f) * h

    // Subtle diagonal silk dispersion wash under card text.
    drawSoftSilkBlob(
        center = Offset(cx - w * 0.22f, cy - h * 0.15f),
        radius = (w * 0.85f).coerceAtLeast(1f),
        color = palette[0],
        peakAlpha = alpha * 0.85f,
    )
    drawSoftSilkBlob(
        center = Offset(cx, cy),
        radius = (w * 0.80f).coerceAtLeast(1f),
        color = palette[1],
        peakAlpha = alpha * 0.95f,
    )
    drawSoftSilkBlob(
        center = Offset(cx + w * 0.24f, cy + h * 0.18f),
        radius = (w * 0.78f).coerceAtLeast(1f),
        color = palette[3],
        peakAlpha = alpha * 0.90f,
    )
    drawSoftSilkBlob(
        center = Offset(cx + w * 0.40f, cy + h * 0.28f),
        radius = (w * 0.70f).coerceAtLeast(1f),
        color = palette[4],
        peakAlpha = alpha * 0.65f,
    )
}

private fun DrawScope.drawSoftSilkBlob(
    center: Offset,
    radius: Float,
    color: Color,
    peakAlpha: Float,
) {
    if (peakAlpha <= 0.001f) return
    drawRect(
        brush = Brush.radialGradient(
            0.0f to color.copy(alpha = peakAlpha),
            0.45f to color.copy(alpha = peakAlpha * 0.48f),
            1.0f to color.copy(alpha = 0f),
            center = center,
            radius = radius,
        ),
    )
}

private fun smoothSilkEase(t: Float): Float = if (t < 0.5f) {
    2f * t * t * (1.5f - t)
} else {
    1f - (-2f * t + 2f).toDouble().pow(2.4).toFloat() / 2f
}

private fun silkBreathEnvelope(t: Float): Float {
    if (t <= 0f || t >= 1f) return 0f
    return if (t < 0.32f) {
        sin((t / 0.32f) * PI / 2.0).toFloat()
    } else {
        val u = (t - 0.32f) / 0.68f
        cos(u * PI / 2.0).pow(1.35).toFloat()
    }
}

private fun buildMonetIridescentPalette(primaryColor: Color, isLightSurface: Boolean): List<Color> {
    val baseHue = primaryColor.hueDegrees()
    val sat = if (isLightSurface) 0.72f else 0.78f
    val lig = if (isLightSurface) 0.64f else 0.74f
    return listOf(
        hslToColor(baseHue - 58f, sat, lig),
        hslToColor(baseHue - 22f, sat, lig + 0.04f),
        hslToColor(baseHue + 4f, sat * 0.65f, if (isLightSurface) 0.86f else 0.88f),
        hslToColor(baseHue + 34f, sat, lig + 0.02f),
        hslToColor(baseHue + 68f, sat, lig),
    )
}

private fun Color.hueDegrees(): Float {
    val max = maxOf(red, green, blue)
    val min = minOf(red, green, blue)
    val delta = max - min
    if (delta <= 1e-5f) return 0f
    val raw = when (max) {
        red -> ((green - blue) / delta) + if (green < blue) 6f else 0f
        green -> ((blue - red) / delta) + 2f
        else -> ((red - green) / delta) + 4f
    }
    return (raw * 60f) % 360f
}

private fun hslToColor(hueDegrees: Float, saturation: Float, lightness: Float): Color {
    val h = ((hueDegrees % 360f) + 360f) % 360f
    val s = saturation.coerceIn(0f, 1f)
    val l = lightness.coerceIn(0f, 1f)
    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = l - c / 2f
    val r1: Float
    val g1: Float
    val b1: Float
    when {
        h < 60f -> {
            r1 = c; g1 = x; b1 = 0f
        }
        h < 120f -> {
            r1 = x; g1 = c; b1 = 0f
        }
        h < 180f -> {
            r1 = 0f; g1 = c; b1 = x
        }
        h < 240f -> {
            r1 = 0f; g1 = x; b1 = c
        }
        h < 300f -> {
            r1 = x; g1 = 0f; b1 = c
        }
        else -> {
            r1 = c; g1 = 0f; b1 = x
        }
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = 1f,
    )
}

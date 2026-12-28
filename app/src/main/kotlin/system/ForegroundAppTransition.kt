// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package system

internal const val ForegroundAppLookbackMillis = 10_000L

internal enum class ForegroundEventType {
    Resumed,
    Paused,
    Stopped,
    Barrier,
}

internal data class ForegroundAppEvent(
    val packageName: String,
    val className: String,
    val type: ForegroundEventType,
    val timestampMillis: Long,
)

internal fun resolveForegroundAppTransition(
    events: List<ForegroundAppEvent>,
    panelPackage: String,
    panelClass: String,
    openedAtMillis: Long,
): String? {
    val panelIndex = events.indexOfLast { event ->
        event.packageName == panelPackage &&
            event.className == panelClass &&
            event.type == ForegroundEventType.Resumed &&
            event.timestampMillis >= openedAtMillis - ForegroundAppLookbackMillis
    }
    if (panelIndex < 0) return null

    val panelInterrupted = events.drop(panelIndex + 1).any { event ->
        event.type == ForegroundEventType.Barrier ||
            (event.packageName == panelPackage && event.className == panelClass &&
                event.type != ForegroundEventType.Resumed)
    }
    if (panelInterrupted) return null

    val beforePanel = events.take(panelIndex)
    val pauseIndex = beforePanel.indexOfLast { it.type == ForegroundEventType.Paused }
    if (pauseIndex < 0) return null
    val source = beforePanel[pauseIndex]
    if (source.packageName.isBlank() || source.packageName == panelPackage) return null
    if (events[panelIndex].timestampMillis - source.timestampMillis !in 0..ForegroundAppLookbackMillis) return null

    // A different activity taking the foreground breaks the direct hand-off.
    val handoffInterrupted = beforePanel.drop(pauseIndex + 1).any { event ->
        event.type == ForegroundEventType.Barrier ||
            event.type == ForegroundEventType.Resumed ||
            (event.type == ForegroundEventType.Stopped && event.packageName != source.packageName)
    }
    if (handoffInterrupted) return null
    return source.packageName
}

// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

internal enum class MainDestination(
    val id: String,
) {
    Home("home"),
    Proxies("proxies"),
    Configurations("configurations"),
    Settings("settings"),
    ;

    val index: Int
        get() = ordinal
}

@Stable
internal class MainDestinationState(initialDestination: MainDestination = MainDestination.Home) {
    var current by mutableStateOf(initialDestination)
        private set

    fun select(destination: MainDestination) {
        current = destination
    }
}

internal fun mainDestinationFromSavedValue(value: String): MainDestination = when (value) {
    "Apps", "apps" -> MainDestination.Configurations
    else -> MainDestination.entries.firstOrNull { destination ->
        destination.name == value || destination.id == value
    } ?: MainDestination.Home
}

private val MainDestinationStateSaver = Saver<MainDestinationState, String>(
    save = { it.current.id },
    restore = { MainDestinationState(mainDestinationFromSavedValue(it)) },
)

@Composable
internal fun rememberMainDestinationState(): MainDestinationState = rememberSaveable(
    saver = MainDestinationStateSaver,
) {
    MainDestinationState()
}

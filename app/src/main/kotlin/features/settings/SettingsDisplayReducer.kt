// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.settings

import engine.mihomo.raw.MihomoRawConfigSnapshot

internal enum class SettingsSectionId {
    Apps,
    Privacy,
    Core,
    Advanced,
    Proxy,
    Vpn,
    Tproxy,
    Tun,
    Tun2Socks,
    Bpf2Socks,
    Logs,
    BackupRestore,
    About,
}

internal data class SettingsSearchItem(
    val section: SettingsSectionId,
    val title: String,
    val summary: String = "",
)

internal enum class SettingsSearchFocusStatus {
    Idle,
    Matches,
    NoResults,
}

internal data class SettingsSearchFocusState(
    val status: SettingsSearchFocusStatus,
    val matchCount: Int,
)

internal fun reduceSettingsSearchFocusState(
    query: String,
    matchCount: Int,
): SettingsSearchFocusState = when {
    query.isBlank() -> SettingsSearchFocusState(SettingsSearchFocusStatus.Idle, 0)
    matchCount > 0 -> SettingsSearchFocusState(SettingsSearchFocusStatus.Matches, matchCount)
    else -> SettingsSearchFocusState(SettingsSearchFocusStatus.NoResults, 0)
}

internal data class SettingsRawConfigState(
    val enabled: Boolean,
    val snapshot: MihomoRawConfigSnapshot? = null,
    val parseError: String? = null,
) {
    val showsReadOnlyYamlValues: Boolean
        get() = enabled

    val unavailableReason: String?
        get() = parseError?.takeIf { enabled && snapshot == null }
}

internal fun matchesSettingsQuery(title: String, summary: String, query: String): Boolean {
    val term = query.trim()
    return term.isEmpty() ||
        title.contains(term, ignoreCase = true) ||
        summary.contains(term, ignoreCase = true)
}

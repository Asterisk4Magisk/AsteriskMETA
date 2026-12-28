// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package engine.vpn

import app.AppState
import app.modes.ProxyAppListModeBlacklist
import app.modes.ProxyAppListModeGlobal
import app.modes.ProxyAppListModeWhitelist
import features.proxy.app.model.toProxyAppSelectionKeyOrNull
import utils.toTrimmedNonEmptyDistinctList

internal data class VpnApplicationPolicy(
    val mode: Int = ProxyAppListModeGlobal,
    val packageNames: List<String> = emptyList(),
) {
    // Protect core sockets individually. The app itself stays in the VPN, even for an empty whitelist.
    fun effectivePackageNames(selfPackageName: String): List<String> = when (mode) {
        ProxyAppListModeWhitelist -> (packageNames + selfPackageName).toTrimmedNonEmptyDistinctList()
        ProxyAppListModeBlacklist -> packageNames.toTrimmedNonEmptyDistinctList() - selfPackageName
        else -> emptyList()
    }
}

internal fun AppState.toVpnApplicationPolicy(currentUserId: Int): VpnApplicationPolicy {
    val mode = when (proxyAppListMode) {
        ProxyAppListModeBlacklist,
        ProxyAppListModeWhitelist,
        ProxyAppListModeGlobal -> proxyAppListMode

        else -> ProxyAppListModeGlobal
    }
    if (mode == ProxyAppListModeGlobal) {
        return VpnApplicationPolicy(mode = mode)
    }
    return VpnApplicationPolicy(
        mode = mode,
        packageNames = proxyAppListSelectedApps.toVpnServicePackageNames(currentUserId),
    )
}

private fun List<String>.toVpnServicePackageNames(currentUserId: Int): List<String> {
    return mapNotNull { key ->
        key.toProxyAppSelectionKeyOrNull()
            ?.takeIf { parsed -> parsed.userIdOr(currentUserId) == currentUserId }
            ?.packageName
    }.distinct()
}

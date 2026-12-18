// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.resources

import app.AppState
import engine.mihomo.raw.readRawLocalProxyOptions
import engine.mihomo.selectedMihomoProfileOrNull
import engine.network.ProxyCredentials
import engine.network.toPortOrNull
import engine.proxy.LocalProxyLoopbackAddress
import engine.proxy.LocalProxyOptions
import engine.proxy.availableLocalProxy

internal fun AppState.resourceFileUpdateOptions(): ResourceFileUpdateOptions {
    val rawProfile = selectedMihomoProfileOrNull()?.takeIf { it.disableOverrides }
    if (rawProfile != null) {
        return ResourceFileUpdateOptions(useRunningProxy = proxyRunning, fallbackRawConfigPath = rawProfile.contentPath)
    }
    return ResourceFileUpdateOptions(
        useRunningProxy = proxyRunning,
        fallbackProxyPort = localProxyPort.toPortOrNull(),
        fallbackProxyUsername = localProxyUsername.trim(),
        fallbackProxyPassword = localProxyPassword,
    )
}

internal suspend fun ResourceFileUpdateOptions.resolveResourceProxy(): ProxyCredentials? {
    if (!useRunningProxy) return null
    return availableLocalProxy {
        if (fallbackRawConfigPath != null) return@availableLocalProxy readRawLocalProxyOptions(fallbackRawConfigPath)
        fallbackProxyPort?.let { port ->
            LocalProxyOptions(LocalProxyLoopbackAddress, port, fallbackProxyUsername, fallbackProxyPassword)
        }
    }
}

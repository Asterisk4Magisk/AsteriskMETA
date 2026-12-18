// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.subscription.runtime

import app.AppState
import engine.mihomo.binding.model.FetchProxy
import engine.mihomo.raw.readRawLocalProxyOptions
import engine.mihomo.selectedMihomoProfileOrNull
import engine.network.ProxyCredentials
import engine.proxy.LocalProxyOptions
import engine.proxy.availableLocalProxy
import engine.proxy.toLocalProxyOptions

internal data class AndroidSubscriptionFetchOptions(
    val useRunningProxy: Boolean = false,
    val fallbackProxy: LocalProxyOptions? = null,
    val fallbackRawConfigPath: String? = null,
)

internal fun AppState.toMihomoFetchOptions(useRunningProxy: Boolean): AndroidSubscriptionFetchOptions {
    val rawProfile = selectedMihomoProfileOrNull()?.takeIf { it.disableOverrides }
    return AndroidSubscriptionFetchOptions(
        useRunningProxy = useRunningProxy,
        fallbackProxy = if (rawProfile == null) toLocalProxyOptions() else null,
        fallbackRawConfigPath = rawProfile?.contentPath,
    )
}

internal suspend fun AndroidSubscriptionFetchOptions.toCoreFetchProxy(): FetchProxy? =
    resolveRunningProxy()?.let { proxy ->
        FetchProxy(proxy.host, proxy.port, proxy.username, proxy.password)
    }

internal suspend fun AndroidSubscriptionFetchOptions.resolveRunningProxy(): ProxyCredentials? {
    if (!useRunningProxy) return null
    return availableLocalProxy {
        if (fallbackRawConfigPath != null) readRawLocalProxyOptions(fallbackRawConfigPath) else fallbackProxy
    }
}

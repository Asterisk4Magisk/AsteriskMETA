// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.resources.runtime

import engine.network.NetworkDefaults
import engine.network.ProxyCredentials
import engine.network.toSocksProxy
import engine.network.withProxyAuthenticator
import features.resources.ResourceFileUpdateOptions
import features.resources.resolveResourceProxy
import java.net.HttpURLConnection
import java.net.SocketException
import java.net.URI

internal suspend fun <T> ResourceFileUpdateOptions.withResourceProxy(request: (ProxyCredentials?) -> T): T {
    fun send(proxy: ProxyCredentials?): T {
        if (proxy != null) {
            AndroidResourceFileLogger.info("Resource file update will use local proxy ${proxy.host}:${proxy.port}")
        }
        return proxy.withProxyAuthenticator { request(proxy) }
    }

    val proxy = resolveResourceProxy()
    try {
        return send(proxy)
    } catch (error: SocketException) {
        // The listener may have disappeared between the SOCKS handshake and the GET.
        if (proxy == null) throw error
        val refreshed = resolveResourceProxy()
        if (refreshed == proxy) throw error
        return send(refreshed)
    }
}

internal fun URI.toHttpConnection(
    proxy: ProxyCredentials?,
): HttpURLConnection {
    val connection = if (proxy == null) {
        toURL().openConnection()
    } else {
        toURL().openConnection(proxy.toSocksProxy())
    }
    return (connection as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 60_000
        instanceFollowRedirects = true
        requestMethod = "GET"
        setRequestProperty("User-Agent", NetworkDefaults.PROJECT_HTTP_USER_AGENT)
    }
}

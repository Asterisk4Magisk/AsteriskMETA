// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package engine.network

import java.net.Authenticator
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.util.concurrent.locks.ReentrantLock

internal interface ProxyCredentials {
    val host: String
    val port: Int
    val username: String
    val password: String
}

internal fun ProxyCredentials.toSocksProxy(): Proxy =
    Proxy(Proxy.Type.SOCKS, InetSocketAddress(host, port))

/** All application-owned changes to the process-wide authenticator use this lock. */
internal inline fun <T> ProxyCredentials?.withProxyAuthenticator(
    interruptible: Boolean = false,
    block: () -> T,
): T {
    if (this == null || username.isBlank()) return block()
    if (interruptible) {
        ProxyAuthenticatorLock.lockInterruptibly()
    } else {
        ProxyAuthenticatorLock.lock()
    }
    try {
        Authenticator.setDefault(toAuthenticator())
        return try {
            block()
        } finally {
            Authenticator.setDefault(null)
        }
    } finally {
        ProxyAuthenticatorLock.unlock()
    }
}

private fun ProxyCredentials.toAuthenticator(): Authenticator =
    object : Authenticator() {
        override fun getPasswordAuthentication(): PasswordAuthentication? {
            if (requestingHost != host || requestingPort != port) return null
            return PasswordAuthentication(username, password.toCharArray())
        }
    }

private val ProxyAuthenticatorLock = ReentrantLock()

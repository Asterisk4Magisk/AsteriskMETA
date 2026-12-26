// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package utils

import io.ktor.http.decodeURLQueryComponent
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

internal fun String.decodeUrlComponentPreservingPlus(): String {
    return runCatching {
        decodeURLQueryComponent(plusIsSpace = false)
    }.getOrElse { this }
}

private val HttpStatus = Regex("""(?i)\bHTTP\s+(\d{3})\b""")

internal fun Throwable.isTransientDownloadFailure(): Boolean =
    isTransientConnectionFailure() ||
        HttpStatus.find(message.orEmpty())?.groupValues?.get(1)?.toIntOrNull()?.let(::isRetryableHttpStatus) == true

private fun Throwable.isTransientConnectionFailure(): Boolean =
    this is SocketException || this is SocketTimeoutException || this is UnknownHostException

private fun isRetryableHttpStatus(code: Int): Boolean =
    code == 408 || code == 429 || code in 500..599

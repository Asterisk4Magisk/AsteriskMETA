// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.mihomo

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.StringRes
import app.R
import com.dokar.quickjs.QuickJsException
import com.dokar.quickjs.quickJs
import engine.network.NetworkDefaults
import engine.network.toSocksProxy
import engine.network.withProxyAuthenticator
import features.subscription.runtime.AndroidSubscriptionFetchOptions
import features.subscription.runtime.resolveRunningProxy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URI
import java.net.URISyntaxException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.util.concurrent.atomic.AtomicReference

internal data class MihomoImportedScript(val name: String?, val content: String)

internal class MihomoScriptImportException(
    @StringRes val messageId: Int,
    val messageArgument: Int? = null,
) : Exception()

internal fun validateMihomoScriptImportSize(name: String, content: String, sourceUrl: String? = null) {
    val url = sourceUrl.orEmpty()
    if (content.length.toLong() + name.length + url.length > MaxScriptImportBytes) throw scriptTooLarge()
    val size = try {
        listOf(name, content, url).sumOf { it.encodeToByteArray(throwOnInvalidSequence = true).size }
    } catch (_: CharacterCodingException) {
        throw MihomoScriptImportException(R.string.mihomo_override_script_invalid_encoding)
    }
    if (size > MaxScriptImportBytes) throw scriptTooLarge()
}

internal suspend fun pickMihomoScriptFile(pickFile: suspend () -> Uri?): Uri? {
    return try {
        pickFile()
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        throw MihomoScriptImportException(R.string.mihomo_override_script_picker_failed)
    }
}

internal fun parseMihomoScriptUrl(value: String): URI? {
    val uri = try {
        URI(value.trim())
    } catch (_: URISyntaxException) {
        return null
    }
    return uri.takeIf {
        it.scheme?.lowercase() in setOf("http", "https") &&
            !it.host.isNullOrBlank() && it.port in -1..65535
    }
}

internal suspend fun readMihomoScriptFile(
    resolver: ContentResolver,
    uri: Uri,
    onValidating: () -> Unit,
): MihomoImportedScript {
    val script = runInterruptible(Dispatchers.IO) {
        try {
            val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
                }
            if (displayName != null && !displayName.endsWith(".js", ignoreCase = true)) {
                throw MihomoScriptImportException(R.string.mihomo_override_script_choose_js)
            }
            val input = resolver.openInputStream(uri)
                ?: throw MihomoScriptImportException(R.string.mihomo_override_script_read_failed)
            MihomoImportedScript(scriptNameFromFileName(displayName), input.readScriptText())
        } catch (_: IOException) {
            throw MihomoScriptImportException(R.string.mihomo_override_script_read_failed)
        } catch (_: SecurityException) {
            throw MihomoScriptImportException(R.string.mihomo_override_script_read_failed)
        }
    }
    onValidating()
    validateMihomoImportedScript(script.content)
    return script
}

internal suspend fun downloadMihomoScript(
    uri: URI,
    fetchOptions: AndroidSubscriptionFetchOptions,
    onValidating: () -> Unit,
): MihomoImportedScript {
    val proxy = fetchOptions.resolveRunningProxy()
    val content = supervisorScope {
        val activeConnection = AtomicReference<HttpURLConnection?>()
        val download = async(Dispatchers.IO) {
            try {
                runInterruptible {
                    proxy.withProxyAuthenticator(interruptible = true) {
                        coroutineContext.ensureActive()
                        val route = proxy?.toSocksProxy() ?: Proxy.NO_PROXY
                        val connection = (uri.toURL().openConnection(route) as HttpURLConnection).apply {
                            connectTimeout = 15_000
                            readTimeout = 60_000
                            instanceFollowRedirects = true
                            requestMethod = "GET"
                            setRequestProperty("User-Agent", NetworkDefaults.PROJECT_HTTP_USER_AGENT)
                        }
                        activeConnection.set(connection)
                        try {
                            coroutineContext.ensureActive()
                            val status = connection.responseCode
                            if (status !in 200..299) {
                                throw MihomoScriptImportException(R.string.mihomo_override_script_http_failed, status)
                            }
                            connection.inputStream.readScriptText()
                        } finally {
                            if (activeConnection.compareAndSet(connection, null)) connection.disconnect()
                        }
                    }
                }
            } catch (_: IOException) {
                coroutineContext.ensureActive()
                throw MihomoScriptImportException(R.string.mihomo_override_script_download_failed)
            }
        }
        try {
            download.await()
        } finally {
            // Cancellation resumes await before this scope joins the blocking download.
            activeConnection.getAndSet(null)?.let { connection ->
                withContext(NonCancellable + Dispatchers.IO) { connection.disconnect() }
            }
        }
    }
    onValidating()
    validateMihomoImportedScript(content)
    return MihomoImportedScript(scriptNameFromFileName(uri.path.substringAfterLast('/')), content)
}

private fun scriptNameFromFileName(fileName: String?): String? {
    val name = fileName?.trim() ?: return null
    return (if (name.endsWith(".js", ignoreCase = true)) name.dropLast(3) else name)
        .trim()
        .takeIf(String::isNotEmpty)
}

private fun InputStream.readScriptText(): String {
    return try {
        val output = ByteArrayOutputStream(DEFAULT_BUFFER_SIZE)
        use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var remaining = MaxScriptImportBytes
            while (true) {
                // Read at most one byte past the limit to detect excess input.
                val count = input.read(buffer, 0, minOf(buffer.size, remaining + 1))
                if (count < 0) break
                if (count > remaining) throw scriptTooLarge()
                output.write(buffer, 0, count)
                remaining -= count
            }
        }
        Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(output.toByteArray())).toString().removePrefix("\uFEFF")
    } catch (_: CharacterCodingException) {
        throw MihomoScriptImportException(R.string.mihomo_override_script_invalid_encoding)
    }
}

private fun scriptTooLarge() = MihomoScriptImportException(
    R.string.mihomo_override_script_too_large,
    MaxScriptImportMegabytes,
)

private const val MaxScriptImportMegabytes = 2
// Leave room for the other columns and row overhead in Android's default 2 MiB CursorWindow.
private const val MaxScriptImportBytes = MaxScriptImportMegabytes * 1_000_000

private suspend fun validateMihomoImportedScript(content: String) {
    if (content.isBlank()) throw MihomoScriptImportException(R.string.mihomo_override_script_empty)
    val hasMain = try {
        withContext(Dispatchers.Default) {
            quickJs {
                // Check the entry point in an isolated runtime without running main against a profile.
                evaluationTimeoutMillis = 1_000
                memoryLimit = 32L * 1024 * 1024
                evaluate<Boolean>(
                    code = "$content\n;typeof main === 'function'",
                    filename = "asteriskmeta-profile-override.js",
                )
            }
        }
    } catch (_: QuickJsException) {
        throw MihomoScriptImportException(R.string.mihomo_override_script_invalid_content)
    }
    if (!hasMain) throw MihomoScriptImportException(R.string.mihomo_override_script_missing_main)
}

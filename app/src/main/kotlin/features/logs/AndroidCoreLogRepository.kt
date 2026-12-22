// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.logs

import android.content.Context
import engine.proxy.DiagnosticRedaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

internal object AndroidCoreLogRepository : InMemoryCoreLogRepository() {
    private const val LogTag = "AndroidCoreLogRepository"
    private val restoredPreviousLogs = AtomicBoolean(false)
    private var appContext: Context? = null
    private val fileStore = BoundedLogFileStore(
        file = { appContext?.androidCoreLogErrorFile() },
        logTag = LogTag,
        onFailure = { message, error -> AndroidAppLogger.warn(LogTag, message, error) },
    )

    fun initialize(context: Context) {
        appContext = context.applicationContext
        restorePreviousLogs()
    }

    fun appendPersisted(level: String, message: String, timestampMillis: Long?) {
        // A profile load error can include the private profile path and the failing rule.
        val text = if (message.startsWith("Load ")) DiagnosticRedaction.redact(message) else message
        super.append(level, text, timestampMillis)
        val persistedTime = timestampMillis?.toString() ?: "—"
        fileStore.appendLine("$persistedTime [$level] $text")
    }

    override fun clear() {
        super.clear()
        fileStore.clear()
    }

    override suspend fun refresh() {
        if (appContext == null) return
        val restoredEntries = withContext(Dispatchers.IO) {
            readRestoredEntries()
        }
        replaceEntries(restoredEntries)
    }

    private fun restorePreviousLogs() {
        if (appContext == null) return
        if (!restoredPreviousLogs.compareAndSet(false, true) || entries.value.isNotEmpty()) {
            return
        }

        replaceEntries(readRestoredEntries())
    }

    private fun readRestoredEntries(): List<CoreLogEntry> {
        return restoredCoreLogEntries(
            lines = fileStore.readLastLines(),
            defaultLevel = "error",
        )
    }
}

// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.logs

import android.content.Context
import engine.proxy.DiagnosticRedaction
import engine.root.runtime.rootAsteriskdLogPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

internal object AndroidCoreLogRepository : AndroidMihomoLogRepository(
    logFile = { context -> context.androidMihomoErrorLog() },
    logTag = "AndroidCoreLogRepository",
)

internal object AndroidAsteriskdLogRepository : AndroidMihomoLogRepository(
    logFile = { context ->
        CoreLogFile(
            path = context.rootAsteriskdLogPath(),
            defaultLevel = "info",
        )
    },
    logTag = "AndroidAsteriskdLogRepository",
)

internal abstract class AndroidMihomoLogRepository(
    private val logFile: (Context) -> CoreLogFile,
    private val logTag: String,
) : InMemoryCoreLogRepository() {
    private val restoredPreviousLogs = AtomicBoolean(false)
    private var appContext: Context? = null
    private val fileStore = BoundedLogFileStore(
        file = { appContext?.let(logFile)?.let { File(it.path) } },
        logTag = logTag,
        onFailure = { message, error -> AndroidAppLogger.warn(logTag, message, error) },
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
        val context = appContext ?: return
        val restoredEntries = withContext(Dispatchers.IO) {
            readRestoredEntries(context)
        }
        replaceEntries(restoredEntries)
    }

    private fun restorePreviousLogs() {
        val context = appContext ?: return
        if (!restoredPreviousLogs.compareAndSet(false, true) || entries.value.isNotEmpty()) {
            return
        }

        replaceEntries(readRestoredEntries(context))
    }

    private fun readRestoredEntries(context: Context): List<CoreLogEntry> {
        val file = logFile(context)
        return restoredCoreLogEntries(
            lines = fileStore.readLastLines(),
            defaultLevel = file.defaultLevel,
        )
    }
}

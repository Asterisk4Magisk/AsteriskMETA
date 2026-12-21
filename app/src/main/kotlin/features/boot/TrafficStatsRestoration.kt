// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.boot

import android.content.BroadcastReceiver
import android.content.Context
import app.AppState
import app.AsteriskApplication
import app.modes.isRootRunMode
import engine.mihomo.raw.loadSelectedRawConfig
import engine.mihomo.raw.usesRawMihomoConfig
import engine.proxy.ProxyEngineStatus
import engine.root.publication.refreshRootBootPackagePaths
import engine.stats.MihomoTrafficStatsNotificationService
import engine.stats.MihomoTrafficStatsRuntime
import engine.stats.toMihomoTrafficStatsRuntime
import features.logs.AndroidAppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds

private const val LogTag = "TrafficStatsRestore"
private val restorationLock = Mutex()

/** Boot, updates and ROOT runtime events restore only an existing proxy's notification. */
internal fun BroadcastReceiver.restoreTrafficStats(
    context: Context,
    boot: Boolean = false,
    packageUpdated: Boolean = false,
) {
    val application = context.applicationContext as AsteriskApplication
    val state = application.stateStore.state.value
    // VPN starts restore their notification through the VPN engine, without any ROOT probe.
    if (!state.runMode.isRootRunMode()) return
    if (boot && !state.enableRootBootScript) return
    val pendingResult = goAsync()
    application.appScope.launch(Dispatchers.IO) {
        try {
            val finished = withTimeoutOrNull(8.seconds) {
                restorationLock.withLock {
                    application.restoreRootTrafficStats(packageUpdated)
                }
            }
            if (finished == null) AndroidAppLogger.warn(LogTag, "Traffic notification restore timed out")
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            AndroidAppLogger.warn(LogTag, "Traffic notification restore failed type=${error.javaClass.simpleName}")
        } finally {
            pendingResult.finish()
        }
    }
}

private suspend fun AsteriskApplication.restoreRootTrafficStats(packageUpdated: Boolean) {
    val states = stateStore.state
    restoreRootTrafficStatsNotification(
        currentState = { states.value },
        readStatus = { proxyEngine.readRootStatus(it.runMode) },
        runtimeFor = { snapshot, runMode ->
            val raw = if (snapshot.usesRawMihomoConfig()) loadSelectedRawConfig(snapshot)?.snapshot else null
            snapshot.toMihomoTrafficStatsRuntime(this, runMode, raw)
        },
        reconcile = { MihomoTrafficStatsNotificationService.reconcile(this, it) },
    )
    if (!packageUpdated) return

    // A start or boot script refresh can publish a new configuration while we wait.
    proxyEngine.withLifecycleLock {
        val current = states.value
        if (current.runMode.isRootRunMode() && current.enableRootBootScript) {
            refreshRootBootPackagePaths()
        }
    }
}

internal suspend fun restoreRootTrafficStatsNotification(
    currentState: () -> AppState,
    readStatus: suspend (AppState) -> ProxyEngineStatus,
    runtimeFor: suspend (AppState, Int) -> MihomoTrafficStatsRuntime?,
    reconcile: (MihomoTrafficStatsRuntime?) -> Unit,
) {
    val snapshot = currentState()
    if (!snapshot.runMode.isRootRunMode()) return
    if (!snapshot.enableTrafficStatsNotification) {
        reconcile(null)
        return
    }
    val status = readStatus(snapshot)
    val runtime = if (status.running) runtimeFor(snapshot, status.runMode ?: snapshot.runMode) else null
    // Discard a stale result if the user changed settings during the status request.
    if (currentState() != snapshot) return
    reconcile(runtime)
}

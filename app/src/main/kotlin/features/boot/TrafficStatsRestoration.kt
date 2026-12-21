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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.cancellation.CancellationException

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
    val pending = goAsync()
    restorationScope.launch {
        try {
            val finished = withTimeoutOrNull(8_000L) {
                restorationLock.withLock {
                    restoreRootTrafficStatsNotification(
                        currentState = { application.stateStore.state.value },
                        readStatus = { application.proxyEngine.readRootStatus(it.runMode) },
                        runtimeFor = { snapshot, runMode ->
                            val raw = if (snapshot.usesRawMihomoConfig()) {
                                application.loadSelectedRawConfig(snapshot)?.snapshot
                            } else null
                            snapshot.toMihomoTrafficStatsRuntime(application, runMode, raw)
                        },
                        reconcile = { MihomoTrafficStatsNotificationService.reconcile(application, it) },
                    )
                    if (packageUpdated) {
                        application.proxyEngine.withLifecycleLock {
                            val current = application.stateStore.state.value
                            if (current.runMode.isRootRunMode() && current.enableRootBootScript) {
                                refreshRootBootPackagePaths(application)
                            }
                        }
                    }
                }
                true
            }
            if (finished == null) AndroidAppLogger.warn(LogTag, "Traffic notification restore timed out")
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            AndroidAppLogger.warn(LogTag, "Traffic notification restore failed type=${error.javaClass.simpleName}")
        } finally {
            pending.finish()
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
    // A user may stop or reconfigure the proxy while the read-only status request is pending.
    if (currentState() != snapshot) return
    reconcile(runtime)
}

private val restorationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private val restorationLock = Mutex()
private const val LogTag = "TrafficStatsRestore"

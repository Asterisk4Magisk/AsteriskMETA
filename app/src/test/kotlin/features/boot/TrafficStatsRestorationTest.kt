package features.boot

import app.AppState
import app.modes.RunModeBpf2Socks
import app.modes.RunModeTproxy
import app.modes.RunModeTun
import app.modes.RunModeTun2Socks
import app.modes.RunModeVpnService
import engine.mihomo.MihomoControlConfig
import engine.proxy.ProxyEngineStatus
import engine.root.runtime.model.RootRuntimeMode
import engine.root.runtime.model.RootRuntimeOwner
import engine.root.runtime.model.RootRuntimeSnapshot
import engine.stats.MihomoTrafficStatsRuntime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrafficStatsRestorationTest {
    private val runtime = MihomoTrafficStatsRuntime(MihomoControlConfig(), useBridge = false)

    @Test fun vpnDoesNotProbeRootOrManageNotifications() = runBlocking {
        restoreRootTrafficStatsNotification(
            currentState = { AppState(runMode = RunModeVpnService, enableTrafficStatsNotification = true) },
            readStatus = { error("VPN must not probe ROOT") },
            runtimeFor = { _, _ -> error("VPN has its own startup") },
            reconcile = { error("VPN must stay independent") },
        )
    }

    @Test fun disabledNotificationDoesNotProbeRoot() = runBlocking {
        val reconciled = mutableListOf<MihomoTrafficStatsRuntime?>()
        restoreRootTrafficStatsNotification(
            currentState = { AppState(runMode = RunModeTproxy) },
            readStatus = { error("Disabled notifications need no probe") },
            runtimeFor = { _, _ -> error("Disabled notifications need no runtime") },
            reconcile = { reconciled += it },
        )
        assertEquals(listOf<MihomoTrafficStatsRuntime?>(null), reconciled)
    }

    @Test fun allRootModesRestoreOnlyAfterConfirmedRunning() = runBlocking {
        for (mode in listOf(RunModeTproxy, RunModeTun, RunModeTun2Socks, RunModeBpf2Socks)) {
            for (ipv6 in listOf(false, true)) {
                val state = AppState(runMode = mode, enableTrafficStatsNotification = true, enableIpv6 = ipv6)
                val reconciled = mutableListOf<MihomoTrafficStatsRuntime?>()
                restoreRootTrafficStatsNotification(
                    currentState = { state },
                    readStatus = { ProxyEngineStatus(running = true, runMode = mode) },
                    runtimeFor = { _, actualMode -> assertEquals(mode, actualMode); runtime },
                    reconcile = { reconciled += it },
                )
                assertEquals(listOf(runtime), reconciled)
            }
        }
    }

    @Test fun idleOrStoppedRuntimeRemovesNotification() = runBlocking {
        val state = AppState(runMode = RunModeTproxy, enableTrafficStatsNotification = true)
        val reconciled = mutableListOf<MihomoTrafficStatsRuntime?>()
        restoreRootTrafficStatsNotification(
            currentState = { state },
            readStatus = { ProxyEngineStatus(running = false) },
            runtimeFor = { _, _ -> error("Must not restore a stopped proxy") },
            reconcile = { reconciled += it },
        )
        assertEquals(listOf<MihomoTrafficStatsRuntime?>(null), reconciled)
    }

    @Test fun changesDuringStatusReadCancelRestoration() = runBlocking {
        var state = AppState(runMode = RunModeTproxy, enableTrafficStatsNotification = true)
        val reconciled = mutableListOf<MihomoTrafficStatsRuntime?>()
        restoreRootTrafficStatsNotification(
            currentState = { state },
            readStatus = {
                state = state.copy(enableTrafficStatsNotification = false)
                ProxyEngineStatus(running = true)
            },
            runtimeFor = { _, _ -> runtime },
            reconcile = { reconciled += it },
        )
        assertTrue(reconciled.isEmpty())
    }

    @Test fun runtimeModeComesFromLiveStatus() = runBlocking {
        val state = AppState(runMode = RunModeTproxy, enableTrafficStatsNotification = true)
        restoreRootTrafficStatsNotification(
            currentState = { state },
            readStatus = { ProxyEngineStatus(running = true, runMode = RunModeBpf2Socks) },
            runtimeFor = { _, mode -> assertEquals(RunModeBpf2Socks, mode); runtime },
            reconcile = { assertEquals(runtime, it) },
        )
    }

    @Test fun foreignOwnerCannotRestoreOurNotification() = runBlocking {
        val state = AppState(runMode = RunModeTproxy, enableTrafficStatsNotification = true)
        val reconciled = mutableListOf<MihomoTrafficStatsRuntime?>()
        restoreRootTrafficStatsNotification(
            currentState = { state },
            readStatus = {
                ProxyEngineStatus.fromRootSnapshot(
                    RootRuntimeOwner.AsteriskMeta, RunModeTproxy,
                    RootRuntimeSnapshot(RootRuntimeOwner.AsteriskBox, RootRuntimeMode.Tproxy, running = true),
                )
            },
            runtimeFor = { _, _ -> error("Must not attach to another application's core") },
            reconcile = { reconciled += it },
        )
        assertEquals(listOf<MihomoTrafficStatsRuntime?>(null), reconciled)
    }

    @Test fun missingRawControllerDoesNotInventRuntime() = runBlocking {
        val state = AppState(runMode = RunModeTproxy, enableTrafficStatsNotification = true)
        val reconciled = mutableListOf<MihomoTrafficStatsRuntime?>()
        restoreRootTrafficStatsNotification(
            currentState = { state },
            readStatus = { ProxyEngineStatus(running = true) },
            runtimeFor = { _, _ -> null },
            reconcile = { reconciled += it },
        )
        assertEquals(listOf<MihomoTrafficStatsRuntime?>(null), reconciled)
    }
}

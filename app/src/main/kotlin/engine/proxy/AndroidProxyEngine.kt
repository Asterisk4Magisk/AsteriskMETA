// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package engine.proxy

import android.content.Context
import app.modes.RunModeVpnService
import app.modes.isRootRunMode
import engine.proxy.mode.AndroidModeProxyEngine
import engine.root.RootModeEngine
import engine.root.runtime.model.RootRuntimeMode
import engine.root.runtime.model.RootRuntimeOwner
import engine.stats.MihomoTrafficStatsNotificationService
import engine.stats.toMihomoTrafficStatsRuntime
import engine.mihomo.MihomoProfileFactory
import engine.mihomo.mihomoControlConfig
import engine.mihomo.requireUsableMihomoProfile
import engine.mihomo.selectedMihomoProfileOrNull
import engine.mihomo.runtime.CoreRestartRequiredException
import engine.mihomo.runtime.MihomoConfigRejectedException
import engine.mihomo.runtime.MihomoControlClient
import engine.mihomo.raw.prepareRawProfile
import engine.mihomo.raw.usesRawMihomoConfig
import engine.root.dns.withRootDnsMutation
import engine.root.publication.publishRootProviderUpdates
import engine.vpn.AndroidMihomoRuntime
import engine.vpn.AsteriskVpnService
import engine.vpn.VpnMihomoEngine
import features.logs.AndroidAppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import system.AndroidRootShellGateway
import features.resources.runtime.mihomoResourceFilesDir
import features.resources.runtime.skipsBundledCoreConfigCheck
import utils.writeAtomically
import java.io.File

/**
 * Process-wide proxy engine shared by the UI, quick settings tile and broadcast control so
 * that every lifecycle operation is serialized by one mutex. VPN permission handling is
 * caller specific and is therefore supplied per start or restart request.
 */
internal class AndroidProxyEngine(
    context: Context,
    rootAccess: AndroidRootShellGateway,
    private val appScope: CoroutineScope,
) : ProxyLifecycleLock {
    private val appContext = context.applicationContext
    private var requestVpnPermission: VpnPermissionRequester = DenyVpnPermission
    private val vpnMihomoEngine = VpnMihomoEngine(
        context = appContext,
        requestVpnPermission = { intent -> requestVpnPermission(intent) },
    )
    private val rootEngines = RootModeEngine.createAll(appContext, rootAccess)
    private val rootEnginesByRunMode = rootEngines.associateBy(RootModeEngine::runMode)
    private val operationMutex = Mutex()
    private val mutableRootStatusWatchGeneration = MutableStateFlow(0L)
    private var activeEngine: AndroidModeProxyEngine? = null
    internal val rootStatusWatchGeneration: StateFlow<Long> =
        mutableRootStatusWatchGeneration.asStateFlow()

    suspend fun start(
        request: ProxyEngineStartRequest,
        requestVpnPermission: VpnPermissionRequester = DenyVpnPermission,
    ): ProxyEngineStatus = operationMutex.withLock {
        withVpnPermissionRequester(requestVpnPermission) {
            startUnlocked(request)
        }
    }

    suspend fun stop(preferredRunMode: Int? = null): ProxyEngineStatus = operationMutex.withLock {
        stopUnlocked(preferredRunMode)
    }

    suspend fun stopCurrentRunMode(runMode: Int): ProxyEngineStatus = operationMutex.withLock {
        stopRunModeUnlocked(runMode, shutdown = false)
    }

    suspend fun shutdownCurrentRunMode(runMode: Int): ProxyEngineStatus = operationMutex.withLock {
        stopRunModeUnlocked(runMode, shutdown = true)
    }

    // Never carry a ROOT engine or its local proxy into VPN, even if ROOT access was lost.
    internal suspend fun leaveRootForVpn(runMode: Int, shutdown: Boolean) {
        operationMutex.withLock {
            try {
                if (shutdown) rootEnginesByRunMode.getValue(runMode).shutdown()
            } finally {
                if (activeEngine is RootModeEngine) activeEngine = null
                LocalProxyRuntime.clear()
                MihomoTrafficStatsNotificationService.reconcile(appContext, null)
            }
        }
    }

    override suspend fun <T> withLifecycleLock(action: suspend () -> T): T =
        operationMutex.withLock { action() }

    suspend fun <T> changeRootCore(
        runMode: Int,
        onRootStopped: () -> Unit,
        action: suspend () -> T,
    ): T = operationMutex.withLock {
        // A resident supervisor also retains the old executable path. Republish on next start.
        if (runMode in rootEnginesByRunMode) {
            stopRunModeUnlocked(runMode, shutdown = true)
            onRootStopped()
        }
        action()
    }

    /** The supervised fallback must still own a running core in the requested ROOT mode. */
    suspend fun restart(request: ProxyEngineStartRequest): ProxyEngineStatus = operationMutex.withLock {
        val engine = rootEnginesByRunMode.getValue(request.appState.runMode)
        val status = engine.status()
        if (!status.running) return@withLock status
        activeEngine = engine
        restartForProfileUnlocked(request, DenyVpnPermission)
    }

    /**
     * Applies a changed profile to the running core without restarting anything: the profile is
     * compiled with the ports the core already runs on, written to a candidate file next to the
     * runtime `config.yaml` and loaded through the core's control API. Only after the core
     * accepted it does the same content become the runtime file, so a refused profile leaves both
     * the core and the file as they were. The TUN, the VpnService, the supervisor, the routing
     * and the firewall are not touched.
     *
     * Everything runs under [operationMutex] against the live status, so a stop from the tile or
     * a broadcast is never undone. A failure surfaces as a [ProfileApplyException] and does not
     * restart the service; the one exception is a core that names startup-only settings it cannot
     * change in place, which takes the supervised restart.
     *
     * A raw profile also configures the VpnService and the supervisor, so it keeps the restart.
     *
     * In VPN mode only the VPN engine and the unix controller are used: no ROOT status probe,
     * shell, daemon request or publication.
     */
    suspend fun applyProfile(
        state: app.AppState,
        requestVpnPermission: VpnPermissionRequester,
        restart: Boolean,
    ): ProxyEngineStatus? = operationMutex.withLock {
        val engine = state.runMode.engine()
        if (engine === vpnMihomoEngine && activeEngine is RootModeEngine) return@withLock null
        // ROOT status is scoped to both the owner and the requested mode. A stale
        // proxyRunning flag must never restart a stopped or replaced service.
        val status = engine.statusForApply() ?: return@withLock null
        if (!status.running || status.runMode != state.runMode) return@withLock null
        activeEngine = engine
        state.requireUsableMihomoProfile()
        val appState = state.copy(proxyRunning = true)
        if (restart || appState.usesRawMihomoConfig()) {
            return@withLock restartForProfileUnlocked(ProxyEngineStartRequest(appState), requestVpnPermission)
        }
        try {
            hotReloadManagedProfile(appState)
        } catch (error: CoreRestartRequiredException) {
            AndroidAppLogger.info(
                LogTag,
                "Profile reload needs a restart for startup-only settings: ${error.fields.joinToString(",")}",
            )
            return@withLock restartForProfileUnlocked(ProxyEngineStartRequest(appState), requestVpnPermission)
        }
        refreshProviderUsageAfterActivation(appState)
        status.copy(appState = appState)
    }

    private suspend fun restartForProfileUnlocked(
        request: ProxyEngineStartRequest,
        requestVpnPermission: VpnPermissionRequester,
    ): ProxyEngineStatus {
        val status = withVpnPermissionRequester(requestVpnPermission) {
            startUnlocked(request, explicitRestart = true)
        }
        if (request.appState.runMode in rootEnginesByRunMode) {
            mutableRootStatusWatchGeneration.update { generation -> generation + 1L }
        }
        return status
    }

    private suspend fun hotReloadManagedProfile(appState: app.AppState) = withContext(Dispatchers.IO) {
        val isVpn = appState.runMode == RunModeVpnService
        val dataDir = appContext.mihomoResourceFilesDir()
        // The candidate stays in the data directory so relative provider paths resolve as they
        // do for `config.yaml`, and the core's safe-path check accepts it.
        val candidate = File(dataDir, "$ProfileCandidatePrefix${java.util.UUID.randomUUID()}$ProfileCandidateSuffix")
        try {
            val profileBytes = try {
                dataDir.deleteStaleProfileCandidates()
                val bytes = MihomoProfileFactory.prepareProfile(appContext, appState).bytes
                writeAtomically(candidate) { output -> output.write(bytes) }
                // Publication only adds provider files the new profile may name; it never
                // replaces the directory the running core reads.
                if (!isVpn) appContext.publishRootProviderUpdates()
                bytes
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                throw ProfileApplyException(ProfileApplyFailure.NotPrepared, error)
            }

            val control = appState.mihomoControlConfig(appContext, appState.runMode)
            var requestSent = false
            val reload: suspend () -> Throwable? = {
                // A core that answered without applying is a result, not a failure of the
                // mutation around it: ROOT DNS enhancement must be resumed for it, not aborted.
                try {
                    requestSent = true
                    MihomoControlClient().reloadProfile(control, candidate.absolutePath, reloadLocally = false)
                    null
                } catch (error: MihomoConfigRejectedException) {
                    error
                } catch (error: CoreRestartRequiredException) {
                    error
                }
            }
            val refused = try {
                if (isVpn) {
                    AsteriskVpnService.updateAgeSecretKey(appContext, appState.selectedMihomoProfileOrNull()?.ageSecretKey)
                    reload()
                } else {
                    appContext.withRootDnsMutation(appState) { reload() }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                // Once sent, the request may have been applied before the answer was lost. Sending
                // it again or restarting would apply a second time, so the outcome is left to the
                // status. A core that could not be reached at all was not asked.
                val asked = requestSent && generateSequence(error) { it.cause }.none { it is java.net.ConnectException }
                throw ProfileApplyException(
                    if (asked) ProfileApplyFailure.Unconfirmed else ProfileApplyFailure.NotPrepared,
                    error,
                )
            }
            when (refused) {
                null -> Unit
                is CoreRestartRequiredException -> throw refused
                else -> throw ProfileApplyException(ProfileApplyFailure.Rejected, refused)
            }

            try {
                // The bytes the core accepted, not a second compile: a script may not be pure.
                writeAtomically(File(dataDir, "config.yaml")) { output -> output.write(profileBytes) }
            } catch (error: Throwable) {
                throw ProfileApplyException(ProfileApplyFailure.RuntimeFileNotSaved, error)
            }
        } finally {
            candidate.delete()
        }
    }

    private suspend fun <T> withVpnPermissionRequester(
        requester: VpnPermissionRequester,
        block: suspend () -> T,
    ): T {
        requestVpnPermission = requester
        return try {
            block()
        } finally {
            requestVpnPermission = DenyVpnPermission
        }
    }

    suspend fun reconfigureServiceControl(nextState: app.AppState): app.AppState {
        val appliedState = operationMutex.withLock {
            val rootEngine = rootEnginesByRunMode[nextState.runMode] ?: return@withLock nextState
            val request = ProxyEngineStartRequest(nextState).prepareRawProfile(appContext)
                .prepareManagedProfile(appContext, verifyAvailability = false)
            val wasRunning = withContext(Dispatchers.Default) {
                AndroidMihomoRuntime.releaseStandby()
                rootEngine.reconfigureServiceControl(request)
            }
            activeEngine = rootEngine.takeIf { wasRunning }
            request.appState.copy(proxyRunning = wasRunning)
        }
        mutableRootStatusWatchGeneration.update { generation -> generation + 1L }
        return appliedState
    }

    suspend fun status(
        preferredRunMode: Int? = null,
        appState: app.AppState? = null,
    ): ProxyEngineStatus = operationMutex.withLock {
        statusUnlocked(preferredRunMode, appState)
    }

    suspend fun isRunning(runMode: Int): Boolean? = operationMutex.withLock {
        runMode.engine().statusForApply()?.running
    }

    private suspend fun AndroidModeProxyEngine.statusForApply(): ProxyEngineStatus? = try {
        status()
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        AndroidAppLogger.warn(LogTag, "Failed to read proxy status", error)
        null
    }

    /** Reads ROOT status without adopting the engine or starting runtime monitors. */
    internal suspend fun readRootStatus(runMode: Int): ProxyEngineStatus = operationMutex.withLock {
        normalizeRootRuntimeStatus(rootEnginesByRunMode.getValue(runMode).readStatus(), ::rootRunMode)
    }

    internal fun observeRootStatus(runMode: Int): Flow<ProxyEngineStatus> {
        val engine = rootEnginesByRunMode[runMode] ?: return emptyFlow()
        return engine.observeStatus().map { status ->
            normalizeRootRuntimeStatus(status, ::rootRunMode)
        }
    }

    private suspend fun startUnlocked(
        request: ProxyEngineStartRequest,
        explicitRestart: Boolean = false,
    ): ProxyEngineStatus = withContext(Dispatchers.Default) {
        val nextEngine = request.appState.runMode.engine()
        // Only leaveRootForVpn may release a ROOT owner on a transition to VPN.
        check(nextEngine !== vpnMihomoEngine || activeEngine !is RootModeEngine) {
            "Cannot start VPN before leaving ROOT mode"
        }
        val validatedRequest = request.prepareRawProfile(appContext)
        val switching = activeEngine?.let { it !== nextEngine } == true
        // Reuse a live engine before resolving ports that it may already own.
        if (!explicitRestart && !switching) {
            nextEngine.resumeIfRunning(validatedRequest)?.let { status ->
                activeEngine = nextEngine
                MihomoTrafficStatsNotificationService.reconcile(
                    appContext,
                    validatedRequest.appState.toMihomoTrafficStatsRuntime(
                        context = appContext,
                        runMode = status.runMode ?: validatedRequest.appState.runMode,
                        rawConfig = validatedRequest.rawConfig,
                    ),
                )
                return@withContext status.copy(appState = request.appState)
            }
        }
        // Resolve runtime ports, build, and validate the exact final profile before
        // notifications, engine replacement, VPN permission, Root commands, or routing changes.
        // A known active engine may still hold the controller port until it is replaced below.
        val ownRuntimeMayHoldPorts = activeEngine != null
        val resolvedRequest = validatedRequest.prepareManagedProfile(appContext, !ownRuntimeMayHoldPorts)
        MihomoTrafficStatsNotificationService.reconcile(appContext, null)
        val currentEngine = findEngineToStop(resolvedRequest.appState.runMode)
        val rootToRootRestart = explicitRestart &&
            currentEngine is RootModeEngine && nextEngine is RootModeEngine
        if (currentEngine != null && currentEngine !== nextEngine && !rootToRootRestart) {
            if (currentEngine is RootModeEngine) currentEngine.shutdown() else currentEngine.stop()
        }
        if (nextEngine is RootModeEngine) {
            AndroidMihomoRuntime.releaseStandby()
        }
        activeEngine = nextEngine
        try {
            // During a mode switch the previous owner must stop before ROOT preflight.
            val resumed = if (switching && !explicitRestart && nextEngine is RootModeEngine) {
                nextEngine.resumeIfRunning(resolvedRequest)
            } else null
            val status = (resumed ?: nextEngine.start(resolvedRequest, explicitRestart))
                .copy(
                    appState = if (request.appState.usesRawMihomoConfig()) {
                        request.appState
                    } else {
                        resolvedRequest.appState
                    },
                )
            val runtime = if (status.running) {
                resolvedRequest.appState.toMihomoTrafficStatsRuntime(
                    context = appContext,
                    runMode = status.runMode ?: resolvedRequest.appState.runMode,
                    rawConfig = resolvedRequest.rawConfig,
                )
            } else {
                null
            }
            MihomoTrafficStatsNotificationService.reconcile(appContext, runtime)
            if (status.running) refreshProviderUsageAfterActivation(resolvedRequest.appState)
            status
        } catch (error: Throwable) {
            MihomoTrafficStatsNotificationService.reconcile(appContext, null)
            throw error
        }
    }

    private fun refreshProviderUsageAfterActivation(appState: app.AppState) {
        if (!appState.runMode.isRootRunMode() || appState.usesRawMihomoConfig()) return
        appScope.launch(Dispatchers.IO) {
            try {
                // Only a custom ROOT executable may lack the bundled core's usage cache.
                if (!appContext.skipsBundledCoreConfigCheck(appState.runMode)) return@launch
                appContext.withRootDnsMutation(appState.copy(proxyRunning = true)) {
                    MihomoControlClient().updateHttpProxyProviders(
                        config = appState.mihomoControlConfig(appContext),
                        useBridge = false,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                AndroidAppLogger.warn(LogTag, "Failed to refresh provider usage after activation", error)
            }
        }
    }

    private suspend fun stopUnlocked(preferredRunMode: Int? = null): ProxyEngineStatus = withContext(Dispatchers.Default) {
        if (preferredRunMode == RunModeVpnService && activeEngine is RootModeEngine) {
            return@withContext vpnMihomoEngine.stop()
        }
        val engine = findEngineToStop(preferredRunMode)
        val stoppedMode = engine?.runMode
        engine?.stop()
        activeEngine = null
        MihomoTrafficStatsNotificationService.reconcile(appContext, null)
        ProxyEngineStatus(running = false, runMode = stoppedMode)
    }

    private suspend fun stopRunModeUnlocked(runMode: Int, shutdown: Boolean): ProxyEngineStatus =
        withContext(Dispatchers.Default) {
            val engine = runMode.engine()
            if (engine === vpnMihomoEngine && activeEngine is RootModeEngine) {
                return@withContext engine.stop()
            }

            suspend fun stop(target: AndroidModeProxyEngine): ProxyEngineStatus =
                if (shutdown && target is RootModeEngine) target.shutdown() else target.stop()

            val active = activeEngine
            if (active != null && active !== engine) stop(active)
            val status = stop(engine)
            activeEngine = null
            MihomoTrafficStatsNotificationService.reconcile(appContext, null)
            status
        }

    private suspend fun findEngineToStop(preferredRunMode: Int?): AndroidModeProxyEngine? {
        activeEngine?.let { return it }
        if (preferredRunMode == RunModeVpnService) return vpnMihomoEngine.takeIf { it.status().running }
        // All ROOT modes share one supervisor. Keep this snapshot local to the lookup.
        val snapshot = rootEngines.first().readStatus().rootSnapshot
        if (snapshot?.owner != RootRuntimeOwner.AsteriskMeta) {
            return vpnMihomoEngine.takeIf { it.status().running }
        }
        preferredRunMode?.let(rootEnginesByRunMode::get)?.let { return it }
        // With no preferred mode, a live VPN takes precedence over an idle monitor.
        if (!snapshot.running && vpnMihomoEngine.status().running) {
            return vpnMihomoEngine
        }
        return rootRunMode(snapshot.mode)?.let(rootEnginesByRunMode::get) ?: rootEngines.first()
    }

    private suspend fun statusUnlocked(
        preferredRunMode: Int? = null,
        appState: app.AppState? = null,
    ): ProxyEngineStatus = withContext(Dispatchers.Default) {
        if (preferredRunMode == RunModeVpnService) {
            val status = vpnMihomoEngine.status()
            // A stale VPN request must neither query nor displace the current ROOT owner.
            if (activeEngine is RootModeEngine) return@withContext status
            activeEngine = vpnMihomoEngine.takeIf { status.running }
            return@withContext status.withTrafficStatsReconciled(appState)
        }
        var rootStatus: ProxyEngineStatus? = null

        suspend fun probeRoot(engine: RootModeEngine): ProxyEngineStatus {
            rootStatus?.let { return it }
            return normalizeRootRuntimeStatus(engine.status(), ::rootRunMode).also { rootStatus = it }
        }

        fun accept(status: ProxyEngineStatus, source: AndroidModeProxyEngine): ProxyEngineStatus {
            activeEngine = status.runMode?.let(rootEnginesByRunMode::get) ?: source
            return status.withTrafficStatsReconciled(appState)
        }

        val active = activeEngine
        val activeStatus = when (active) {
            is RootModeEngine -> probeRoot(active)
            else -> active?.status()
        }
        if (activeStatus?.running == true) {
            return@withContext accept(activeStatus, checkNotNull(active))
        }

        var fallbackStatus = activeStatus
        preferredRunMode?.engine()?.let { preferredEngine ->
            val preferredStatus = if (preferredEngine is RootModeEngine) {
                probeRoot(preferredEngine)
            } else {
                preferredEngine.status()
            }
            if (preferredStatus.running) {
                return@withContext accept(preferredStatus, preferredEngine)
            }
            if (preferredStatus.rootSnapshot != null || fallbackStatus?.rootSnapshot == null) {
                fallbackStatus = preferredStatus
            }
        }

        if (rootStatus == null) {
            val probeEngine = rootEngines.first()
            val status = probeRoot(probeEngine)
            if (status.running) return@withContext accept(status, probeEngine)
            if (status.rootSnapshot != null && fallbackStatus?.rootSnapshot == null) {
                fallbackStatus = status
            }
        }

        if (active !== vpnMihomoEngine) {
            val status = vpnMihomoEngine.status()
            if (status.running) return@withContext accept(status, vpnMihomoEngine)
        }

        activeEngine = null
        (fallbackStatus ?: ProxyEngineStatus(running = false, runMode = preferredRunMode))
            .withTrafficStatsReconciled(appState)
    }

    private fun rootRunMode(mode: RootRuntimeMode): Int? = rootEngines
        .firstOrNull { engine -> engine.daemonMode.wireValue == mode.wireValue }
        ?.runMode

    private fun Int.engine(): AndroidModeProxyEngine {
        return rootEnginesByRunMode[this] ?: vpnMihomoEngine
    }

    /**
     * Status reads only stop the traffic stats service. They must not start it: entry points
     * such as the quick settings tile read the status right before a stop request, and the
     * visible UI restores the notification through TrafficStatsNotificationSynchronizer.
     */
    private fun ProxyEngineStatus.withTrafficStatsReconciled(appState: app.AppState?): ProxyEngineStatus {
        if (!running || appState?.enableTrafficStatsNotification == false) {
            MihomoTrafficStatsNotificationService.reconcile(appContext, null)
        }
        return this
    }
}

internal fun normalizeRootRuntimeStatus(
    probed: ProxyEngineStatus,
    runModeFor: (RootRuntimeMode) -> Int?,
): ProxyEngineStatus {
    val snapshot = probed.rootSnapshot ?: return probed
    val activeRunMode = runModeFor(snapshot.mode) ?: probed.runMode ?: return probed
    return ProxyEngineStatus.fromRootSnapshot(
        localOwner = RootRuntimeOwner.AsteriskMeta,
        runMode = activeRunMode,
        snapshot = snapshot,
    )
}

private const val LogTag = "AndroidProxyEngine"
private const val ProfileCandidatePrefix = "config.apply-"
private const val ProfileCandidateSuffix = ".yaml"

/** Candidates are deleted when their reload ends; these are from a process that died first. */
private fun File.deleteStaleProfileCandidates() {
    listFiles { file ->
        file.isFile && file.name.startsWith(ProfileCandidatePrefix) && file.name.endsWith(ProfileCandidateSuffix)
    }?.forEach(File::delete)
}

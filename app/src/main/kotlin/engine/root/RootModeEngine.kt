// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package engine.root

import android.content.Context
import app.R
import engine.mihomo.BundledCore
import engine.mihomo.BundledCoreMarker
import engine.mihomo.CoreCapabilitiesStore
import engine.proxy.LocalProxyRuntime
import engine.proxy.ProxyEngineStartRequest
import engine.proxy.ProxyEngineStatus
import engine.proxy.ProxyStartRequirementException
import engine.proxy.ReportedProxyStartException
import engine.proxy.mode.AndroidModeProxyEngine
import engine.root.config.prepareRootConfigBuildContext
import engine.root.config.RootModeStartConfig
import engine.root.config.RootBpf2SocksDefaultBridgePort as ConfigRootBpf2SocksDefaultBridgePort
import engine.root.mode.RootModeCatalog
import engine.root.mode.RootModeDefinition
import engine.root.mode.DefaultTproxyPort as ModeDefaultTproxyPort
import engine.root.mode.DefaultTun2SocksProxyPort as ModeDefaultTun2SocksProxyPort
import engine.root.publication.rootRuntimeLayout
import engine.root.runtime.RootFailureWatcher
import engine.root.runtime.RootFailureAnalyzer
import engine.root.runtime.RootFailureReport
import engine.root.runtime.RootPrivateDnsException
import engine.root.runtime.RootRuntimeBusyException
import engine.root.runtime.RootRuntimeConflictException
import engine.root.runtime.RootSupervisorController
import engine.root.runtime.boundSnapshot
import engine.root.runtime.toStableProxyEngineStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlin.coroutines.cancellation.CancellationException
import system.RootShellGateway

internal class RootModeEngine(
    private val context: Context,
    private val rootAccess: RootShellGateway,
    private val definition: RootModeDefinition,
) : AndroidModeProxyEngine {
    private val controller = RootSupervisorController(context, rootAccess)

    internal val daemonMode: engine.root.daemon.config.AsteriskdMode
        get() = definition.daemonMode

    override val runMode: Int
        get() = definition.runMode

    override suspend fun start(request: ProxyEngineStartRequest): ProxyEngineStatus {
        return start(request, explicitRestart = false, resumeAlreadyChecked = false)
    }

    suspend fun startAfterResumeCheck(request: ProxyEngineStartRequest): ProxyEngineStatus {
        return start(request, explicitRestart = false, resumeAlreadyChecked = true)
    }

    suspend fun restart(request: ProxyEngineStartRequest): ProxyEngineStatus {
        return start(request, explicitRestart = true, resumeAlreadyChecked = false)
    }

    suspend fun resumeIfRunning(request: ProxyEngineStartRequest): ProxyEngineStatus? {
        if (!currentCoreSupportsThisMode() || BundledCoreMarker.needsRepublish(context)) return null
        if (!rootAccess.hasRootAccess()) throw ProxyStartRequirementException(context, definition.rootRequiredErrorResId)
        controller.preflightStart(definition.daemonMode, explicitRestart = false) ?: return null
        val restored = buildLocalProxyOptions(request)
        val confirmed = controller.preflightStart(definition.daemonMode, explicitRestart = false) ?: return null
        restored?.let(LocalProxyRuntime::update) ?: LocalProxyRuntime.clear()
        return controller.proxyStatus(confirmed, runMode, definition.daemonMode)
    }

    private suspend fun start(
        request: ProxyEngineStartRequest,
        explicitRestart: Boolean,
        resumeAlreadyChecked: Boolean,
    ): ProxyEngineStatus {
        if (!resumeAlreadyChecked && !rootAccess.hasRootAccess()) {
            throw ProxyStartRequirementException(context, definition.rootRequiredErrorResId)
        }
        if (!currentCoreSupportsThisMode()) {
            if (rootAccess.hasRootAccess() && controller.ownsRuntime()) {
                controller.shutdownOwn()
            }
            throw ProxyStartRequirementException(context, R.string.error_root_tun_unsupported, BundledCore.displayName)
        }
        val republish = BundledCoreMarker.needsRepublish(context)
        val restart = explicitRestart || republish
        if (!restart) {
            if (!resumeAlreadyChecked) resumeIfRunning(request)?.let { return it }
        } else {
            controller.preflightStart(definition.daemonMode, explicitRestart = true)
        }

        LocalProxyRuntime.clear()
        val rootContext = context.prepareRootConfigBuildContext(request)
        val config = definition.buildConfig(rootContext)
        require(config.asteriskdConfig.mode == definition.daemonMode)
        return runCatching {
            val snapshot = if (restart) {
                controller.restart(config.root, config.asteriskdConfig)
            } else {
                controller.start(config.root, config.asteriskdConfig)
            }
            controller.requireRunning(snapshot, definition.daemonMode)
            BundledCoreMarker.record(context)
            config.localProxyOptions?.let(LocalProxyRuntime::update) ?: LocalProxyRuntime.clear()
            controller.proxyStatus(snapshot, runMode, definition.daemonMode)
        }.onFailure {
            LocalProxyRuntime.clear()
        }.getOrElse { error ->
            if (error is CancellationException) throw error
            if (error is RootRuntimeConflictException || error is RootRuntimeBusyException) throw error
            // Diagnostics are best effort; keep the original startup failure as the cause.
            // Preserve the original cause even when diagnostic collection fails.
            val occurredAt = System.currentTimeMillis()
            val attempt = RootFailureWatcher.currentAttempt()
            if (error is RootPrivateDnsException) {
                if (RootFailureWatcher.claimTip(attempt)) throw error
                throw ReportedProxyStartException(error.message.orEmpty(), error)
            }
            val explanation = RootFailureAnalyzer.analyze(runMode, error, occurredAt)
            val report = try {
                RootFailureReport.build(context, rootAccess, context.rootRuntimeLayout(), occurredAt)
            } catch (diagnosticError: Exception) {
                if (diagnosticError is CancellationException) throw diagnosticError
                null
            }
            RootFailureWatcher.publish(
                if (report == null) explanation else explanation.copy(
                    deviceInfo = report.deviceInfo,
                    serviceLog = report.serviceLog,
                ),
                expectedAttempt = attempt,
            )
            throw ReportedProxyStartException(
                context.getString(definition.startFailedErrorResId, error.message.orEmpty()),
                error,
            )
        }
    }

    private fun buildLocalProxyOptions(request: ProxyEngineStartRequest) =
        LocalProxyRuntime.current() ?: definition
            .buildConfig(context.prepareRootConfigBuildContext(request))
            .localProxyOptions

    override suspend fun stop(): ProxyEngineStatus {
        controller.stopOwn()
        LocalProxyRuntime.clear()
        return status()
    }

    suspend fun shutdown(): ProxyEngineStatus {
        controller.shutdownOwn()
        LocalProxyRuntime.clear()
        return status()
    }

    suspend fun reconfigureServiceControl(request: ProxyEngineStartRequest): Boolean {
        if (!rootAccess.hasRootAccess()) throw ProxyStartRequirementException(context, definition.rootRequiredErrorResId)
        if (!currentCoreSupportsThisMode()) {
            throw ProxyStartRequirementException(context, R.string.error_root_tun_unsupported, BundledCore.displayName)
        }
        val config = definition.buildConfig(context.prepareRootConfigBuildContext(request))
        require(config.asteriskdConfig.mode == definition.daemonMode)
        val wasRunning = controller.reconfigureServiceControl(config.root, config.asteriskdConfig)
        BundledCoreMarker.record(context)
        if (wasRunning) {
            config.localProxyOptions?.let(LocalProxyRuntime::update) ?: LocalProxyRuntime.clear()
        } else {
            LocalProxyRuntime.clear()
        }
        return wasRunning
    }

    suspend fun ownsRuntime(): Boolean {
        return controller.ownsRuntime()
    }

    internal suspend fun readStatus(): ProxyEngineStatus {
        val snapshot = controller.status().boundSnapshot()
            ?: return ProxyEngineStatus(running = false, runMode = runMode)
        return controller.proxyStatus(snapshot, runMode, definition.daemonMode)
    }

    override suspend fun status(): ProxyEngineStatus {
        return controller.proxyStatus(runMode, definition.daemonMode)
    }

    fun observeStatus(): Flow<ProxyEngineStatus> = controller.observeStatus()
        .mapNotNull { snapshot ->
            snapshot.toStableProxyEngineStatus(runMode, definition.daemonMode)
        }
        .distinctUntilChanged()

    private suspend fun currentCoreSupportsThisMode(): Boolean {
        return CoreCapabilitiesStore.supportsRunMode(runMode)
    }

    companion object {
        const val DefaultTproxyPort = ModeDefaultTproxyPort
        const val DefaultTun2SocksProxyPort = ModeDefaultTun2SocksProxyPort
        const val DefaultBpf2SocksBridgePort = ConfigRootBpf2SocksDefaultBridgePort

        fun createAll(context: Context, rootAccess: RootShellGateway): List<RootModeEngine> =
            RootModeCatalog.definitions.map { definition -> RootModeEngine(context, rootAccess, definition) }

        fun prepareConfig(context: Context, runMode: Int, request: ProxyEngineStartRequest): RootModeStartConfig {
            val definition = RootModeCatalog.require(runMode)
            return definition.buildConfig(context.prepareRootConfigBuildContext(request)).also { config ->
                require(config.asteriskdConfig.mode == definition.daemonMode)
            }
        }
    }
}

// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.settings.usecase

import android.content.Context
import app.AppState
import app.modes.isRootRunMode
import engine.mihomo.BundledCore
import engine.mihomo.CoreCapabilitiesStore
import engine.proxy.ProxyEngineStartRequest
import engine.proxy.ProxyLifecycleLock
import engine.root.RootModeEngine
import engine.root.runtime.RootFailureKind
import engine.root.runtime.RootOperationResult
import engine.root.runtime.RootRequestedAction
import engine.root.runtime.RootSupervisorController
import engine.root.runtime.toAppLogMessage
import features.logs.AndroidAppLogger
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import system.AndroidRootShellGateway
import kotlin.coroutines.cancellation.CancellationException

internal class RootBootScriptUseCase(
    context: Context,
    private val rootAccess: AndroidRootShellGateway,
    lifecycleLock: ProxyLifecycleLock,
    private val operationGate: RootBootScriptOperationGate = RootBootScriptOperationGate(lifecycleLock),
) {
    private val appContext = context.applicationContext
    private val controller = RootSupervisorController(appContext, rootAccess)

    suspend fun setEnabled(
        state: AppState,
        enabled: Boolean,
    ): RootBootScriptResult = operationGate.exclusiveWithLifecycle {
        if (!rootAccess.hasRootAccess()) {
            return@exclusiveWithLifecycle RootBootScriptResult.RootUnavailable
        }
        if (enabled) {
            install(state)
        } else {
            uninstallUnlocked()
        }
    }

    /**
     * Republishes the boot configuration for [state]. A start or restart in progress may be
     * about to launch from the same runtime files with a freshly resolved control port, so
     * this waits for it and then re-checks [isStillCurrent] against the state it left.
     */
    suspend fun refresh(
        state: AppState,
        isStillCurrent: () -> Boolean = { true },
    ): RootBootScriptResult = operationGate.exclusiveWithLifecycle {
        refreshUnlocked(state, isStillCurrent)
    }

    /** [refresh] for callers already inside [ProxyLifecycleLock.withLifecycleLock]. */
    suspend fun refreshWithinLifecycle(state: AppState): RootBootScriptResult =
        operationGate.exclusive { refreshUnlocked(state) { true } }

    private suspend fun refreshUnlocked(
        state: AppState,
        isStillCurrent: () -> Boolean,
    ): RootBootScriptResult {
        if (!isStillCurrent() || !state.enableRootBootScript) {
            return RootBootScriptResult.Success
        }
        if (!rootAccess.hasRootAccess()) {
            return RootBootScriptResult.RootUnavailable
        }
        return install(state)
    }

    suspend fun uninstall(rootAccessVerified: Boolean = false): RootBootScriptResult =
        operationGate.exclusive {
            if (!rootAccessVerified && !rootAccess.hasRootAccess()) {
                return@exclusive RootBootScriptResult.RootUnavailable
            }
            uninstallUnlocked()
        }

    suspend fun uninstallAndThen(
        rootAccessVerified: Boolean = false,
        afterUninstall: suspend () -> Unit,
    ): RootBootScriptResult = operationGate.exclusive {
        if (!rootAccessVerified && !rootAccess.hasRootAccess()) {
            return@exclusive RootBootScriptResult.RootUnavailable
        }
        val result = uninstallUnlocked()
        if (result == RootBootScriptResult.Success) {
            afterUninstall()
        }
        result
    }

    private suspend fun uninstallUnlocked(): RootBootScriptResult =
        runCatching {
            controller.removeBoot()
        }.fold(
            onSuccess = { RootBootScriptResult.Success },
            onFailure = { error -> error.toRootBootScriptFailure() },
        )

    private suspend fun install(state: AppState): RootBootScriptResult {
        return runCatching {
            if (!CoreCapabilitiesStore.supportsRunMode(state.runMode)) {
                AndroidAppLogger.warn(
                    RootBootLogTag,
                    "Removed ROOT TUN boot script because ${BundledCore.displayName} does not support ROOT TUN",
                )
                if (controller.ownsRuntime()) {
                    controller.shutdownOwn()
                }
                return uninstallUnlocked()
            }
            val request = ProxyEngineStartRequest(state)
            if (state.runMode.isRootRunMode()) {
                installRootBootScript(state.runMode, request)
            }
        }.fold(
            onSuccess = { RootBootScriptResult.Success },
            onFailure = { error -> error.toRootBootScriptFailure() },
        )
    }

    private suspend fun installRootBootScript(
        runMode: Int,
        request: ProxyEngineStartRequest,
    ) {
        val config = RootModeEngine.prepareConfig(appContext, runMode, request)
        controller.publishBoot(config.root, config.asteriskdConfig)
    }
}

private fun Throwable.toRootBootScriptFailure(): RootBootScriptResult.Failed {
    if (this is CancellationException) throw this
    val operationResult = RootOperationResult.Failure(RootFailureKind.InternalFailure)
    AndroidAppLogger.error(
        RootBootLogTag,
        operationResult.toAppLogMessage(RootRequestedAction.BootRefresh),
    )
    return RootBootScriptResult.Failed(this)
}

internal sealed interface RootBootScriptResult {
    data object Success : RootBootScriptResult

    data object RootUnavailable : RootBootScriptResult

    data class Failed(val error: Throwable) : RootBootScriptResult
}

internal class RootBootScriptOperationGate(
    private val lifecycleLock: ProxyLifecycleLock,
) {
    private val mutex = Mutex()

    /** Boot script removal touches no runtime configuration file. */
    suspend fun <T> exclusive(action: suspend () -> T): T =
        mutex.withLock { action() }

    /**
     * Boot publication writes the runtime configuration a running or launching cycle reads,
     * so it waits for any lifecycle operation. The lifecycle lock is always taken first.
     */
    suspend fun <T> exclusiveWithLifecycle(action: suspend () -> T): T =
        lifecycleLock.withLifecycleLock { mutex.withLock { action() } }
}

private const val RootBootLogTag = "RootBootScript"

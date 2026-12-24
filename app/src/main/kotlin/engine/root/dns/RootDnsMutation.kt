// SPDX-License-Identifier: GPL-3.0
package engine.root.dns

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal interface RootDnsMutationBackend {
    suspend fun status(): RootDnsEnhancementState
    suspend fun suspendDns(token: RootDnsEnhancementState): RootDnsEnhancementState
    suspend fun resumeDns(token: RootDnsEnhancementState): RootDnsEnhancementState
    suspend fun abortDns(token: RootDnsEnhancementState)
}

/** Serializes mutations against the live cycle, never a saved settings/capability snapshot. */
internal object RootDnsMutation {
    private val mutex = Mutex()

    suspend fun <T> run(
        usesDaemonDns: Boolean,
        backendFactory: () -> RootDnsMutationBackend,
        mutation: suspend () -> T,
    ): T {
        // In particular, constructing a root shell is forbidden on the VPN/core-managed path.
        if (!usesDaemonDns) return mutation()
        return mutex.withLock {
            val backend = backendFactory()
            val token = backend.status()
            if (!token.required) return@withLock mutation()
            check(token.ready) { token.reason ?: "Application list enhancement is not active" }
            val suspended = try {
                backend.suspendDns(token).also {
                    check(it.sameCycle(token) && it.generation == token.generation &&
                        it.phase == RootDnsEnhancementPhase.Inactive) {
                        "DNS withdrawal did not acknowledge the current cycle"
                    }
                }
            } catch (failure: Throwable) {
                backend.abortAndThrow(token, failure)
            }

            // A failed or cancelled core operation may have partially applied its changes.
            // Always rebuild DNS before returning its result or releasing the mutex.
            val result = runCatching { mutation() }
            try {
                val resumed = withContext(NonCancellable) { backend.resumeDns(suspended) }
                check(resumed.sameCycle(token) && resumed.ready &&
                    resumed.generation.toULong() > token.generation.toULong()) {
                    "DNS enhancement did not activate a fresh generation"
                }
            } catch (recovery: Throwable) {
                val failure = result.exceptionOrNull() ?: recovery
                if (failure !== recovery) failure.addSuppressed(recovery)
                backend.abortAndThrow(token, failure)
            }
            val value = result.getOrThrow()
            currentCoroutineContext().ensureActive()
            value
        }
    }

    private suspend fun RootDnsMutationBackend.abortAndThrow(
        token: RootDnsEnhancementState,
        failure: Throwable,
    ): Nothing {
        // The daemon checks the original token atomically to protect a newer cycle.
        withContext(NonCancellable) {
            runCatching { abortDns(token) }.exceptionOrNull()?.let { cleanup ->
                if (cleanup !== failure) failure.addSuppressed(cleanup)
            }
        }
        throw failure
    }

    private fun RootDnsEnhancementState.sameCycle(other: RootDnsEnhancementState): Boolean =
        required && instanceId == other.instanceId && cycleId == other.cycleId
}

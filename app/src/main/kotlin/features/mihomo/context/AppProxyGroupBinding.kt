// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.mihomo.context

import kotlinx.serialization.Serializable

@Serializable
data class AppProxyGroupBinding(
    val profileId: Int,
    val userSerial: Long,
    val packageName: String,
    // Null is an explicit choice to keep normal group navigation for this app.
    val groupName: String? = null,
)

fun List<AppProxyGroupBinding>.withBinding(binding: AppProxyGroupBinding): List<AppProxyGroupBinding> =
    filterNot { it.hasSameKey(binding) } + binding

fun AppProxyGroupBinding.hasSameKey(other: AppProxyGroupBinding): Boolean =
    profileId == other.profileId && userSerial == other.userSerial && packageName == other.packageName

internal data class ProxyGroupPositionRequest(val profileId: Int, val groupName: String)

internal enum class ProxyGroupPositionResult { Waiting, Applied, Missing, Cancelled }

internal class ProxyGroupPositionGate(var completed: Boolean = false) {
    fun userInteracted() { completed = true }

    fun resolve(
        request: ProxyGroupPositionRequest?,
        profileId: Int,
        snapshotReady: Boolean,
        groupNames: Set<String>,
    ): ProxyGroupPositionResult {
        if (completed || request == null) return ProxyGroupPositionResult.Waiting
        if (request.profileId != profileId) {
            completed = true
            return ProxyGroupPositionResult.Cancelled
        }
        if (!snapshotReady) return ProxyGroupPositionResult.Waiting
        completed = true
        return if (request.groupName in groupNames) ProxyGroupPositionResult.Applied else ProxyGroupPositionResult.Missing
    }
}

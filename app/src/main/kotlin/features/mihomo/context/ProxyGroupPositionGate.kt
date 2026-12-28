// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.mihomo.context

internal data class ProxyGroupPositionRequest(
    val profileId: Int,
    val groupName: String,
)

internal class ProxyGroupPositionGate(var completed: Boolean = false) {
    fun userInteracted() {
        completed = true
    }

    fun resolve(
        request: ProxyGroupPositionRequest,
        profileId: Int,
        snapshotReady: Boolean,
        groupNames: Set<String>,
    ): String? {
        if (completed) return null
        if (request.profileId != profileId) {
            completed = true
            return null
        }
        if (!snapshotReady) return null
        completed = true
        return request.groupName.takeIf { it in groupNames }
    }
}

// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.automation

import app.AsteriskApplication
import app.MihomoProfileType
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal suspend fun AsteriskApplication.updateBroadcastSubscriptions(progress: BroadcastUpdateProgress): Boolean {
    val ids = stateStore.state.value.mihomoProfiles
        .filter { it.type == MihomoProfileType.Url && it.url.isNotBlank() }.map { it.id }
    var failures = 0
    for (id in ids) {
        currentCoroutineContext().ensureActive()
        if (progress.completed(id.toString())) continue
        val profile = stateStore.state.value.mihomoProfiles.firstOrNull { it.id == id } ?: continue
        if (profile.type != MihomoProfileType.Url || profile.url.isBlank()) continue
        // The worker reports the entire broadcast once.
        val result = subscriptionUpdates.update(profile, logFailures = false)
        currentCoroutineContext().ensureActive()
        stateStore.awaitPersistence()
        progress.record(id.toString(), result.failures.isEmpty())
        failures += result.failedProfileCount
    }
    return failures == 0 && progress.succeeded()
}

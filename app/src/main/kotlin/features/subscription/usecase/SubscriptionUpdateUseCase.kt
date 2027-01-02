// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.subscription.usecase

import app.AppState
import app.MihomoProfileState
import app.MihomoProfileType
import app.hasRuntimeRelevantChanges
import data.AndroidAppStateStore
import engine.mihomo.MihomoProfileContentStore
import engine.mihomo.MihomoProviderImport
import features.logs.AndroidAppLogger
import features.subscription.SubscriptionSchedule
import features.subscription.parseSubscriptionSchedule
import features.subscription.runtime.AndroidMihomoProfilePreparer
import features.subscription.runtime.AndroidSubscriptionFetchOptions
import features.subscription.runtime.commitMihomoProfile
import features.subscription.runtime.toMihomoFetchOptions
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ui.text.formatTemplate
import utils.isTransientDownloadFailure

internal data class MihomoProfileSubscriptionFailure(
    val stage: MihomoProfileSyncStage,
    val error: Throwable,
)

internal data class MihomoProfileSubscriptionUpdateResult(
    val updatedProfileCount: Int = 0,
    val failures: List<MihomoProfileSubscriptionFailure> = emptyList(),
) {
    val failedProfileCount: Int get() = failures.size
}

internal class SubscriptionUpdateUseCase(
    private val stateStore: AndroidAppStateStore,
    private val profilePreparer: AndroidMihomoProfilePreparer,
    private val contentStore: MihomoProfileContentStore,
) {
    private val locks = ConcurrentHashMap<Int, Mutex>()
    private val requests = MutableStateFlow(0)
    val requestCount = requests.asStateFlow()

    private fun lockFor(id: Int) = locks.computeIfAbsent(id) { Mutex() }

    suspend fun update(
        profile: MihomoProfileState,
        requireScheduled: Boolean = false,
        logFailures: Boolean = true,
    ): MihomoProfileSubscriptionUpdateResult {
        requests.update { it + 1 }
        return try {
            lockFor(profile.id).withLock {
                updateProfile(profile, requireScheduled) {}
            }.also { if (logFailures) it.logFailures(1) }
        } finally {
            requests.update { it - 1 }
        }
    }

    suspend fun tryUpdateAll(
        profiles: List<MihomoProfileState>,
        onReserved: () -> Unit,
        onProfileStarted: (MihomoProfileState, Int, Int) -> Unit,
        onStage: (MihomoProfileState, MihomoProfileSyncStage) -> Unit,
        onProfileCompleted: (MihomoProfileSubscriptionUpdateResult) -> Unit,
    ): MihomoProfileSubscriptionUpdateResult? {
        if (!requests.compareAndSet(0, 1)) return null
        val reserved = mutableListOf<Mutex>()
        try {
            for (id in profiles.map { it.id }.distinct().sorted()) {
                val lock = lockFor(id)
                if (!lock.tryLock()) return null
                reserved += lock
            }
            onReserved()
            var updated = 0
            val failures = mutableListOf<MihomoProfileSubscriptionFailure>()
            profiles.forEachIndexed { index, profile ->
                currentCoroutineContext().ensureActive()
                onProfileStarted(profile, index + 1, profiles.size)
                val result = updateProfile(profile, requireScheduled = false) { onStage(profile, it) }
                updated += result.updatedProfileCount
                failures += result.failures
                onProfileCompleted(result)
            }
            return MihomoProfileSubscriptionUpdateResult(updated, failures).also { it.logFailures(profiles.size) }
        } finally {
            reserved.asReversed().forEach { it.unlock() }
            requests.update { it - 1 }
        }
    }

    private suspend fun updateProfile(
        profile: MihomoProfileState,
        requireScheduled: Boolean,
        onStage: (MihomoProfileSyncStage) -> Unit,
    ): MihomoProfileSubscriptionUpdateResult {
        val snapshot = stateStore.state.value
        if (!snapshot.accepts(profile, requireScheduled)) return MihomoProfileSubscriptionUpdateResult()
        var stage = MihomoProfileSyncStage.Downloading
        return try {
            val result = profilePreparer.prepare(profile, null, snapshot.toSubscriptionFetchOptions(profile)) {
                stage = it
                onStage(it)
            }
            profilePreparer.withProviders(
                snapshot, profile, result,
                onProgress = {
                    if (stage != MihomoProfileSyncStage.PreparingProviders) {
                        stage = MihomoProfileSyncStage.PreparingProviders
                        onStage(stage)
                    }
                },
            ) { prepared, providers, progress ->
                if (prepared is MihomoProfilePreparation.Failure) {
                    stage = prepared.stage
                    throw prepared.error
                }
                if (progress != null && progress.failures.isNotEmpty()) {
                    throw providerFailure(progress.failures.values)
                }
                check(prepared is MihomoProfilePreparation.Success)
                commit(snapshot, profile, prepared, providers, requireScheduled)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            currentCoroutineContext().ensureActive()
            MihomoProfileSubscriptionUpdateResult(failures = listOf(MihomoProfileSubscriptionFailure(stage, error)))
        }
    }

    private suspend fun commit(
        snapshot: AppState,
        profile: MihomoProfileState,
        prepared: MihomoProfilePreparation.Success,
        providers: MihomoProviderImport?,
        requireScheduled: Boolean,
    ): MihomoProfileSubscriptionUpdateResult = commitMihomoProfile {
        val content = contentStore.writePendingSubscription(profile.id, prepared.content)
        var accepted: AppState? = null
        try {
            stateStore.update { state ->
                // A removed, edited or unscheduled subscription must not publish its cache.
                if (state.runMode != snapshot.runMode || !state.accepts(profile, requireScheduled)) return@update state
                providers?.publish()
                val updated = state.mihomoProfiles.map { current ->
                    if (current.id != profile.id) current else current.copy(
                        contentPath = content.path,
                        contentSha256 = content.sha256,
                        contentSizeBytes = content.sizeBytes,
                        subscriptionInfo = prepared.subscriptionInfo,
                        lastUpdatedAtMillis = Clock.System.now().toEpochMilliseconds(),
                        syncFailed = false,
                    )
                }
                state.copy(mihomoProfiles = updated).also { accepted = it }
            }
        } finally {
            if (accepted == null) contentStore.delete(content)
        }
        val applied = accepted ?: return@commitMihomoProfile MihomoProfileSubscriptionUpdateResult()
        val referenced = applied.mihomoProfiles.mapNotNullTo(mutableSetOf()) { it.contentPath.takeIf(String::isNotBlank) }
        contentStore.pruneSubscriptionHistory(profile.id, referenced)
        MihomoProfileSubscriptionUpdateResult(updatedProfileCount = 1)
    }
}

private fun AppState.accepts(profile: MihomoProfileState, requireScheduled: Boolean): Boolean {
    val current = mihomoProfiles.firstOrNull { it.id == profile.id } ?: return false
    if (requireScheduled) {
        if (!current.enabled || parseSubscriptionSchedule(current.updateInterval) !is SubscriptionSchedule.Enabled) return false
    }
    return current.type == MihomoProfileType.Url && current.url.isNotBlank() &&
        !current.hasRuntimeRelevantChanges(profile) &&
        current.userAgent == profile.userAgent &&
        current.requestHeaders == profile.requestHeaders &&
        current.updateInterval == profile.updateInterval &&
        current.updateViaProxy == profile.updateViaProxy &&
        current.enabled == profile.enabled
}

// Only sanitized reasons leave the importer. Retain transient failures for WorkManager.
private fun providerFailure(reasons: Collection<String>): IOException {
    val errors = reasons.map { reason ->
        when {
            reason == "timeout" -> SocketTimeoutException("Provider download timed out")
            reason.toIntOrNull() != null -> IOException("Provider HTTP $reason")
            else -> IOException("Provider unavailable")
        }
    }
    return errors.firstOrNull { it.isTransientDownloadFailure() } ?: errors.first()
}

private fun MihomoProfileSubscriptionUpdateResult.logFailures(total: Int) {
    val first = failures.firstOrNull() ?: return
    AndroidAppLogger.warn(
        "SubscriptionUpdateUseCase",
        "Subscription update failures | failed=$failedProfileCount total=$total " +
            "firstStage=${first.stage} firstType=${first.error.javaClass.simpleName}",
    )
}

internal fun AppState.toSubscriptionFetchOptions(profile: MihomoProfileState): AndroidSubscriptionFetchOptions =
    toMihomoFetchOptions(profile.updateViaProxy)

internal fun subscriptionUpdateMessage(
    result: MihomoProfileSubscriptionUpdateResult,
    successTemplate: String,
    failedTemplate: String,
): String {
    val template = if (result.failedProfileCount > 0) failedTemplate else successTemplate
    return template.formatTemplate(
        "profileCount" to result.updatedProfileCount,
        "failedCount" to result.failedProfileCount,
    )
}

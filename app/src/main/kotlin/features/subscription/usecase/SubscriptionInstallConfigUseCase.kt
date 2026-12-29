// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.subscription.usecase

import android.content.Context
import app.DefaultMihomoProfileId
import app.MihomoProfileState
import app.MihomoProfileType
import app.R
import data.AndroidAppStateStore
import engine.mihomo.ImportProgress
import engine.mihomo.MihomoProfileContentStore
import engine.mihomo.MihomoProviderImport
import features.logs.AndroidAppLogger
import features.mihomo.MihomoProfileSaveDraft
import features.mihomo.MihomoProfileSavePreparation
import features.mihomo.MihomoProfileSaveUseCase
import features.mihomo.saveMihomoProfileState
import features.resources.runtime.skipsBundledCoreConfigCheck
import features.subscription.SubscriptionInstallConfig
import features.subscription.runtime.AndroidMihomoProfilePreparer
import features.subscription.runtime.mihomoCoreFetchLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ui.feedback.AndroidToastTipNotifier

internal sealed interface ProfileImportState {
    data class Sync(val stage: MihomoProfileSyncStage) : ProfileImportState
    data class Invalid(val failure: MihomoProfileSavePreparation.Failure) : ProfileImportState
    data class Resources(val progress: ImportProgress) : ProfileImportState
    data object Committing : ProfileImportState
}

/** One foreground import shared by the editor, file picker, QR scanner and external links. */
internal class SubscriptionInstallConfigUseCase(
    private val context: Context,
    private val scope: CoroutineScope,
    private val stateStore: AndroidAppStateStore,
    profilePreparer: AndroidMihomoProfilePreparer,
    contentStore: MihomoProfileContentStore,
) {
    private val save = MihomoProfileSaveUseCase.create(profilePreparer, contentStore) { name, ordinal ->
        context.getString(R.string.mihomo_profile_name_duplicate, name, ordinal)
    }
    private val notifier = AndroidToastTipNotifier(context)
    private val lock = Mutex()
    private val mutableState = MutableStateFlow<ProfileImportState?>(null)
    val state = mutableState.asStateFlow()
    var isNew: Boolean = false
        private set
    private var task: Job? = null
    private var decision: CompletableDeferred<Boolean>? = null

    fun retry() { decision?.complete(true) }
    fun saveAnyway() { decision?.complete(false) }
    fun cancel() {
        if (mutableState.value != ProfileImportState.Committing) task?.cancel()
    }

    private suspend fun retryRequested(failure: ProfileImportState): Boolean {
        val answer = CompletableDeferred<Boolean>()
        decision = answer
        mutableState.value = failure
        return try { answer.await() } finally { decision = null }
    }

    suspend fun install(config: SubscriptionInstallConfig): Boolean = install(
        MihomoProfileSaveDraft(
            desiredProfile = MihomoProfileState(
                id = DefaultMihomoProfileId,
                name = config.name,
                type = MihomoProfileType.Url,
                url = config.url,
                userAgent = config.userAgent,
                updateInterval = config.updateInterval,
                updateViaProxy = config.updateViaProxy,
            ),
            originalProfile = null,
            otherProfileNames = stateStore.state.value.mihomoProfiles.map { it.name },
        ),
    )

    // The application owns the work. Recreating an activity only reattaches the dialog.
    suspend fun install(draft: MihomoProfileSaveDraft): Boolean = scope.async(Dispatchers.Main.immediate) {
        if (!lock.tryLock()) {
            notifier.show(context.getString(R.string.mihomo_import_busy))
            return@async false
        }
        isNew = draft.originalProfile == null
        task = currentCoroutineContext().job
        try {
            runImport(draft)
            true
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            val fallback = if (isNew) R.string.subscription_install_config_failed else R.string.mihomo_profile_save_failed
            notifier.showError(error, context.getString(fallback))
            false
        } finally {
            task = null
            mutableState.value = null
            lock.unlock()
        }
    }.await()

    private suspend fun runImport(draft: MihomoProfileSaveDraft) {
        val profile = draft.desiredProfile
        while (true) {
            val snapshot = stateStore.state.value
            val result = save.prepare(draft, snapshot.toSubscriptionFetchOptions(profile)) {
                mutableState.value = ProfileImportState.Sync(it)
            }
            if (result is MihomoProfileSavePreparation.Failure) {
                if (retryRequested(ProfileImportState.Invalid(result))) continue
                commit(draft, result)
                return
            }
            val content = result.content
            if (content.isNullOrBlank() ||
                withContext(Dispatchers.IO) { context.skipsBundledCoreConfigCheck(snapshot.runMode) }
            ) {
                commit(draft, result)
                return
            }
            val candidate = MihomoProviderImport(context)
            try {
                try {
                    withContext(Dispatchers.IO) { candidate.stage(snapshot, profile, content) }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    AndroidAppLogger.warn("ProfileImport", "Failed to prepare provider paths", error)
                    val failure = MihomoProfileSavePreparation.Failure(
                        MihomoProfileSyncStage.Verifying, error, content, result.subscriptionInfo, result.remoteName,
                    )
                    if (retryRequested(ProfileImportState.Invalid(failure))) continue
                    commit(draft, failure)
                    return
                }
                while (true) {
                    val progress = candidate.load(profile.ageSecretKey) {
                        mutableState.value = ProfileImportState.Resources(it)
                    }
                    val incomplete = progress.failures.isNotEmpty()
                    if (incomplete && retryRequested(ProfileImportState.Resources(progress))) continue
                    commit(draft, result, candidate, incomplete)
                    return
                }
            } finally {
                withContext(NonCancellable + Dispatchers.IO) { candidate.close() }
            }
        }
    }

    private suspend fun commit(
        draft: MihomoProfileSaveDraft,
        result: MihomoProfileSavePreparation,
        candidate: MihomoProviderImport? = null,
        incomplete: Boolean = false,
    ) {
        mihomoCoreFetchLock.withLock {
            currentCoroutineContext().ensureActive()
            mutableState.value = ProfileImportState.Committing
            withContext(NonCancellable + Dispatchers.IO) {
                candidate?.publish()
                var profile = save.commit(draft, result)
                if (incomplete) profile = profile.copy(syncFailed = true)
                if (draft.originalProfile == null && draft.desiredProfile.lastUpdatedAtMillis > 0L) {
                    profile = profile.copy(lastUpdatedAtMillis = draft.desiredProfile.lastUpdatedAtMillis)
                }
                saveMihomoProfileState(stateStore::update, profile, draft.originalProfile == null)
                stateStore.awaitPersistence()
            }
        }
        val message = when {
            incomplete && isNew -> R.string.mihomo_import_incomplete
            incomplete -> R.string.mihomo_profile_saved_incomplete
            result is MihomoProfileSavePreparation.Failure -> R.string.mihomo_profile_save_sync_failed_saved
            draft.originalProfile == null -> R.string.mihomo_profile_imported
            result.content != null -> R.string.mihomo_profile_save_sync_success
            else -> return
        }
        notifier.show(context.getString(message))
    }
}

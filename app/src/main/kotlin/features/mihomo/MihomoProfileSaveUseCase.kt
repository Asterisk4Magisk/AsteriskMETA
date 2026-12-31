// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.mihomo

import app.AppState
import app.MihomoProfileState
import app.MihomoProfileType
import app.MihomoRuleOverrideState
import app.MihomoSubscriptionInfo
import app.nextAvailableMihomoProfileId
import app.nextMihomoIdAfter
import engine.mihomo.MihomoProfileContentRef
import engine.mihomo.MihomoProfileContentStore
import features.subscription.runtime.AndroidMihomoProfilePreparer
import features.subscription.runtime.AndroidSubscriptionFetchOptions
import features.subscription.usecase.MihomoProfilePreparation
import features.subscription.usecase.MihomoProfileSyncStage
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import features.subscription.resolveSubscriptionName

internal data class MihomoProfileSaveDraft(
    val desiredProfile: MihomoProfileState,
    val originalProfile: MihomoProfileState?,
    val localContent: String? = null,
    val contentChanged: Boolean = false,
    val remoteOptionsChanged: Boolean = false,
    // Names of the other profiles, used to disambiguate an auto-assigned name.
    val otherProfileNames: Collection<String> = emptyList(),
)

/**
 * Whether the edit changed nothing but the rule override. Such a save must not prepare, fetch
 * or rewrite the configuration: see [saveMihomoProfileRuleOverride].
 */
internal fun MihomoProfileSaveDraft.changesOnlyRuleOverride(): Boolean {
    val original = originalProfile ?: return false
    return !contentChanged && !remoteOptionsChanged &&
        desiredProfile.ruleOverride != original.ruleOverride &&
        desiredProfile.copy(ruleOverride = original.ruleOverride) == original
}

/**
 * Stores [ruleOverride] on the profile as it is in the state right now. A subscription update
 * that finished while the editor was open keeps its content reference, traffic and sync time,
 * which replacing the whole profile with the editor's copy would undo.
 */
internal fun saveMihomoProfileRuleOverride(
    updateAppState: ((AppState) -> AppState) -> Unit,
    profileId: Int,
    ruleOverride: MihomoRuleOverrideState,
) {
    updateAppState { state ->
        state.copy(
            mihomoProfiles = state.mihomoProfiles.map { item ->
                if (item.id == profileId) item.copy(ruleOverride = ruleOverride) else item
            },
        )
    }
}

internal class MihomoProfileSaveUseCase(
    private val prepareProfile: suspend (
        MihomoProfileState,
        String?,
        AndroidSubscriptionFetchOptions,
        (MihomoProfileSyncStage) -> Unit,
    ) -> MihomoProfilePreparation.Checked,
    private val writeContent: suspend (MihomoProfileState?, String) -> MihomoProfileContentRef,
    private val deleteContent: suspend (MihomoProfileState) -> Unit,
    private val nowMillis: () -> Long,
    private val formatDuplicateName: (name: String, ordinal: Int) -> String,
) {
    suspend fun prepare(
        draft: MihomoProfileSaveDraft,
        fetchOptions: AndroidSubscriptionFetchOptions,
        onStage: (MihomoProfileSyncStage) -> Unit,
    ): MihomoProfilePreparation {
        // Edited content of a URL profile is validated like a local file; it stays a URL
        // profile and the next subscription update overwrites the edit.
        if (draft.localContent != null) return prepareFile(draft, fetchOptions, onStage)
        return when (draft.desiredProfile.type) {
            MihomoProfileType.Url -> prepareUrl(draft, fetchOptions, onStage)
            MihomoProfileType.File -> prepareFile(draft, fetchOptions, onStage)
        }
    }

    suspend fun commit(
        draft: MihomoProfileSaveDraft,
        preparation: MihomoProfilePreparation,
    ): MihomoProfileState {
        val desired = draft.desiredProfile
        val original = draft.originalProfile
        val failed = preparation is MihomoProfilePreparation.Failure
        val preparedContent = preparation.content
        val urlChanged = original != null && desired.url != original.url
        val editsUrlContent = desired.type == MihomoProfileType.Url && draft.localContent != null
        val clearContent = when {
            desired.type == MihomoProfileType.File || editsUrlContent -> preparedContent?.isBlank() == true
            else -> failed && preparedContent == null && (original == null || urlChanged)
        }
        // A retry still needs the local content for provider preparation, but
        // the existing content reference is valid until the user edits it.
        val reuseContent = draft.localContent != null && !draft.contentChanged && original?.hasContent == true
        val contentRef = when {
            clearContent -> {
                if (original?.hasContent == true) {
                    deleteContent(original)
                }
                null
            }

            preparedContent != null && !reuseContent -> writeContent(original, preparedContent)
            else -> original?.takeIf { profile -> profile.hasContent }?.let { profile ->
                MihomoProfileContentRef(
                    path = profile.contentPath,
                    sha256 = profile.contentSha256,
                    sizeBytes = profile.contentSizeBytes,
                )
            }
        }
        val preparedSubscriptionInfo = preparation.subscriptionInfo
        val subscriptionInfo = when {
            preparedSubscriptionInfo != null -> preparedSubscriptionInfo
            desired.type == MihomoProfileType.Url && urlChanged && clearContent -> MihomoSubscriptionInfo()
            else -> original?.subscriptionInfo ?: desired.subscriptionInfo
        }
        val lastUpdatedAtMillis = when {
            failed -> original?.lastUpdatedAtMillis ?: 0L
            // A URL profile's time is its last subscription sync, which a local edit is not.
            editsUrlContent -> original?.lastUpdatedAtMillis ?: desired.lastUpdatedAtMillis
            preparedContent != null -> nowMillis()
            else -> original?.lastUpdatedAtMillis ?: desired.lastUpdatedAtMillis
        }
        val name = resolveAutoAssignedName(
            draft = draft,
            remoteName = preparation.remoteName,
        ) ?: desired.name
        return desired.copy(
            name = name,
            contentPath = contentRef?.path.orEmpty(),
            contentSha256 = contentRef?.sha256.orEmpty(),
            contentSizeBytes = contentRef?.sizeBytes ?: 0L,
            subscriptionInfo = subscriptionInfo,
            lastUpdatedAtMillis = lastUpdatedAtMillis,
            syncFailed = failed,
        )
    }

    private suspend fun prepareUrl(
        draft: MihomoProfileSaveDraft,
        fetchOptions: AndroidSubscriptionFetchOptions,
        onStage: (MihomoProfileSyncStage) -> Unit,
    ): MihomoProfilePreparation {
        val original = draft.originalProfile
        // A blank name is auto-assigned from the response, so it needs a fetch.
        val requiresSync = original == null ||
            draft.remoteOptionsChanged ||
            draft.desiredProfile.name.isBlank() ||
            !original.hasContent ||
            original.syncFailed
        if (!requiresSync) {
            return MihomoProfilePreparation.KeepSubscription(content = null)
        }
        return prepareProfile(draft.desiredProfile, null, fetchOptions, onStage)
    }

    /**
     * Resolve a profile name when the user left it blank on a URL profile.
     *
     * Returns `null` when the user supplied a name, so later saves never rename
     * the profile. Otherwise prefers the server's `Content-Disposition` filename
     * and falls back to the URL host; see features.subscription.SubscriptionNaming, shared with
     * AsteriskBOX's outbound group naming.
     */
    private fun resolveAutoAssignedName(
        draft: MihomoProfileSaveDraft,
        remoteName: String?,
    ): String? {
        val desired = draft.desiredProfile
        if (desired.type != MihomoProfileType.Url || desired.name.isNotBlank()) return null
        return resolveSubscriptionName(
            preferredName = remoteName,
            subscriptionUrl = desired.url,
            takenNames = draft.otherProfileNames,
            formatDuplicate = formatDuplicateName,
        ) ?: desired.url
    }

    private suspend fun prepareFile(
        draft: MihomoProfileSaveDraft,
        fetchOptions: AndroidSubscriptionFetchOptions,
        onStage: (MihomoProfileSyncStage) -> Unit,
    ): MihomoProfilePreparation {
        val content = checkNotNull(draft.localContent)
        val requiresPreparation = draft.contentChanged || draft.originalProfile?.syncFailed == true
        if (!requiresPreparation) {
            return MihomoProfilePreparation.KeepSubscription(content = null)
        }
        return when (val result = prepareProfile(draft.desiredProfile, content, fetchOptions, onStage)) {
            is MihomoProfilePreparation.Success -> MihomoProfilePreparation.KeepSubscription(content = content)

            is MihomoProfilePreparation.Failure -> MihomoProfilePreparation.Failure(
                stage = result.stage,
                error = result.error,
                content = content,
            )
        }
    }

    companion object {
        fun create(
            profilePreparer: AndroidMihomoProfilePreparer,
            contentStore: MihomoProfileContentStore,
            formatDuplicateName: (name: String, ordinal: Int) -> String,
        ): MihomoProfileSaveUseCase {
            return MihomoProfileSaveUseCase(
                prepareProfile = profilePreparer::prepare,
                writeContent = { original, content ->
                    withContext(Dispatchers.IO) {
                        if (original == null) {
                            contentStore.writeNew(content)
                        } else {
                            contentStore.write(original, content)
                        }
                    }
                },
                deleteContent = { profile ->
                    withContext(Dispatchers.IO) {
                        contentStore.delete(profile)
                    }
                },
                nowMillis = { Clock.System.now().toEpochMilliseconds() },
                formatDuplicateName = formatDuplicateName,
            )
        }
    }
}

/**
 * Store [profile] in the app state and return it as stored. A new profile gets the next free
 * id and becomes the selection when it is the first one; an edit replaces the profile in place
 * and marks a restart only when it changes what the running core loaded.
 */
internal fun saveMihomoProfileState(
    updateAppState: ((AppState) -> AppState) -> Unit,
    profile: MihomoProfileState,
    isNew: Boolean,
): MihomoProfileState {
    var savedProfile = profile
    updateAppState { state ->
        if (isNew) {
            val profileId = state.nextAvailableMihomoProfileId()
            savedProfile = profile.copy(id = profileId)
            val shouldSelectProfile = state.mihomoProfiles.isEmpty()
            state.copy(
                mihomoProfiles = state.mihomoProfiles + savedProfile,
                nextMihomoProfileId = nextMihomoIdAfter(profileId),
                selectedMihomoProfileId = if (shouldSelectProfile) {
                    savedProfile.id
                } else {
                    state.selectedMihomoProfileId
                },
            )
        } else {
            state.copy(
                mihomoProfiles = state.mihomoProfiles.map { item ->
                    if (item.id == profile.id) profile else item
                },
            )
        }
    }
    return savedProfile
}

// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.subscription.runtime

import android.content.Context
import app.AppState
import app.MihomoProfileState
import app.MihomoSubscriptionInfo
import data.AndroidAppStateStore
import data.AppSettingsPreferences
import engine.mihomo.ImportProgress
import engine.mihomo.MihomoProviderImport
import engine.mihomo.binding.MihomoBridge as Clash
import engine.mihomo.binding.model.ProfileOptions
import engine.mihomo.binding.model.FetchStatus
import engine.mihomo.requireMihomoProfileSize
import features.logs.AndroidAppLogger
import features.resources.runtime.skipsBundledCoreConfigCheck
import features.subscription.decodeContentDispositionFilename
import features.subscription.resolveSubscriptionRequestHeaders
import features.subscription.usecase.MihomoProfilePreparation
import features.subscription.usecase.MihomoProfileSyncStage
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import utils.writeAtomically

internal class AndroidMihomoProfilePreparer(
    context: Context,
) {
    private val appContext = context.applicationContext

    suspend fun prepare(
        profile: MihomoProfileState,
        profileContent: String?,
        fetchOptions: AndroidSubscriptionFetchOptions,
        onStage: (MihomoProfileSyncStage) -> Unit,
    ): MihomoProfilePreparation.Checked = mihomoCoreFetchLock.withLock {
        val sourceUrl = profile.url
        val ageSecretKey = profile.ageSecretKey
        val processingDir = File(appContext.cacheDir, "$ProcessingDirPrefix-${System.nanoTime()}")
        var lastAction = if (profileContent == null) {
            FetchStatus.Action.FetchConfiguration
        } else {
            FetchStatus.Action.Decrypting
        }
        var subscriptionInfo: MihomoSubscriptionInfo? = null
        var remoteName: String? = null
        fun prepared(content: String) = MihomoProfilePreparation.Success(
            content = content,
            subscriptionInfo = subscriptionInfo ?: MihomoSubscriptionInfo(),
            remoteName = remoteName,
        )

        try {
            withContext(Dispatchers.IO) {
                check(processingDir.mkdir()) { "Unable to create profile directory" }
                if (profileContent != null) {
                    requireMihomoProfileSize(profileContent.length.toLong())
                    val bytes = profileContent.toByteArray(Charsets.UTF_8)
                    requireMihomoProfileSize(bytes.size.toLong())
                    writeAtomically(File(processingDir, ConfigFileName)) { it.write(bytes) }
                }
            }
            val statuses = Channel<FetchStatus>(Channel.UNLIMITED)
            try {
                coroutineScope {
                    val collector = launch {
                        for (status in statuses) {
                            lastAction = status.action
                            if (status.action == FetchStatus.Action.SubscriptionInfo) {
                                subscriptionInfo = status.toSubscriptionInfo()
                                remoteName = decodeContentDispositionFilename(status.subContentDisposition)
                            }
                            status.action.toSyncStageOrNull()?.let(onStage)
                        }
                    }
                    try {
                        val headers = if (profileContent == null &&
                            (sourceUrl.startsWith("https://", ignoreCase = true) ||
                                sourceUrl.startsWith("http://", ignoreCase = true))
                        ) {
                            resolveSubscriptionRequestHeaders(
                                profile.requestHeaders,
                            ) { AppSettingsPreferences(appContext).getOrCreateSubscriptionHwid() }
                        } else emptyMap()
                        Clash.prepareProfile(
                            path = processingDir,
                            url = if (profileContent == null) sourceUrl else "",
                            options = ProfileOptions(
                                userAgent = profile.userAgent,
                                requestHeaders = headers,
                                proxy = fetchOptions.toCoreFetchProxy(),
                                ageKey = ageSecretKey.trim(),
                            ),
                            reportStatus = { status -> statuses.trySend(status) },
                        )
                    } finally {
                        statuses.close()
                        collector.join()
                    }
                }
                val content = withContext(Dispatchers.IO) {
                    processingDir.readPreparedProfileContent(ageSecretKey)
                } ?: error("Configuration file is empty")
                prepared(content)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                currentCoroutineContext().ensureActive()
                val content = try {
                    withContext(Dispatchers.IO) {
                        processingDir.readPreparedProfileContent(ageSecretKey)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    currentCoroutineContext().ensureActive()
                    null
                }
                // Only the final parse by the bundled core is skipped; download and decryption
                // failures still fail, and the custom core validates the profile when it starts.
                if (content != null && lastAction == FetchStatus.Action.Verifying &&
                    appContext.skipsBundledCoreConfigCheck(AndroidAppStateStore.get(appContext).state.value.runMode)
                ) {
                    AndroidAppLogger.debug(LogTag, "Bundled check skipped for custom ROOT core")
                    prepared(content)
                } else {
                    MihomoProfilePreparation.Failure(
                        stage = lastAction.toSyncStageOrNull() ?: MihomoProfileSyncStage.Downloading,
                        error = localizeHwidError(error),
                        content = content,
                        subscriptionInfo = subscriptionInfo,
                        remoteName = remoteName,
                    )
                }
            }
        } finally {
            withContext(NonCancellable + Dispatchers.IO) {
                processingDir.deleteRecursively()
            }
        }
    }

    // Keep the candidate private until the caller accepts the configuration. A retry reuses
    // successful downloads without holding the core lock while the user decides.
    suspend fun <T> withProviders(
        state: AppState,
        profile: MihomoProfileState,
        prepared: MihomoProfilePreparation,
        onProgress: (ImportProgress) -> Unit,
        retry: suspend (ImportProgress) -> Boolean = { false },
        finish: suspend (MihomoProfilePreparation, MihomoProviderImport?, ImportProgress?) -> T,
    ): T {
        val content = prepared.content
        if (prepared is MihomoProfilePreparation.Failure || content.isNullOrBlank() ||
            withContext(Dispatchers.IO) { appContext.skipsBundledCoreConfigCheck(state.runMode) }
        ) return finish(prepared, null, null)

        var candidate: MihomoProviderImport? = null
        try {
            val providers = try {
                withContext(Dispatchers.IO) {
                    MihomoProviderImport(appContext).also {
                        candidate = it
                        it.stage(state, profile, content)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                currentCoroutineContext().ensureActive()
                val failure = MihomoProfilePreparation.Failure(
                    MihomoProfileSyncStage.Verifying, error, content, prepared.subscriptionInfo, prepared.remoteName,
                )
                return finish(failure, null, null)
            }
            while (true) {
                val progress = providers.load(profile.ageSecretKey, onProgress)
                if (progress.failures.isNotEmpty() && retry(progress)) continue
                return finish(prepared, providers, progress)
            }
        } finally {
            withContext(NonCancellable) {
                withContext(Dispatchers.IO) { candidate?.close() }
            }
        }
    }

    private fun localizeHwidError(error: Throwable): Throwable {
        val message = when (error.message) {
            "HWID_LIMIT_REACHED" -> app.R.string.subscription_hwid_limit_reached
            "HWID_NOT_SUPPORTED" -> app.R.string.subscription_hwid_not_supported
            else -> return error
        }
        return IllegalStateException(appContext.getString(message), error)
    }
}

// Once publication begins, return the result even if the batch was cancelled during the write.
internal suspend fun <T> commitMihomoProfile(
    onStart: () -> Unit = {},
    commit: suspend () -> T,
): T = mihomoCoreFetchLock.withLock {
    currentCoroutineContext().ensureActive()
    onStart()
    withContext(NonCancellable) {
        withContext(Dispatchers.IO) { commit() }
    }
}

private fun FetchStatus.Action.toSyncStageOrNull(): MihomoProfileSyncStage? = when (this) {
    FetchStatus.Action.FetchConfiguration -> MihomoProfileSyncStage.Downloading
    FetchStatus.Action.Decrypting -> MihomoProfileSyncStage.Decrypting
    FetchStatus.Action.FetchProviders -> MihomoProfileSyncStage.PreparingProviders
    FetchStatus.Action.Verifying -> MihomoProfileSyncStage.Verifying
    FetchStatus.Action.SubscriptionInfo -> null
}

private fun FetchStatus.toSubscriptionInfo(): MihomoSubscriptionInfo {
    return MihomoSubscriptionInfo(
        uploadBytes = subUpload?.coerceAtLeast(0L) ?: 0L,
        downloadBytes = subDownload?.coerceAtLeast(0L) ?: 0L,
        totalBytes = subTotal?.coerceAtLeast(0L) ?: 0L,
        expireAtSeconds = subExpire?.coerceAtLeast(0L)?.div(1000L) ?: 0L,
    )
}

private fun File.readPreparedProfileContent(ageSecretKey: String): String? {
    val file = File(this, ConfigFileName)
    if (!file.isFile) return null
    requireMihomoProfileSize(file.length())
    return Clash.decryptAge(
        file.readText(Charsets.UTF_8),
        ageSecretKey.trim().takeIf(String::isNotBlank),
    ).takeIf(String::isNotBlank)
}

private const val ConfigFileName = "config.yaml"
private const val ProcessingDirPrefix = "mihomo-profile-processing"
private const val LogTag = "MihomoProfilePreparer"

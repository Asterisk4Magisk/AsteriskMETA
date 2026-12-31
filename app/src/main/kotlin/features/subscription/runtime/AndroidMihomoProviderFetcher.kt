// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.subscription.runtime

import android.content.Context
import engine.mihomo.MihomoProviderImport
import engine.mihomo.MihomoProviderRefreshResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class AndroidMihomoProviderFetcher(context: Context) {
    private val appContext = context.applicationContext

    suspend fun refreshProxyProviders(
        profileContent: String,
        ageSecretKey: String,
        fetchOptions: AndroidSubscriptionFetchOptions,
    ): MihomoProviderRefreshResult = mihomoCoreFetchLock.withLock {
        if (profileContent.isBlank()) return@withLock MihomoProviderRefreshResult()
        withContext(Dispatchers.IO) {
            val candidate = MihomoProviderImport(appContext)
            try {
                candidate.stageRefresh(profileContent, ageSecretKey, fetchOptions.resolveRunningProxy())
                val result = candidate.load(ageSecretKey) {}
                ensureActive()
                candidate.publishProviders()
                MihomoProviderRefreshResult(
                    totalCount = result.providers.size,
                    successCount = result.ready.size,
                    failedCount = result.failures.size,
                )
            } finally {
                candidate.close()
            }
        }
    }
}

internal val mihomoCoreFetchLock = Mutex()

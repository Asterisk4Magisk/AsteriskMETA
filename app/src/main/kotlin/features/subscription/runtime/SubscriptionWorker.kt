// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.subscription.runtime

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.AsteriskApplication

internal class SubscriptionWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result {
        val profileId = inputData.getInt(SubscriptionProfileIdKey, MissingProfileId)
        if (profileId == MissingProfileId) return Result.success()
        val application = applicationContext as? AsteriskApplication ?: return Result.failure()
        val runner = SubscriptionWorkerRunner(
            stateProvider = { application.stateStore.state.value },
            update = { profile -> application.subscriptionUpdates.update(profile, requireScheduled = true) },
        )
        return when (runner.run(profileId)) {
            SubscriptionWorkerResult.SUCCESS -> Result.success()
            SubscriptionWorkerResult.RETRY -> Result.retry()
            SubscriptionWorkerResult.FAILURE -> Result.failure()
        }
    }

    private companion object {
        const val MissingProfileId = Int.MIN_VALUE
    }
}

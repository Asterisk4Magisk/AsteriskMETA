// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.subscription.usecase

import app.MihomoSubscriptionInfo

internal enum class MihomoProfileSyncStage {
    Downloading,
    Decrypting,
    PreparingProviders,
    Verifying,
}

internal sealed interface MihomoProfilePreparation {
    val content: String?
    val subscriptionInfo: MihomoSubscriptionInfo? get() = null
    val remoteName: String? get() = null

    // A core check always returns either prepared content or a recoverable failure.
    sealed interface Checked : MihomoProfilePreparation

    data class Success(
        override val content: String,
        override val subscriptionInfo: MihomoSubscriptionInfo,
        override val remoteName: String?,
    ) : Checked

    data class Failure(
        val stage: MihomoProfileSyncStage,
        val error: Throwable,
        override val content: String? = null,
        override val subscriptionInfo: MihomoSubscriptionInfo? = null,
        override val remoteName: String? = null,
    ) : Checked

    // Local edits and metadata-only saves retain the previous subscription information.
    data class KeepSubscription(override val content: String?) : MihomoProfilePreparation
}

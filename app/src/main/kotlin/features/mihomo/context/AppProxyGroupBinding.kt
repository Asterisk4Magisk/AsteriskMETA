// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.mihomo.context

import kotlinx.serialization.Serializable

@Serializable
data class AppProxyGroupBinding(
    val profileId: Int,
    val userSerial: Long,
    val packageName: String,
    // Null in saved bindings also means no linked group.
    val groupName: String? = null,
)

internal fun List<AppProxyGroupBinding>.withBinding(binding: AppProxyGroupBinding): List<AppProxyGroupBinding> {
    val remaining = filterNot { it.hasSameKey(binding) }
    return if (binding.groupName == null) remaining else remaining + binding
}

private fun AppProxyGroupBinding.hasSameKey(other: AppProxyGroupBinding): Boolean =
    profileId == other.profileId && userSerial == other.userSerial && packageName == other.packageName

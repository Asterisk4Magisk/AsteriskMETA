// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package data.backup

import app.MihomoProfileType
import app.structuralError

internal fun AppBackupData.validateForRestore() {
    requireValidIds("Mihomo profile", mihomoProfiles, AppBackupMihomoProfile::id)
    requireValidIds("override script", mihomoOverrideScripts, AppBackupMihomoOverrideScript::id)
    val bindingKeys = mutableSetOf<Triple<Int, Long, String>>()
    appProxyGroupBindings.forEach { binding ->
        require(
            mihomoProfiles.any { it.id == binding.profileId } &&
                binding.userSerial >= 0L &&
                binding.packageName.isNotBlank() &&
                binding.groupName?.isBlank() != true,
        ) { "Invalid app proxy group binding" }
        require(bindingKeys.add(Triple(binding.profileId, binding.userSerial, binding.packageName))) {
            "Duplicate app proxy group binding"
        }
    }
    mihomoProfiles.forEach { profile ->
        require(MihomoProfileType.entries.any { type -> type.storageValue == profile.type }) {
            "Unknown Mihomo profile type: ${profile.type}"
        }
        // A damaged override is refused: restoring the profile without it would silently
        // change how the profile routes.
        profile.ruleOverride.structuralError()?.let { reason ->
            throw IllegalArgumentException("Invalid rule override in Mihomo profile ${profile.id}: $reason")
        }
    }
}

private inline fun <T> requireValidIds(
    label: String,
    items: List<T>,
    idOf: (T) -> Int,
) {
    val ids = mutableSetOf<Int>()
    items.forEach { item ->
        val id = idOf(item)
        require(id > 0) { "$label ID must be positive" }
        require(id < Int.MAX_VALUE) { "$label ID is too large" }
        require(ids.add(id)) { "Duplicate $label ID: $id" }
    }
}

// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package engine.mihomo.runtime

internal data class MihomoProxyGroupSources(
    val providerNames: Set<String>,
    val proxyNames: Set<String>,
    val includeAllProxies: Boolean = false,
    val excludedTypes: Set<String> = emptySet(),
    val emptyFallback: String = "COMPATIBLE",
)

internal fun Map<String, Any?>.mihomoProxyGroupSources(): Map<String, MihomoProxyGroupSources> {
    val providerNames by lazy(LazyThreadSafetyMode.NONE) {
        val rawProviders = resolveTopLevelYamlEntry("proxy-providers") as? Map<*, *>
        if (rawProviders == null) emptySet() else rawProviders.collectMergedYamlKeys()
    }
    val rawGroups = resolveTopLevelYamlEntry("proxy-groups") as? List<*>
    return rawGroups.orEmpty().mapNotNull { value ->
        val rawGroup = value as? Map<*, *> ?: return@mapNotNull null
        val group = rawGroup.mergeTopLevelYamlMap()
        val name = group["name"] as? String ?: return@mapNotNull null
        val includeAll = group["include-all"] == true
        name to MihomoProxyGroupSources(
            providerNames = if (includeAll || group["include-all-providers"] == true) {
                providerNames
            } else {
                (group["use"] as? List<*>)?.filterIsInstance<String>()?.toSet().orEmpty()
            },
            proxyNames = (group["proxies"] as? List<*>)?.filterIsInstance<String>()?.toSet().orEmpty(),
            includeAllProxies = includeAll || group["include-all-proxies"] == true,
            excludedTypes = (group["exclude-type"] as? String)?.takeIf(String::isNotEmpty)
                ?.lowercase()?.split('|')?.toSet().orEmpty(),
            emptyFallback = (group["empty-fallback"] as? String)?.takeIf(String::isNotEmpty) ?: "COMPATIBLE",
        )
    }.toMap()
}

private fun Map<*, *>.collectMergedYamlKeys(): Set<String> {
    val keys = linkedSetOf<String>()
    collectMergedYamlKeysInto(this, keys)
    return keys
}

private fun collectMergedYamlKeysInto(value: Any?, destination: MutableSet<String>) {
    when (value) {
        is Map<*, *> -> {
            collectMergedYamlKeysInto(value["<<"], destination)
            value.keys.forEach { key ->
                val name = key as? String ?: return@forEach
                if (name != "<<") destination += name
            }
        }
        is List<*> -> value.forEach { item -> collectMergedYamlKeysInto(item, destination) }
    }
}

private fun Map<*, *>.mergeTopLevelYamlMap(): Map<*, *> {
    if (!containsKey("<<")) return this
    val merged = linkedMapOf<String, Any?>()
    mergeTopLevelYamlValueInto(this["<<"], merged)
    forEach { [key, value] ->
        val name = key as? String ?: return@forEach
        if (name != "<<") merged[name] = value
    }
    return merged
}

private fun mergeTopLevelYamlValueInto(value: Any?, destination: MutableMap<String, Any?>) {
    when (value) {
        is Map<*, *> -> {
            value.mergeTopLevelYamlMap().forEach { [key, childValue] ->
                val name = key as? String ?: return@forEach
                if (!destination.containsKey(name)) {
                    destination[name] = childValue
                }
            }
        }
        is List<*> -> value.forEach { item -> mergeTopLevelYamlValueInto(item, destination) }
    }
}

private object YamlKeyMissing

private fun Map<*, *>.resolveTopLevelYamlEntry(key: String): Any? {
    if (containsKey(key)) return this[key]
    val merged = resolveMergedYamlEntry(this["<<"], key)
    return if (merged === YamlKeyMissing) null else merged
}

private fun resolveMergedYamlEntry(mergeValue: Any?, key: String): Any? = when (mergeValue) {
    is Map<*, *> -> if (mergeValue.containsKey(key)) {
        mergeValue[key]
    } else {
        resolveMergedYamlEntry(mergeValue["<<"], key)
    }
    is List<*> -> {
        var found: Any? = YamlKeyMissing
        for (item in mergeValue) {
            val candidate = resolveMergedYamlEntry(item, key)
            if (candidate !== YamlKeyMissing) {
                found = candidate
                break
            }
        }
        found
    }
    else -> YamlKeyMissing
}

// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package engine.mihomo.runtime

import engine.mihomo.MihomoBuiltInRuleTargets
import engine.mihomo.isMihomoMatchRule
import engine.mihomo.mihomoSourceRules
import engine.mihomo.toMihomoFormRuleOrNull
import engine.proxy.RuntimeRouteRule

internal fun MihomoProxiesState.runtimeRuleTarget(rules: List<RuntimeRouteRule>): String? {
    val match = rules.firstOrNull { it.type.equals("Match", ignoreCase = true) }?.policy
    return ruleTarget(match, rules.asSequence().map { it.policy })
}

// Standby has no /rules endpoint. Its already loaded configuration includes profile overrides.
internal fun MihomoProxiesState.profileRuleTarget(profile: Map<String, Any?>): String? {
    val rules = profile.mihomoSourceRules()
    val match = rules.firstOrNull { it.isMihomoMatchRule() }?.substringAfter(',')?.trim()
    return ruleTarget(match, rules.asSequence().mapNotNull { it.toMihomoFormRuleOrNull()?.target })
}

internal fun MihomoProxiesState.hasRuleTarget(name: String): Boolean =
    name in MihomoBuiltInRuleTargets || MihomoProxyNodeId(name) in topLevelProxyIds || allGroups.any { it.name == name }

private fun MihomoProxiesState.ruleTarget(match: String?, policies: Sequence<String>): String? {
    if (!match.isNullOrBlank() && hasRuleTarget(match)) return match
    val counts = policies.groupingBy { it }.eachCount()
    // maxByOrNull keeps the first visible group on a tie, including an empty rule list.
    return groups.asSequence()
        .filter { !it.hidden && it.now.isNotBlank() }
        .maxByOrNull { counts[it.name] ?: 0 }?.name
}

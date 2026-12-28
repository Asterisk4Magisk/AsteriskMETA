// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.mihomo

import app.modes.MihomoProxyGroupLayoutExpandable
import app.modes.MihomoProxyLayoutAuto
import app.modes.MihomoProxyLayoutDouble
import app.modes.MihomoProxyLayoutMultiple
import app.modes.MihomoProxyLayoutSingle
import app.modes.MihomoProxySortDefault
import app.modes.MihomoProxySortDelay
import app.modes.MihomoProxySortName
import engine.mihomo.runtime.MihomoProxiesState
import engine.mihomo.runtime.MihomoProxyGroup
import engine.mihomo.runtime.MihomoProxyNode
import engine.mihomo.runtime.MihomoProxyNodeId
import engine.mihomo.runtime.MihomoRuntimeState
import features.proxy.ProxyLocateTarget
import features.proxy.proxyNodeTarget

internal fun MihomoProxyNodeId.toMihomoProxyLazyItemKey(): String {
    val provider = providerName
    return buildString {
        append("mihomo-proxy:")
        if (provider == null) {
            append("-1:")
        } else {
            append(provider.length).append(':').append(provider)
        }
        append(name.length).append(':').append(name)
        fallbackGroupName?.let { append(':').append(it) }
    }
}

internal fun mihomoProxyNodeGridItemKey(
    nodeId: MihomoProxyNodeId,
    index: Int,
    delaySortEnabled: Boolean,
    groupName: String? = null,
): String {
    val groupPrefix = groupName?.let { name -> "${name.length}:$name:" }.orEmpty()
    return if (delaySortEnabled) {
        "delay-slot:$groupPrefix$index"
    } else {
        "node:$groupPrefix${nodeId.toMihomoProxyLazyItemKey()}"
    }
}

internal fun resolveJumpTargetProxyGroup(
    nodeId: MihomoProxyNodeId,
    visibleGroupsByName: Map<String, MihomoProxyGroup>,
): MihomoProxyGroup? {
    if (nodeId.providerName != null || nodeId.fallbackGroupName != null) return null
    return visibleGroupsByName[nodeId.name]
}

internal fun matchesMihomoProxyNodeQuery(
    node: MihomoProxyNode,
    keyword: String,
): Boolean {
    if (keyword.isEmpty()) return true
    val displayType = node.type.displayMihomoProtocolName()
    return node.name.contains(keyword, ignoreCase = true) ||
        node.providerName.orEmpty().contains(keyword, ignoreCase = true) ||
        node.type.contains(keyword, ignoreCase = true) ||
        displayType.contains(keyword, ignoreCase = true)
}

internal fun shouldClearSearchForProxyGroupJump(
    groupLayout: Int,
    query: String,
    targetGroup: MihomoProxyGroup,
    targetNodeName: String?,
    visibleProxies: MihomoProxiesState,
): Boolean {
    val keyword = query.trim()
    if (keyword.isEmpty()) return false
    val expandable = groupLayout == MihomoProxyGroupLayoutExpandable
    if (expandable && targetGroup.name.contains(keyword, ignoreCase = true)) return false
    if (targetGroup.all.isEmpty()) return expandable
    val hasSelection = targetNodeName != null && targetGroup.all.any { it.name == targetNodeName }
    return targetGroup.all.none { member ->
        (!hasSelection || member.name == targetNodeName) &&
            matchesMihomoProxyNodeQuery(visibleProxies.node(member), keyword)
    }
}

internal fun resolveExpandableProxyLocateTarget(
    sections: List<MihomoProxyGroupSection>,
    targetGroupName: String,
    currentNodeName: String?,
    columns: Int,
    isExpanded: (MihomoProxyGroup) -> Boolean,
): ProxyLocateTarget? {
    var itemIndex = 0
    for (section in sections) {
        val group = section.group
        val nodes = section.nodes
        if (group.name == targetGroupName) {
            val nodeIndex = currentNodeName
                ?.takeIf(String::isNotBlank)
                ?.let { name -> nodes.indexOfFirst { it.name == name } }
                ?: -1
            return if (nodeIndex >= 0 && isExpanded(group)) {
                proxyNodeTarget(itemIndex + 1, nodeIndex, columns, nodes[nodeIndex].name)
            } else {
                ProxyLocateTarget(itemIndex, itemIndex, null)
            }
        }
        itemIndex += 1 + if (isExpanded(group)) nodes.size.coerceAtLeast(1) else 0
    }
    return null
}

internal fun reduceMihomoProxyNodeNames(
    group: MihomoProxyGroup?,
    proxies: MihomoProxiesState,
    query: String,
    sort: Int,
    sortProxies: MihomoProxiesState = proxies,
): List<MihomoProxyNodeId> {
    val keyword = query.trim()
    val members = group?.all ?: return emptyList()
    val filtered = if (keyword.isEmpty()) members else members.filter { nodeId ->
        matchesMihomoProxyNodeQuery(proxies.node(nodeId), keyword)
    }
    return filtered.sortMihomoProxyNodeNames(sortProxies, resolveMihomoProxySort(sort))
}

internal data class MihomoProxyGroupSection(
    val group: MihomoProxyGroup,
    val nodes: List<MihomoProxyNodeId>,
)

internal fun reduceMihomoProxyGroupSections(
    proxies: MihomoProxiesState,
    query: String,
    sort: Int,
    sortProxies: MihomoProxiesState = proxies,
): List<MihomoProxyGroupSection> {
    val keyword = query.trim()
    return proxies.groups.mapNotNull { group ->
        val matchesGroup = group.name.contains(keyword, ignoreCase = true)
        val nodes = reduceMihomoProxyNodeNames(
            group = group,
            proxies = proxies,
            query = if (matchesGroup) "" else keyword,
            sort = sort,
            sortProxies = sortProxies,
        )
        if (matchesGroup || nodes.isNotEmpty()) MihomoProxyGroupSection(group, nodes) else null
    }
}

internal enum class MihomoProxyLoadingPresentation {
    None,
    Initial,
    ContentRefresh,
}

internal fun resolveMihomoProxyLoadingPresentation(
    pageRefreshInProgress: Boolean,
    hasProxySnapshot: Boolean,
): MihomoProxyLoadingPresentation = when {
    !pageRefreshInProgress -> MihomoProxyLoadingPresentation.None
    hasProxySnapshot -> MihomoProxyLoadingPresentation.ContentRefresh
    else -> MihomoProxyLoadingPresentation.Initial
}

internal fun resolveMihomoProxyLayout(layout: Int, isWideScreen: Boolean): Int {
    return when (layout) {
        MihomoProxyLayoutSingle, MihomoProxyLayoutDouble, MihomoProxyLayoutMultiple -> layout
        MihomoProxyLayoutAuto -> if (isWideScreen) MihomoProxyLayoutMultiple else MihomoProxyLayoutDouble
        else -> if (isWideScreen) MihomoProxyLayoutMultiple else MihomoProxyLayoutDouble
    }
}

internal fun resolveMihomoProxyColumns(layout: Int): Int {
    return when (layout) {
        MihomoProxyLayoutSingle -> 1
        MihomoProxyLayoutMultiple -> 3
        else -> 2
    }
}

internal fun resolveMihomoProxySort(sort: Int): Int {
    return when (sort) {
        MihomoProxySortName, MihomoProxySortDelay -> sort
        else -> MihomoProxySortDefault
    }
}

internal fun isMihomoProxyNodeCurrent(
    group: MihomoProxyGroup,
    nodeName: String,
    pendingSelections: Map<String, String>,
): Boolean {
    return (pendingSelections[group.name] ?: group.now) == nodeName
}

internal val MihomoRuntimeState.hasCurrentProxySnapshot: Boolean
    get() = running && proxySnapshotEpoch == runtimeEpoch

internal fun List<MihomoProxyGroup>.linkableGroupNames(): Set<String> =
    asSequence().filter { !it.hidden && isMihomoProxyGroupSelectable(it) }.map { it.name }.toSet()

internal fun isMihomoProxyGroupSelectable(group: MihomoProxyGroup): Boolean {
    return when (group.type.normalizedMihomoGroupType()) {
        "select", "selector", "urltest", "fallback" -> true
        else -> false
    }
}

private fun List<MihomoProxyNodeId>.sortMihomoProxyNodeNames(
    proxies: MihomoProxiesState,
    sort: Int,
): List<MihomoProxyNodeId> {
    return when (sort) {
        MihomoProxySortName -> sortedWith(
            compareBy<MihomoProxyNodeId, String>(String.CASE_INSENSITIVE_ORDER) { nodeId ->
                proxies.node(nodeId).name
            }.thenBy(String.CASE_INSENSITIVE_ORDER) { nodeId -> nodeId.providerName.orEmpty() },
        )
        MihomoProxySortDelay -> sortedWith(
            compareBy<MihomoProxyNodeId> { nodeId ->
                proxies.node(nodeId).delay.toMihomoProxyDelaySortValue()
            }.thenBy(String.CASE_INSENSITIVE_ORDER) { nodeId ->
                proxies.node(nodeId).name
            }.thenBy(String.CASE_INSENSITIVE_ORDER) { nodeId -> nodeId.providerName.orEmpty() },
        )
        else -> this
    }
}

private fun Int?.toMihomoProxyDelaySortValue(): Int {
    return when {
        this == null -> Int.MAX_VALUE
        this < 0 -> Int.MAX_VALUE - 1
        else -> this
    }
}

private fun String.normalizedMihomoGroupType(): String {
    return trim().lowercase().replace("-", "").replace("_", "").replace(" ", "")
}

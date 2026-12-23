// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.proxy

import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

private const val ArrivalSettleMillis = 120L
private const val HighlightLifetimeMillis = 1_150L
private const val LayoutTimeoutMillis = 1_000L
private const val MaxRelocations = 2
private const val PreScrollDistance = 12

internal data class ProxyLocateTarget(
    val scrollItemIndex: Int,
    val targetItemIndex: Int,
    val nodeName: String?,
)

internal fun proxyNodeTarget(firstItem: Int, index: Int, columns: Int, name: String) =
    ProxyLocateTarget(firstItem + index / columns * columns, firstItem + index, name)

internal class ProxyGroupLocator {
    // A null query denotes the ordinary locate action, which never resets search or highlights.
    private class Request(val id: Long, val group: String, val jumpQuery: String?)
    private class Highlight(val request: Request, val node: String?)

    private var sequence = 0L
    private var pending by mutableStateOf<Request?>(null)
    private var highlight by mutableStateOf<Highlight?>(null)

    val pendingGroup: String? get() = pending?.group

    fun locate(group: String, jumpQuery: String? = null) {
        if (group.isBlank()) return
        if (jumpQuery != null) highlight = null
        pending = Request(++sequence, group, jumpQuery)
    }

    fun cancel() {
        pending = null
    }

    fun highlightId(group: String, node: String? = null): Long {
        val active = highlight ?: return 0L
        return if (active.request.group == group && active.node == node) active.request.id else 0L
    }

    @Composable
    fun ObserveGroups(groupNames: List<String>) {
        LaunchedEffect(groupNames) {
            if (pendingGroup !in groupNames) cancel()
        }
        LaunchedEffect(highlight) {
            val active = highlight ?: return@LaunchedEffect
            delay(HighlightLifetimeMillis)
            if (highlight === active) highlight = null
        }
    }

    @Composable
    fun ObserveGrid(
        grid: LazyGridState,
        columns: Int,
        query: String,
        clearSearchIfNeeded: (String) -> Boolean,
        pager: PagerState? = null,
        page: Int = 0,
        pageGroup: String? = null,
        resolveTarget: (String) -> ProxyLocateTarget?,
    ) {
        val request = pending?.takeIf { pager == null || it.group == pageGroup }
        val resolve by rememberUpdatedState(resolveTarget)
        val currentColumns by rememberUpdatedState(columns)
        val currentQuery by rememberUpdatedState(query)
        val clearSearch by rememberUpdatedState(clearSearchIfNeeded)

        LaunchedEffect(grid, pageGroup) {
            grid.interactionSource.interactions.collect { interaction ->
                if (interaction is DragInteraction.Start && (pager == null || pendingGroup == pageGroup)) {
                    cancel()
                }
            }
        }
        LaunchedEffect(grid, request, pager, page) {
            if (request == null) return@LaunchedEffect
            fun target() = resolve(request.group)
            try {
                if (pager != null) {
                    snapshotFlow {
                        pager.settledPage == page && pager.currentPage == page &&
                            !pager.isScrollInProgress && abs(pager.currentPageOffsetFraction) < 0.001f
                    }.first { it }
                }
                // Give the newly expanded group or the destination page a layout pass.
                withFrameNanos { }
                var searchCleared = false
                var relocations = 0
                suspend fun revealSelection(destination: ProxyLocateTarget?): Boolean {
                    if (destination?.nodeName != null || searchCleared || pending !== request ||
                        currentQuery.isBlank() || currentQuery != request.jumpQuery || !clearSearch(request.group)
                    ) return false
                    searchCleared = true
                    withTimeoutOrNull(LayoutTimeoutMillis) {
                        snapshotFlow { currentQuery.isEmpty() }.first { it }
                    }
                    withFrameNanos { }
                    return true
                }

                while (pending === request) {
                    val destination = target()
                    if (revealSelection(destination)) continue
                    if (destination == null) break
                    if (grid.layoutInfo.totalItemsCount <= destination.scrollItemIndex) {
                        val ready = withTimeoutOrNull(LayoutTimeoutMillis) {
                            snapshotFlow {
                                val latest = target()
                                latest == null || grid.layoutInfo.totalItemsCount > latest.scrollItemIndex
                            }.first { it }
                        }
                        if (ready == null) break
                        continue
                    }
                    grid.scrollToTarget(destination.scrollItemIndex, currentColumns)
                    if (pending !== request) break
                    var arrived = target()
                    if (request.jumpQuery != null && destination.sameRowAndNode(arrived)) {
                        delay(ArrivalSettleMillis)
                        if (pending !== request) break
                        arrived = target()
                    }
                    if (revealSelection(arrived)) continue
                    if (arrived == null) break
                    if (!destination.sameRowAndNode(arrived)) {
                        if (relocations++ >= MaxRelocations) break
                        continue
                    }
                    if (request.jumpQuery != null &&
                        grid.layoutInfo.visibleItemsInfo.any { it.index == arrived.targetItemIndex }
                    ) {
                        highlight = Highlight(request, arrived.nodeName)
                    }
                    break
                }
            } finally {
                if (pending === request) cancel()
            }
        }
    }
}

private fun ProxyLocateTarget.sameRowAndNode(other: ProxyLocateTarget?): Boolean =
    other != null && scrollItemIndex == other.scrollItemIndex && nodeName == other.nodeName

private suspend fun LazyGridState.scrollToTarget(index: Int, columns: Int) {
    val first = firstVisibleItemIndex
    if (abs(first - index) > PreScrollDistance) {
        val nearby = if (index > first) index - columns else index + columns
        scrollToItem(nearby.coerceIn(0, layoutInfo.totalItemsCount - 1))
    }
    animateScrollToItem(index)
    if (isScrollInProgress) snapshotFlow { !isScrollInProgress }.first { it }
    withFrameNanos { }
}

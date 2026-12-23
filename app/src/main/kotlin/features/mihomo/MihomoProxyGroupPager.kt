// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.mihomo

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.pageLeft
import androidx.compose.ui.semantics.pageRight
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import ui.theme.AsteriskMotion

@Composable
internal fun MihomoProxyGroupPager(
    state: PagerState,
    modifier: Modifier = Modifier,
    onUserDragStart: () -> Unit = {},
    pageContent: @Composable PagerScope.(Int) -> Unit,
) {
    val spatial = AsteriskMotion.spatial<Float>()
    val animation = remember(spatial) {
        if (spatial is SpringSpec<Float> && spatial.visibilityThreshold == null) {
            spring(
                dampingRatio = spatial.dampingRatio,
                stiffness = spatial.stiffness,
                visibilityThreshold = 1f,
            )
        } else {
            spatial
        }
    }
    val flingState = rememberUpdatedState(
        PagerDefaults.flingBehavior(state, snapAnimationSpec = animation),
    )
    val overscroll = rememberUpdatedState(rememberOverscrollEffect())
    val userDragStart = rememberUpdatedState(onUserDragStart)
    val scope = rememberCoroutineScope()
    val left = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1 else -1

    fun pageBy(step: Int): Boolean {
        val target = state.currentPage + step
        if (target !in 0 until state.pageCount) return false
        userDragStart.value()
        scope.launch { state.animateScrollToPage(target, animationSpec = animation) }
        return true
    }

    val gestures = if (state.pageCount <= 1) Modifier else Modifier
        .proxyGroupDrag(state, left, flingState, overscroll, userDragStart)
        .semantics {
            pageLeft { pageBy(left) }
            pageRight { pageBy(-left) }
        }

    HorizontalPager(
        state = state,
        modifier = modifier.then(gestures),
        userScrollEnabled = false,
        overscrollEffect = overscroll.value,
        verticalAlignment = Alignment.Top,
        pageContent = pageContent,
    )
}

// Wait for a dominant axis, yielding exact diagonals to vertical scrolling.
private fun Offset.horizontalDrag(slop: Float): Boolean? = when {
    abs(x) >= slop && abs(x) > abs(y) -> true
    abs(y) >= slop && abs(y) > 0f -> false
    else -> null
}

// A flinging grid already owns Main, so arbitrate in Initial before the grid consumes the move.
private fun Modifier.proxyGroupDrag(
    state: PagerState,
    left: Int,
    flingState: State<FlingBehavior>,
    overscroll: State<OverscrollEffect?>,
    onUserDragStart: State<() -> Unit>,
) = pointerInput(state, left) {
    val slop = viewConfiguration.touchSlop
    val maxVelocity = viewConfiguration.maximumFlingVelocity.let { Velocity(it, it) }
    val tracker = VelocityTracker()
    coroutineScope {
        awaitEachGesture {
            val down = awaitFirstDown(pass = PointerEventPass.Initial)
            // Block accidental clicks during page transitions while keeping drags and scrolls alive.
            if (state.isScrollInProgress) down.consume()
            if (down.type == PointerType.Mouse) return@awaitEachGesture
            tracker.resetTracking()
            tracker.addPointerInputChange(down)
            var pointer = down.id
            var travel = Offset.Zero
            var drag: Channel<Float>? = null
            var velocity = 0f
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.any { it.isConsumed }) break
                    val change = event.changes.firstOrNull { it.id == pointer } ?: break
                    tracker.addPointerInputChange(change)
                    if (!change.pressed) {
                        val next = event.changes.firstOrNull { it.pressed && it.type != PointerType.Mouse }
                        if (next == null) {
                            // Leave final UP unconsumed so HorizontalPager's internal
                            // dragDirectionDetector finishes and records upDownDifference.
                            velocity = tracker.calculateVelocity(maxVelocity).x
                            break
                        }
                        if (drag != null) event.changes.forEach { it.consume() }
                        pointer = next.id
                        tracker.resetTracking()
                        tracker.addPointerInputChange(next)
                        continue
                    }

                    val delta = change.position - change.previousPosition
                    if (drag == null) {
                        travel += delta
                        val horizontal = travel.horizontalDrag(slop) ?: continue
                        if (!horizontal) break
                        onUserDragStart.value()

                        // One user mutation owns the drag and interrupts any previous snap.
                        val deltas = Channel<Float>(Channel.UNLIMITED)
                        drag = deltas
                        launch(start = CoroutineStart.UNDISPATCHED) {
                            state.scroll(MutatePriority.UserInput) {
                                for (distance in deltas) dragBy(distance, left, overscroll.value)
                            }
                            state.scroll { settle(velocity, left, flingState.value, overscroll.value) }
                        }
                        deltas.trySend(travel.x - sign(travel.x) * slop)
                    } else {
                        drag.trySend(delta.x)
                    }
                    event.changes.forEach { it.consume() }
                }
            } finally {
                drag?.close()
            }
        }
    }
}

// Overscroll uses screen coordinates. Only the pager's scroll direction depends on RTL.
private fun ScrollScope.dragBy(distance: Float, left: Int, overscroll: OverscrollEffect?) {
    if (overscroll == null) {
        scrollBy(distance * left)
        return
    }
    overscroll.applyToScroll(Offset(distance, 0f), NestedScrollSource.UserInput) { available ->
        Offset(scrollBy(available.x * left) * left, 0f)
    }
}

private suspend fun ScrollScope.settle(
    velocity: Float,
    left: Int,
    fling: FlingBehavior,
    overscroll: OverscrollEffect?,
) {
    with(fling) {
        if (overscroll == null) {
            performFling(velocity * left)
            return
        }
        // Keep horizontal velocity local: the enclosing bottom sheet handles vertical flings.
        overscroll.applyToFling(Velocity(velocity, 0f)) { available ->
            val remaining = performFling(available.x * left)
            Velocity(available.x - remaining * left, 0f)
        }
    }
}

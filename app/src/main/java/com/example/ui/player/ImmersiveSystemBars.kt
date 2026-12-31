package com.example.ui.player

import android.app.Activity
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.hypot

/**
 * Synchronizes Android system bars (status bar / control panel and navigation buttons)
 * with the player's media controls visibility.
 *
 * When [hideBars] is true, both system bars smoothly hide and can be revealed again by
 * swiping/dragging from the screen edges ([WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE]).
 * When the system reports the bars becoming visible again while [hideBars] is true,
 * [onSystemBarsRevealed] is called so media controls reappear in sync.
 */
@Composable
fun ImmersiveSystemBarsEffect(
    hideBars: Boolean,
    onSystemBarsRevealed: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val latestOnRevealed by rememberUpdatedState(onSystemBarsRevealed)
    val latestHideBars by rememberUpdatedState(hideBars)

    var lastHideRequestedAtMs by remember { mutableLongStateOf(0L) }

    // Apply hide/show whenever hideBars changes
    LaunchedEffect(activity, hideBars) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hideBars) {
            lastHideRequestedAtMs = System.currentTimeMillis()
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Detect when system bars transition hidden -> visible (e.g., user drags/pulls them back)
    val statusBarsInsets = WindowInsets.statusBars
    val navBarsInsets = WindowInsets.navigationBars
    LaunchedEffect(density, layoutDirection) {
        var wasVisible = true
        snapshotFlow {
            statusBarsInsets.getTop(density) > 0 ||
                navBarsInsets.getBottom(density) > 0 ||
                navBarsInsets.getLeft(density, layoutDirection) > 0 ||
                navBarsInsets.getRight(density, layoutDirection) > 0
        }
            .distinctUntilChanged()
            .collect { isNowVisible ->
                val settled = System.currentTimeMillis() - lastHideRequestedAtMs > 400L
                if (!wasVisible && isNowVisible && latestHideBars && settled) {
                    latestOnRevealed()
                }
                wasVisible = isNowVisible
            }
    }

    // Always restore system bars and default behavior when leaving the player screen
    DisposableEffect(activity) {
        onDispose {
            activity?.window?.let { window ->
                val controller = WindowCompat.getInsetsController(window, view)
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}

/**
 * Non-consuming edge-drag observer that triggers [onReveal] when [active] is true
 * (i.e. controls and system bars are hidden) and the user drags inward from any screen edge.
 *
 * Uses [PointerEventPass.Initial] and never consumes events so system bar edge swipes
 * and existing player gestures continue to work normally.
 */
fun Modifier.detectEdgeBarReveal(
    active: Boolean,
    edgeSlop: Dp = 44.dp,
    dragThreshold: Dp = 18.dp,
    onReveal: () -> Unit,
): Modifier = this.pointerInput(active) {
    if (!active) return@pointerInput
    val edgePx = edgeSlop.toPx()
    val thresholdPx = dragThreshold.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val w = size.width.toFloat()
        val h = size.height.toFloat()
        val nearEdge = down.position.y <= edgePx ||
            down.position.y >= h - edgePx ||
            down.position.x <= edgePx ||
            down.position.x >= w - edgePx
        if (!nearEdge) return@awaitEachGesture

        var revealed = false
        while (true) {
            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!revealed) {
                val dist = hypot(
                    change.position.x - down.position.x,
                    change.position.y - down.position.y,
                )
                if (dist >= thresholdPx) {
                    revealed = true
                    onReveal()
                }
            }
            if (!change.pressed) break
        }
    }
}

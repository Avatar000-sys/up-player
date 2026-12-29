package com.example.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.VideoScaleMode
import com.example.player.TimeFormatter
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MarqueeAccent
import com.example.ui.theme.PlayerGlassPanel
import com.example.ui.theme.PlayerOnControl
import com.example.ui.theme.PlayerOnControlMuted
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

sealed interface GestureOverlayState {
    data object None : GestureOverlayState
    data class DoubleTapSeek(val isForward: Boolean, val seconds: Int) : GestureOverlayState
    data class ScrubPreview(val targetMs: Long, val deltaMs: Long) : GestureOverlayState
    data class Brightness(val fraction: Float) : GestureOverlayState
    data class Volume(val fraction: Float) : GestureOverlayState
    data class ScaleChanged(val mode: VideoScaleMode) : GestureOverlayState
    data object SpeedBoost : GestureOverlayState
}

suspend fun PointerInputScope.detectPlayerGestures(
    isLocked: Boolean,
    gesturesEnabled: Boolean,
    edgeGuardPx: Float,
    longPressTimeoutMs: Long = 420L,
    doubleTapTimeoutMs: Long = 260L,
    onSingleTap: () -> Unit,
    onDoubleTapLeft: () -> Unit,
    onDoubleTapCenter: () -> Unit,
    onDoubleTapRight: () -> Unit,
    onLongPressStart: () -> Unit,
    onLongPressEnd: () -> Unit,
    onHorizontalDragStart: () -> Unit,
    onHorizontalDragDelta: (deltaPx: Float, widthPx: Float) -> Unit,
    onHorizontalDragEnd: () -> Unit,
    onVerticalLeftDrag: (fractionDelta: Float) -> Unit,
    onVerticalRightDrag: (fractionDelta: Float) -> Unit,
    onVerticalDragEnd: () -> Unit,
    onPinchToggle: () -> Unit,
) = coroutineScope {
    var lastTapTime = 0L
    var lastTapX = 0f
    var pendingSingleTapJob: kotlinx.coroutines.Job? = null

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val width = size.width.toFloat().coerceAtLeast(1f)
        val height = size.height.toFloat().coerceAtLeast(1f)

        val isEdgeStart = down.position.x < edgeGuardPx ||
            down.position.x > width - edgeGuardPx ||
            down.position.y < edgeGuardPx ||
            down.position.y > height - edgeGuardPx

        if (isLocked || !gesturesEnabled) {
            var moved = false
            do {
                val event = awaitPointerEvent()
                if (event.changes.any { (it.position - down.position).getDistance() > viewConfiguration.touchSlop }) {
                    moved = true
                }
            } while (event.changes.any { it.pressed })
            if (!moved) {
                onSingleTap()
            }
            return@awaitEachGesture
        }

        val startPos = down.position
        val touchSlop = viewConfiguration.touchSlop
        var totalDx = 0f
        var totalDy = 0f
        var gestureMode = GestureMode.NONE
        var longPressTriggered = false
        var pinchTriggered = false
        var anyMoved = false

        val longPressJob = launch {
            delay(longPressTimeoutMs)
            if (gestureMode == GestureMode.NONE && !anyMoved) {
                longPressTriggered = true
                gestureMode = GestureMode.LONG_PRESS
                pendingSingleTapJob?.cancel()
                onLongPressStart()
            }
        }

        try {
            while (true) {
                val event = awaitPointerEvent()
                val pressedChanges = event.changes.filter { it.pressed }
                if (pressedChanges.isEmpty()) break

                if (pressedChanges.size >= 2) {
                    longPressJob.cancel()
                    pendingSingleTapJob?.cancel()
                    val zoom = event.calculateZoom()
                    if (!pinchTriggered && abs(zoom - 1f) > 0.14f) {
                        pinchTriggered = true
                        gestureMode = GestureMode.PINCH
                        onPinchToggle()
                    }
                    event.changes.forEach { it.consume() }
                    continue
                }

                if (longPressTriggered) {
                    event.changes.forEach { it.consume() }
                    continue
                }

                val change = pressedChanges.first()
                val delta = change.positionChange()
                totalDx += delta.x
                totalDy += delta.y

                if (!anyMoved && (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop)) {
                    anyMoved = true
                    longPressJob.cancel()
                    if (!isEdgeStart && gestureMode == GestureMode.NONE) {
                        pendingSingleTapJob?.cancel()
                        gestureMode = if (abs(totalDx) > abs(totalDy) * 1.15f) {
                            onHorizontalDragStart()
                            GestureMode.HORIZONTAL_SCRUB
                        } else if (startPos.x < width / 2f) {
                            GestureMode.VERTICAL_LEFT
                        } else {
                            GestureMode.VERTICAL_RIGHT
                        }
                    }
                }

                when (gestureMode) {
                    GestureMode.HORIZONTAL_SCRUB -> {
                        change.consume()
                        onHorizontalDragDelta(delta.x, width)
                    }
                    GestureMode.VERTICAL_LEFT -> {
                        change.consume()
                        onVerticalLeftDrag(-delta.y / (height * 0.72f))
                    }
                    GestureMode.VERTICAL_RIGHT -> {
                        change.consume()
                        onVerticalRightDrag(-delta.y / (height * 0.72f))
                    }
                    else -> Unit
                }
            }
        } finally {
            longPressJob.cancel()
        }

        when (gestureMode) {
            GestureMode.LONG_PRESS -> onLongPressEnd()
            GestureMode.HORIZONTAL_SCRUB -> onHorizontalDragEnd()
            GestureMode.VERTICAL_LEFT, GestureMode.VERTICAL_RIGHT -> onVerticalDragEnd()
            GestureMode.PINCH -> Unit
            GestureMode.NONE -> {
                if (!anyMoved) {
                    val now = System.currentTimeMillis()
                    val isDoubleTap = (now - lastTapTime) < doubleTapTimeoutMs &&
                        abs(startPos.x - lastTapX) < width * 0.35f
                    if (isDoubleTap) {
                        pendingSingleTapJob?.cancel()
                        lastTapTime = 0L
                        val zone = startPos.x / width
                        when {
                            zone < 0.33f -> onDoubleTapLeft()
                            zone > 0.67f -> onDoubleTapRight()
                            else -> onDoubleTapCenter()
                        }
                    } else {
                        lastTapTime = now
                        lastTapX = startPos.x
                        pendingSingleTapJob?.cancel()
                        pendingSingleTapJob = launch {
                            delay(doubleTapTimeoutMs)
                            onSingleTap()
                        }
                    }
                }
            }
        }
    }
}

private enum class GestureMode {
    NONE,
    HORIZONTAL_SCRUB,
    VERTICAL_LEFT,
    VERTICAL_RIGHT,
    PINCH,
    LONG_PRESS,
}

@Composable
fun GestureFeedbackOverlay(
    overlayState: GestureOverlayState,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val fadeMs = if (reduceMotion) 0 else 180

    Box(modifier = modifier.fillMaxSize()) {
        val seekState = overlayState as? GestureOverlayState.DoubleTapSeek
        AnimatedVisibility(
            visible = seekState != null,
            enter = fadeIn(tween(fadeMs)) + scaleIn(tween(fadeMs), initialScale = 0.94f),
            exit = fadeOut(tween(fadeMs)),
            modifier = Modifier.fillMaxSize(),
        ) {
            seekState?.let { seek ->
                Row(modifier = Modifier.fillMaxSize()) {
                    if (seek.isForward) Box(modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .weight(0.9f)
                            .fillMaxHeight()
                            .clip(
                                RoundedCornerShape(
                                    topStart = if (seek.isForward) 160.dp else 0.dp,
                                    bottomStart = if (seek.isForward) 160.dp else 0.dp,
                                    topEnd = if (seek.isForward) 0.dp else 160.dp,
                                    bottomEnd = if (seek.isForward) 0.dp else 160.dp,
                                )
                            )
                            .background(
                                Brush.horizontalGradient(
                                    colors = if (seek.isForward) {
                                        listOf(MarqueeAccent.copy(alpha = 0.08f), Color.White.copy(alpha = 0.22f))
                                    } else {
                                        listOf(Color.White.copy(alpha = 0.22f), MarqueeAccent.copy(alpha = 0.08f))
                                    }
                                )
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (seek.isForward) {
                                    Icons.Outlined.FastForward
                                } else {
                                    Icons.Outlined.FastRewind
                                },
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(38.dp),
                            )
                            Text(
                                text = if (seek.isForward) "+${seek.seconds}s" else "-${seek.seconds}s",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                            )
                        }
                    }
                    if (!seek.isForward) Box(modifier = Modifier.weight(1f))
                }
            }
        }

        val scrubState = overlayState as? GestureOverlayState.ScrubPreview
        AnimatedVisibility(
            visible = scrubState != null,
            enter = fadeIn(tween(fadeMs)) + scaleIn(tween(fadeMs), initialScale = 0.88f),
            exit = fadeOut(tween(fadeMs)) + scaleOut(tween(fadeMs), targetScale = 0.92f),
            modifier = Modifier.align(Alignment.Center),
        ) {
            scrubState?.let { scrub ->
                PlayerGlassPanel(
                    shape = RoundedCornerShape(22.dp),
                    strong = true,
                    accentGlow = true,
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 26.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = TimeFormatter.formatTimestamp(scrub.targetMs),
                            style = MaterialTheme.typography.headlineMedium,
                            color = PlayerOnControl,
                        )
                        Text(
                            text = TimeFormatter.formatDelta(scrub.deltaMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF7CB9FF),
                        )
                    }
                }
            }
        }

        val levelFraction = when (overlayState) {
            is GestureOverlayState.Brightness -> overlayState.fraction
            is GestureOverlayState.Volume -> overlayState.fraction
            else -> null
        }
        val isBrightness = overlayState is GestureOverlayState.Brightness
        AnimatedVisibility(
            visible = levelFraction != null,
            enter = fadeIn(tween(fadeMs)) + scaleIn(tween(fadeMs), initialScale = 0.9f),
            exit = fadeOut(tween(fadeMs)) + scaleOut(tween(fadeMs), targetScale = 0.92f),
            modifier = Modifier.align(Alignment.Center),
        ) {
            levelFraction?.let { frac ->
                PlayerGlassPanel(
                    shape = RoundedCornerShape(22.dp),
                    strong = true,
                ) {
                    Row(
                        modifier = Modifier
                            .width(220.dp)
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = when {
                                isBrightness -> Icons.Outlined.Brightness6
                                frac <= 0.001f -> Icons.AutoMirrored.Outlined.VolumeOff
                                else -> Icons.AutoMirrored.Outlined.VolumeUp
                            },
                            contentDescription = stringResource(
                                if (isBrightness) R.string.player_brightness else R.string.player_volume,
                            ),
                            tint = PlayerOnControl,
                            modifier = Modifier.size(24.dp),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    if (isBrightness) R.string.player_brightness else R.string.player_volume,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = PlayerOnControlMuted,
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.2f)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(frac.coerceIn(0f, 1f))
                                        .height(5.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(MarqueeAccent, Color(0xFF70BAFF))
                                            )
                                        ),
                                )
                            }
                        }
                        Text(
                            text = "${(frac * 100f).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = PlayerOnControl,
                        )
                    }
                }
            }
        }

        val scaleState = overlayState as? GestureOverlayState.ScaleChanged
        AnimatedVisibility(
            visible = scaleState != null,
            enter = fadeIn(tween(fadeMs)) + scaleIn(tween(fadeMs), initialScale = 0.88f),
            exit = fadeOut(tween(fadeMs)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 80.dp),
        ) {
            scaleState?.let { scale ->
                PlayerGlassPanel(shape = CircleShape, strong = true) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AspectRatio,
                            contentDescription = null,
                            tint = PlayerOnControl,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(
                                if (scale.mode == VideoScaleMode.FILL) {
                                    R.string.player_scale_fill
                                } else {
                                    R.string.player_scale_fit
                                },
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = PlayerOnControl,
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = overlayState is GestureOverlayState.SpeedBoost,
            enter = fadeIn(tween(fadeMs)) + scaleIn(tween(fadeMs), initialScale = 0.88f),
            exit = fadeOut(tween(fadeMs)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 74.dp),
        ) {
            PlayerGlassPanel(shape = CircleShape, strong = true, accentGlow = true) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FastForward,
                        contentDescription = null,
                        tint = MarqueeAccent,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.player_speed_boost),
                        style = MaterialTheme.typography.labelLarge,
                        color = PlayerOnControl,
                    )
                }
            }
        }
    }
}

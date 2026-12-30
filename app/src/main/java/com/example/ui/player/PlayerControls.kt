package com.example.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Forward30
import androidx.compose.material.icons.outlined.Forward5
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Replay30
import androidx.compose.material.icons.outlined.Replay5
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PlaybackSpeeds
import com.example.data.VideoScaleMode
import com.example.player.AbLoopState
import com.example.player.PlayerUiState
import com.example.player.SleepTimerOption
import com.example.player.TimeFormatter
import com.example.ui.theme.GlassCircleSurface
import com.example.ui.theme.GlassMotion
import com.example.ui.theme.glassMenuContainerColor
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MarqueeAccent
import com.example.ui.theme.PlayerGlassPanel
import com.example.ui.theme.PlayerOnControl
import com.example.ui.theme.PlayerOnControlMuted
import com.example.ui.theme.PlayerScrubberBuffer
import com.example.ui.theme.PlayerScrubberTrack

@Composable
fun PlayerControlsOverlay(
    state: PlayerUiState,
    skipDurationSec: Int,
    onMenuExpandedChange: (Boolean) -> Unit,
    onDragStateChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onOpenFile: () -> Unit,
    onScreenshot: () -> Unit,
    onShowVideoInfo: () -> Unit,
    onOpenSettings: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onReplay: () -> Unit,
    onSkipBack: () -> Unit,
    onSkipForward: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleRemainingTime: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenTracks: () -> Unit,
    onOpenSpeed: () -> Unit,
    onToggleLoop: () -> Unit,
    onRotate: () -> Unit,
    onEnterPip: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onToggleScaleMode: () -> Unit,
    onToggleLock: () -> Unit,
    onPlayFromStart: () -> Unit,
    onDismissResumePrompt: () -> Unit,
    onOpenAbLoop: () -> Unit,
    onClearAbLoop: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onStepFrameBack: () -> Unit,
    onStepFrameForward: () -> Unit,
    onPreviousVideo: () -> Unit = {},
    onNextVideo: () -> Unit = {},
    onUserInteraction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val morphMs = if (reduceMotion) 0 else 180
    var overflowExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.58f),
                    0.26f to Color.Transparent,
                    0.68f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.68f),
                )
            )
            .safeDrawingPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        // Top glass bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassCircleSurface(
                onClick = onBack,
                darkGlass = true,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("player_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = PlayerOnControl,
                    modifier = Modifier.size(22.dp),
                )
            }

            PlayerGlassPanel(
                shape = CircleShape,
                modifier = Modifier.weight(1f, fill = false),
            ) {
                Text(
                    text = state.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = PlayerOnControl,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                )
            }

            if (state.hasVideoQueue) {
                PlayerGlassPanel(shape = CircleShape) {
                    Text(
                        text = stringResource(
                            R.string.video_queue_position,
                            state.videoQueueIndex + 1,
                            state.videoQueue.size,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = PlayerOnControlMuted,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            GlassCircleSurface(
                onClick = {
                    onUserInteraction()
                    onToggleLock()
                },
                darkGlass = true,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("player_lock_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = stringResource(R.string.cd_lock_controls),
                    tint = PlayerOnControl,
                    modifier = Modifier.size(21.dp),
                )
            }

            Box {
                GlassCircleSurface(
                    onClick = {
                        overflowExpanded = true
                        onMenuExpandedChange(true)
                        onUserInteraction()
                    },
                    darkGlass = true,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("player_overflow_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = PlayerOnControl,
                        modifier = Modifier.size(22.dp),
                    )
                }
                DropdownMenu(
                    expanded = overflowExpanded,
                    onDismissRequest = {
                        overflowExpanded = false
                        onMenuExpandedChange(false)
                    },
                    containerColor = glassMenuContainerColor(darkTheme = true),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_open), color = PlayerOnControl) },
                        leadingIcon = { Icon(Icons.Outlined.FolderOpen, null, tint = PlayerOnControl) },
                        onClick = {
                            overflowExpanded = false
                            onMenuExpandedChange(false)
                            onOpenFile()
                        },
                        modifier = Modifier.testTag("player_menu_open"),
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_screenshot), color = PlayerOnControl) },
                        leadingIcon = { Icon(Icons.Outlined.PhotoCamera, null, tint = PlayerOnControl) },
                        onClick = {
                            overflowExpanded = false
                            onMenuExpandedChange(false)
                            onScreenshot()
                        },
                        modifier = Modifier.testTag("player_menu_screenshot"),
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_ab_loop), color = PlayerOnControl) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Repeat,
                                contentDescription = null,
                                tint = if (state.abLoop.hasAnyPoint) Color(0xFF2EC4B6) else PlayerOnControl,
                            )
                        },
                        onClick = {
                            overflowExpanded = false
                            onMenuExpandedChange(false)
                            onOpenAbLoop()
                        },
                        modifier = Modifier.testTag("player_menu_ab_loop"),
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_sleep_timer), color = PlayerOnControl) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Timer,
                                contentDescription = null,
                                tint = if (state.sleepTimerOption != SleepTimerOption.OFF) MarqueeAccent else PlayerOnControl,
                            )
                        },
                        onClick = {
                            overflowExpanded = false
                            onMenuExpandedChange(false)
                            onOpenSleepTimer()
                        },
                        modifier = Modifier.testTag("player_menu_sleep_timer"),
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_video_info), color = PlayerOnControl) },
                        leadingIcon = { Icon(Icons.Outlined.Info, null, tint = PlayerOnControl) },
                        onClick = {
                            overflowExpanded = false
                            onMenuExpandedChange(false)
                            onShowVideoInfo()
                        },
                        modifier = Modifier.testTag("player_menu_info"),
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_settings), color = PlayerOnControl) },
                        leadingIcon = { Icon(Icons.Outlined.Settings, null, tint = PlayerOnControl) },
                        onClick = {
                            overflowExpanded = false
                            onMenuExpandedChange(false)
                            onOpenSettings()
                        },
                        modifier = Modifier.testTag("player_menu_settings"),
                    )
                }
            }
        }

        // Center frosted transport controls — compact layout so all buttons fit cleanly on phones
        Row(
            modifier = Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (state.hasVideoQueue) 12.dp else 20.dp),
        ) {
            if (state.hasVideoQueue) {
                GlassCircleSurface(
                    onClick = {
                        if (state.hasPreviousVideo) {
                            onUserInteraction()
                            onPreviousVideo()
                        }
                    },
                    darkGlass = true,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("player_previous_video_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SkipPrevious,
                        contentDescription = stringResource(R.string.cd_previous_video),
                        tint = if (state.hasPreviousVideo) PlayerOnControl else PlayerOnControlMuted.copy(alpha = 0.35f),
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            if (!state.isEnded) {
                GlassCircleSurface(
                    onClick = {
                        onUserInteraction()
                        onSkipBack()
                    },
                    darkGlass = true,
                    modifier = Modifier
                        .size(56.dp)
                        .testTag("player_skip_back_button"),
                ) {
                    Icon(
                        imageVector = skipBackIcon(skipDurationSec),
                        contentDescription = stringResource(R.string.cd_skip_back, skipDurationSec),
                        tint = PlayerOnControl,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            val centerActionKey = when {
                state.isEnded -> "replay"
                state.isPlaying -> "pause"
                else -> "play"
            }

            GlassCircleSurface(
                onClick = {
                    onUserInteraction()
                    if (state.isEnded) onReplay() else onTogglePlayPause()
                },
                active = state.isEnded,
                darkGlass = true,
                modifier = Modifier
                    .size(76.dp)
                    .testTag(if (state.isEnded) "player_replay_button" else "player_play_pause_button"),
            ) {
                AnimatedContent(
                    targetState = centerActionKey,
                    transitionSpec = {
                        (fadeIn(tween(morphMs)) + scaleIn(tween(morphMs), initialScale = 0.72f)) togetherWith
                            (fadeOut(tween(morphMs)) + scaleOut(tween(morphMs), targetScale = 0.72f))
                    },
                    label = "play_pause_morph",
                ) { mode ->
                    Icon(
                        imageVector = when (mode) {
                            "replay" -> Icons.Outlined.Replay
                            "pause" -> Icons.Outlined.Pause
                            else -> Icons.Outlined.PlayArrow
                        },
                        contentDescription = when (mode) {
                            "replay" -> stringResource(R.string.cd_replay)
                            "pause" -> stringResource(R.string.cd_pause)
                            else -> stringResource(R.string.cd_play)
                        },
                        tint = PlayerOnControl,
                        modifier = Modifier.size(40.dp),
                    )
                }
            }

            if (!state.isEnded) {
                GlassCircleSurface(
                    onClick = {
                        onUserInteraction()
                        onSkipForward()
                    },
                    darkGlass = true,
                    modifier = Modifier
                        .size(56.dp)
                        .testTag("player_skip_forward_button"),
                ) {
                    Icon(
                        imageVector = skipForwardIcon(skipDurationSec),
                        contentDescription = stringResource(R.string.cd_skip_forward, skipDurationSec),
                        tint = PlayerOnControl,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            if (state.hasVideoQueue) {
                GlassCircleSurface(
                    onClick = {
                        if (state.hasNextVideo) {
                            onUserInteraction()
                            onNextVideo()
                        }
                    },
                    darkGlass = true,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("player_next_video_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SkipNext,
                        contentDescription = stringResource(R.string.cd_next_video),
                        tint = if (state.hasNextVideo) PlayerOnControl else PlayerOnControlMuted.copy(alpha = 0.35f),
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }

        // Bottom floating smoked-glass dock
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!state.isEnded && !state.isPlaying) {
                PlayerGlassPanel(shape = CircleShape) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        IconButton(
                            onClick = {
                                onUserInteraction()
                                onStepFrameBack()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_step_back_frame_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ChevronLeft,
                                contentDescription = stringResource(R.string.cd_step_back_frame),
                                tint = PlayerOnControl,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Text(
                            text = stringResource(R.string.player_frame_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = PlayerOnControlMuted,
                        )
                        IconButton(
                            onClick = {
                                onUserInteraction()
                                onStepFrameForward()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_step_forward_frame_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = stringResource(R.string.cd_step_forward_frame),
                                tint = PlayerOnControl,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
            state.resumePromptPositionMs?.let { resumedMs ->
                PlayerGlassPanel(
                    shape = CircleShape,
                    strong = true,
                    accentGlow = true,
                ) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.player_resumed_at,
                                TimeFormatter.formatTimestamp(resumedMs),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = PlayerOnControl,
                        )
                        Surface(
                            shape = CircleShape,
                            color = MarqueeAccent,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    onUserInteraction()
                                    onPlayFromStart()
                                }
                                .testTag("player_play_from_start_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.player_play_from_start),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                        IconButton(
                            onClick = onDismissResumePrompt,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Text("×", color = PlayerOnControlMuted, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }

            if (state.abLoop.hasAnyPoint || state.sleepTimerOption != SleepTimerOption.OFF) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.abLoop.hasAnyPoint) {
                        val aMs = state.abLoop.startMs
                        val bMs = state.abLoop.endMs
                        val badgeText = when {
                            aMs != null && bMs != null -> stringResource(
                                R.string.player_ab_badge_full,
                                TimeFormatter.formatTimestamp(aMs),
                                TimeFormatter.formatTimestamp(bMs),
                            )
                            aMs != null -> stringResource(
                                R.string.player_ab_badge_a,
                                TimeFormatter.formatTimestamp(aMs),
                            )
                            else -> stringResource(
                                R.string.player_ab_badge_b,
                                TimeFormatter.formatTimestamp(bMs ?: 0L),
                            )
                        }
                        PlayerGlassPanel(shape = CircleShape, accentGlow = state.abLoop.isActive) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 14.dp, end = 2.dp),
                            ) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF7BE8DF),
                                    modifier = Modifier.clickable {
                                        onUserInteraction()
                                        onOpenAbLoop()
                                    },
                                )
                                IconButton(
                                    onClick = {
                                        onUserInteraction()
                                        onClearAbLoop()
                                    },
                                    modifier = Modifier.testTag("player_ab_clear_badge"),
                                ) {
                                    Text(
                                        text = "×",
                                        color = PlayerOnControlMuted,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                }
                            }
                        }
                    }

                    if (state.sleepTimerOption != SleepTimerOption.OFF) {
                        val sleepLabel = when {
                            state.sleepTimerOption == SleepTimerOption.END_OF_TRACK ->
                                stringResource(R.string.player_sleep_end_active)
                            state.sleepRemainingSeconds != null ->
                                stringResource(
                                    R.string.music_sleep_active,
                                    TimeFormatter.formatTimestamp(state.sleepRemainingSeconds * 1000L),
                                )
                            else -> ""
                        }
                        if (sleepLabel.isNotEmpty()) {
                            PlayerGlassPanel(shape = CircleShape, accentGlow = true) {
                                Text(
                                    text = sleepLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF9AC9FF),
                                    modifier = Modifier
                                        .clickable {
                                            onUserInteraction()
                                            onOpenSleepTimer()
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            }

            PlayerGlassPanel(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    // Glowing seekbar row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = TimeFormatter.formatTimestamp(state.positionMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = PlayerOnControl,
                            modifier = Modifier.padding(start = 6.dp),
                        )

                        MarqueeSeekBar(
                            positionMs = state.positionMs,
                            bufferedMs = state.bufferedPositionMs,
                            durationMs = state.durationMs,
                            abLoop = state.abLoop,
                            enabled = state.durationMs > 0L,
                            onSeekTo = onSeekTo,
                            onDragStateChange = { dragging ->
                                onDragStateChange(dragging)
                                onUserInteraction()
                            },
                            modifier = Modifier.weight(1f),
                        )

                        val endLabel = if (state.showRemainingTime && state.durationMs > 0L) {
                            TimeFormatter.formatRemaining(state.positionMs, state.durationMs)
                        } else {
                            TimeFormatter.formatDuration(state.durationMs)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = state.durationMs > 0L) {
                                    onUserInteraction()
                                    onToggleRemainingTime()
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                                .testTag("player_duration_toggle"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = endLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = PlayerOnControl,
                            )
                        }
                    }

                    // Bottom utility icons row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = {
                                onUserInteraction()
                                onToggleMute()
                            },
                            modifier = Modifier.testTag("player_mute_button"),
                        ) {
                            AnimatedContent(
                                targetState = state.isMuted,
                                transitionSpec = { fadeIn(tween(morphMs)) togetherWith fadeOut(tween(morphMs)) },
                                label = "mute_morph",
                            ) { muted ->
                                Icon(
                                    imageVector = if (muted) {
                                        Icons.AutoMirrored.Outlined.VolumeOff
                                    } else {
                                        Icons.AutoMirrored.Outlined.VolumeUp
                                    },
                                    contentDescription = stringResource(
                                        if (muted) R.string.cd_unmute else R.string.cd_mute,
                                    ),
                                    tint = if (muted) MarqueeAccent else PlayerOnControl,
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                onUserInteraction()
                                onOpenTracks()
                            },
                            modifier = Modifier.testTag("player_tracks_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Subtitles,
                                contentDescription = stringResource(R.string.cd_tracks),
                                tint = if (!state.subtitlesDisabled) MarqueeAccent else PlayerOnControl,
                            )
                        }

                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    onUserInteraction()
                                    onOpenSpeed()
                                }
                                .padding(horizontal = 10.dp)
                                .testTag("player_speed_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Speed,
                                    contentDescription = stringResource(R.string.cd_speed),
                                    tint = if (state.playbackSpeed != 1.0f) MarqueeAccent else PlayerOnControl,
                                    modifier = Modifier.size(20.dp),
                                )
                                if (state.playbackSpeed != 1.0f) {
                                    Text(
                                        text = PlaybackSpeeds.format(state.playbackSpeed),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MarqueeAccent,
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = {
                                onUserInteraction()
                                onToggleLoop()
                            },
                            modifier = Modifier.testTag("player_loop_button"),
                        ) {
                            AnimatedContent(
                                targetState = state.isLooping,
                                transitionSpec = { fadeIn(tween(morphMs)) togetherWith fadeOut(tween(morphMs)) },
                                label = "loop_morph",
                            ) { looping ->
                                Icon(
                                    imageVector = if (looping) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat,
                                    contentDescription = stringResource(
                                        if (looping) R.string.cd_loop_on else R.string.cd_loop_off,
                                    ),
                                    tint = if (looping) MarqueeAccent else PlayerOnControl,
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                onUserInteraction()
                                onToggleScaleMode()
                            },
                            modifier = Modifier.testTag("player_scale_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AspectRatio,
                                contentDescription = stringResource(R.string.cd_scale_mode),
                                tint = if (state.scaleMode == VideoScaleMode.FILL) MarqueeAccent else PlayerOnControl,
                            )
                        }

                        IconButton(
                            onClick = {
                                onUserInteraction()
                                onRotate()
                            },
                            modifier = Modifier.testTag("player_rotate_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ScreenRotation,
                                contentDescription = stringResource(R.string.cd_rotate),
                                tint = PlayerOnControl,
                            )
                        }

                        IconButton(
                            onClick = {
                                onUserInteraction()
                                onEnterPip()
                            },
                            modifier = Modifier.testTag("player_pip_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PictureInPictureAlt,
                                contentDescription = stringResource(R.string.cd_pip),
                                tint = PlayerOnControl,
                            )
                        }

                        IconButton(
                            onClick = {
                                onUserInteraction()
                                onToggleFullscreen()
                            },
                            modifier = Modifier.testTag("player_fullscreen_button"),
                        ) {
                            AnimatedContent(
                                targetState = state.isFullscreen,
                                transitionSpec = { fadeIn(tween(morphMs)) togetherWith fadeOut(tween(morphMs)) },
                                label = "fullscreen_morph",
                            ) { full ->
                                Icon(
                                    imageVector = if (full) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                                    contentDescription = stringResource(
                                        if (full) R.string.cd_exit_fullscreen else R.string.cd_enter_fullscreen,
                                    ),
                                    tint = PlayerOnControl,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlayerLockedOverlay(
    showUnlockButton: Boolean,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!showUnlockButton) return
    Box(
        modifier = modifier
            .safeDrawingPadding()
            .padding(16.dp),
    ) {
        PlayerGlassPanel(
            shape = CircleShape,
            strong = true,
            accentGlow = true,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .clip(CircleShape)
                .clickable(onClick = onUnlock)
                .testTag("player_unlock_button"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.LockOpen,
                    contentDescription = stringResource(R.string.cd_unlock_controls),
                    tint = PlayerOnControl,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(R.string.cd_unlock_controls),
                    style = MaterialTheme.typography.labelLarge,
                    color = PlayerOnControl,
                )
            }
        }
    }
}

@Composable
private fun MarqueeSeekBar(
    positionMs: Long,
    bufferedMs: Long,
    durationMs: Long,
    abLoop: AbLoopState = AbLoopState(),
    enabled: Boolean,
    onSeekTo: (Long) -> Unit,
    onDragStateChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val thumbRadiusDp by animateDpAsState(
        targetValue = if (isDragging) 10.dp else 7.dp,
        animationSpec = GlassMotion.DpSpring,
        label = "seek_thumb_radius",
    )

    val activeFraction = if (isDragging) {
        dragFraction
    } else if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val bufferedFraction = if (durationMs > 0L) {
        (bufferedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val seekBarCd = stringResource(R.string.cd_seek_bar)

    Box(
        modifier = modifier
            .height(48.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .semantics {
                contentDescription = seekBarCd
                progressBarRangeInfo = ProgressBarRangeInfo(activeFraction, 0f..1f)
            }
            .pointerInput(enabled, durationMs) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val frac = (offset.x / widthPx).coerceIn(0f, 1f)
                    onSeekTo((frac * durationMs).toLong())
                }
            }
            .pointerInput(enabled, durationMs) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        onDragStateChange(true)
                        dragFraction = (offset.x / widthPx).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        onSeekTo((dragFraction * durationMs).toLong())
                        isDragging = false
                        onDragStateChange(false)
                    },
                    onDragCancel = {
                        isDragging = false
                        onDragStateChange(false)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / widthPx).coerceIn(0f, 1f)
                    },
                )
            }
            .testTag("player_seek_bar"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp),
        ) {
            val centerY = size.height / 2f
            val trackHeight = 4.5.dp.toPx()
            val startX = 8.dp.toPx()
            val endX = size.width - 8.dp.toPx()
            val trackWidth = (endX - startX).coerceAtLeast(1f)

            drawLine(
                color = PlayerScrubberTrack,
                start = Offset(startX, centerY),
                end = Offset(endX, centerY),
                strokeWidth = trackHeight,
                cap = StrokeCap.Round,
            )

            val bufferEndX = startX + trackWidth * bufferedFraction
            drawLine(
                color = PlayerScrubberBuffer,
                start = Offset(startX, centerY),
                end = Offset(bufferEndX, centerY),
                strokeWidth = trackHeight,
                cap = StrokeCap.Round,
            )

            val progressX = startX + trackWidth * activeFraction
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(MarqueeAccent, Color(0xFF69B7FF)),
                    startX = startX,
                    endX = progressX.coerceAtLeast(startX + 1f),
                ),
                start = Offset(startX, centerY),
                end = Offset(progressX, centerY),
                strokeWidth = trackHeight,
                cap = StrokeCap.Round,
            )

            // A–B Loop range highlight and point markers
            if (durationMs > 0L && abLoop.hasAnyPoint) {
                val loopColor = Color(0xFF2EC4B6)
                val aFrac = abLoop.startMs?.let { (it.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) }
                val bFrac = abLoop.endMs?.let { (it.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) }
                if (aFrac != null && bFrac != null && bFrac > aFrac) {
                    drawLine(
                        color = loopColor.copy(alpha = 0.85f),
                        start = Offset(startX + trackWidth * aFrac, centerY),
                        end = Offset(startX + trackWidth * bFrac, centerY),
                        strokeWidth = trackHeight + 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                aFrac?.let { frac ->
                    val x = startX + trackWidth * frac
                    drawLine(
                        color = Color(0xFF7BE8DF),
                        start = Offset(x, centerY - 9.dp.toPx()),
                        end = Offset(x, centerY + 9.dp.toPx()),
                        strokeWidth = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                bFrac?.let { frac ->
                    val x = startX + trackWidth * frac
                    drawLine(
                        color = loopColor,
                        start = Offset(x, centerY - 9.dp.toPx()),
                        end = Offset(x, centerY + 9.dp.toPx()),
                        strokeWidth = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }

            // Luminous glow around thumb
            val thumbRadius = thumbRadiusDp.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        MarqueeAccent.copy(alpha = if (isDragging) 0.55f else 0.32f),
                        Color.Transparent,
                    ),
                    center = Offset(progressX, centerY),
                    radius = thumbRadius * 2.2f,
                ),
                radius = thumbRadius * 2.2f,
                center = Offset(progressX, centerY),
            )
            drawCircle(
                color = Color.White,
                radius = thumbRadius,
                center = Offset(progressX, centerY),
            )
            drawCircle(
                color = MarqueeAccent,
                radius = thumbRadius * 0.44f,
                center = Offset(progressX, centerY),
            )
        }
    }
}

private fun skipBackIcon(seconds: Int): ImageVector = when (seconds) {
    5 -> Icons.Outlined.Replay5
    30 -> Icons.Outlined.Replay30
    else -> Icons.Outlined.Replay10
}

private fun skipForwardIcon(seconds: Int): ImageVector = when (seconds) {
    5 -> Icons.Outlined.Forward5
    30 -> Icons.Outlined.Forward30
    else -> Icons.Outlined.Forward10
}

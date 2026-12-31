package com.example.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PlaybackSpeeds
import com.example.data.TrackOption
import com.example.data.VideoError
import com.example.data.VideoInfo
import com.example.player.AbLoopState
import com.example.player.SleepTimerOption
import com.example.player.TimeFormatter
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassDialog
import com.example.ui.theme.GlassSheet
import com.example.ui.theme.MarqueeAccent
import com.example.ui.theme.MarqueeError
import com.example.ui.theme.PlayerGlassPanel
import com.example.ui.theme.PlayerOnControl
import com.example.ui.theme.PlayerOnControlMuted

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TracksSheet(
    videoTracks: List<TrackOption>,
    isVideoQualityAuto: Boolean,
    activeVideoQualityLabel: String?,
    audioTracks: List<TrackOption>,
    subtitleTracks: List<TrackOption>,
    subtitlesDisabled: Boolean,
    onSelectVideoQuality: (TrackOption?) -> Unit,
    onSelectAudio: (TrackOption) -> Unit,
    onSelectSubtitle: (TrackOption?) -> Unit,
    onLoadExternalSubtitle: () -> Unit,
    onDismiss: () -> Unit,
) {
    GlassSheet(
        onDismissRequest = onDismiss,
        darkTheme = true,
        contentColor = PlayerOnControl,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.tracks_title),
                style = MaterialTheme.typography.titleLarge,
                color = PlayerOnControl,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            if (videoTracks.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.tracks_video_section),
                    style = MaterialTheme.typography.labelMedium,
                    color = PlayerOnControlMuted,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
                PlayerGlassPanel(shape = RoundedCornerShape(18.dp)) {
                    Column {
                        val autoLabel = if (!activeVideoQualityLabel.isNullOrBlank()) {
                            stringResource(R.string.tracks_video_auto_current, activeVideoQualityLabel)
                        } else {
                            stringResource(R.string.tracks_video_auto)
                        }
                        TrackOptionRow(
                            label = autoLabel,
                            selected = isVideoQualityAuto,
                            onClick = {
                                onSelectVideoQuality(null)
                                onDismiss()
                            },
                            testTag = "track_video_auto",
                        )
                        videoTracks.forEach { track ->
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                            TrackOptionRow(
                                label = track.label,
                                selected = !isVideoQualityAuto && track.isSelected,
                                onClick = {
                                    onSelectVideoQuality(track)
                                    onDismiss()
                                },
                                testTag = "track_video_${track.id}",
                            )
                        }
                    }
                }
                if (videoTracks.size == 1) {
                    Text(
                        text = stringResource(R.string.tracks_video_single),
                        style = MaterialTheme.typography.bodySmall,
                        color = PlayerOnControlMuted,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }

            Text(
                text = stringResource(R.string.tracks_audio_section),
                style = MaterialTheme.typography.labelMedium,
                color = PlayerOnControlMuted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
            if (audioTracks.isEmpty()) {
                Text(
                    text = stringResource(R.string.tracks_no_audio),
                    style = MaterialTheme.typography.bodyMedium,
                    color = PlayerOnControlMuted,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            } else {
                PlayerGlassPanel(shape = RoundedCornerShape(18.dp)) {
                    Column {
                        audioTracks.forEachIndexed { index, track ->
                            TrackOptionRow(
                                label = track.label,
                                selected = track.isSelected,
                                onClick = {
                                    onSelectAudio(track)
                                    onDismiss()
                                },
                            )
                            if (index < audioTracks.lastIndex) {
                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                            }
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.tracks_subtitle_section),
                style = MaterialTheme.typography.labelMedium,
                color = PlayerOnControlMuted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
            PlayerGlassPanel(shape = RoundedCornerShape(18.dp)) {
                Column {
                    TrackOptionRow(
                        label = stringResource(R.string.tracks_subtitles_off),
                        selected = subtitlesDisabled,
                        onClick = {
                            onSelectSubtitle(null)
                            onDismiss()
                        },
                        testTag = "track_subtitles_off",
                    )
                    if (subtitleTracks.isNotEmpty()) {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        subtitleTracks.forEachIndexed { index, track ->
                            TrackOptionRow(
                                label = track.label,
                                selected = !subtitlesDisabled && track.isSelected,
                                onClick = {
                                    onSelectSubtitle(track)
                                    onDismiss()
                                },
                            )
                            if (index < subtitleTracks.lastIndex) {
                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                            }
                        }
                    }
                }
            }

            if (subtitleTracks.isEmpty()) {
                Text(
                    text = stringResource(R.string.tracks_no_subtitles),
                    style = MaterialTheme.typography.bodySmall,
                    color = PlayerOnControlMuted,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.08f))
                        ),
                        shape = CircleShape,
                    )
                    .clickable {
                        onDismiss()
                        onLoadExternalSubtitle()
                    }
                    .testTag("load_external_subtitle_button"),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Subtitles,
                        contentDescription = null,
                        tint = PlayerOnControl,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.tracks_load_external),
                        style = MaterialTheme.typography.labelLarge,
                        color = PlayerOnControl,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeedSheet(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    GlassSheet(
        onDismissRequest = onDismiss,
        darkTheme = true,
        contentColor = PlayerOnControl,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.speed_title),
                style = MaterialTheme.typography.titleLarge,
                color = PlayerOnControl,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            PlayerGlassPanel(shape = RoundedCornerShape(18.dp)) {
                Column {
                    PlaybackSpeeds.ALL.forEachIndexed { index, speed ->
                        val selected = currentSpeed == speed
                        TrackOptionRow(
                            label = PlaybackSpeeds.format(speed),
                            selected = selected,
                            onClick = {
                                onSelectSpeed(speed)
                                onDismiss()
                            },
                            testTag = "speed_option_${speed}",
                        )
                        if (index < PlaybackSpeeds.ALL.lastIndex) {
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun TrackOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) Color(0xFF7CB9FF) else PlayerOnControl,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = MarqueeAccent,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun VideoInfoDialog(
    info: VideoInfo,
    onDismiss: () -> Unit,
) {
    val unknown = stringResource(R.string.info_unknown)
    val none = stringResource(R.string.info_none)
    val resolutionText = if (info.width > 0 && info.height > 0) "${info.width} × ${info.height}" else unknown
    val sizeText = TimeFormatter.formatFileSize(info.sizeBytes) ?: unknown
    val durationText = if (info.durationMs > 0L) TimeFormatter.formatDuration(info.durationMs) else unknown

    GlassDialog(
        onDismissRequest = onDismiss,
        darkTheme = true,
        title = { Text(stringResource(R.string.info_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoRow(stringResource(R.string.info_name), info.name.ifBlank { unknown })
                InfoRow(stringResource(R.string.info_size), sizeText)
                InfoRow(stringResource(R.string.info_duration), durationText)
                InfoRow(stringResource(R.string.info_resolution), resolutionText)
                InfoRow(stringResource(R.string.info_video_codec), info.videoCodec ?: unknown)
                InfoRow(stringResource(R.string.info_audio_codec), info.audioCodec ?: none)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close), color = Color(0xFF7CB9FF))
            }
        },
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = PlayerOnControlMuted,
            modifier = Modifier.weight(0.4f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = PlayerOnControl,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.6f),
        )
    }
}

@Composable
fun PlayerErrorOverlay(
    error: VideoError,
    onRetry: () -> Unit,
    onOpenAnother: () -> Unit,
    onRemoveFromRecent: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.86f))
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        PlayerGlassPanel(
            shape = RoundedCornerShape(28.dp),
            strong = true,
            modifier = Modifier.widthIn(max = 460.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = MarqueeError,
                    modifier = Modifier.size(54.dp),
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = error.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = PlayerOnControl,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = error.message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = PlayerOnControlMuted,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(24.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlassButton(
                        onClick = onOpenAnother,
                        primary = true,
                        darkTheme = true,
                        modifier = Modifier.testTag("error_open_another_button"),
                    ) {
                        Icon(Icons.Outlined.FolderOpen, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.action_open_file), color = Color.White)
                    }
                    GlassButton(
                        onClick = onRetry,
                        darkTheme = true,
                        blurEnabled = false,
                        modifier = Modifier.testTag("error_retry_button"),
                    ) {
                        Text(stringResource(R.string.action_retry), color = PlayerOnControl)
                    }
                }

                if (error.canOfferRemoveFromRecent) {
                    Spacer(modifier = Modifier.height(18.dp))
                    Text(
                        text = stringResource(R.string.error_remove_broken_prompt),
                        style = MaterialTheme.typography.bodySmall,
                        color = PlayerOnControlMuted,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(
                        onClick = onRemoveFromRecent,
                        colors = ButtonDefaults.textButtonColors(contentColor = MarqueeError),
                        modifier = Modifier.testTag("error_remove_recent_button"),
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.error_remove_from_recent))
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = onBack) {
                    Text(stringResource(R.string.cd_back), color = PlayerOnControlMuted)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AbLoopSheet(
    abLoop: AbLoopState,
    currentPositionMs: Long,
    onSetA: () -> Unit,
    onSetB: () -> Unit,
    onJumpA: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val notSet = stringResource(R.string.player_ab_not_set)
    GlassSheet(
        onDismissRequest = onDismiss,
        darkTheme = true,
        contentColor = PlayerOnControl,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.player_ab_title),
                style = MaterialTheme.typography.titleLarge,
                color = PlayerOnControl,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Text(
                text = stringResource(R.string.player_ab_hint),
                style = MaterialTheme.typography.bodySmall,
                color = PlayerOnControlMuted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            PlayerGlassPanel(shape = RoundedCornerShape(18.dp)) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    InfoRow(
                        label = stringResource(R.string.player_ab_point_a),
                        value = abLoop.startMs?.let(TimeFormatter::formatTimestamp) ?: notSet,
                    )
                    InfoRow(
                        label = stringResource(R.string.player_ab_point_b),
                        value = abLoop.endMs?.let(TimeFormatter::formatTimestamp) ?: notSet,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onSetA,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = MarqueeAccent),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ab_set_a_button"),
                ) {
                    Text(
                        stringResource(
                            R.string.player_ab_set_a,
                            TimeFormatter.formatTimestamp(currentPositionMs),
                        ),
                        maxLines = 1,
                    )
                }
                Button(
                    onClick = onSetB,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2EC4B6)),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ab_set_b_button"),
                ) {
                    Text(
                        stringResource(
                            R.string.player_ab_set_b,
                            TimeFormatter.formatTimestamp(currentPositionMs),
                        ),
                        maxLines = 1,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        onJumpA()
                        onDismiss()
                    },
                    enabled = abLoop.startMs != null,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ab_jump_a_button"),
                ) {
                    Text(
                        text = stringResource(R.string.player_ab_jump_a),
                        color = if (abLoop.startMs != null) PlayerOnControl else PlayerOnControlMuted.copy(alpha = 0.45f),
                    )
                }
                TextButton(
                    onClick = {
                        onClear()
                        onDismiss()
                    },
                    enabled = abLoop.hasAnyPoint,
                    colors = ButtonDefaults.textButtonColors(contentColor = MarqueeError),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ab_clear_button"),
                ) {
                    Text(stringResource(R.string.player_ab_clear))
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoSleepTimerSheet(
    selected: SleepTimerOption,
    onSelect: (SleepTimerOption) -> Unit,
    onDismiss: () -> Unit,
) {
    GlassSheet(
        onDismissRequest = onDismiss,
        darkTheme = true,
        contentColor = PlayerOnControl,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.music_sleep_timer_title),
                style = MaterialTheme.typography.titleLarge,
                color = PlayerOnControl,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            PlayerGlassPanel(shape = RoundedCornerShape(18.dp)) {
                Column {
                    SleepTimerOption.entries.forEachIndexed { index, option ->
                        val label = when (option) {
                            SleepTimerOption.OFF -> stringResource(R.string.music_sleep_off)
                            SleepTimerOption.END_OF_TRACK -> stringResource(R.string.player_sleep_end_of_video)
                            else -> stringResource(R.string.music_sleep_minutes, option.minutes ?: 0)
                        }
                        TrackOptionRow(
                            label = label,
                            selected = selected == option,
                            onClick = {
                                onSelect(option)
                                onDismiss()
                            },
                            testTag = "video_sleep_${option.name.lowercase()}",
                        )
                        if (index < SleepTimerOption.entries.lastIndex) {
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

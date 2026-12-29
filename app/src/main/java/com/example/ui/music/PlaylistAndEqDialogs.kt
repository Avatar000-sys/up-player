package com.example.ui.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PlaylistEntity
import com.example.player.EqualizerPreset
import com.example.player.EqualizerUiState
import com.example.ui.theme.MarqueeAccent
import com.example.ui.theme.PlayerGlassPanel
import com.example.ui.theme.PlayerOnControl
import com.example.ui.theme.PlayerOnControlMuted
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun PlaylistNameDialog(
    title: String,
    confirmLabel: String,
    initialName: String = "",
    darkTheme: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    val valid = name.trim().isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (darkTheme) Color(0xEC1E2330) else Color(0xF5FFFFFF),
        shape = RoundedCornerShape(22.dp),
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 40) name = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.music_playlist_name_hint)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("playlist_name_input"),
                shape = RoundedCornerShape(14.dp),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim()) },
                enabled = valid,
                modifier = Modifier.testTag("confirm_playlist_name_button"),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun DeletePlaylistDialog(
    playlist: PlaylistEntity,
    darkTheme: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (darkTheme) Color(0xEC1E2330) else Color(0xF5FFFFFF),
        shape = RoundedCornerShape(22.dp),
        title = { Text(stringResource(R.string.music_playlist_delete_title)) },
        text = { Text(stringResource(R.string.music_playlist_delete_message, playlist.name)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("confirm_delete_playlist_button"),
            ) {
                Text(stringResource(R.string.music_playlist_delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
    playlists: List<PlaylistEntity>,
    memberships: Map<Long, List<String>>,
    trackUri: String,
    darkGlass: Boolean,
    onTogglePlaylist: (PlaylistEntity) -> Unit,
    onCreateNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val contentColor = if (darkGlass) PlayerOnControl else MaterialTheme.colorScheme.onSurface
    val mutedColor = if (darkGlass) PlayerOnControlMuted else MaterialTheme.colorScheme.onSurfaceVariant

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (darkGlass) Color(0xEB151923) else Color(0xF5FFFFFF),
        contentColor = contentColor,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.music_playlist_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = contentColor,
                )
                TextButton(
                    onClick = onCreateNew,
                    modifier = Modifier.testTag("sheet_new_playlist_button"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                        text = stringResource(R.string.music_playlist_new),
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }

            if (playlists.isEmpty()) {
                Text(
                    text = stringResource(R.string.music_playlist_no_playlists),
                    style = MaterialTheme.typography.bodyMedium,
                    color = mutedColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 16.dp),
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (darkGlass) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f)
                        ),
                ) {
                    playlists.forEachIndexed { index, playlist ->
                        val isMember = memberships[playlist.id].orEmpty().contains(trackUri)
                        val count = memberships[playlist.id].orEmpty().size
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onTogglePlaylist(playlist) }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("playlist_toggle_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.QueueMusic,
                                contentDescription = null,
                                tint = if (isMember) MarqueeAccent else mutedColor,
                                modifier = Modifier.size(22.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = contentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (count == 1) {
                                        stringResource(R.string.music_song_count_one)
                                    } else {
                                        stringResource(R.string.music_songs_count, count)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = mutedColor,
                                )
                            }
                            if (isMember) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = MarqueeAccent,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        if (index < playlists.lastIndex) {
                            HorizontalDivider(
                                color = if (darkGlass) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f),
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerSheet(
    state: EqualizerUiState,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqualizerPreset) -> Unit,
    onBandLevelChanged: (Int, Int) -> Unit,
    onBassBoostChanged: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xEB151923),
        contentColor = PlayerOnControl,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.GraphicEq, contentDescription = null, tint = MarqueeAccent)
                    Text(
                        text = stringResource(R.string.music_eq_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = PlayerOnControl,
                    )
                }
                Switch(
                    checked = state.isEnabled,
                    enabled = state.isAvailable,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("eq_enable_switch"),
                )
            }

            if (!state.isAvailable) {
                PlayerGlassPanel(shape = RoundedCornerShape(18.dp)) {
                    Text(
                        text = stringResource(R.string.music_eq_unavailable),
                        style = MaterialTheme.typography.bodyMedium,
                        color = PlayerOnControlMuted,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                // Preset pills
                val presets = listOf(
                    EqualizerPreset.FLAT to R.string.music_eq_preset_flat,
                    EqualizerPreset.BASS to R.string.music_eq_preset_bass,
                    EqualizerPreset.VOCAL to R.string.music_eq_preset_vocal,
                    EqualizerPreset.ACOUSTIC to R.string.music_eq_preset_acoustic,
                    EqualizerPreset.ELECTRONIC to R.string.music_eq_preset_electronic,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presets.forEach { (preset, labelRes) ->
                        val selected = state.preset == preset
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) {
                                        Brush.horizontalGradient(listOf(Color(0xFF6C63FF), MarqueeAccent))
                                    } else {
                                        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.06f)))
                                    },
                                    CircleShape,
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) Color.White.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.14f),
                                    shape = CircleShape,
                                )
                                .clickable { onSelectPreset(preset) }
                                .padding(horizontal = 16.dp)
                                .testTag("eq_preset_${preset.name.lowercase()}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) Color.White else PlayerOnControlMuted,
                            )
                        }
                    }
                }

                // Frequency bands
                PlayerGlassPanel(shape = RoundedCornerShape(18.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        state.bands.forEach { band ->
                            val db = band.levelMb / 100f
                            val dbText = String.format(Locale.US, "%+.1f dB", db)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = band.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PlayerOnControl,
                                    modifier = Modifier.weight(0.24f),
                                )
                                Slider(
                                    value = band.levelMb.toFloat(),
                                    onValueChange = { onBandLevelChanged(band.index, it.roundToInt()) },
                                    valueRange = state.minLevelMb.toFloat()..state.maxLevelMb.toFloat(),
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = MarqueeAccent,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.16f),
                                    ),
                                    modifier = Modifier.weight(0.54f),
                                )
                                Text(
                                    text = dbText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PlayerOnControlMuted,
                                    modifier = Modifier.weight(0.22f),
                                )
                            }
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.music_eq_bass_boost),
                                style = MaterialTheme.typography.labelMedium,
                                color = PlayerOnControl,
                                modifier = Modifier.weight(0.28f),
                            )
                            Slider(
                                value = state.bassBoostStrength.toFloat(),
                                onValueChange = { onBassBoostChanged(it.roundToInt()) },
                                valueRange = 0f..1000f,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color(0xFF7B68EE),
                                    inactiveTrackColor = Color.White.copy(alpha = 0.16f),
                                ),
                                modifier = Modifier
                                    .weight(0.52f)
                                    .testTag("eq_bass_slider"),
                            )
                            Text(
                                text = "${(state.bassBoostStrength / 10)}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = PlayerOnControlMuted,
                                modifier = Modifier.weight(0.20f),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

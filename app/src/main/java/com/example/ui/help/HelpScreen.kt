package com.example.ui.help

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Pinch
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AmbientGlassBackdrop
import com.example.ui.theme.GlassBackdropHost
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassCircleSurface
import com.example.ui.theme.GlassMotion
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MarqueeAccent

private data class HelpEntry(
    val icon: ImageVector,
    val title: String,
    val description: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpScreen(
    onBack: () -> Unit,
) {
    val darkTheme = LocalIsDarkTheme.current
    val reduceMotion = LocalReduceMotion.current
    var revealed by remember { mutableStateOf(reduceMotion) }

    LaunchedEffect(Unit) { revealed = true }

    val buttons = listOf(
        HelpEntry(Icons.Outlined.FolderOpen, "Open…", "Opens the system file picker to choose a local video file."),
        HelpEntry(Icons.Outlined.PlayArrow, "Play / Pause", "Starts or pauses video playback, or replays after ending."),
        HelpEntry(Icons.Outlined.Replay10, "Skip Back", "Jumps backward by your configured skip duration."),
        HelpEntry(Icons.Outlined.Forward10, "Skip Forward", "Jumps forward by your configured skip duration."),
        HelpEntry(Icons.AutoMirrored.Outlined.VolumeOff, "Mute", "Silences or restores the video audio without changing device volume."),
        HelpEntry(Icons.Outlined.Subtitles, "Subtitles & Audio", "Switches embedded tracks, disables subtitles, or loads an SRT/VTT file."),
        HelpEntry(Icons.Outlined.Speed, "Playback Speed", "Selects playback speed from 0.5× up to 2×."),
        HelpEntry(Icons.Outlined.Repeat, "Loop", "Repeats the current video automatically when it reaches the end."),
        HelpEntry(Icons.Outlined.ScreenRotation, "Rotate", "Switches between portrait and landscape orientation."),
        HelpEntry(Icons.Outlined.PictureInPictureAlt, "Picture-in-Picture", "Shrinks the video into a floating corner window."),
        HelpEntry(Icons.Outlined.Fullscreen, "Fullscreen", "Hides system bars for an unobstructed viewing experience."),
        HelpEntry(Icons.Outlined.AspectRatio, "Fit / Fill", "Cycles between showing the full frame or filling the screen."),
        HelpEntry(Icons.Outlined.Lock, "Lock Controls", "Hides buttons and ignores touch gestures until unlocked."),
        HelpEntry(Icons.Outlined.Repeat, "A–B Loop", "Sets A and B markers to automatically repeat a selected video segment."),
        HelpEntry(Icons.Outlined.FastForward, "Frame Step", "While paused, use −1f and +1f buttons to step one frame backward or forward."),
        HelpEntry(Icons.Outlined.Timer, "Sleep Timer", "Stops video playback automatically after 15–60 minutes or at the end of the video."),
        HelpEntry(Icons.AutoMirrored.Outlined.Sort, "Filter & Sort Videos", "Filter recent videos by All, Favorites, Watch Later, In Progress, or Watched, and sort by Recent, Name, Duration, Progress, or Most Played."),
        HelpEntry(Icons.Outlined.FavoriteBorder, "Video Menus & Favorites", "Use the heart or row menu on any video to Favorite, Watch Later, Play from start, Mark watched, view Details, or Remove."),
        HelpEntry(Icons.Outlined.Timer, "Controls Auto-Hide", "Choose how long player controls stay visible during playback (2s, 3s, 5s, or 8s) in Settings."),
        HelpEntry(Icons.Outlined.PhotoCamera, "Screenshot", "Saves the current video frame to Pictures/P.U Player without controls."),
        HelpEntry(Icons.Outlined.Info, "Video Info", "Displays file name, size, duration, resolution, and codec details."),
    )

    val gestures = listOf(
        HelpEntry(Icons.Outlined.TouchApp, "Single Tap", "Shows or hides the player controls."),
        HelpEntry(Icons.Outlined.Replay10, "Double Tap Left / Right", "Skips backward or forward by your configured skip duration."),
        HelpEntry(Icons.Outlined.PlayArrow, "Double Tap Center", "Plays or pauses the video."),
        HelpEntry(Icons.Outlined.Swipe, "Horizontal Drag", "Scrubs through the timeline and previews the time difference."),
        HelpEntry(Icons.Outlined.Brightness6, "Vertical Drag (Left)", "Adjusts screen brightness for the current playback window."),
        HelpEntry(Icons.AutoMirrored.Outlined.VolumeUp, "Vertical Drag (Right)", "Adjusts device media volume."),
        HelpEntry(Icons.Outlined.Pinch, "Pinch", "Switches between Fit and Fill video scaling."),
        HelpEntry(Icons.Outlined.FastForward, "Long Press", "Temporarily plays at 2× speed until you lift your finger."),
    )

    val shortcuts = listOf(
        HelpEntry(Icons.Outlined.Keyboard, "Space", "Toggles play and pause."),
        HelpEntry(Icons.Outlined.Keyboard, "Left / Right Arrow", "Seeks backward or forward by your configured skip duration."),
        HelpEntry(Icons.Outlined.Keyboard, "Up / Down Arrow", "Increases or decreases media volume."),
        HelpEntry(Icons.Outlined.Keyboard, "M", "Mutes or unmutes audio."),
        HelpEntry(Icons.Outlined.Keyboard, "F", "Enters or exits fullscreen mode."),
        HelpEntry(Icons.Outlined.Keyboard, ", / .", "Steps one frame backward or forward when paused."),
        HelpEntry(Icons.Outlined.Keyboard, "A / B / C", "Sets A–B loop point A, sets point B, or clears the active loop."),
        HelpEntry(Icons.Outlined.Keyboard, "Ctrl + O", "Opens the file picker to choose a video."),
        HelpEntry(Icons.Outlined.Keyboard, "Esc", "Exits fullscreen or returns to the previous screen."),
    )

    val musicFeatures = listOf(
        HelpEntry(Icons.Outlined.LibraryMusic, "Audio Library", "Add one or more local audio files (MP3, FLAC, AAC, Opus, WAV) in the Music tab."),
        HelpEntry(Icons.Outlined.FavoriteBorder, "Favorites & Smart Menus", "Filter songs by All, Favorites, Most Played, or Recently Played, or use the Music tab menu for quick actions."),
        HelpEntry(Icons.AutoMirrored.Outlined.QueueMusic, "Song Row Menu", "Tap the menu on any song to Play now, Play next, Add to queue, Favorite, Add to playlist, view Song info, or Remove."),
        HelpEntry(Icons.AutoMirrored.Outlined.QueueMusic, "Playlists", "Create custom offline playlists, filter by playlist pill, and save songs via the song menu."),
        HelpEntry(Icons.Outlined.GraphicEq, "Equalizer & Bass Boost", "Tune live frequency bands and Bass Boost with saved Flat, Bass, Vocal, Acoustic, or Electronic presets."),
        HelpEntry(Icons.Outlined.AutoAwesome, "Now Playing Themes", "Preview and apply Classic, CD, Vinyl, Cassette, Visualizer (audio-reactive, no mic needed), or Minimal themes in Settings > Appearance or Now Playing."),
        HelpEntry(Icons.AutoMirrored.Outlined.Sort, "Sort Songs", "Order your library by Recent, Title, Artist, Duration, or Most Played."),
        HelpEntry(Icons.Outlined.Shuffle, "Shuffle & Repeat", "Toggle shuffle or cycle Repeat Off, All, and One from Now Playing."),
        HelpEntry(Icons.Outlined.Timer, "Sleep Timer", "Pause audio automatically after 15–60 minutes or at the end of the current song."),
        HelpEntry(Icons.AutoMirrored.Outlined.QueueMusic, "Up Next Queue", "Tap to play, drag the handle to reorder, or swipe left to remove songs from the queue."),
        HelpEntry(Icons.Outlined.Swipe, "Swipe Cover", "Swipe the artwork area left or right on Now Playing to skip next or previous."),
        HelpEntry(Icons.Outlined.DarkMode, "Colors & AMOLED", "Switch between System, Light, Dark, and AMOLED Black with Blue, Purple, Green, Orange, Red, or Artwork accent colors."),
    )

    GlassBackdropHost(
        modifier = Modifier.fillMaxSize(),
        background = { AmbientGlassBackdrop(darkTheme = darkTheme) },
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.statusBars,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.help_title),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    },
                    navigationIcon = {
                        Box(modifier = Modifier.padding(start = 8.dp)) {
                            GlassCircleSurface(
                                onClick = onBack,
                                darkGlass = darkTheme,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("help_back_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                    ),
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding(),
                contentAlignment = Alignment.TopCenter,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 640.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    item(key = "buttons") {
                        AnimatedVisibility(
                            visible = revealed,
                            enter = fadeIn(tween(if (reduceMotion) 0 else 320)) +
                                slideInVertically(GlassMotion.SlideSpring) { it / 8 },
                        ) {
                            HelpSection(
                                title = stringResource(R.string.help_section_buttons),
                                entries = buttons,
                                darkTheme = darkTheme,
                            )
                        }
                    }
                    item(key = "gestures") {
                        AnimatedVisibility(
                            visible = revealed,
                            enter = fadeIn(tween(if (reduceMotion) 0 else 360, delayMillis = if (reduceMotion) 0 else 70)) +
                                slideInVertically(GlassMotion.SlideSpring) { it / 8 },
                        ) {
                            HelpSection(
                                title = stringResource(R.string.help_section_gestures),
                                entries = gestures,
                                darkTheme = darkTheme,
                            )
                        }
                    }
                    item(key = "keyboard") {
                        AnimatedVisibility(
                            visible = revealed,
                            enter = fadeIn(tween(if (reduceMotion) 0 else 400, delayMillis = if (reduceMotion) 0 else 130)) +
                                slideInVertically(GlassMotion.SlideSpring) { it / 8 },
                        ) {
                            HelpSection(
                                title = stringResource(R.string.help_section_keyboard),
                                entries = shortcuts,
                                darkTheme = darkTheme,
                            )
                        }
                    }
                    item(key = "music") {
                        AnimatedVisibility(
                            visible = revealed,
                            enter = fadeIn(tween(if (reduceMotion) 0 else 440, delayMillis = if (reduceMotion) 0 else 180)) +
                                slideInVertically(GlassMotion.SlideSpring) { it / 8 },
                        ) {
                            HelpSection(
                                title = stringResource(R.string.tab_music),
                                entries = musicFeatures,
                                darkTheme = darkTheme,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HelpSection(
    title: String,
    entries: List<HelpEntry>,
    darkTheme: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 6.dp),
        )
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            darkTheme = darkTheme,
        ) {
            Column {
                entries.forEachIndexed { index, entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    MarqueeAccent.copy(alpha = if (darkTheme) 0.22f else 0.13f)
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = entry.icon,
                                contentDescription = null,
                                tint = MarqueeAccent,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = entry.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (index < entries.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 64.dp, end = 16.dp),
                            color = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color(0xFF241F31).copy(alpha = 0.08f),
                        )
                    }
                }
            }
        }
    }
}

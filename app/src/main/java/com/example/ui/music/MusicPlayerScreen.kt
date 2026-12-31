package com.example.ui.music

import android.content.Context
import android.graphics.BitmapFactory
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.MusicTrackEntity
import com.example.data.PlaybackSpeeds
import com.example.player.AudioVisualizerProcessor
import com.example.player.MusicPlayerViewModel
import com.example.player.MusicRepeatMode
import com.example.player.SleepTimerOption
import com.example.player.TimeFormatter
import com.example.settings.MusicPlayerTheme
import com.example.ui.player.ImmersiveSystemBarsEffect
import com.example.ui.player.SpeedSheet
import com.example.ui.player.detectEdgeBarReveal
import kotlinx.coroutines.delay
import com.example.ui.theme.GlassBackdropHost
import com.example.ui.theme.GlassCircleSurface
import com.example.ui.theme.GlassDialog
import com.example.ui.theme.GlassMotion
import com.example.ui.theme.GlassSheet
import com.example.ui.theme.glassMenuContainerColor
import com.example.ui.theme.LocalAccentOverride
import com.example.ui.theme.LocalGlassAccent
import com.example.ui.theme.LocalGlassSecondary
import com.example.ui.theme.LocalIsAmoledTheme
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.PlayerGlassPanel
import com.example.ui.theme.PlayerOnControl
import com.example.ui.theme.PlayerOnControlMuted
import com.example.ui.theme.PlayerScrubberTrack
import com.example.ui.theme.rememberAnimatedArtworkPalette
import com.example.ui.theme.rememberArtworkBackdrop
import com.example.ui.theme.rememberCachedBitmap
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MusicPlayerScreen(
    viewModel: MusicPlayerViewModel,
    onBack: () -> Unit,
    onAddSongs: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val equalizerState by viewModel.equalizerState.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val playlistMemberships by viewModel.playlistMemberships.collectAsStateWithLifecycle()
    val playerTheme by viewModel.musicPlayerTheme.collectAsStateWithLifecycle()
    val controlsAutoHideSec by viewModel.controlsAutoHideSec.collectAsStateWithLifecycle()
    val reduceMotion = LocalReduceMotion.current
    val morphMs = if (reduceMotion) 0 else 180
    val chromeFadeMs = if (reduceMotion) 0 else 220

    val isTalkBackActive = remember(context) {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        am?.isTouchExplorationEnabled == true
    }

    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var isDraggingSeek by remember { mutableStateOf(false) }

    var menuExpanded by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showEqSheet by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var showPlaylistSheet by remember { mutableStateOf(false) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var artDragOffsetX by remember { mutableFloatStateOf(0f) }

    val anyOverlayOpen = menuExpanded ||
        showSpeedSheet ||
        showSleepSheet ||
        showQueueSheet ||
        showEqSheet ||
        showThemeSheet ||
        showPlaylistSheet ||
        showCreatePlaylist ||
        showInfoDialog

    // Always reveal controls when paused, TalkBack active, or any overlay/sheet is open
    LaunchedEffect(state.isPlaying, anyOverlayOpen, isTalkBackActive) {
        if (!state.isPlaying || anyOverlayOpen || isTalkBackActive) {
            controlsVisible = true
        }
    }

    // Auto-hide controls & system bars after idle playback delay
    LaunchedEffect(
        controlsVisible,
        state.isPlaying,
        isDraggingSeek,
        anyOverlayOpen,
        interactionTick,
        isTalkBackActive,
        controlsAutoHideSec,
    ) {
        if (
            controlsVisible &&
            state.isPlaying &&
            !isDraggingSeek &&
            !anyOverlayOpen &&
            !isTalkBackActive
        ) {
            delay(controlsAutoHideSec.coerceAtLeast(2) * 1_000L)
            controlsVisible = false
        }
    }

    // Sync mobile navigation buttons & status bar with music player controls visibility
    ImmersiveSystemBarsEffect(
        hideBars = !controlsVisible,
        onSystemBarsRevealed = {
            controlsVisible = true
            interactionTick++
        },
    )

    val revealControls: () -> Unit = {
        controlsVisible = true
        interactionTick++
    }

    val track = state.currentTrack
    val artBitmap = rememberCachedBitmap(track?.albumArtPath, maxDimPx = 512)

    val audioBands by AudioVisualizerProcessor.bands.collectAsStateWithLifecycle()
    val accentOverride = LocalAccentOverride.current
    val isAmoled = LocalIsAmoledTheme.current
    val artworkBackdrop = rememberArtworkBackdrop(artworkPath = track?.albumArtPath, darkTheme = true)
    val resolvedPalette = remember(playerTheme, artworkBackdrop.palette, accentOverride) {
        playerTheme.resolvePalette(artworkBackdrop.palette, accentOverride)
    }
    val artworkPalette = rememberAnimatedArtworkPalette(resolvedPalette)
    val accentColor = artworkPalette.primary
    val secondaryColor = artworkPalette.secondary
    val sheetSurfaceColor = if (isAmoled) Color(0xF50A0A0D) else artworkPalette.deepBase.copy(alpha = 0.92f)
    val progressFraction = if (state.durationMs > 0L) {
        (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    // Stable system bar insets so the album art / visualizer stage never jumps when bars hide/show
    val stableTopPadding = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val stableBottomPadding = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()

    CompositionLocalProvider(
        LocalGlassAccent provides accentColor,
        LocalGlassSecondary provides secondaryColor,
    ) {
    GlassBackdropHost(
        modifier = Modifier
            .fillMaxSize()
            .detectEdgeBarReveal(
                active = !controlsVisible,
                onReveal = revealControls,
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        controlsVisible = !controlsVisible
                        interactionTick++
                    },
                )
            },
        background = {
            // Full-screen themed frosted glass backdrop
            MusicThemeBackdrop(
                theme = playerTheme,
                backdrop = artworkBackdrop,
                palette = artworkPalette,
            )
        },
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { _ ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = stableTopPadding,
                        bottom = stableBottomPadding,
                    )
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Top glass bar (auto-hides smoothly with system bars)
                AnimatedVisibility(
                    visible = controlsVisible,
                    enter = fadeIn(tween(chromeFadeMs)) + slideInVertically(tween(chromeFadeMs)) { -it / 2 },
                    exit = fadeOut(tween(chromeFadeMs)) + slideOutVertically(tween(chromeFadeMs)) { -it / 2 },
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    GlassCircleSurface(
                        onClick = onBack,
                        darkGlass = true,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("music_player_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = PlayerOnControl,
                            modifier = Modifier.size(26.dp),
                        )
                    }

                    PlayerGlassPanel(
                        shape = CircleShape,
                        accentGlow = playerTheme == MusicPlayerTheme.VISUALIZER,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable { showThemeSheet = true }
                            .testTag("music_theme_pill_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Palette,
                                contentDescription = stringResource(R.string.cd_music_theme),
                                tint = accentColor,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(playerTheme.labelRes()),
                                style = MaterialTheme.typography.labelLarge,
                                color = PlayerOnControl,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Box {
                        GlassCircleSurface(
                            onClick = { menuExpanded = true },
                            darkGlass = true,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("music_player_overflow"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = stringResource(R.string.cd_more_options),
                                tint = PlayerOnControl,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = glassMenuContainerColor(darkTheme = true),
                            shape = RoundedCornerShape(20.dp),
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.music_menu_add_songs), color = PlayerOnControl) },
                                leadingIcon = { Icon(Icons.Outlined.LibraryMusic, null, tint = PlayerOnControl) },
                                onClick = {
                                    menuExpanded = false
                                    onAddSongs()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.music_theme_menu), color = PlayerOnControl) },
                                leadingIcon = { Icon(Icons.Outlined.Palette, null, tint = accentColor) },
                                onClick = {
                                    menuExpanded = false
                                    showThemeSheet = true
                                },
                                modifier = Modifier.testTag("music_menu_theme"),
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.music_menu_equalizer), color = PlayerOnControl) },
                                leadingIcon = { Icon(Icons.Outlined.GraphicEq, null, tint = PlayerOnControl) },
                                onClick = {
                                    menuExpanded = false
                                    showEqSheet = true
                                },
                                modifier = Modifier.testTag("music_menu_equalizer"),
                            )
                            if (track != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.music_playlist_add_to), color = PlayerOnControl) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.QueueMusic, null, tint = PlayerOnControl) },
                                    onClick = {
                                        menuExpanded = false
                                        showPlaylistSheet = true
                                    },
                                    modifier = Modifier.testTag("music_menu_add_to_playlist"),
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.music_menu_song_info), color = PlayerOnControl) },
                                    leadingIcon = { Icon(Icons.Outlined.Info, null, tint = PlayerOnControl) },
                                    onClick = {
                                        menuExpanded = false
                                        showInfoDialog = true
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.music_menu_sleep_timer), color = PlayerOnControl) },
                                leadingIcon = { Icon(Icons.Outlined.Timer, null, tint = PlayerOnControl) },
                                onClick = {
                                    menuExpanded = false
                                    showSleepSheet = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_settings), color = PlayerOnControl) },
                                leadingIcon = { Icon(Icons.Outlined.Settings, null, tint = PlayerOnControl) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenSettings()
                                },
                            )
                        }
                    }
                }
                }

                Spacer(modifier = Modifier.weight(0.5f))

                // Interactive Now Playing Theme Stage (Classic, CD, Vinyl, Cassette, Visualizer, Minimal)
                Box(
                    modifier = Modifier
                        .widthIn(max = 320.dp)
                        .fillMaxWidth(0.86f)
                        .graphicsLayer {
                            translationX = artDragOffsetX * 0.35f
                        }
                        .pointerInput(track?.uri) {
                            if (track == null) return@pointerInput
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    when {
                                        artDragOffsetX <= -90f -> viewModel.skipNext()
                                        artDragOffsetX >= 90f -> viewModel.skipPrevious()
                                    }
                                    artDragOffsetX = 0f
                                },
                                onDragCancel = { artDragOffsetX = 0f },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    artDragOffsetX = (artDragOffsetX + dragAmount).coerceIn(-180f, 180f)
                                },
                            )
                        }
                        .testTag("music_album_art"),
                    contentAlignment = Alignment.Center,
                ) {
                    NowPlayingThemeStage(
                        theme = playerTheme,
                        title = track?.title ?: stringResource(R.string.music_title),
                        artist = track?.displayArtist ?: stringResource(R.string.music_unknown_artist),
                        album = track?.album,
                        formatBadge = track?.formatBadge,
                        artworkBitmap = artBitmap,
                        isPlaying = state.isPlaying,
                        progressFraction = progressFraction,
                        audioBands = audioBands,
                        accentColor = accentColor,
                        secondaryColor = secondaryColor,
                        deepBaseColor = artworkPalette.deepBase,
                        isPreview = false,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (track != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    AnimatedVisibility(
                        visible = controlsVisible,
                        enter = fadeIn(tween(chromeFadeMs)),
                        exit = fadeOut(tween(chromeFadeMs)),
                    ) {
                        Text(
                            text = stringResource(R.string.music_swipe_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = PlayerOnControlMuted.copy(alpha = 0.52f),
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(0.5f))

                // Track title & metadata (hidden on Minimal since Minimal already shows oversized typography)
                Column(
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (playerTheme != MusicPlayerTheme.MINIMAL) {
                        Text(
                            text = track?.title ?: stringResource(R.string.music_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = PlayerOnControl,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = track?.displayArtist ?: stringResource(R.string.music_unknown_artist),
                            style = MaterialTheme.typography.bodyLarge,
                            color = PlayerOnControlMuted,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val albumText = track?.album
                        if (!albumText.isNullOrBlank()) {
                            Text(
                                text = albumText,
                                style = MaterialTheme.typography.labelMedium,
                                color = PlayerOnControlMuted.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    track?.formatBadge?.let { badge ->
                        Spacer(modifier = Modifier.height(4.dp))
                        PlayerGlassPanel(shape = CircleShape) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = PlayerOnControlMuted,
                                modifier = Modifier
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                                    .testTag("music_format_badge"),
                            )
                        }
                    }

                    if (state.sleepTimerOption != SleepTimerOption.OFF) {
                        Spacer(modifier = Modifier.height(6.dp))
                        PlayerGlassPanel(shape = CircleShape, accentGlow = true) {
                            val remSeconds = state.sleepRemainingSeconds
                            Text(
                                text = when {
                                    state.sleepTimerOption == SleepTimerOption.END_OF_TRACK ->
                                        stringResource(R.string.music_sleep_end_active)
                                    remSeconds != null ->
                                        stringResource(
                                            R.string.music_sleep_active,
                                            TimeFormatter.formatTimestamp(remSeconds * 1000L),
                                        )
                                    else -> ""
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                // Smoked glass audio controls dock (auto-hides smoothly with system bars)
                AnimatedVisibility(
                    visible = controlsVisible,
                    enter = fadeIn(tween(chromeFadeMs)) + slideInVertically(tween(chromeFadeMs)) { it / 2 },
                    exit = fadeOut(tween(chromeFadeMs)) + slideOutVertically(tween(chromeFadeMs)) { it / 2 },
                ) {
                PlayerGlassPanel(
                    modifier = Modifier
                        .widthIn(max = 480.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Seek bar
                        Column {
                            MusicSeekBar(
                                positionMs = state.positionMs,
                                durationMs = state.durationMs,
                                enabled = state.durationMs > 0L,
                                accentColor = accentColor,
                                secondaryColor = secondaryColor,
                                onDragStateChange = { dragging ->
                                    isDraggingSeek = dragging
                                    interactionTick++
                                },
                                onSeekTo = { pos ->
                                    viewModel.seekTo(pos)
                                    interactionTick++
                                },
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = TimeFormatter.formatTimestamp(state.positionMs),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PlayerOnControlMuted,
                                )
                                val endText = if (state.showRemainingTime && state.durationMs > 0L) {
                                    TimeFormatter.formatRemaining(state.positionMs, state.durationMs)
                                } else {
                                    TimeFormatter.formatDuration(state.durationMs)
                                }
                                Text(
                                    text = endText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PlayerOnControlMuted,
                                    modifier = Modifier.clickable(enabled = state.durationMs > 0L) {
                                        viewModel.toggleRemainingTime()
                                        interactionTick++
                                    },
                                )
                            }
                        }

                        // Primary transport controls: Shuffle, Previous, Play/Pause, Next, Repeat
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    viewModel.toggleShuffle()
                                    interactionTick++
                                },
                                modifier = Modifier.testTag("music_shuffle_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Shuffle,
                                    contentDescription = stringResource(
                                        if (state.shuffleEnabled) R.string.cd_shuffle_on else R.string.cd_shuffle_off,
                                    ),
                                    tint = if (state.shuffleEnabled) accentColor else PlayerOnControlMuted,
                                )
                            }

                            GlassCircleSurface(
                                onClick = {
                                    viewModel.skipPrevious()
                                    interactionTick++
                                },
                                darkGlass = true,
                                modifier = Modifier
                                    .size(52.dp)
                                    .testTag("music_prev_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SkipPrevious,
                                    contentDescription = stringResource(R.string.cd_previous_track),
                                    tint = PlayerOnControl,
                                    modifier = Modifier.size(28.dp),
                                )
                            }

                            GlassCircleSurface(
                                onClick = {
                                    viewModel.togglePlayPause()
                                    interactionTick++
                                },
                                active = true,
                                modifier = Modifier
                                    .size(72.dp)
                                    .testTag("music_play_pause_button"),
                            ) {
                                AnimatedContent(
                                    targetState = state.isPlaying,
                                    transitionSpec = {
                                        (fadeIn(tween(morphMs)) + scaleIn(tween(morphMs), initialScale = 0.72f)) togetherWith
                                            (fadeOut(tween(morphMs)) + scaleOut(tween(morphMs), targetScale = 0.72f))
                                    },
                                    label = "music_play_morph",
                                ) { playing ->
                                    Icon(
                                        imageVector = if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                        contentDescription = stringResource(
                                            if (playing) R.string.cd_pause else R.string.cd_play,
                                        ),
                                        tint = Color.White,
                                        modifier = Modifier.size(38.dp),
                                    )
                                }
                            }

                            GlassCircleSurface(
                                onClick = {
                                    viewModel.skipNext()
                                    interactionTick++
                                },
                                darkGlass = true,
                                modifier = Modifier
                                    .size(52.dp)
                                    .testTag("music_next_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SkipNext,
                                    contentDescription = stringResource(R.string.cd_next_track),
                                    tint = PlayerOnControl,
                                    modifier = Modifier.size(28.dp),
                                )
                            }

                            IconButton(
                                onClick = {
                                    viewModel.cycleRepeatMode()
                                    interactionTick++
                                },
                                modifier = Modifier.testTag("music_repeat_button"),
                            ) {
                                Icon(
                                    imageVector = if (state.repeatMode == MusicRepeatMode.ONE) {
                                        Icons.Outlined.RepeatOne
                                    } else {
                                        Icons.Outlined.Repeat
                                    },
                                    contentDescription = stringResource(R.string.cd_repeat_mode),
                                    tint = if (state.repeatMode != MusicRepeatMode.OFF) accentColor else PlayerOnControlMuted,
                                )
                            }
                        }

                        // Secondary utility row: Favorite, Speed, Sleep Timer, Queue, Mute
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    track?.let(viewModel::toggleFavorite)
                                    interactionTick++
                                },
                                enabled = track != null,
                                modifier = Modifier.testTag("music_player_favorite_button"),
                            ) {
                                AnimatedContent(
                                    targetState = track?.isFavorite == true,
                                    transitionSpec = {
                                        (fadeIn(tween(morphMs)) + scaleIn(tween(morphMs), initialScale = 0.72f)) togetherWith
                                            (fadeOut(tween(morphMs)) + scaleOut(tween(morphMs), targetScale = 0.72f))
                                    },
                                    label = "music_fav_morph",
                                ) { isFav ->
                                    Icon(
                                        imageVector = if (isFav) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                        contentDescription = stringResource(
                                            if (isFav) R.string.cd_favorite_remove else R.string.cd_favorite_add,
                                        ),
                                        tint = if (isFav) Color(0xFFFF5C8A) else PlayerOnControlMuted,
                                    )
                                }
                            }

                            IconButton(
                                onClick = { showSpeedSheet = true },
                                modifier = Modifier.testTag("music_speed_button"),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.Speed,
                                        contentDescription = stringResource(R.string.cd_speed),
                                        tint = if (state.playbackSpeed != 1.0f) accentColor else PlayerOnControlMuted,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    if (state.playbackSpeed != 1.0f) {
                                        Text(
                                            text = PlaybackSpeeds.format(state.playbackSpeed),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = accentColor,
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = { showSleepSheet = true },
                                modifier = Modifier.testTag("music_sleep_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Timer,
                                    contentDescription = stringResource(R.string.cd_sleep_timer),
                                    tint = if (state.sleepTimerOption != SleepTimerOption.OFF) accentColor else PlayerOnControlMuted,
                                )
                            }

                            IconButton(
                                onClick = { showQueueSheet = true },
                                modifier = Modifier.testTag("music_queue_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.QueueMusic,
                                    contentDescription = stringResource(R.string.cd_queue),
                                    tint = PlayerOnControlMuted,
                                )
                            }

                            IconButton(
                                onClick = {
                                    viewModel.toggleMute()
                                    interactionTick++
                                },
                                modifier = Modifier.testTag("music_mute_button"),
                            ) {
                                Icon(
                                    imageVector = if (state.isMuted) {
                                        Icons.AutoMirrored.Outlined.VolumeOff
                                    } else {
                                        Icons.AutoMirrored.Outlined.VolumeUp
                                    },
                                    contentDescription = stringResource(
                                        if (state.isMuted) R.string.cd_unmute else R.string.cd_mute,
                                    ),
                                    tint = if (state.isMuted) accentColor else PlayerOnControlMuted,
                                )
                            }
                        }
                    }
                }
                }

                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    if (showSpeedSheet) {
        SpeedSheet(
            currentSpeed = state.playbackSpeed,
            onSelectSpeed = viewModel::setPlaybackSpeed,
            onDismiss = { showSpeedSheet = false },
        )
    }

    if (showSleepSheet) {
        SleepTimerSheet(
            selected = state.sleepTimerOption,
            sheetColor = sheetSurfaceColor,
            accentColor = accentColor,
            onSelect = {
                viewModel.setSleepTimer(it)
                showSleepSheet = false
            },
            onDismiss = { showSleepSheet = false },
        )
    }

    if (showQueueSheet) {
        QueueSheet(
            queue = state.queue,
            currentUri = state.currentTrack?.uri,
            sheetColor = sheetSurfaceColor,
            accentColor = accentColor,
            onJumpToIndex = {
                viewModel.jumpToQueueIndex(it)
                showQueueSheet = false
            },
            onMoveItem = viewModel::moveQueueItem,
            onRemoveIndex = viewModel::removeFromQueue,
            onDismiss = { showQueueSheet = false },
        )
    }

    if (showEqSheet) {
        EqualizerSheet(
            state = equalizerState,
            onToggleEnabled = viewModel::setEqEnabled,
            onSelectPreset = viewModel::selectEqPreset,
            onBandLevelChanged = viewModel::setEqBandLevel,
            onBassBoostChanged = viewModel::setBassBoost,
            onDismiss = { showEqSheet = false },
        )
    }

    if (showThemeSheet) {
        MusicPlayerThemeSheet(
            selected = playerTheme,
            artworkPalette = artworkBackdrop.palette,
            sheetColor = sheetSurfaceColor,
            accentColor = accentColor,
            accentOverride = accentOverride,
            onSelect = { selectedTheme ->
                viewModel.setMusicPlayerTheme(selectedTheme)
                showThemeSheet = false
            },
            onDismiss = { showThemeSheet = false },
        )
    }

    if (showPlaylistSheet && track != null) {
        AddToPlaylistSheet(
            playlists = playlists,
            memberships = playlistMemberships,
            trackUri = track.uri,
            darkGlass = true,
            onTogglePlaylist = { playlist -> viewModel.toggleTrackInPlaylist(playlist, track.uri) },
            onCreateNew = {
                showPlaylistSheet = false
                showCreatePlaylist = true
            },
            onDismiss = { showPlaylistSheet = false },
        )
    }

    if (showCreatePlaylist) {
        PlaylistNameDialog(
            title = stringResource(R.string.music_playlist_new_title),
            confirmLabel = stringResource(R.string.music_playlist_create),
            darkTheme = true,
            onConfirm = { name ->
                viewModel.createPlaylist(name)
                showCreatePlaylist = false
            },
            onDismiss = { showCreatePlaylist = false },
        )
    }

    if (showInfoDialog && track != null) {
        SongInfoDialog(track = track, onDismiss = { showInfoDialog = false })
    }
    }
}

@Composable
private fun MusicSeekBar(
    positionMs: Long,
    durationMs: Long,
    enabled: Boolean,
    accentColor: Color,
    secondaryColor: Color,
    onDragStateChange: (Boolean) -> Unit = {},
    onSeekTo: (Long) -> Unit,
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val thumbRadiusDp by animateDpAsState(
        targetValue = if (isDragging) 10.dp else 7.dp,
        animationSpec = GlassMotion.DpSpring,
        label = "music_thumb_radius",
    )

    val activeFraction = if (isDragging) {
        dragFraction
    } else if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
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
            .testTag("music_seek_bar"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp),
        ) {
            val cy = size.height / 2f
            val startX = 8.dp.toPx()
            val endX = size.width - 8.dp.toPx()
            val span = (endX - startX).coerceAtLeast(1f)
            val progressX = startX + span * activeFraction

            drawLine(
                color = PlayerScrubberTrack,
                start = Offset(startX, cy),
                end = Offset(endX, cy),
                strokeWidth = 4.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(secondaryColor, accentColor),
                    startX = startX,
                    endX = progressX.coerceAtLeast(startX + 1f),
                ),
                start = Offset(startX, cy),
                end = Offset(progressX, cy),
                strokeWidth = 4.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            val r = thumbRadiusDp.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentColor.copy(alpha = if (isDragging) 0.60f else 0.36f), Color.Transparent),
                    center = Offset(progressX, cy),
                    radius = r * 2.2f,
                ),
                radius = r * 2.2f,
                center = Offset(progressX, cy),
            )
            drawCircle(color = Color.White, radius = r, center = Offset(progressX, cy))
            drawCircle(color = accentColor, radius = r * 0.42f, center = Offset(progressX, cy))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SleepTimerSheet(
    selected: SleepTimerOption,
    sheetColor: Color,
    accentColor: Color,
    onSelect: (SleepTimerOption) -> Unit,
    onDismiss: () -> Unit,
) {
    GlassSheet(
        onDismissRequest = onDismiss,
        darkTheme = true,
        containerTint = sheetColor,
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
            PlayerGlassPanel(shape = RoundedCornerShape(20.dp)) {
                Column {
                    SleepTimerOption.entries.forEachIndexed { index, option ->
                        val label = when (option) {
                            SleepTimerOption.OFF -> stringResource(R.string.music_sleep_off)
                            SleepTimerOption.END_OF_TRACK -> stringResource(R.string.music_sleep_end_of_track)
                            else -> stringResource(R.string.music_sleep_minutes, option.minutes ?: 0)
                        }
                        val isSelected = selected == option
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(option) }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isSelected) accentColor else PlayerOnControl,
                            )
                            if (isSelected) {
                                Icon(Icons.Outlined.Check, null, tint = accentColor, modifier = Modifier.size(20.dp))
                            }
                        }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueSheet(
    queue: List<MusicTrackEntity>,
    currentUri: String?,
    sheetColor: Color,
    accentColor: Color,
    onJumpToIndex: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveIndex: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val rowStepPx = remember(density) { with(density) { 64.dp.toPx() } }
    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    GlassSheet(
        onDismissRequest = onDismiss,
        darkTheme = true,
        containerTint = sheetColor,
        contentColor = PlayerOnControl,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.music_queue_title),
                style = MaterialTheme.typography.titleLarge,
                color = PlayerOnControl,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            if (queue.isEmpty()) {
                Text(
                    text = stringResource(R.string.music_queue_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = PlayerOnControlMuted,
                    modifier = Modifier.padding(16.dp),
                )
            } else {
                PlayerGlassPanel(shape = RoundedCornerShape(18.dp)) {
                    LazyColumn(modifier = Modifier.fillMaxWidth()) {
                        itemsIndexed(
                            items = queue,
                            key = { idx, item -> "${item.uri}_$idx" },
                        ) { index, item ->
                            val isCurrent = item.uri == currentUri
                            val isDragging = draggingIndex == index
                            val dismissState = rememberSwipeToDismissBoxState(
                                confirmValueChange = { value ->
                                    if (value == SwipeToDismissBoxValue.EndToStart) {
                                        onRemoveIndex(index)
                                        true
                                    } else {
                                        false
                                    }
                                },
                            )
                            SwipeToDismissBox(
                                state = dismissState,
                                enableDismissFromStartToEnd = false,
                                enableDismissFromEndToStart = true,
                                backgroundContent = {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color(0xFFD32F2F).copy(alpha = 0.85f))
                                            .padding(horizontal = 20.dp),
                                        contentAlignment = Alignment.CenterEnd,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = stringResource(R.string.cd_remove_from_queue),
                                            tint = Color.White,
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .graphicsLayer {
                                        translationY = if (isDragging) dragOffsetY else 0f
                                        shadowElevation = if (isDragging) 12f else 0f
                                    }
                                    .background(
                                        if (isDragging) Color.White.copy(alpha = 0.12f) else Color.Transparent,
                                    ),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (isDragging) Color(0xFF232838) else Color.Transparent)
                                        .clickable { onJumpToIndex(index) }
                                        .padding(start = 6.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    // Drag handle for drag-to-reorder
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .pointerInput(index, queue.size) {
                                                detectDragGestures(
                                                    onDragStart = {
                                                        draggingIndex = index
                                                        dragOffsetY = 0f
                                                    },
                                                    onDragEnd = {
                                                        draggingIndex = null
                                                        dragOffsetY = 0f
                                                    },
                                                    onDragCancel = {
                                                        draggingIndex = null
                                                        dragOffsetY = 0f
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        val currentIdx = draggingIndex ?: return@detectDragGestures
                                                        dragOffsetY += dragAmount.y
                                                        if (dragOffsetY > rowStepPx && currentIdx < queue.lastIndex) {
                                                            onMoveItem(currentIdx, currentIdx + 1)
                                                            draggingIndex = currentIdx + 1
                                                            dragOffsetY -= rowStepPx
                                                        } else if (dragOffsetY < -rowStepPx && currentIdx > 0) {
                                                            onMoveItem(currentIdx, currentIdx - 1)
                                                            draggingIndex = currentIdx - 1
                                                            dragOffsetY += rowStepPx
                                                        }
                                                    },
                                                )
                                            }
                                            .testTag("queue_drag_handle_$index"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DragHandle,
                                            contentDescription = stringResource(R.string.cd_drag_to_reorder),
                                            tint = if (isDragging) accentColor else PlayerOnControlMuted,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = if (isCurrent) accentColor else PlayerOnControl,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${item.displayArtist} · ${TimeFormatter.formatDuration(item.durationMs)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PlayerOnControlMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (queue.size > 1) {
                                        IconButton(
                                            onClick = { onMoveItem(index, index - 1) },
                                            enabled = index > 0,
                                            modifier = Modifier.testTag("queue_move_up_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.KeyboardArrowUp,
                                                contentDescription = stringResource(R.string.cd_move_up),
                                                tint = if (index > 0) PlayerOnControlMuted else PlayerOnControlMuted.copy(alpha = 0.28f),
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = { onMoveItem(index, index + 1) },
                                            enabled = index < queue.lastIndex,
                                            modifier = Modifier.testTag("queue_move_down_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.KeyboardArrowDown,
                                                contentDescription = stringResource(R.string.cd_move_down),
                                                tint = if (index < queue.lastIndex) PlayerOnControlMuted else PlayerOnControlMuted.copy(alpha = 0.28f),
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { onRemoveIndex(index) },
                                        modifier = Modifier.testTag("queue_remove_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = stringResource(R.string.cd_remove_from_queue),
                                            tint = PlayerOnControlMuted,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                            if (index < queue.lastIndex) {
                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
internal fun SongInfoDialog(
    track: MusicTrackEntity,
    onDismiss: () -> Unit,
    darkTheme: Boolean = true,
) {
    val unknown = stringResource(R.string.info_unknown)
    val titleColor = if (darkTheme) PlayerOnControl else MaterialTheme.colorScheme.onSurface
    val mutedColor = if (darkTheme) PlayerOnControlMuted else MaterialTheme.colorScheme.onSurfaceVariant
    val buttonColor = LocalGlassAccent.current
    GlassDialog(
        onDismissRequest = onDismiss,
        darkTheme = darkTheme,
        title = { Text(stringResource(R.string.music_song_info_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SongInfoRow(stringResource(R.string.info_name), track.title, titleColor, mutedColor)
                SongInfoRow(stringResource(R.string.music_info_artist), track.displayArtist, titleColor, mutedColor)
                SongInfoRow(stringResource(R.string.music_info_album), track.displayAlbum, titleColor, mutedColor)
                SongInfoRow(stringResource(R.string.info_duration), TimeFormatter.formatDuration(track.durationMs), titleColor, mutedColor)
                SongInfoRow(stringResource(R.string.info_size), TimeFormatter.formatFileSize(track.fileSizeBytes) ?: unknown, titleColor, mutedColor)
                SongInfoRow(stringResource(R.string.music_info_codec), track.codec ?: unknown, titleColor, mutedColor)
                SongInfoRow(
                    stringResource(R.string.music_info_bitrate),
                    if (track.bitrateBps > 0) "${track.bitrateBps / 1000} kbps" else unknown,
                    titleColor,
                    mutedColor,
                )
                SongInfoRow(
                    stringResource(R.string.music_info_sample_rate),
                    if (track.sampleRateHz > 0) "${track.sampleRateHz / 1000.0} kHz" else unknown,
                    titleColor,
                    mutedColor,
                )
                SongInfoRow(
                    stringResource(R.string.music_info_plays),
                    track.playCount.toString(),
                    titleColor,
                    mutedColor,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close), color = buttonColor)
            }
        },
    )
}

@Composable
internal fun SongInfoRow(
    label: String,
    value: String,
    valueColor: Color = PlayerOnControl,
    labelColor: Color = PlayerOnControlMuted,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = labelColor,
            modifier = Modifier.weight(0.4f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = valueColor,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.6f),
        )
    }
}

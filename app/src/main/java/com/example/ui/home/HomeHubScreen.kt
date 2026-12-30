package com.example.ui.home

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.FolderRepository
import com.example.data.MusicTrackEntity
import android.net.Uri
import com.example.data.StreamRepository
import com.example.torrent.TorrentRepository
import com.example.player.MusicPlayerUiState
import com.example.player.MusicPlayerViewModel
import com.example.player.MusicQuickFilter
import com.example.ui.folders.FoldersTabContent
import com.example.ui.folders.ScanProgressBanner
import com.example.ui.music.MusicTabContent
import com.example.ui.streams.StreamsTabContent
import com.example.ui.theme.AmbientGlassBackdrop
import com.example.ui.theme.ArtworkGlassBackdrop
import com.example.ui.theme.GlassBackdropHost
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassCircleSurface
import com.example.ui.theme.GlassMotion
import com.example.ui.theme.glassMenuContainerColor
import com.example.ui.theme.LocalAccentOverride
import com.example.ui.theme.LocalGlassAccent
import com.example.ui.theme.LocalGlassSecondary
import com.example.ui.theme.LocalIsAmoledTheme
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.rememberArtworkBackdrop
import com.example.ui.theme.rememberCachedBitmap
import com.example.ui.welcome.VideoFeedback
import com.example.ui.welcome.VideoFilter
import com.example.ui.welcome.VideoTabContent
import com.example.ui.welcome.WelcomeViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

enum class HomeTab {
    MUSIC,
    VIDEO,
    FOLDERS,
    STREAMS,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeHubScreen(
    selectedTab: HomeTab,
    onSelectTab: (HomeTab) -> Unit,
    welcomeViewModel: WelcomeViewModel,
    musicViewModel: MusicPlayerViewModel,
    folderRepository: FolderRepository,
    streamRepository: StreamRepository,
    torrentRepository: TorrentRepository,
    openTorrentsRequest: Int = 0,
    incomingTorrentLink: String? = null,
    onIncomingTorrentConsumed: () -> Unit = {},
    onOpenVideoPicker: () -> Unit,
    onAddFolder: () -> Unit,
    onScanDeviceStorage: () -> Unit = {},
    onImportM3uFile: () -> Unit = {},
    onPickTorrentFile: () -> Unit = {},
    onOpenRecentVideo: (String) -> Unit,
    onOpenVideoQueue: (uris: List<String>, startIndex: Int, shuffle: Boolean) -> Unit = { uris, idx, _ ->
        uris.getOrNull(idx)?.let(onOpenRecentVideo)
    },
    onOpenStreamQueue: (urls: List<String>, startIndex: Int, titlesByUri: Map<String, String>) -> Unit = { urls, idx, _ ->
        urls.getOrNull(idx)?.let(onOpenRecentVideo)
    },
    onPlayLocalTorrentAudio: (Uri) -> Unit = {},
    onAddMusicSongs: () -> Unit,
    onOpenMusicPlayer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val darkTheme = LocalIsDarkTheme.current
    val reduceMotion = LocalReduceMotion.current
    val allTracks by musicViewModel.allTracks.collectAsStateWithLifecycle()
    val filteredTracks by musicViewModel.filteredTracks.collectAsStateWithLifecycle()
    val playlists by musicViewModel.playlists.collectAsStateWithLifecycle()
    val memberships by musicViewModel.playlistMemberships.collectAsStateWithLifecycle()
    val libraryStats by musicViewModel.libraryStats.collectAsStateWithLifecycle()
    // Strip ticking positionMs/durationMs so HomeHubScreen and tab lists never recompose on playback ticks.
    val musicStateFlow = remember(musicViewModel) {
        musicViewModel.uiState
            .map { it.copy(positionMs = 0L, durationMs = 0L) }
            .distinctUntilChanged()
    }
    val musicState by musicStateFlow.collectAsStateWithLifecycle(initialValue = musicViewModel.uiState.value)
    val recentVideos by welcomeViewModel.recentVideos.collectAsStateWithLifecycle()
    val scanProgress by folderRepository.scanProgress.collectAsStateWithLifecycle()

    val backdropArtworkPath = remember(musicState.currentTrack?.albumArtPath, allTracks.firstOrNull()?.albumArtPath, recentVideos.firstOrNull()?.thumbnailPath) {
        musicState.currentTrack?.albumArtPath?.takeIf { it.isNotBlank() }
            ?: allTracks.firstOrNull { !it.albumArtPath.isNullOrBlank() }?.albumArtPath
            ?: recentVideos.firstOrNull { !it.thumbnailPath.isNullOrBlank() }?.thumbnailPath
    }
    val artworkBackdrop = rememberArtworkBackdrop(artworkPath = backdropArtworkPath, darkTheme = darkTheme)
    val artworkPalette = artworkBackdrop.palette
    val accentOverride = LocalAccentOverride.current
    val isAmoled = LocalIsAmoledTheme.current
    val accentColor = accentOverride ?: artworkPalette.primary
    val secondaryColor = if (accentOverride != null) accentOverride.copy(alpha = 0.76f) else artworkPalette.secondary

    var menuExpanded by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = androidx.compose.runtime.rememberCoroutineScope()

    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        musicViewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }
    LaunchedEffect(Unit) {
        welcomeViewModel.feedback.collect { event ->
            val msg = when (event) {
                is VideoFeedback.FavoriteUpdated -> context.getString(
                    if (event.isFavorite) R.string.video_toast_fav_added else R.string.video_toast_fav_removed
                )
                is VideoFeedback.WatchLaterUpdated -> context.getString(
                    if (event.isWatchLater) R.string.video_toast_wl_added else R.string.video_toast_wl_removed
                )
                VideoFeedback.MarkedWatched -> context.getString(R.string.video_toast_marked_watched)
                VideoFeedback.ProgressReset -> context.getString(R.string.video_toast_progress_reset)
                is VideoFeedback.ClearedWatched -> context.getString(R.string.video_toast_cleared_watched, event.count)
            }
            snackbarHostState.showSnackbar(msg)
        }
    }
    LaunchedEffect(Unit) {
        folderRepository.scanSummaries.collect { summary ->
            val base = when {
                summary.wasCancelled -> context.getString(
                    R.string.folder_scan_summary_cancelled,
                    summary.totalAdded,
                    summary.folderName,
                )
                summary.totalAdded == 0 -> context.getString(
                    R.string.folder_scan_summary_none,
                    summary.folderName,
                )
                else -> context.getString(
                    R.string.folder_scan_summary_added,
                    summary.addedAudio,
                    summary.addedVideo,
                    summary.folderName,
                )
            }
            val skipped = if (summary.skippedDuplicates > 0 || summary.skippedUnreadable > 0) {
                context.getString(
                    R.string.folder_scan_summary_skipped,
                    summary.skippedDuplicates,
                    summary.skippedUnreadable,
                )
            } else {
                ""
            }
            snackbarHostState.showSnackbar(base + skipped)
        }
    }

    val showMiniPlayer = musicState.currentTrack != null && musicState.isAudioSessionActive
    val bottomContentPadding = if (showMiniPlayer) 180.dp else 104.dp

    CompositionLocalProvider(
        LocalGlassAccent provides accentColor,
        LocalGlassSecondary provides secondaryColor,
    ) {
    GlassBackdropHost(
        modifier = Modifier.fillMaxSize(),
        background = {
            if (isAmoled) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                )
            } else if (backdropArtworkPath != null) {
                ArtworkGlassBackdrop(
                    backdrop = artworkBackdrop,
                    palette = artworkPalette,
                    darkTheme = darkTheme,
                    intensity = if (selectedTab == HomeTab.MUSIC) 0.94f else 0.78f,
                )
            } else {
                AmbientGlassBackdrop(darkTheme = darkTheme)
            }
        },
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.statusBars,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = if (showMiniPlayer) 156.dp else 88.dp, start = 16.dp, end = 16.dp),
                ) { data ->
                    GlassCard(
                        shape = RoundedCornerShape(18.dp),
                        darkTheme = darkTheme,
                    ) {
                        Text(
                            text = data.visuals.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }
            },
            topBar = {
                TopAppBar(
                    title = {
                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = {
                                fadeIn(tween(if (reduceMotion) 0 else 180)) togetherWith
                                    fadeOut(tween(if (reduceMotion) 0 else 160))
                            },
                            label = "home_title",
                        ) { tab ->
                            Text(
                                text = when (tab) {
                                    HomeTab.MUSIC -> stringResource(R.string.tab_music)
                                    HomeTab.VIDEO -> stringResource(R.string.tab_videos)
                                    HomeTab.FOLDERS -> stringResource(R.string.tab_folders)
                                    HomeTab.STREAMS -> stringResource(R.string.tab_streams)
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                    ),
                    actions = {
                        Box(modifier = Modifier.padding(end = 8.dp)) {
                            GlassCircleSurface(
                                onClick = { menuExpanded = true },
                                darkGlass = darkTheme,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("welcome_overflow_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MoreVert,
                                    contentDescription = stringResource(R.string.cd_more_options),
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                                containerColor = glassMenuContainerColor(darkTheme),
                                shape = RoundedCornerShape(20.dp),
                            ) {
                                when (selectedTab) {
                                    HomeTab.VIDEO -> {
                                        if (recentVideos.isEmpty()) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.menu_open)) },
                                                leadingIcon = { Icon(Icons.Outlined.FolderOpen, null) },
                                                onClick = {
                                                    menuExpanded = false
                                                    onOpenVideoPicker()
                                                },
                                                modifier = Modifier.testTag("topbar_video_open"),
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.video_filter_favorites)) },
                                            leadingIcon = { Icon(Icons.Outlined.FavoriteBorder, null) },
                                            onClick = {
                                                menuExpanded = false
                                                welcomeViewModel.setFilter(VideoFilter.FAVORITES)
                                            },
                                            modifier = Modifier.testTag("topbar_video_favorites"),
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.video_filter_watch_later)) },
                                            leadingIcon = { Icon(Icons.Outlined.BookmarkBorder, null) },
                                            onClick = {
                                                menuExpanded = false
                                                welcomeViewModel.setFilter(VideoFilter.WATCH_LATER)
                                            },
                                            modifier = Modifier.testTag("topbar_video_watch_later"),
                                        )
                                    }
                                    HomeTab.MUSIC -> {
                                        if (allTracks.isEmpty()) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.music_menu_add_songs)) },
                                                leadingIcon = { Icon(Icons.Outlined.LibraryMusic, null) },
                                                onClick = {
                                                    menuExpanded = false
                                                    onAddMusicSongs()
                                                },
                                                modifier = Modifier.testTag("topbar_music_add"),
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.music_filter_favorites)) },
                                            leadingIcon = { Icon(Icons.Outlined.FavoriteBorder, null) },
                                            onClick = {
                                                menuExpanded = false
                                                musicViewModel.setQuickFilter(MusicQuickFilter.FAVORITES)
                                            },
                                            modifier = Modifier.testTag("topbar_music_favorites"),
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.music_filter_most_played)) },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.TrendingUp, null) },
                                            onClick = {
                                                menuExpanded = false
                                                musicViewModel.setQuickFilter(MusicQuickFilter.MOST_PLAYED)
                                            },
                                            modifier = Modifier.testTag("topbar_music_most_played"),
                                        )
                                    }
                                    HomeTab.FOLDERS -> {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.settings_scan_device_storage)) },
                                            leadingIcon = { Icon(Icons.Outlined.FolderOpen, null) },
                                            onClick = {
                                                menuExpanded = false
                                                onScanDeviceStorage()
                                            },
                                            modifier = Modifier.testTag("topbar_folder_scan_device"),
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.welcome_add_folder_button)) },
                                            leadingIcon = { Icon(Icons.Outlined.Folder, null) },
                                            onClick = {
                                                menuExpanded = false
                                                onAddFolder()
                                            },
                                            modifier = Modifier.testTag("topbar_folder_add"),
                                        )
                                    }
                                    HomeTab.STREAMS -> {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.streams_import_file_button)) },
                                            leadingIcon = { Icon(Icons.Outlined.FolderOpen, null) },
                                            onClick = {
                                                menuExpanded = false
                                                onImportM3uFile()
                                            },
                                            modifier = Modifier.testTag("topbar_streams_import_m3u"),
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.torrent_pick_file_button)) },
                                            leadingIcon = { Icon(Icons.Outlined.FolderOpen, null) },
                                            onClick = {
                                                menuExpanded = false
                                                onPickTorrentFile()
                                            },
                                            modifier = Modifier.testTag("topbar_streams_pick_torrent"),
                                        )
                                    }
                                }
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    color = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f),
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_settings)) },
                                    leadingIcon = { Icon(Icons.Outlined.Settings, null) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenSettings()
                                    },
                                    modifier = Modifier.testTag("menu_settings"),
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_help)) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.HelpOutline, null) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenHelp()
                                    },
                                    modifier = Modifier.testTag("menu_help"),
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_about)) },
                                    leadingIcon = { Icon(Icons.Outlined.Info, null) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenAbout()
                                    },
                                    modifier = Modifier.testTag("menu_about"),
                                )
                            }
                        }
                    },
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                val enterMs = if (reduceMotion) 0 else 200
                val exitMs = if (reduceMotion) 0 else 140
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        val forward = targetState.ordinal >= initialState.ordinal
                        val dir = if (forward) 1 else -1
                        (fadeIn(tween(enterMs, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(enterMs, easing = FastOutSlowInEasing)) { dir * it / 28 }) togetherWith
                            (fadeOut(tween(exitMs, easing = FastOutSlowInEasing)) +
                                slideOutHorizontally(tween(exitMs, easing = FastOutSlowInEasing)) { -dir * it / 28 })
                    },
                    label = "home_tab_content",
                    modifier = Modifier.fillMaxSize(),
                ) { tab ->
                    when (tab) {
                        HomeTab.VIDEO -> VideoTabContent(
                            viewModel = welcomeViewModel,
                            bottomInsetPadding = bottomContentPadding,
                            onOpenFilePicker = onOpenVideoPicker,
                            onAddFolder = onAddFolder,
                            onOpenRecent = onOpenRecentVideo,
                            onPlayVideoQueue = onOpenVideoQueue,
                        )
                        HomeTab.MUSIC -> MusicTabContent(
                            allTracks = allTracks,
                            filteredTracks = filteredTracks,
                            playlists = playlists,
                            playlistMemberships = memberships,
                            libraryStats = libraryStats,
                            playerState = musicState,
                            bottomInsetPadding = bottomContentPadding,
                            onAddSongs = onAddMusicSongs,
                            onSearchQueryChanged = musicViewModel::onSearchQueryChanged,
                            onQuickFilterChanged = musicViewModel::setQuickFilter,
                            onResetFilters = musicViewModel::resetFiltersAndSort,
                            onSelectPlaylist = musicViewModel::selectPlaylist,
                            onCreatePlaylist = musicViewModel::createPlaylist,
                            onRenamePlaylist = musicViewModel::renamePlaylist,
                            onDeletePlaylist = musicViewModel::deletePlaylist,
                            onToggleTrackInPlaylist = musicViewModel::toggleTrackInPlaylist,
                            onSortOptionChanged = musicViewModel::setSortOption,
                            onToggleFavorite = musicViewModel::toggleFavorite,
                            onTrackClick = { track ->
                                musicViewModel.playTrack(track)
                                onOpenMusicPlayer()
                            },
                            onPlayTrackInQueue = { track, queue, shuffle ->
                                musicViewModel.playTrack(track, customQueue = queue, shuffle = shuffle)
                                onOpenMusicPlayer()
                            },
                            onPlayNext = musicViewModel::playNext,
                            onAddToQueue = musicViewModel::addToQueue,
                            onPlayAll = {
                                musicViewModel.playAll(shuffle = false)
                                onOpenMusicPlayer()
                            },
                            onShuffleAll = {
                                musicViewModel.playAll(shuffle = true)
                                onOpenMusicPlayer()
                            },
                            onRemoveTrack = musicViewModel::removeTrackFromLibrary,
                        )
                        HomeTab.FOLDERS -> FoldersTabContent(
                            folderRepository = folderRepository,
                            bottomInsetPadding = bottomContentPadding,
                            onAddFolder = onAddFolder,
                            onScanDeviceStorage = onScanDeviceStorage,
                            onPlayAudioTrack = { track, folderTracks ->
                                musicViewModel.playTrack(track, customQueue = folderTracks, shuffle = false)
                                onOpenMusicPlayer()
                            },
                            onPlayAudioList = { tracks, shuffle ->
                                tracks.firstOrNull()?.let { first ->
                                    musicViewModel.playTrack(first, customQueue = tracks, shuffle = shuffle)
                                    onOpenMusicPlayer()
                                }
                            },
                            onPlayVideoQueue = onOpenVideoQueue,
                            onFolderRemoved = { /* snackbar shown via repository/UI */ },
                        )
                        HomeTab.STREAMS -> StreamsTabContent(
                            streamRepository = streamRepository,
                            torrentRepository = torrentRepository,
                            bottomInsetPadding = bottomContentPadding,
                            onImportM3uFile = onImportM3uFile,
                            onPickTorrentFile = onPickTorrentFile,
                            onPlayStreamQueue = onOpenStreamQueue,
                            onPlayLocalVideo = { uri, title ->
                                onOpenStreamQueue(listOf(uri), 0, mapOf(uri to title))
                            },
                            onPlayLocalAudio = onPlayLocalTorrentAudio,
                            openTorrentsRequest = openTorrentsRequest,
                            incomingTorrentLink = incomingTorrentLink,
                            onIncomingTorrentConsumed = onIncomingTorrentConsumed,
                            onShowMessage = { msg ->
                                snackbarScope.launch { snackbarHostState.showSnackbar(msg) }
                            },
                        )
                    }
                }

                // Floating Mini-Player + Bottom Video / Music Glass Tab Bar
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AnimatedVisibility(
                        visible = scanProgress.isScanning || scanProgress.isEnriching,
                        enter = fadeIn(tween(if (reduceMotion) 0 else 200)) +
                            slideInVertically(GlassMotion.SlideSpring) { it / 2 },
                        exit = fadeOut(tween(if (reduceMotion) 0 else 180)) +
                            slideOutVertically(tween(if (reduceMotion) 0 else 180)) { it / 2 },
                    ) {
                        ScanProgressBanner(
                            progress = scanProgress,
                            darkTheme = darkTheme,
                            onCancel = folderRepository::cancelActiveScan,
                            modifier = Modifier.widthIn(max = 520.dp),
                        )
                    }

                    AnimatedVisibility(
                        visible = showMiniPlayer,
                        enter = fadeIn(tween(if (reduceMotion) 0 else 220)) +
                            slideInVertically(GlassMotion.SlideSpring) { it / 2 },
                        exit = fadeOut(tween(if (reduceMotion) 0 else 180)) +
                            slideOutVertically(tween(if (reduceMotion) 0 else 180)) { it / 2 },
                    ) {
                        musicState.currentTrack?.let { current ->
                            MusicMiniPlayerBar(
                                track = current,
                                state = musicState,
                                progressStateFlow = musicViewModel.uiState,
                                darkTheme = darkTheme,
                                accentColor = accentColor,
                                secondaryColor = secondaryColor,
                                onExpand = onOpenMusicPlayer,
                                onTogglePlayPause = musicViewModel::togglePlayPause,
                                onNext = musicViewModel::skipNext,
                            )
                        }
                    }

                    FloatingGlassTabBar(
                        selectedTab = selectedTab,
                        darkTheme = darkTheme,
                        accentColor = accentColor,
                        secondaryColor = secondaryColor,
                        onSelectTab = onSelectTab,
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun MusicMiniPlayerBar(
    track: MusicTrackEntity,
    state: MusicPlayerUiState,
    progressStateFlow: StateFlow<MusicPlayerUiState>,
    darkTheme: Boolean,
    accentColor: Color,
    secondaryColor: Color,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    val artBitmap = rememberCachedBitmap(track.albumArtPath, maxDimPx = 128)

    GlassCard(
        modifier = Modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .shadow(
                elevation = if (darkTheme) 8.dp else 12.dp,
                shape = RoundedCornerShape(20.dp),
                ambientColor = accentColor.copy(alpha = 0.24f),
                spotColor = Color.Black.copy(alpha = 0.18f),
            )
            .clickable(onClick = onExpand)
            .testTag("music_mini_player"),
        shape = RoundedCornerShape(20.dp),
        darkTheme = darkTheme,
        elevation = 0.dp,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(secondaryColor, accentColor))),
                    contentAlignment = Alignment.Center,
                ) {
                    if (artBitmap != null) {
                        Image(
                            bitmap = artBitmap,
                            contentDescription = stringResource(R.string.cd_open_now_playing),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.MusicNote,
                            contentDescription = stringResource(R.string.cd_open_now_playing),
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.displayArtist,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.testTag("mini_player_play_pause"),
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = stringResource(if (state.isPlaying) R.string.cd_pause else R.string.cd_play),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }

                IconButton(
                    onClick = onNext,
                    modifier = Modifier.testTag("mini_player_next"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SkipNext,
                        contentDescription = stringResource(R.string.cd_next_track),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            MiniPlayerProgressBar(
                progressStateFlow = progressStateFlow,
                darkTheme = darkTheme,
                accentColor = accentColor,
                secondaryColor = secondaryColor,
            )
        }
    }
}

@Composable
private fun MiniPlayerProgressBar(
    progressStateFlow: StateFlow<MusicPlayerUiState>,
    darkTheme: Boolean,
    accentColor: Color,
    secondaryColor: Color,
) {
    val state by progressStateFlow.collectAsStateWithLifecycle()
    val progress = if (state.durationMs > 0L) {
        (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.5.dp)
            .background(
                if (darkTheme) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    scaleX = progress
                }
                .background(Brush.horizontalGradient(listOf(secondaryColor, accentColor))),
        )
    }
}

@Composable
private fun FloatingGlassTabBar(
    selectedTab: HomeTab,
    darkTheme: Boolean,
    accentColor: Color,
    secondaryColor: Color,
    onSelectTab: (HomeTab) -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current

    GlassCard(
        modifier = Modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .height(64.dp)
            .shadow(
                elevation = if (darkTheme) 12.dp else 16.dp,
                shape = CircleShape,
                ambientColor = accentColor.copy(alpha = 0.28f),
                spotColor = Color.Black.copy(alpha = 0.20f),
            ),
        shape = CircleShape,
        darkTheme = darkTheme,
        elevation = 0.dp,
    ) {
        val tabs = remember {
            listOf(
                Triple(HomeTab.MUSIC, Icons.Outlined.MusicNote, R.string.tab_music),
                Triple(HomeTab.VIDEO, Icons.Outlined.Movie, R.string.tab_videos),
                Triple(HomeTab.FOLDERS, Icons.Outlined.Folder, R.string.tab_folders),
                Triple(HomeTab.STREAMS, Icons.Outlined.LiveTv, R.string.tab_streams),
            )
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(5.dp),
        ) {
            val density = LocalDensity.current
            val pillWidth = maxWidth / tabs.size.toFloat()
            val pillWidthPx = with(density) { pillWidth.toPx() }
            val selectedIndex = tabs.indexOfFirst { it.first == selectedTab }.coerceAtLeast(0)
            val indicatorOffsetPx by animateFloatAsState(
                targetValue = pillWidthPx * selectedIndex,
                animationSpec = if (reduceMotion) tween(0) else GlassMotion.FloatSpring,
                label = "tab_indicator_px",
            )

            // Animated sliding active capsule moved purely on the GPU render thread (zero re-layout).
            Box(
                modifier = Modifier
                    .width(pillWidth)
                    .fillMaxSize()
                    .graphicsLayer { translationX = indicatorOffsetPx }
                    .clip(CircleShape)
                    .background(
                        brush = Brush.horizontalGradient(listOf(secondaryColor, accentColor)),
                        shape = CircleShape,
                    )
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.44f),
                        shape = CircleShape,
                    ),
            )

            Row(modifier = Modifier.fillMaxSize()) {
                tabs.forEach { (tab, icon, labelRes) ->
                    TabBarItem(
                        icon = icon,
                        label = stringResource(labelRes),
                        selected = selectedTab == tab,
                        onClick = { onSelectTab(tab) },
                        testTag = "tab_${tab.name.lowercase()}",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun TabBarItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val contentTint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentTint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

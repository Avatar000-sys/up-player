package com.example.ui.music

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MusicTrackEntity
import com.example.data.PlaylistEntity
import com.example.player.MusicLibraryStats
import com.example.player.MusicPlayerUiState
import com.example.player.MusicQuickFilter
import com.example.player.MusicSortOption
import com.example.player.TimeFormatter
import com.example.ui.theme.BreathingLogoHalo
import com.example.ui.theme.GlassCard
import com.example.ui.theme.rememberCachedBitmap
import com.example.ui.theme.GlassCircleSurface
import com.example.ui.theme.GlassDialog
import com.example.ui.theme.glassMenuContainerColor
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MarqueeAccent
import com.example.ui.theme.springBounce
import java.io.File

@Composable
fun MusicTabContent(
    allTracks: List<MusicTrackEntity>,
    filteredTracks: List<MusicTrackEntity>,
    playlists: List<PlaylistEntity>,
    playlistMemberships: Map<Long, List<String>>,
    libraryStats: MusicLibraryStats,
    playerState: MusicPlayerUiState,
    bottomInsetPadding: androidx.compose.ui.unit.Dp,
    onAddSongs: () -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onQuickFilterChanged: (MusicQuickFilter) -> Unit,
    onResetFilters: () -> Unit,
    onSelectPlaylist: (Long?) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onToggleTrackInPlaylist: (PlaylistEntity, String) -> Unit,
    onSortOptionChanged: (MusicSortOption) -> Unit,
    onToggleFavorite: (MusicTrackEntity) -> Unit,
    onTrackClick: (MusicTrackEntity) -> Unit,
    onPlayTrackInQueue: (MusicTrackEntity, List<MusicTrackEntity>, Boolean) -> Unit = { track, _, _ ->
        onTrackClick(track)
    },
    onPlayNext: (MusicTrackEntity) -> Unit,
    onAddToQueue: (MusicTrackEntity) -> Unit,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onRemoveTrack: (MusicTrackEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val darkTheme = LocalIsDarkTheme.current
    var trackToRemove by remember { mutableStateOf<MusicTrackEntity?>(null) }
    var trackForPlaylist by remember { mutableStateOf<MusicTrackEntity?>(null) }
    var trackForInfo by remember { mutableStateOf<MusicTrackEntity?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var playlistToRename by remember { mutableStateOf<PlaylistEntity?>(null) }
    var playlistToDelete by remember { mutableStateOf<PlaylistEntity?>(null) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var tabMenuExpanded by remember { mutableStateOf(false) }
    var selectedSection by remember { mutableStateOf(MusicSection.SONGS) }
    var selectedAlbumKey by remember { mutableStateOf<String?>(null) }
    var selectedLibrary by remember { mutableStateOf<SelectedLibrary?>(null) }
    var albumSearchQuery by remember { mutableStateOf("") }

    val activePlaylist = remember(playlists, playerState.selectedPlaylistId) {
        playerState.selectedPlaylistId?.let { id -> playlists.firstOrNull { it.id == id } }
    }
    val unknownAlbumLabel = stringResource(R.string.music_unknown_album)
    val albums = remember(allTracks, albumSearchQuery, unknownAlbumLabel) {
        MusicAlbumGrouper.group(
            tracks = allTracks,
            query = albumSearchQuery,
            unknownAlbumLabel = unknownAlbumLabel,
        )
    }
    val selectedAlbum = remember(allTracks, selectedAlbumKey, unknownAlbumLabel) {
        selectedAlbumKey?.let { key ->
            MusicAlbumGrouper.group(allTracks, "", unknownAlbumLabel).firstOrNull { it.key == key }
        }
    }
    val favoriteTracks = remember(allTracks) {
        allTracks.filter { it.isFavorite }.sortedBy { it.title.lowercase() }
    }
    val mostPlayedTracks = remember(allTracks) {
        allTracks.filter { it.playCount > 0 }.sortedWith(compareByDescending<MusicTrackEntity> { it.playCount }.thenBy { it.title.lowercase() })
    }
    val recentlyPlayedTracks = remember(allTracks) {
        allTracks.filter { it.lastPlayedAt > 0L }.sortedByDescending { it.lastPlayedAt }
    }

    // Handle hardware back when drilled into an Album or Library detail view
    BackHandler(enabled = selectedSection == MusicSection.ALBUMS && selectedAlbumKey != null) {
        selectedAlbumKey = null
    }
    BackHandler(enabled = selectedSection == MusicSection.LIBRARIES && selectedLibrary != null) {
        selectedLibrary = null
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = bottomInsetPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (allTracks.isEmpty()) {
                item(key = "music_hero") {
                    MusicHeroCard(
                        compact = false,
                        darkTheme = darkTheme,
                        onAddSongs = onAddSongs,
                    )
                }
            } else {
                item(key = "music_section_switcher") {
                    MusicSectionSwitcher(
                        selected = selectedSection,
                        darkTheme = darkTheme,
                        onSelect = { section ->
                            selectedSection = section
                            if (section != MusicSection.ALBUMS) selectedAlbumKey = null
                            if (section != MusicSection.LIBRARIES) selectedLibrary = null
                        },
                    )
                }

                when (selectedSection) {
                MusicSection.SONGS -> {
                item(key = "music_stats") {
                    MusicLibraryStatsStrip(
                        stats = libraryStats,
                        darkTheme = darkTheme,
                    )
                }

                item(key = "music_search") {
                    GlassSearchField(
                        query = playerState.searchQuery,
                        darkTheme = darkTheme,
                        onQueryChanged = onSearchQueryChanged,
                    )
                }

                item(key = "music_filters") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MusicFilterPill(
                            label = stringResource(R.string.music_filter_all),
                            selected = playerState.quickFilter == MusicQuickFilter.ALL && playerState.selectedPlaylistId == null,
                            darkTheme = darkTheme,
                            onClick = {
                                onSelectPlaylist(null)
                                onQuickFilterChanged(MusicQuickFilter.ALL)
                            },
                            testTag = "music_filter_all",
                        )
                        MusicFilterPill(
                            label = stringResource(R.string.music_filter_favorites),
                            selected = playerState.quickFilter == MusicQuickFilter.FAVORITES,
                            darkTheme = darkTheme,
                            onClick = { onQuickFilterChanged(MusicQuickFilter.FAVORITES) },
                            testTag = "music_filter_favorites",
                        )
                        MusicFilterPill(
                            label = stringResource(R.string.music_filter_most_played),
                            selected = playerState.quickFilter == MusicQuickFilter.MOST_PLAYED,
                            darkTheme = darkTheme,
                            onClick = { onQuickFilterChanged(MusicQuickFilter.MOST_PLAYED) },
                            testTag = "music_filter_most_played",
                        )
                        MusicFilterPill(
                            label = stringResource(R.string.music_filter_recent_played),
                            selected = playerState.quickFilter == MusicQuickFilter.RECENTLY_PLAYED,
                            darkTheme = darkTheme,
                            onClick = { onQuickFilterChanged(MusicQuickFilter.RECENTLY_PLAYED) },
                            testTag = "music_filter_recently_played",
                        )
                        playlists.forEach { playlist ->
                            MusicFilterPill(
                                label = playlist.name,
                                selected = playerState.selectedPlaylistId == playlist.id,
                                darkTheme = darkTheme,
                                onClick = { onSelectPlaylist(playlist.id) },
                                testTag = "music_filter_playlist_${playlist.id}",
                            )
                        }
                        MusicNewPlaylistPill(
                            darkTheme = darkTheme,
                            onClick = { showCreatePlaylist = true },
                        )
                    }
                }

                if (activePlaylist != null) {
                    val playlistUris = playlistMemberships[activePlaylist.id].orEmpty().toSet()
                    val playlistTracks = allTracks.filter { it.uri in playlistUris }
                    val playlistDuration = TimeFormatter.formatDuration(
                        playlistTracks.sumOf { it.durationMs.coerceAtLeast(0L) },
                    )
                    item(key = "music_active_playlist") {
                        val playlistSummary = if (playlistTracks.size == 1) {
                            stringResource(R.string.music_playlist_summary_one, playlistDuration)
                        } else {
                            stringResource(R.string.music_playlist_summary_many, playlistTracks.size, playlistDuration)
                        }
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            darkTheme = darkTheme,
                            elevation = if (darkTheme) 0.dp else 4.dp,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.QueueMusic,
                                    contentDescription = null,
                                    tint = MarqueeAccent,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp),
                                ) {
                                    Text(
                                        text = activePlaylist.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = playlistSummary,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("music_active_playlist_summary"),
                                    )
                                }
                                IconButton(
                                    onClick = { playlistToRename = activePlaylist },
                                    modifier = Modifier.testTag("music_rename_playlist_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = stringResource(R.string.music_playlist_rename),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { playlistToDelete = activePlaylist },
                                    modifier = Modifier.testTag("music_delete_playlist_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = stringResource(R.string.music_playlist_delete),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "music_actions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val countLabel = if (filteredTracks.size == 1) {
                            stringResource(R.string.music_song_count_one)
                        } else {
                            stringResource(R.string.music_songs_count, filteredTracks.size)
                        }
                        Column {
                            Text(
                                text = activePlaylist?.name ?: stringResource(R.string.music_songs_section),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = countLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box {
                                val sortLabel = when (playerState.sortOption) {
                                    MusicSortOption.RECENT -> stringResource(R.string.music_sort_recent)
                                    MusicSortOption.TITLE -> stringResource(R.string.music_sort_title)
                                    MusicSortOption.ARTIST -> stringResource(R.string.music_sort_artist)
                                    MusicSortOption.DURATION -> stringResource(R.string.music_sort_duration)
                                    MusicSortOption.MOST_PLAYED -> stringResource(R.string.music_sort_most_played)
                                }
                                Row(
                                    modifier = Modifier
                                        .height(48.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (darkTheme) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.72f),
                                            CircleShape,
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = Color.White.copy(alpha = if (darkTheme) 0.18f else 0.7f),
                                            shape = CircleShape,
                                        )
                                        .clickable { sortMenuExpanded = true }
                                        .padding(horizontal = 14.dp)
                                        .semantics { contentDescription = "Sort songs: $sortLabel" }
                                        .testTag("music_sort_button"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Sort,
                                        contentDescription = stringResource(R.string.cd_sort_songs),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = sortLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }

                                DropdownMenu(
                                    expanded = sortMenuExpanded,
                                    onDismissRequest = { sortMenuExpanded = false },
                                    containerColor = glassMenuContainerColor(darkTheme),
                                    shape = RoundedCornerShape(20.dp),
                                ) {
                                    val options = listOf(
                                        MusicSortOption.RECENT to R.string.music_sort_recent,
                                        MusicSortOption.TITLE to R.string.music_sort_title,
                                        MusicSortOption.ARTIST to R.string.music_sort_artist,
                                        MusicSortOption.DURATION to R.string.music_sort_duration,
                                        MusicSortOption.MOST_PLAYED to R.string.music_sort_most_played,
                                    )
                                    options.forEach { (option, labelRes) ->
                                        val selected = playerState.sortOption == option
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = stringResource(labelRes),
                                                    color = if (selected) MarqueeAccent else MaterialTheme.colorScheme.onSurface,
                                                )
                                            },
                                            trailingIcon = if (selected) {
                                                { Icon(Icons.Outlined.Check, null, tint = MarqueeAccent, modifier = Modifier.size(18.dp)) }
                                            } else {
                                                null
                                            },
                                            onClick = {
                                                onSortOptionChanged(option)
                                                sortMenuExpanded = false
                                            },
                                            modifier = Modifier.testTag("music_sort_${option.name.lowercase()}"),
                                        )
                                    }
                                }
                            }

                            Box {
                                GlassCircleSurface(
                                    onClick = { tabMenuExpanded = true },
                                    darkGlass = darkTheme,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("music_tab_menu_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FilterList,
                                        contentDescription = stringResource(R.string.cd_music_tab_menu),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                DropdownMenu(
                                    expanded = tabMenuExpanded,
                                    onDismissRequest = { tabMenuExpanded = false },
                                    containerColor = glassMenuContainerColor(darkTheme),
                                    shape = RoundedCornerShape(20.dp),
                                ) {
                                    if (filteredTracks.isNotEmpty()) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.music_play_all)) },
                                            leadingIcon = { Icon(Icons.Outlined.PlayArrow, null, tint = MarqueeAccent) },
                                            onClick = {
                                                tabMenuExpanded = false
                                                onPlayAll()
                                            },
                                            modifier = Modifier.testTag("music_tab_menu_play_all"),
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.music_shuffle_all)) },
                                            leadingIcon = { Icon(Icons.Outlined.Shuffle, null) },
                                            onClick = {
                                                tabMenuExpanded = false
                                                onShuffleAll()
                                            },
                                            modifier = Modifier.testTag("music_tab_menu_shuffle"),
                                        )
                                    }
                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 4.dp),
                                        color = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f),
                                    )
                                    listOf(
                                        Triple(MusicQuickFilter.FAVORITES, R.string.music_filter_favorites, Icons.Outlined.FavoriteBorder),
                                        Triple(MusicQuickFilter.MOST_PLAYED, R.string.music_filter_most_played, Icons.AutoMirrored.Outlined.TrendingUp),
                                        Triple(MusicQuickFilter.RECENTLY_PLAYED, R.string.music_filter_recent_played, Icons.Outlined.History),
                                    ).forEach { (qf, labelRes, icon) ->
                                        val selected = playerState.quickFilter == qf
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = stringResource(labelRes),
                                                    color = if (selected) MarqueeAccent else MaterialTheme.colorScheme.onSurface,
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(icon, null, tint = if (selected) MarqueeAccent else MaterialTheme.colorScheme.onSurfaceVariant)
                                            },
                                            trailingIcon = if (selected) {
                                                { Icon(Icons.Outlined.Check, null, tint = MarqueeAccent, modifier = Modifier.size(18.dp)) }
                                            } else {
                                                null
                                            },
                                            onClick = {
                                                onQuickFilterChanged(qf)
                                                tabMenuExpanded = false
                                            },
                                            modifier = Modifier.testTag("music_tab_menu_${qf.name.lowercase()}"),
                                        )
                                    }
                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 4.dp),
                                        color = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f),
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.music_playlist_new)) },
                                        leadingIcon = { Icon(Icons.Outlined.Add, null) },
                                        onClick = {
                                            tabMenuExpanded = false
                                            showCreatePlaylist = true
                                        },
                                        modifier = Modifier.testTag("music_tab_menu_new_playlist"),
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.music_menu_reset_filters)) },
                                        leadingIcon = { Icon(Icons.Outlined.RestartAlt, null) },
                                        onClick = {
                                            onResetFilters()
                                            tabMenuExpanded = false
                                        },
                                        modifier = Modifier.testTag("music_tab_menu_reset"),
                                    )
                                }
                            }
                        }
                    }
                }

                if (filteredTracks.isNotEmpty()) {
                    item(key = "music_play_row") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MusicActionChip(
                                icon = Icons.Outlined.PlayArrow,
                                label = stringResource(R.string.music_play_all),
                                filled = true,
                                darkTheme = darkTheme,
                                onClick = onPlayAll,
                                testTag = "music_play_all_button",
                            )
                            MusicActionChip(
                                icon = Icons.Outlined.Shuffle,
                                label = stringResource(R.string.music_shuffle_all),
                                filled = false,
                                darkTheme = darkTheme,
                                onClick = onShuffleAll,
                                testTag = "music_shuffle_all_button",
                            )
                        }
                    }
                }

                if (filteredTracks.isEmpty()) {
                    item(key = "music_empty_search") {
                        val emptyText = when {
                            activePlaylist != null && playerState.searchQuery.isBlank() ->
                                stringResource(R.string.music_playlist_empty)
                            playerState.quickFilter == MusicQuickFilter.FAVORITES && playerState.searchQuery.isBlank() ->
                                stringResource(R.string.music_no_favorites)
                            playerState.quickFilter == MusicQuickFilter.MOST_PLAYED && playerState.searchQuery.isBlank() ->
                                stringResource(R.string.music_no_most_played)
                            playerState.quickFilter == MusicQuickFilter.RECENTLY_PLAYED && playerState.searchQuery.isBlank() ->
                                stringResource(R.string.music_no_recent_played)
                            else ->
                                stringResource(R.string.music_no_search_results)
                        }
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            darkTheme = darkTheme,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp, horizontal = 20.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = emptyText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = filteredTracks,
                        key = { _, track -> track.uri },
                        contentType = { _, _ -> "music_track_row" },
                    ) { index, track ->
                        val isCurrent = playerState.currentTrack?.uri == track.uri &&
                            playerState.isAudioSessionActive
                        val shape = when {
                            filteredTracks.size == 1 -> RoundedCornerShape(22.dp)
                            index == 0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                            index == filteredTracks.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
                            else -> RoundedCornerShape(6.dp)
                        }
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = shape,
                            darkTheme = darkTheme,
                            blurEnabled = false,
                            elevation = 0.dp,
                        ) {
                            MusicTrackRow(
                                track = track,
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && playerState.isPlaying,
                                darkTheme = darkTheme,
                                onClick = { onTrackClick(track) },
                                onLongClick = { trackToRemove = track },
                                onToggleFavorite = { onToggleFavorite(track) },
                                onPlayNext = { onPlayNext(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onAddToPlaylist = { trackForPlaylist = track },
                                onShowInfo = { trackForInfo = track },
                                onRemove = { trackToRemove = track },
                            )
                        }
                    }
                }
                } // end MusicSection.SONGS

                MusicSection.ALBUMS -> {
                    if (selectedAlbum != null) {
                        val albumTracks = selectedAlbum.tracks
                        item(key = "album_detail_header") {
                            val albumCountText = if (albumTracks.size == 1) {
                                stringResource(R.string.music_song_count_one)
                            } else {
                                stringResource(R.string.music_songs_count, albumTracks.size)
                            }
                            val albumSubtitle = buildString {
                                if (!selectedAlbum.artist.isNullOrBlank()) {
                                    append(selectedAlbum.artist)
                                    append(" · ")
                                }
                                append(albumCountText)
                                if (selectedAlbum.totalDurationMs > 0L) {
                                    append(" · ")
                                    append(TimeFormatter.formatDuration(selectedAlbum.totalDurationMs))
                                }
                            }
                            MusicDetailHeaderCard(
                                title = selectedAlbum.title,
                                subtitle = albumSubtitle,
                                backContentDescription = stringResource(R.string.cd_back_to_albums),
                                artworkPath = selectedAlbum.artworkPath,
                                icon = Icons.Outlined.Album,
                                darkTheme = darkTheme,
                                showPlayActions = albumTracks.isNotEmpty(),
                                onBack = { selectedAlbumKey = null },
                                onPlayAll = {
                                    albumTracks.firstOrNull()?.let { first ->
                                        onPlayTrackInQueue(first, albumTracks, false)
                                    }
                                },
                                onShuffleAll = {
                                    albumTracks.firstOrNull()?.let { first ->
                                        onPlayTrackInQueue(first, albumTracks, true)
                                    }
                                },
                            )
                        }
                        itemsIndexed(
                            items = albumTracks,
                            key = { _, track -> "album_${selectedAlbum.key}_${track.uri}" },
                            contentType = { _, _ -> "music_track_row" },
                        ) { index, track ->
                            val isCurrent = playerState.currentTrack?.uri == track.uri &&
                                playerState.isAudioSessionActive
                            val shape = when {
                                albumTracks.size == 1 -> RoundedCornerShape(22.dp)
                                index == 0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                                index == albumTracks.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
                                else -> RoundedCornerShape(6.dp)
                            }
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                shape = shape,
                                darkTheme = darkTheme,
                                blurEnabled = false,
                                elevation = 0.dp,
                            ) {
                                MusicTrackRow(
                                    track = track,
                                    isCurrent = isCurrent,
                                    isPlaying = isCurrent && playerState.isPlaying,
                                    darkTheme = darkTheme,
                                    onClick = { onPlayTrackInQueue(track, albumTracks, false) },
                                    onLongClick = { trackToRemove = track },
                                    onToggleFavorite = { onToggleFavorite(track) },
                                    onPlayNext = { onPlayNext(track) },
                                    onAddToQueue = { onAddToQueue(track) },
                                    onAddToPlaylist = { trackForPlaylist = track },
                                    onShowInfo = { trackForInfo = track },
                                    onRemove = { trackToRemove = track },
                                )
                            }
                        }
                    } else {
                        item(key = "albums_search") {
                            GlassSearchField(
                                query = albumSearchQuery,
                                darkTheme = darkTheme,
                                placeholderRes = R.string.music_album_search_placeholder,
                                onQueryChanged = { albumSearchQuery = it },
                            )
                        }
                        item(key = "albums_count_header") {
                            val countText = if (albums.size == 1) {
                                stringResource(R.string.music_album_count_one)
                            } else {
                                stringResource(R.string.music_albums_count, albums.size)
                            }
                            Text(
                                text = countText,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(horizontal = 6.dp),
                            )
                        }
                        if (albums.isEmpty()) {
                            item(key = "albums_empty") {
                                GlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(22.dp),
                                    darkTheme = darkTheme,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 32.dp, horizontal = 20.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.music_albums_empty),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = albums,
                                key = { _, album -> "album_card_${album.key}" },
                                contentType = { _, _ -> "music_album_card" },
                            ) { index, album ->
                                val shape = when {
                                    albums.size == 1 -> RoundedCornerShape(22.dp)
                                    index == 0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                                    index == albums.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
                                    else -> RoundedCornerShape(6.dp)
                                }
                                MusicAlbumCard(
                                    album = album,
                                    darkTheme = darkTheme,
                                    shape = shape,
                                    onClick = { selectedAlbumKey = album.key },
                                )
                            }
                        }
                    }
                } // end MusicSection.ALBUMS

                MusicSection.LIBRARIES -> {
                    val activeLib = selectedLibrary
                    if (activeLib != null) {
                        val customPlaylist = (activeLib as? SelectedLibrary.CustomPlaylist)?.let { sel ->
                            playlists.firstOrNull { it.id == sel.playlistId }
                        }
                        val libTracks = when (activeLib) {
                            SelectedLibrary.Favorites -> favoriteTracks
                            SelectedLibrary.MostPlayed -> mostPlayedTracks
                            SelectedLibrary.RecentlyPlayed -> recentlyPlayedTracks
                            is SelectedLibrary.CustomPlaylist -> {
                                val uris = playlistMemberships[activeLib.playlistId].orEmpty().toSet()
                                allTracks.filter { it.uri in uris }
                            }
                        }
                        val libIcon = when (activeLib) {
                            SelectedLibrary.Favorites -> Icons.Filled.Favorite
                            SelectedLibrary.MostPlayed -> Icons.AutoMirrored.Outlined.TrendingUp
                            SelectedLibrary.RecentlyPlayed -> Icons.Outlined.History
                            is SelectedLibrary.CustomPlaylist -> Icons.AutoMirrored.Outlined.QueueMusic
                        }
                        val libTint = when (activeLib) {
                            SelectedLibrary.Favorites -> Color(0xFFFF4D6D)
                            SelectedLibrary.MostPlayed -> Color(0xFF2EC4B6)
                            SelectedLibrary.RecentlyPlayed -> Color(0xFF7B8CFF)
                            is SelectedLibrary.CustomPlaylist -> MarqueeAccent
                        }
                        val libDuration = TimeFormatter.formatDuration(
                            libTracks.sumOf { it.durationMs.coerceAtLeast(0L) },
                        )

                        item(key = "library_detail_header") {
                            val libTitle = when (activeLib) {
                                SelectedLibrary.Favorites -> stringResource(R.string.music_library_favorites_title)
                                SelectedLibrary.MostPlayed -> stringResource(R.string.music_library_most_played_title)
                                SelectedLibrary.RecentlyPlayed -> stringResource(R.string.music_library_recent_title)
                                is SelectedLibrary.CustomPlaylist -> customPlaylist?.name ?: stringResource(R.string.music_playlists_section)
                            }
                            val libSubtitle = if (libTracks.size == 1) {
                                stringResource(R.string.music_playlist_summary_one, libDuration)
                            } else {
                                stringResource(R.string.music_playlist_summary_many, libTracks.size, libDuration)
                            }
                            MusicDetailHeaderCard(
                                title = libTitle,
                                subtitle = libSubtitle,
                                backContentDescription = stringResource(R.string.cd_back_to_libraries),
                                icon = libIcon,
                                iconTint = libTint,
                                darkTheme = darkTheme,
                                showPlayActions = libTracks.isNotEmpty(),
                                onBack = { selectedLibrary = null },
                                onPlayAll = {
                                    libTracks.firstOrNull()?.let { first ->
                                        onPlayTrackInQueue(first, libTracks, false)
                                    }
                                },
                                onShuffleAll = {
                                    libTracks.firstOrNull()?.let { first ->
                                        onPlayTrackInQueue(first, libTracks, true)
                                    }
                                },
                                onRename = customPlaylist?.let { target -> { playlistToRename = target } },
                                onDelete = customPlaylist?.let { target -> { playlistToDelete = target } },
                            )
                        }
                        if (libTracks.isEmpty()) {
                            item(key = "library_detail_empty") {
                                val libEmptyMsg = when (activeLib) {
                                    SelectedLibrary.Favorites -> stringResource(R.string.music_no_favorites)
                                    SelectedLibrary.MostPlayed -> stringResource(R.string.music_no_most_played)
                                    SelectedLibrary.RecentlyPlayed -> stringResource(R.string.music_no_recent_played)
                                    is SelectedLibrary.CustomPlaylist -> stringResource(R.string.music_playlist_empty)
                                }
                                GlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(22.dp),
                                    darkTheme = darkTheme,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 32.dp, horizontal = 20.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = libEmptyMsg,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = libTracks,
                                key = { _, track -> "lib_${activeLib}_${track.uri}" },
                                contentType = { _, _ -> "music_track_row" },
                            ) { index, track ->
                                val isCurrent = playerState.currentTrack?.uri == track.uri &&
                                    playerState.isAudioSessionActive
                                val shape = when {
                                    libTracks.size == 1 -> RoundedCornerShape(22.dp)
                                    index == 0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                                    index == libTracks.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
                                    else -> RoundedCornerShape(6.dp)
                                }
                                GlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = shape,
                                    darkTheme = darkTheme,
                                    blurEnabled = false,
                                    elevation = 0.dp,
                                ) {
                                    MusicTrackRow(
                                        track = track,
                                        isCurrent = isCurrent,
                                        isPlaying = isCurrent && playerState.isPlaying,
                                        darkTheme = darkTheme,
                                        onClick = { onPlayTrackInQueue(track, libTracks, false) },
                                        onLongClick = { trackToRemove = track },
                                        onToggleFavorite = { onToggleFavorite(track) },
                                        onPlayNext = { onPlayNext(track) },
                                        onAddToQueue = { onAddToQueue(track) },
                                        onAddToPlaylist = { trackForPlaylist = track },
                                        onShowInfo = { trackForInfo = track },
                                        onRemove = { trackToRemove = track },
                                    )
                                }
                            }
                        }
                    } else {
                        // Favorites Library prominently at the top of Libraries
                        item(key = "library_favorites_card") {
                            val favCount = if (favoriteTracks.size == 1) {
                                stringResource(R.string.music_song_count_one)
                            } else {
                                stringResource(R.string.music_songs_count, favoriteTracks.size)
                            }
                            MusicLibraryCard(
                                title = stringResource(R.string.music_library_favorites_title),
                                subtitle = "$favCount · ${stringResource(R.string.music_library_favorites_subtitle)}",
                                icon = Icons.Filled.Favorite,
                                iconTint = Color(0xFFFF4D6D),
                                darkTheme = darkTheme,
                                accentHighlight = true,
                                testTag = "music_library_favorites",
                                onClick = { selectedLibrary = SelectedLibrary.Favorites },
                            )
                        }
                        item(key = "library_most_played_card") {
                            val countText = if (mostPlayedTracks.size == 1) {
                                stringResource(R.string.music_song_count_one)
                            } else {
                                stringResource(R.string.music_songs_count, mostPlayedTracks.size)
                            }
                            MusicLibraryCard(
                                title = stringResource(R.string.music_library_most_played_title),
                                subtitle = "$countText · ${stringResource(R.string.music_library_most_played_subtitle)}",
                                icon = Icons.AutoMirrored.Outlined.TrendingUp,
                                iconTint = Color(0xFF2EC4B6),
                                darkTheme = darkTheme,
                                testTag = "music_library_most_played",
                                onClick = { selectedLibrary = SelectedLibrary.MostPlayed },
                            )
                        }
                        item(key = "library_recent_card") {
                            val countText = if (recentlyPlayedTracks.size == 1) {
                                stringResource(R.string.music_song_count_one)
                            } else {
                                stringResource(R.string.music_songs_count, recentlyPlayedTracks.size)
                            }
                            MusicLibraryCard(
                                title = stringResource(R.string.music_library_recent_title),
                                subtitle = "$countText · ${stringResource(R.string.music_library_recent_subtitle)}",
                                icon = Icons.Outlined.History,
                                iconTint = Color(0xFF7B8CFF),
                                darkTheme = darkTheme,
                                testTag = "music_library_recently_played",
                                onClick = { selectedLibrary = SelectedLibrary.RecentlyPlayed },
                            )
                        }
                        item(key = "library_playlists_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, start = 6.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.music_playlists_section),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                MusicNewPlaylistPill(
                                    darkTheme = darkTheme,
                                    onClick = { showCreatePlaylist = true },
                                )
                            }
                        }
                        if (playlists.isEmpty()) {
                            item(key = "library_playlists_empty") {
                                GlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(22.dp),
                                    darkTheme = darkTheme,
                                ) {
                                    Text(
                                        text = stringResource(R.string.music_playlist_no_playlists),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(20.dp),
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = playlists,
                                key = { _, playlist -> "lib_playlist_${playlist.id}" },
                                contentType = { _, _ -> "music_playlist_card" },
                            ) { index, playlist ->
                                val memberCount = playlistMemberships[playlist.id].orEmpty().size
                                val countText = if (memberCount == 1) {
                                    stringResource(R.string.music_song_count_one)
                                } else {
                                    stringResource(R.string.music_songs_count, memberCount)
                                }
                                val shape = when {
                                    playlists.size == 1 -> RoundedCornerShape(22.dp)
                                    index == 0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                                    index == playlists.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
                                    else -> RoundedCornerShape(6.dp)
                                }
                                MusicLibraryCard(
                                    title = playlist.name,
                                    subtitle = countText,
                                    icon = Icons.AutoMirrored.Outlined.QueueMusic,
                                    iconTint = MarqueeAccent,
                                    darkTheme = darkTheme,
                                    shape = shape,
                                    testTag = "music_library_playlist_${playlist.id}",
                                    onClick = { selectedLibrary = SelectedLibrary.CustomPlaylist(playlist.id) },
                                )
                            }
                        }
                    }
                } // end MusicSection.LIBRARIES
                } // end when (selectedSection)
            }
        }
    }

    if (showCreatePlaylist) {
        PlaylistNameDialog(
            title = stringResource(R.string.music_playlist_new_title),
            confirmLabel = stringResource(R.string.music_playlist_create),
            darkTheme = darkTheme,
            onConfirm = { name ->
                onCreatePlaylist(name)
                showCreatePlaylist = false
            },
            onDismiss = { showCreatePlaylist = false },
        )
    }

    playlistToRename?.let { target ->
        PlaylistNameDialog(
            title = stringResource(R.string.music_playlist_rename_title),
            confirmLabel = stringResource(R.string.music_playlist_save),
            initialName = target.name,
            darkTheme = darkTheme,
            onConfirm = { newName ->
                onRenamePlaylist(target.id, newName)
                playlistToRename = null
            },
            onDismiss = { playlistToRename = null },
        )
    }

    playlistToDelete?.let { target ->
        DeletePlaylistDialog(
            playlist = target,
            darkTheme = darkTheme,
            onConfirm = {
                onDeletePlaylist(target.id)
                if ((selectedLibrary as? SelectedLibrary.CustomPlaylist)?.playlistId == target.id) {
                    selectedLibrary = null
                }
                playlistToDelete = null
            },
            onDismiss = { playlistToDelete = null },
        )
    }

    trackForPlaylist?.let { target ->
        AddToPlaylistSheet(
            playlists = playlists,
            memberships = playlistMemberships,
            trackUri = target.uri,
            darkGlass = darkTheme,
            onTogglePlaylist = { playlist -> onToggleTrackInPlaylist(playlist, target.uri) },
            onCreateNew = {
                trackForPlaylist = null
                showCreatePlaylist = true
            },
            onDismiss = { trackForPlaylist = null },
        )
    }

    trackForInfo?.let { target ->
        SongInfoDialog(
            track = target,
            darkTheme = darkTheme,
            onDismiss = { trackForInfo = null },
        )
    }

    trackToRemove?.let { target ->
        GlassDialog(
            onDismissRequest = { trackToRemove = null },
            darkTheme = darkTheme,
            title = { Text(stringResource(R.string.music_remove_title)) },
            text = { Text(stringResource(R.string.music_remove_message, target.title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemoveTrack(target)
                        trackToRemove = null
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("confirm_remove_music_button"),
                ) {
                    Text(stringResource(R.string.action_remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { trackToRemove = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun MusicHeroCard(
    compact: Boolean,
    darkTheme: Boolean,
    onAddSongs: () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (compact) 4.dp else 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            darkTheme = darkTheme,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = if (compact) 22.dp else 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier.size(if (compact) 86.dp else 124.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BreathingLogoHalo(
                        modifier = Modifier.fillMaxSize(),
                        color = Color(0xFF6C63FF),
                    )
                    Box(
                        modifier = Modifier
                            .size(if (compact) 62.dp else 88.dp)
                            .shadow(
                                elevation = 16.dp,
                                shape = CircleShape,
                                ambientColor = Color(0xFF6C63FF).copy(alpha = 0.45f),
                                spotColor = Color(0xFF6C63FF).copy(alpha = 0.45f),
                            )
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF7B68EE), MarqueeAccent, Color(0xFF2EC4B6))
                                )
                            )
                            .border(
                                width = 1.5.dp,
                                brush = Brush.verticalGradient(
                                    listOf(Color.White.copy(alpha = 0.72f), Color.White.copy(alpha = 0.12f))
                                ),
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MusicNote,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(if (compact) 30.dp else 44.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (compact) 10.dp else 16.dp))

                Text(
                    text = stringResource(R.string.music_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = stringResource(R.string.music_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(if (compact) 18.dp else 26.dp))

                Box(
                    modifier = Modifier
                        .springBounce(pressed = pressed, pressedScale = 0.94f, reduceMotion = reduceMotion)
                        .shadow(
                            elevation = 14.dp,
                            shape = CircleShape,
                            ambientColor = Color(0xFF6C63FF).copy(alpha = 0.42f),
                            spotColor = MarqueeAccent.copy(alpha = 0.50f),
                        )
                        .height(50.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF6C63FF), MarqueeAccent)
                            ),
                            shape = CircleShape,
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.55f), Color.Transparent)
                            ),
                            shape = CircleShape,
                        )
                        .clickable(
                            interactionSource = interactionSource,
                            indication = ripple(color = Color.White),
                            onClick = onAddSongs,
                        )
                        .padding(horizontal = 28.dp)
                        .testTag("music_add_songs_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LibraryMusic,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(R.string.music_add_songs),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = stringResource(R.string.music_audio_only_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun GlassSearchField(
    query: String,
    darkTheme: Boolean,
    placeholderRes: Int = R.string.music_search_placeholder,
    onQueryChanged: (String) -> Unit,
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = CircleShape,
        darkTheme = darkTheme,
        elevation = if (darkTheme) 0.dp else 4.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(placeholderRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChanged,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MarqueeAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("music_search_input"),
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChanged("") }) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.action_clear),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MusicActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    filled: Boolean,
    darkTheme: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val bgBrush = if (filled) {
        Brush.horizontalGradient(listOf(Color(0xFF6C63FF), MarqueeAccent))
    } else if (darkTheme) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.08f)))
    } else {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.6f)))
    }
    val contentTint = if (filled) Color.White else MaterialTheme.colorScheme.onSurface

    Box(
        modifier = Modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(bgBrush, CircleShape)
            .border(
                width = 1.dp,
                color = if (filled) Color.White.copy(alpha = 0.35f) else Color.White.copy(alpha = if (darkTheme) 0.18f else 0.7f),
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, tint = contentTint, modifier = Modifier.size(18.dp))
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = contentTint)
        }
    }
}

@Composable
private fun MusicFilterPill(
    label: String,
    selected: Boolean,
    darkTheme: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val bgBrush = if (selected) {
        Brush.horizontalGradient(listOf(Color(0xFF6C63FF), MarqueeAccent))
    } else if (darkTheme) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.07f)))
    } else {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.80f), Color.White.copy(alpha = 0.56f)))
    }
    val textColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface

    Box(
        modifier = Modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(bgBrush, CircleShape)
            .border(
                width = 1.dp,
                color = if (selected) Color.White.copy(alpha = 0.36f) else Color.White.copy(alpha = if (darkTheme) 0.16f else 0.7f),
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = textColor,
        )
    }
}

@Composable
private fun MusicLibraryStatsStrip(
    stats: MusicLibraryStats,
    darkTheme: Boolean,
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("music_library_stats"),
        shape = RoundedCornerShape(18.dp),
        darkTheme = darkTheme,
        elevation = if (darkTheme) 0.dp else 4.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val countText = if (stats.trackCount == 1) {
                stringResource(R.string.music_song_count_one)
            } else {
                stringResource(R.string.music_songs_count, stats.trackCount)
            }
            val durationText = stringResource(
                R.string.music_stats_duration,
                TimeFormatter.formatDuration(stats.totalDurationMs),
            )
            val favText = stringResource(R.string.music_stats_favorites, stats.favoritesCount)
            val playsText = stringResource(R.string.music_stats_plays, stats.totalPlays)

            Text(
                text = "$countText  ·  $durationText  ·  $favText  ·  $playsText",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun MusicNewPlaylistPill(
    darkTheme: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(
                if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.65f),
                CircleShape,
            )
            .border(
                width = 1.dp,
                color = MarqueeAccent.copy(alpha = if (darkTheme) 0.55f else 0.45f),
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp)
            .testTag("music_new_playlist_button"),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                tint = MarqueeAccent,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.music_playlist_new),
                style = MaterialTheme.typography.labelLarge,
                color = MarqueeAccent,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MusicTrackRow(
    track: MusicTrackEntity,
    isCurrent: Boolean,
    isPlaying: Boolean,
    darkTheme: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onShowInfo: () -> Unit,
    onRemove: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }
    val artBitmap = rememberCachedBitmap(track.albumArtPath, maxDimPx = 144)
    val artCd = stringResource(R.string.cd_album_art, track.title)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isCurrent) {
                    MarqueeAccent.copy(alpha = if (darkTheme) 0.16f else 0.10f)
                } else {
                    Color.Transparent
                }
            )
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
            .padding(start = 12.dp, end = 2.dp, top = 10.dp, bottom = 10.dp)
            .testTag("music_track_row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.linearGradient(listOf(Color(0xFF282E42), Color(0xFF1A1E2B)))
                )
                .border(
                    width = 1.dp,
                    color = if (isCurrent) MarqueeAccent.copy(alpha = 0.7f) else Color.White.copy(alpha = if (darkTheme) 0.16f else 0.6f),
                    shape = RoundedCornerShape(14.dp),
                )
                .semantics { contentDescription = artCd },
            contentAlignment = Alignment.Center,
        ) {
            if (artBitmap != null) {
                Image(
                    bitmap = artBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isCurrent) MarqueeAccent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(track.displayArtist)
                    track.formatBadge?.let {
                        append(" · ")
                        append(it)
                    }
                    if (!isPlaying && track.durationMs > 0L) {
                        append(" · ")
                        append(TimeFormatter.formatDuration(track.durationMs))
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (isPlaying) {
            EqualizerPulse(
                color = MarqueeAccent,
                modifier = Modifier.padding(start = 6.dp, end = 2.dp),
            )
        }

        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.testTag("music_track_favorite_button"),
        ) {
            Icon(
                imageVector = if (track.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = stringResource(
                    if (track.isFavorite) R.string.cd_favorite_remove else R.string.cd_favorite_add,
                ),
                tint = if (track.isFavorite) Color(0xFFFF5C8A) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.testTag("music_track_options_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = stringResource(R.string.cd_track_options),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = glassMenuContainerColor(darkTheme),
                shape = RoundedCornerShape(20.dp),
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.music_row_play_now)) },
                    leadingIcon = { Icon(Icons.Outlined.PlayArrow, null, tint = MarqueeAccent) },
                    onClick = {
                        menuExpanded = false
                        onClick()
                    },
                    modifier = Modifier.testTag("music_row_play_now"),
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.music_row_play_next)) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.PlaylistPlay, null) },
                    onClick = {
                        menuExpanded = false
                        onPlayNext()
                    },
                    modifier = Modifier.testTag("music_row_play_next"),
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.music_row_add_to_queue)) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.PlaylistAdd, null) },
                    onClick = {
                        menuExpanded = false
                        onAddToQueue()
                    },
                    modifier = Modifier.testTag("music_row_add_to_queue"),
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(
                                if (track.isFavorite) R.string.cd_favorite_remove else R.string.cd_favorite_add,
                            )
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (track.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = null,
                            tint = if (track.isFavorite) Color(0xFFFF5C8A) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onToggleFavorite()
                    },
                    modifier = Modifier.testTag("music_row_favorite"),
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.music_playlist_add_to)) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.QueueMusic, null) },
                    onClick = {
                        menuExpanded = false
                        onAddToPlaylist()
                    },
                    modifier = Modifier.testTag("music_row_add_to_playlist"),
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.music_row_song_info)) },
                    leadingIcon = { Icon(Icons.Outlined.Info, null) },
                    onClick = {
                        menuExpanded = false
                        onShowInfo()
                    },
                    modifier = Modifier.testTag("music_row_song_info"),
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f),
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.action_remove),
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onRemove()
                    },
                    modifier = Modifier.testTag("music_row_remove"),
                )
            }
        }
    }
}

@Composable
fun EqualizerPulse(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val transition = rememberInfiniteTransition(label = "eq_pulse")
    val h1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar1",
    )
    val h2 by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(340, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar2",
    )
    val h3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar3",
    )

    Row(
        modifier = modifier.height(18.dp),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        val bar1 = if (reduceMotion) 0.55f else h1
        val bar2 = if (reduceMotion) 0.95f else h2
        val bar3 = if (reduceMotion) 0.65f else h3
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(16.dp)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    scaleY = bar1
                }
                .clip(CircleShape)
                .background(color),
        )
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(16.dp)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    scaleY = bar2
                }
                .clip(CircleShape)
                .background(color),
        )
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(16.dp)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    scaleY = bar3
                }
                .clip(CircleShape)
                .background(color),
        )
    }
}

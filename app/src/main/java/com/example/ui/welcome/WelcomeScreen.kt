package com.example.ui.welcome

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.RecentVideoEntity
import com.example.player.TimeFormatter
import com.example.ui.theme.AmbientGlassBackdrop
import com.example.ui.theme.BreathingLogoHalo
import com.example.ui.theme.GlassBackdropHost
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassCircleSurface
import com.example.ui.theme.GlassDialog
import com.example.ui.theme.GlassMotion
import com.example.ui.theme.glassMenuContainerColor
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MarqueeAccent
import com.example.ui.theme.springBounce
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WelcomeScreen(
    viewModel: WelcomeViewModel,
    onOpenFilePicker: () -> Unit,
    onAddFolder: () -> Unit = {},
    onOpenRecent: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val recentVideos by viewModel.recentVideos.collectAsStateWithLifecycle()
    val darkTheme = LocalIsDarkTheme.current
    val reduceMotion = LocalReduceMotion.current

    var menuExpanded by remember { mutableStateOf(false) }
    var itemToRemove by remember { mutableStateOf<RecentVideoEntity?>(null) }
    var revealed by remember { mutableStateOf(reduceMotion) }

    LaunchedEffect(Unit) {
        revealed = true
    }

    LaunchedEffect(recentVideos) {
        viewModel.ensureThumbnails(recentVideos)
    }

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
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        actionIconContentColor = MaterialTheme.colorScheme.onBackground,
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
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_settings)) },
                                    leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenSettings()
                                    },
                                    modifier = Modifier.testTag("menu_settings"),
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_help)) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenHelp()
                                    },
                                    modifier = Modifier.testTag("menu_help"),
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_about)) },
                                    leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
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
                    .padding(innerPadding)
                    .navigationBarsPadding(),
                contentAlignment = Alignment.TopCenter,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 640.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "hero") {
                        AnimatedVisibility(
                            visible = revealed,
                            enter = fadeIn(tween(if (reduceMotion) 0 else 360)) +
                                slideInVertically(GlassMotion.SlideSpring) { it / 8 },
                        ) {
                            WelcomeHero(
                                compact = recentVideos.isNotEmpty(),
                                darkTheme = darkTheme,
                                onOpenFilePicker = onOpenFilePicker,
                                onAddFolder = onAddFolder,
                            )
                        }
                    }

                    if (recentVideos.isNotEmpty()) {
                        item(key = "recent_header") {
                            AnimatedVisibility(
                                visible = revealed,
                                enter = fadeIn(tween(if (reduceMotion) 0 else 420, delayMillis = if (reduceMotion) 0 else 80)) +
                                    slideInVertically(GlassMotion.SlideSpring) { it / 5 },
                            ) {
                                Text(
                                    text = stringResource(R.string.welcome_recent_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(top = 16.dp, bottom = 2.dp, start = 6.dp),
                                )
                            }
                        }

                        item(key = "recent_group") {
                            AnimatedVisibility(
                                visible = revealed,
                                enter = fadeIn(tween(if (reduceMotion) 0 else 480, delayMillis = if (reduceMotion) 0 else 120)) +
                                    slideInVertically(GlassMotion.SlideSpring) { it / 6 },
                            ) {
                                GlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(22.dp),
                                    darkTheme = darkTheme,
                                ) {
                                    Column {
                                        recentVideos.forEachIndexed { index, video ->
                                            RecentVideoRow(
                                                video = video,
                                                darkTheme = darkTheme,
                                                onClick = { onOpenRecent(video.uri) },
                                                onPlayFromStart = {
                                                    viewModel.playFromStart(video.uri) { onOpenRecent(it) }
                                                },
                                                onToggleFavorite = { viewModel.toggleFavorite(video) },
                                                onToggleWatchLater = { viewModel.toggleWatchLater(video) },
                                                onMarkWatched = { viewModel.markAsWatched(video) },
                                                onResetProgress = { viewModel.resetProgress(video) },
                                                onShowDetails = { /* standalone WelcomeScreen fallback */ },
                                                onRemove = { itemToRemove = video },
                                                onLongClick = { itemToRemove = video },
                                            )
                                            if (index < recentVideos.lastIndex) {
                                                HorizontalDivider(
                                                    modifier = Modifier.padding(start = 128.dp, end = 16.dp),
                                                    color = if (darkTheme) {
                                                        Color.White.copy(alpha = 0.08f)
                                                    } else {
                                                        Color(0xFF241F31).copy(alpha = 0.08f)
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    itemToRemove?.let { target ->
        GlassDialog(
            onDismissRequest = { itemToRemove = null },
            darkTheme = darkTheme,
            title = { Text(stringResource(R.string.welcome_remove_recent_title)) },
            text = {
                Text(stringResource(R.string.welcome_remove_recent_message, target.displayName))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.removeRecent(target.uri)
                        itemToRemove = null
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("confirm_remove_recent_button"),
                ) {
                    Text(stringResource(R.string.action_remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToRemove = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
fun VideoTabContent(
    viewModel: WelcomeViewModel,
    bottomInsetPadding: androidx.compose.ui.unit.Dp,
    onOpenFilePicker: () -> Unit,
    onAddFolder: () -> Unit = {},
    onOpenRecent: (String) -> Unit,
    onPlayVideoQueue: (uris: List<String>, startIndex: Int, shuffle: Boolean) -> Unit = { uris, idx, _ ->
        uris.getOrNull(idx)?.let(onOpenRecent)
    },
    modifier: Modifier = Modifier,
) {
    val recentVideos by viewModel.recentVideos.collectAsStateWithLifecycle()
    val filteredVideos by viewModel.filteredVideos.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val sortOption by viewModel.sortOption.collectAsStateWithLifecycle()
    val libraryStats by viewModel.libraryStats.collectAsStateWithLifecycle()
    val darkTheme = LocalIsDarkTheme.current
    val reduceMotion = LocalReduceMotion.current

    var itemToRemove by remember { mutableStateOf<RecentVideoEntity?>(null) }
    var itemForDetails by remember { mutableStateOf<RecentVideoEntity?>(null) }
    var showClearWatchedDialog by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var tabMenuExpanded by remember { mutableStateOf(false) }
    var revealed by remember { mutableStateOf(reduceMotion) }

    LaunchedEffect(Unit) {
        revealed = true
    }

    LaunchedEffect(recentVideos) {
        viewModel.ensureThumbnails(recentVideos)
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
            if (recentVideos.isEmpty()) {
                item(key = "hero") {
                    AnimatedVisibility(
                        visible = revealed,
                        enter = fadeIn(tween(if (reduceMotion) 0 else 360)) +
                            slideInVertically(GlassMotion.SlideSpring) { it / 8 },
                    ) {
                        WelcomeHero(
                            compact = false,
                            darkTheme = darkTheme,
                            onOpenFilePicker = onOpenFilePicker,
                            onAddFolder = onAddFolder,
                        )
                    }
                }
            }

            if (recentVideos.isNotEmpty()) {
                item(key = "video_stats") {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_library_stats"),
                        shape = RoundedCornerShape(18.dp),
                        darkTheme = darkTheme,
                        elevation = if (darkTheme) 0.dp else 4.dp,
                    ) {
                        val countText = if (libraryStats.videoCount == 1) {
                            stringResource(R.string.video_count_one)
                        } else {
                            stringResource(R.string.video_count_many, libraryStats.videoCount)
                        }
                        val durText = stringResource(
                            R.string.music_stats_duration,
                            TimeFormatter.formatDuration(libraryStats.totalDurationMs),
                        )
                        val unfText = stringResource(
                            R.string.video_stats_unfinished,
                            libraryStats.unfinishedCount,
                        )
                        val favText = stringResource(
                            R.string.video_stats_favorites,
                            libraryStats.favoritesCount,
                        )
                        val savedText = stringResource(
                            R.string.video_stats_watch_later,
                            libraryStats.watchLaterCount,
                        )
                        Text(
                            text = "$countText  ·  $durText  ·  $favText  ·  $savedText  ·  $unfText",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }

                if (recentVideos.size >= 2) {
                    item(key = "video_search") {
                        AnimatedVisibility(
                            visible = revealed,
                            enter = fadeIn(tween(if (reduceMotion) 0 else 400, delayMillis = if (reduceMotion) 0 else 60)) +
                                slideInVertically(GlassMotion.SlideSpring) { it / 6 },
                        ) {
                            VideoSearchField(
                                query = searchQuery,
                                darkTheme = darkTheme,
                                onQueryChanged = viewModel::onSearchQueryChanged,
                            )
                        }
                    }
                }

                item(key = "video_filters") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val filterItems = listOf(
                            VideoFilter.ALL to R.string.video_filter_all,
                            VideoFilter.FAVORITES to R.string.video_filter_favorites,
                            VideoFilter.WATCH_LATER to R.string.video_filter_watch_later,
                            VideoFilter.UNFINISHED to R.string.video_filter_unfinished,
                            VideoFilter.WATCHED to R.string.video_filter_watched,
                        )
                        filterItems.forEach { (itemFilter, labelRes) ->
                            VideoFilterPill(
                                label = stringResource(labelRes),
                                selected = filter == itemFilter,
                                darkTheme = darkTheme,
                                onClick = { viewModel.setFilter(itemFilter) },
                                testTag = "video_filter_${itemFilter.name.lowercase()}",
                            )
                        }
                    }
                }

                item(key = "recent_header") {
                    AnimatedVisibility(
                        visible = revealed,
                        enter = fadeIn(tween(if (reduceMotion) 0 else 420, delayMillis = if (reduceMotion) 0 else 80)) +
                            slideInVertically(GlassMotion.SlideSpring) { it / 5 },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 2.dp, start = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.welcome_recent_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box {
                                    val sortLabel = when (sortOption) {
                                        VideoSortOption.RECENT -> stringResource(R.string.video_sort_recent)
                                        VideoSortOption.NAME -> stringResource(R.string.video_sort_name)
                                        VideoSortOption.DATE -> stringResource(R.string.video_sort_date)
                                        VideoSortOption.DURATION -> stringResource(R.string.video_sort_duration)
                                        VideoSortOption.PROGRESS -> stringResource(R.string.video_sort_progress)
                                        VideoSortOption.MOST_PLAYED -> stringResource(R.string.video_sort_most_played)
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
                                            .testTag("video_sort_button"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.Sort,
                                            contentDescription = stringResource(R.string.cd_sort_videos),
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
                                        listOf(
                                            VideoSortOption.RECENT to R.string.video_sort_recent,
                                            VideoSortOption.NAME to R.string.video_sort_name,
                                            VideoSortOption.DATE to R.string.video_sort_date,
                                            VideoSortOption.DURATION to R.string.video_sort_duration,
                                            VideoSortOption.PROGRESS to R.string.video_sort_progress,
                                            VideoSortOption.MOST_PLAYED to R.string.video_sort_most_played,
                                        ).forEach { (option, labelRes) ->
                                            val selected = sortOption == option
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
                                                    viewModel.setSortOption(option)
                                                    sortMenuExpanded = false
                                                },
                                                modifier = Modifier.testTag("video_sort_${option.name.lowercase()}"),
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
                                            .testTag("video_tab_menu_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.FilterList,
                                            contentDescription = stringResource(R.string.cd_video_tab_menu),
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
                                        val nextUnfinished = viewModel.nextUnfinishedVideo()
                                        if (nextUnfinished != null) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.video_menu_continue)) },
                                                leadingIcon = { Icon(Icons.Outlined.PlayArrow, null, tint = MarqueeAccent) },
                                                onClick = {
                                                    tabMenuExpanded = false
                                                    onOpenRecent(nextUnfinished.uri)
                                                },
                                                modifier = Modifier.testTag("video_tab_menu_continue"),
                                            )
                                        }
                                        HorizontalDivider(
                                            modifier = Modifier.padding(vertical = 4.dp),
                                            color = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f),
                                        )
                                        listOf(
                                            Triple(VideoFilter.FAVORITES, R.string.video_filter_favorites, Icons.Outlined.FavoriteBorder),
                                            Triple(VideoFilter.WATCH_LATER, R.string.video_filter_watch_later, Icons.Outlined.BookmarkBorder),
                                            Triple(VideoFilter.UNFINISHED, R.string.video_filter_unfinished, Icons.Outlined.PlayArrow),
                                            Triple(VideoFilter.WATCHED, R.string.video_filter_watched, Icons.Outlined.DoneAll),
                                        ).forEach { (itemFilter, labelRes, icon) ->
                                            val selected = filter == itemFilter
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
                                                    viewModel.setFilter(itemFilter)
                                                    tabMenuExpanded = false
                                                },
                                                modifier = Modifier.testTag("video_tab_menu_${itemFilter.name.lowercase()}"),
                                            )
                                        }
                                        HorizontalDivider(
                                            modifier = Modifier.padding(vertical = 4.dp),
                                            color = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f),
                                        )
                                        if (libraryStats.watchedCount > 0) {
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = stringResource(R.string.video_menu_clear_watched),
                                                        color = MaterialTheme.colorScheme.error,
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(Icons.Outlined.DeleteSweep, null, tint = MaterialTheme.colorScheme.error)
                                                },
                                                onClick = {
                                                    tabMenuExpanded = false
                                                    showClearWatchedDialog = true
                                                },
                                                modifier = Modifier.testTag("video_tab_menu_clear_watched"),
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.video_menu_reset_filters)) },
                                            leadingIcon = { Icon(Icons.Outlined.RestartAlt, null) },
                                            onClick = {
                                                viewModel.resetFiltersAndSort()
                                                tabMenuExpanded = false
                                            },
                                            modifier = Modifier.testTag("video_tab_menu_reset"),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (filteredVideos.isNotEmpty()) {
                    item(key = "video_play_all_row") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(CircleShape)
                                    .background(MarqueeAccent, CircleShape)
                                    .clickable {
                                        onPlayVideoQueue(filteredVideos.map { it.uri }, 0, false)
                                    }
                                    .padding(horizontal = 18.dp)
                                    .testTag("video_play_all_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Outlined.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Text(
                                    text = stringResource(R.string.music_play_all),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (darkTheme) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.78f),
                                        CircleShape,
                                    )
                                    .border(
                                        1.dp,
                                        if (darkTheme) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.12f),
                                        CircleShape,
                                    )
                                    .clickable {
                                        onPlayVideoQueue(filteredVideos.map { it.uri }, 0, true)
                                    }
                                    .padding(horizontal = 18.dp)
                                    .testTag("video_shuffle_all_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.Shuffle,
                                    null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = stringResource(R.string.music_shuffle_all),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                if (filteredVideos.isEmpty()) {
                    item(key = "video_empty_search") {
                        val emptyText = when {
                            searchQuery.isNotBlank() -> stringResource(R.string.video_no_search_results)
                            filter == VideoFilter.FAVORITES -> stringResource(R.string.video_no_favorites)
                            filter == VideoFilter.WATCH_LATER -> stringResource(R.string.video_no_watch_later)
                            filter == VideoFilter.UNFINISHED -> stringResource(R.string.video_no_unfinished)
                            filter == VideoFilter.WATCHED -> stringResource(R.string.video_no_watched)
                            else -> stringResource(R.string.video_no_search_results)
                        }
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            darkTheme = darkTheme,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp, horizontal = 20.dp),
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
                        items = filteredVideos,
                        key = { _, video -> video.uri },
                    ) { index, video ->
                        val shape = when {
                            filteredVideos.size == 1 -> RoundedCornerShape(22.dp)
                            index == 0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                            index == filteredVideos.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
                            else -> RoundedCornerShape(6.dp)
                        }
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = shape,
                            darkTheme = darkTheme,
                            blurEnabled = false,
                            elevation = 0.dp,
                        ) {
                            RecentVideoRow(
                                video = video,
                                darkTheme = darkTheme,
                                onClick = {
                                    onPlayVideoQueue(filteredVideos.map { it.uri }, index, false)
                                },
                                onPlayFromStart = {
                                    viewModel.playFromStart(video.uri) { onOpenRecent(it) }
                                },
                                onToggleFavorite = { viewModel.toggleFavorite(video) },
                                onToggleWatchLater = { viewModel.toggleWatchLater(video) },
                                onMarkWatched = { viewModel.markAsWatched(video) },
                                onResetProgress = { viewModel.resetProgress(video) },
                                onShowDetails = { itemForDetails = video },
                                onRemove = { itemToRemove = video },
                                onLongClick = { itemToRemove = video },
                            )
                        }
                    }
                }
            }
        }
    }

    itemToRemove?.let { target ->
        GlassDialog(
            onDismissRequest = { itemToRemove = null },
            darkTheme = darkTheme,
            title = { Text(stringResource(R.string.welcome_remove_recent_title)) },
            text = {
                Text(stringResource(R.string.welcome_remove_recent_message, target.displayName))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.removeRecent(target.uri)
                        itemToRemove = null
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("confirm_remove_recent_button"),
                ) {
                    Text(stringResource(R.string.action_remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToRemove = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showClearWatchedDialog) {
        GlassDialog(
            onDismissRequest = { showClearWatchedDialog = false },
            darkTheme = darkTheme,
            title = { Text(stringResource(R.string.video_clear_watched_title)) },
            text = {
                Text(stringResource(R.string.video_clear_watched_message, libraryStats.watchedCount))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearWatched()
                        showClearWatchedDialog = false
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("confirm_clear_watched_button"),
                ) {
                    Text(stringResource(R.string.action_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearWatchedDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    itemForDetails?.let { target ->
        VideoDetailsDialog(
            video = target,
            darkTheme = darkTheme,
            onDismiss = { itemForDetails = null },
        )
    }
}

@Composable
private fun WelcomeHero(
    compact: Boolean,
    darkTheme: Boolean,
    onOpenFilePicker: () -> Unit,
    onAddFolder: () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                top = if (compact) 16.dp else 72.dp,
                bottom = if (compact) 8.dp else 24.dp,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 0.dp else 4.dp),
            shape = RoundedCornerShape(28.dp),
            darkTheme = darkTheme,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = if (compact) 28.dp else 44.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier.size(if (compact) 104.dp else 132.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BreathingLogoHalo(
                        modifier = Modifier.fillMaxSize(),
                        color = MarqueeAccent,
                    )
                    Box(
                        modifier = Modifier
                            .size(if (compact) 76.dp else 98.dp)
                            .shadow(
                                elevation = 16.dp,
                                shape = CircleShape,
                                ambientColor = MarqueeAccent.copy(alpha = 0.45f),
                                spotColor = MarqueeAccent.copy(alpha = 0.45f),
                            )
                            .clip(CircleShape)
                            .border(
                                width = 1.5.dp,
                                brush = Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.65f),
                                        MarqueeAccent.copy(alpha = 0.35f),
                                    )
                                ),
                                shape = CircleShape,
                            ),
                    ) {
                        Image(
                            painter = painterResource(R.drawable.marquee_icon_full_1798442777617),
                            contentDescription = stringResource(R.string.cd_app_logo),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.welcome_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.welcome_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(28.dp))

                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    // Luminous liquid-glass primary CTA pill
                    Box(
                        modifier = Modifier
                            .springBounce(pressed = pressed, pressedScale = 0.94f, reduceMotion = reduceMotion)
                            .shadow(
                                elevation = 14.dp,
                                shape = CircleShape,
                                ambientColor = MarqueeAccent.copy(alpha = 0.48f),
                                spotColor = MarqueeAccent.copy(alpha = 0.55f),
                            )
                            .height(52.dp)
                            .clip(CircleShape)
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color(0xFF4D9BF5), MarqueeAccent, Color(0xFF286AC2)),
                                ),
                                shape = CircleShape,
                            )
                            .border(
                                width = 1.dp,
                                brush = Brush.verticalGradient(
                                    listOf(Color.White.copy(alpha = 0.55f), Color.Transparent),
                                ),
                                shape = CircleShape,
                            )
                            .clickable(
                                interactionSource = interactionSource,
                                indication = ripple(color = Color.White),
                                onClick = onOpenFilePicker,
                            )
                            .padding(horizontal = 24.dp)
                            .testTag("open_video_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FolderOpen,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.welcome_open_button),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                maxLines = 1,
                            )
                        }
                    }

                    // Secondary glass pill: Add Folder
                    Box(
                        modifier = Modifier
                            .height(52.dp)
                            .clip(CircleShape)
                            .background(
                                color = if (darkTheme) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.78f),
                                shape = CircleShape,
                            )
                            .border(
                                width = 1.dp,
                                color = if (darkTheme) Color.White.copy(alpha = 0.24f) else Color(0xFF241F31).copy(alpha = 0.14f),
                                shape = CircleShape,
                            )
                            .clickable(
                                indication = ripple(),
                                interactionSource = remember { MutableInteractionSource() },
                                onClick = onAddFolder,
                            )
                            .padding(horizontal = 20.dp)
                            .testTag("add_folder_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CreateNewFolder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.welcome_add_folder_button),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentVideoRow(
    video: RecentVideoEntity,
    darkTheme: Boolean,
    onClick: () -> Unit,
    onPlayFromStart: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleWatchLater: () -> Unit,
    onMarkWatched: () -> Unit,
    onResetProgress: () -> Unit,
    onShowDetails: () -> Unit,
    onRemove: () -> Unit,
    onLongClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }
    val bitmap = remember(video.thumbnailPath) {
        val path = video.thumbnailPath ?: return@remember null
        val file = File(path)
        if (file.exists()) {
            runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
        } else {
            null
        }
    }

    val durationText = if (video.durationMs > 0L) {
        TimeFormatter.formatDuration(video.durationMs)
    } else {
        stringResource(R.string.welcome_unknown_duration)
    }
    val thumbCd = stringResource(R.string.cd_video_thumbnail, video.displayName)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
            .padding(start = 12.dp, end = 2.dp, top = 10.dp, bottom = 10.dp)
            .testTag("recent_item_row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(96.dp)
                .height(58.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF1A1D24))
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = if (darkTheme) 0.16f else 0.65f),
                    shape = RoundedCornerShape(12.dp),
                )
                .semantics { contentDescription = thumbCd },
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.VideoFile,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(28.dp),
                )
            }
            if (video.isWatchLater) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.68f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.video_badge_watch_later),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFFD166),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = video.displayName,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = durationText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (video.isFinished) {
                    Surface(
                        shape = CircleShape,
                        color = MarqueeAccent.copy(alpha = if (darkTheme) 0.28f else 0.16f),
                    ) {
                        Text(
                            text = stringResource(R.string.welcome_finished_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (darkTheme) Color(0xFFB5D6FF) else Color(0xFF0E4A94),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                } else if (video.shouldOfferResume) {
                    Text(
                        text = stringResource(
                            R.string.video_left_at,
                            TimeFormatter.formatTimestamp(video.positionMs),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (darkTheme) Color(0xFF9AC9FF) else MarqueeAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (video.durationMs > 0L && video.progressFraction > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(
                            if (darkTheme) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.09f)
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (video.isFinished) 1f else video.progressFraction)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(MarqueeAccent, Color(0xFF60B2FF))
                                )
                            ),
                    )
                }
            }
        }

        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.testTag("video_row_favorite_button"),
        ) {
            Icon(
                imageVector = if (video.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = stringResource(
                    if (video.isFavorite) R.string.video_menu_fav_remove else R.string.video_menu_fav_add,
                ),
                tint = if (video.isFavorite) Color(0xFFFF5C8A) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.testTag("video_row_options_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = stringResource(R.string.cd_video_options),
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
                    text = {
                        Text(
                            if (video.shouldOfferResume) {
                                stringResource(R.string.video_menu_resume, TimeFormatter.formatTimestamp(video.positionMs))
                            } else {
                                stringResource(R.string.video_menu_play)
                            }
                        )
                    },
                    leadingIcon = { Icon(Icons.Outlined.PlayArrow, null, tint = MarqueeAccent) },
                    onClick = {
                        menuExpanded = false
                        onClick()
                    },
                    modifier = Modifier.testTag("video_row_menu_play"),
                )
                if (video.shouldOfferResume || video.isFinished) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.video_menu_play_start)) },
                        leadingIcon = { Icon(Icons.Outlined.Replay, null) },
                        onClick = {
                            menuExpanded = false
                            onPlayFromStart()
                        },
                        modifier = Modifier.testTag("video_row_menu_play_start"),
                    )
                }
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(
                                if (video.isFavorite) R.string.video_menu_fav_remove else R.string.video_menu_fav_add,
                            )
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (video.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = null,
                            tint = if (video.isFavorite) Color(0xFFFF5C8A) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onToggleFavorite()
                    },
                    modifier = Modifier.testTag("video_row_menu_favorite"),
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(
                                if (video.isWatchLater) R.string.video_menu_watch_later_remove else R.string.video_menu_watch_later_add,
                            )
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (video.isWatchLater) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = null,
                            tint = if (video.isWatchLater) Color(0xFFFFB703) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onToggleWatchLater()
                    },
                    modifier = Modifier.testTag("video_row_menu_watch_later"),
                )
                if (video.durationMs > 0L) {
                    if (!video.isFinished) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.video_menu_mark_watched)) },
                            leadingIcon = { Icon(Icons.Outlined.DoneAll, null) },
                            onClick = {
                                menuExpanded = false
                                onMarkWatched()
                            },
                            modifier = Modifier.testTag("video_row_menu_mark_watched"),
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.video_menu_reset_progress)) },
                            leadingIcon = { Icon(Icons.Outlined.RestartAlt, null) },
                            onClick = {
                                menuExpanded = false
                                onResetProgress()
                            },
                            modifier = Modifier.testTag("video_row_menu_reset_progress"),
                        )
                    }
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.video_menu_details)) },
                    leadingIcon = { Icon(Icons.Outlined.Info, null) },
                    onClick = {
                        menuExpanded = false
                        onShowDetails()
                    },
                    modifier = Modifier.testTag("video_row_menu_details"),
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
                    modifier = Modifier.testTag("video_row_menu_remove"),
                )
            }
        }
    }
}

@Composable
private fun VideoDetailsDialog(
    video: RecentVideoEntity,
    darkTheme: Boolean,
    onDismiss: () -> Unit,
) {
    val unknown = stringResource(R.string.info_unknown)
    val statuses = buildList {
        if (video.isFavorite) add(stringResource(R.string.video_status_favorite))
        if (video.isWatchLater) add(stringResource(R.string.video_status_watch_later))
    }.ifEmpty { listOf(stringResource(R.string.video_status_standard)) }.joinToString(" · ")
    val progressLabel = if (video.durationMs > 0L) {
        "${TimeFormatter.formatTimestamp(video.positionMs)} / ${TimeFormatter.formatDuration(video.durationMs)} (${(video.progressFraction * 100f).toInt()}%)"
    } else {
        TimeFormatter.formatTimestamp(video.positionMs)
    }
    GlassDialog(
        onDismissRequest = onDismiss,
        darkTheme = darkTheme,
        title = { Text(stringResource(R.string.info_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                VideoDetailRow(stringResource(R.string.info_name), video.displayName)
                VideoDetailRow(stringResource(R.string.info_duration), TimeFormatter.formatDuration(video.durationMs))
                VideoDetailRow(stringResource(R.string.video_info_progress), progressLabel)
                VideoDetailRow(
                    stringResource(R.string.info_resolution),
                    if (video.width > 0 && video.height > 0) "${video.width} × ${video.height}" else unknown,
                )
                VideoDetailRow(stringResource(R.string.info_size), TimeFormatter.formatFileSize(video.fileSizeBytes) ?: unknown)
                VideoDetailRow(stringResource(R.string.music_info_plays), video.playCount.toString())
                VideoDetailRow(stringResource(R.string.video_info_status), statuses)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close), color = MarqueeAccent)
            }
        },
    )
}

@Composable
private fun VideoDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.38f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.62f),
        )
    }
}

@Composable
private fun VideoSearchField(
    query: String,
    darkTheme: Boolean,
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
                        text = stringResource(R.string.video_search_placeholder),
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
                        .testTag("video_search_input"),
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
private fun VideoFilterPill(
    label: String,
    selected: Boolean,
    darkTheme: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val bgBrush = if (selected) {
        Brush.horizontalGradient(listOf(Color(0xFF4D9BF5), MarqueeAccent))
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

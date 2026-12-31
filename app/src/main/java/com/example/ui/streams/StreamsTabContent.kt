package com.example.ui.streams

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.IptvPlaylistEntity
import com.example.data.PlaylistImportResult
import com.example.data.StreamItemEntity
import com.example.data.StreamRepository
import com.example.data.StreamUrlValidator
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassDialog
import com.example.ui.theme.LocalGlassAccent
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.glassMenuContainerColor
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import com.example.torrent.TorrentRepository
import com.example.ui.theme.LocalReduceMotion
import kotlinx.coroutines.launch
import java.util.Locale

enum class StreamsSection {
    LIVE,
    TORRENTS,
}

private enum class StreamQuickFilter {
    ALL,
    FAVORITES,
    DIRECT,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StreamsTabContent(
    streamRepository: StreamRepository,
    torrentRepository: TorrentRepository,
    bottomInsetPadding: Dp,
    onImportM3uFile: () -> Unit,
    onPickTorrentFile: () -> Unit,
    onPlayStreamQueue: (urls: List<String>, startIndex: Int, titlesByUri: Map<String, String>) -> Unit,
    onPlayLocalVideo: (uri: String, title: String) -> Unit,
    onPlayLocalAudio: (uri: Uri) -> Unit,
    onShowMessage: (String) -> Unit,
    openTorrentsRequest: Int = 0,
    incomingTorrentLink: String? = null,
    onIncomingTorrentConsumed: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val darkTheme = LocalIsDarkTheme.current
    val accent = LocalGlassAccent.current
    val scope = rememberCoroutineScope()

    val playlists by streamRepository.playlists.collectAsStateWithLifecycle(initialValue = emptyList())
    val allStreams by streamRepository.streams.collectAsStateWithLifecycle(initialValue = emptyList())

    var activeSection by rememberSaveable { mutableStateOf(StreamsSection.LIVE) }
    var lastHandledTorrentsRequest by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(openTorrentsRequest, incomingTorrentLink) {
        if (openTorrentsRequest > lastHandledTorrentsRequest || !incomingTorrentLink.isNullOrBlank()) {
            lastHandledTorrentsRequest = openTorrentsRequest
            activeSection = StreamsSection.TORRENTS
        }
    }

    val torrentUiState = rememberTorrentUiController(
        torrentRepository = torrentRepository,
        incomingTorrentLink = incomingTorrentLink,
        onIncomingTorrentConsumed = onIncomingTorrentConsumed,
        onShowMessage = onShowMessage,
    )

    var urlInput by rememberSaveable { mutableStateOf("") }
    var nameInput by rememberSaveable { mutableStateOf("") }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var quickFilter by rememberSaveable { mutableStateOf(StreamQuickFilter.ALL) }
    var selectedPlaylistId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedGroup by rememberSaveable { mutableStateOf<String?>(null) }
    var isImporting by remember { mutableStateOf(false) }
    var inlineError by remember { mutableStateOf<String?>(null) }
    var playlistToDelete by remember { mutableStateOf<IptvPlaylistEntity?>(null) }

    val availableGroups by remember(allStreams, selectedPlaylistId, quickFilter) {
        derivedStateOf {
            allStreams
                .asSequence()
                .filter { item ->
                    when {
                        selectedPlaylistId != null -> item.playlistId == selectedPlaylistId
                        quickFilter == StreamQuickFilter.FAVORITES -> item.isFavorite
                        quickFilter == StreamQuickFilter.DIRECT -> item.playlistId == null
                        else -> true
                    }
                }
                .mapNotNull { it.groupTitle?.trim()?.takeIf(String::isNotBlank) }
                .distinct()
                .sortedBy { it.lowercase(Locale.US) }
                .toList()
        }
    }

    val filteredStreams by remember(allStreams, selectedPlaylistId, quickFilter, selectedGroup, searchQuery) {
        derivedStateOf {
            val q = searchQuery.trim().lowercase(Locale.US)
            allStreams.filter { item ->
                val matchesScope = when {
                    selectedPlaylistId != null -> item.playlistId == selectedPlaylistId
                    quickFilter == StreamQuickFilter.FAVORITES -> item.isFavorite
                    quickFilter == StreamQuickFilter.DIRECT -> item.playlistId == null
                    else -> true
                }
                if (!matchesScope) return@filter false
                if (selectedGroup != null && !item.groupTitle.equals(selectedGroup, ignoreCase = true)) {
                    return@filter false
                }
                if (q.isEmpty()) return@filter true
                item.title.lowercase(Locale.US).contains(q) ||
                    item.groupTitle.orEmpty().lowercase(Locale.US).contains(q) ||
                    item.url.lowercase(Locale.US).contains(q)
            }
        }
    }

    val handleImportResult: (PlaylistImportResult) -> Unit = { result ->
        when (result) {
            is PlaylistImportResult.Imported -> {
                val base = context.getString(
                    R.string.streams_imported_playlist,
                    result.channelCount,
                    result.playlistName,
                )
                val skipped = if (result.skippedCount > 0) {
                    context.getString(R.string.streams_imported_skipped, result.skippedCount)
                } else {
                    ""
                }
                onShowMessage(base + skipped)
                selectedPlaylistId = result.playlistId
                selectedGroup = null
                urlInput = ""
                nameInput = ""
                inlineError = null
            }
            is PlaylistImportResult.PlayDirectly -> {
                urlInput = ""
                nameInput = ""
                inlineError = null
                onPlayStreamQueue(
                    listOf(result.url),
                    0,
                    mapOf(result.url to result.title),
                )
            }
            is PlaylistImportResult.Failed -> {
                inlineError = result.reason
                onShowMessage(result.reason)
            }
        }
    }

    val onImportRemoteM3u: () -> Unit = {
        focusManager.clearFocus()
        val validUrl = StreamUrlValidator.normalizeAndValidatePlaylistUrl(urlInput)
        if (validUrl == null) {
            inlineError = context.getString(R.string.streams_invalid_url)
        } else {
            inlineError = null
            isImporting = true
            val chosenName = nameInput.trim().takeIf { it.isNotBlank() }
            scope.launch {
                val result = streamRepository.importRemotePlaylist(validUrl, customName = chosenName)
                isImporting = false
                handleImportResult(result)
            }
        }
    }

    val onPlayDirectUrl: () -> Unit = {
        focusManager.clearFocus()
        val validUrl = StreamUrlValidator.normalizeAndValidateStreamUrl(urlInput)
        if (validUrl == null) {
            inlineError = context.getString(R.string.streams_invalid_url)
        } else if (StreamUrlValidator.isM3uPlaylistOnlyUrl(validUrl)) {
            onImportRemoteM3u()
        } else {
            inlineError = null
            val chosenName = nameInput.trim().takeIf { it.isNotBlank() }
            scope.launch {
                val saved = streamRepository.saveDirectStream(validUrl, title = chosenName, markPlayed = true)
                val title = saved?.title ?: chosenName ?: StreamUrlValidator.deriveTitleFromUrl(validUrl)
                urlInput = ""
                nameInput = ""
                onPlayStreamQueue(listOf(validUrl), 0, mapOf(validUrl to title))
            }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = accent,
        unfocusedBorderColor = if (darkTheme) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.16f),
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        cursorColor = accent,
    )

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
            item(key = "streams_section_switcher") {
                StreamsSectionSwitcher(
                    selected = activeSection,
                    darkTheme = darkTheme,
                    accent = accent,
                    onSelect = { activeSection = it },
                )
            }

            if (activeSection == StreamsSection.TORRENTS) {
                torrentSectionItems(
                    uiState = torrentUiState,
                    torrentRepository = torrentRepository,
                    context = context,
                    darkTheme = darkTheme,
                    accent = accent,
                    onPickTorrentFile = onPickTorrentFile,
                    onPlayLocalVideo = onPlayLocalVideo,
                    onPlayLocalAudio = onPlayLocalAudio,
                    onShowMessage = onShowMessage,
                )
            } else {
            // VLC-style New Network Stream / IPTV Import Card
            item(key = "streams_input_card") {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    darkTheme = darkTheme,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(accent.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LiveTv,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.streams_header_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.streams_header_subtitle),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = {
                                urlInput = it
                                inlineError = null
                            },
                            placeholder = { Text(stringResource(R.string.streams_url_placeholder)) },
                            leadingIcon = { Icon(Icons.Outlined.Link, contentDescription = null) },
                            trailingIcon = {
                                if (urlInput.isNotEmpty()) {
                                    IconButton(onClick = {
                                        urlInput = ""
                                        inlineError = null
                                    }) {
                                        Icon(Icons.Outlined.Clear, contentDescription = stringResource(R.string.action_clear))
                                    }
                                } else {
                                    IconButton(onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        val text = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                                        if (!text.isNullOrBlank()) {
                                            urlInput = text
                                            inlineError = null
                                        }
                                    }) {
                                        Icon(
                                            Icons.Outlined.ContentPaste,
                                            contentDescription = stringResource(R.string.cd_paste_url),
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go,
                            ),
                            keyboardActions = KeyboardActions(onGo = { onPlayDirectUrl() }),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("streams_url_input"),
                        )

                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            placeholder = { Text(stringResource(R.string.streams_name_placeholder)) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("streams_name_input"),
                        )

                        inlineError?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GlassButton(
                                onClick = onPlayDirectUrl,
                                primary = true,
                                darkTheme = darkTheme,
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                modifier = Modifier.testTag("streams_play_button"),
                            ) {
                                Icon(Icons.Outlined.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Text(
                                    text = stringResource(R.string.streams_play_button),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                )
                            }

                            GlassButton(
                                onClick = { if (!isImporting) onImportRemoteM3u() },
                                darkTheme = darkTheme,
                                blurEnabled = false,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier.testTag("streams_import_m3u_button"),
                            ) {
                                if (isImporting) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = accent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                } else {
                                    Icon(
                                        Icons.Outlined.PlaylistAdd,
                                        null,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.streams_import_m3u_button),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }

                            GlassButton(
                                onClick = onImportM3uFile,
                                darkTheme = darkTheme,
                                blurEnabled = false,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier.testTag("streams_import_file_button"),
                            ) {
                                Icon(
                                    Icons.Outlined.FolderOpen,
                                    null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = stringResource(R.string.streams_import_file_button),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            // IPTV Playlists Strip
            if (playlists.isNotEmpty()) {
                item(key = "streams_playlists_header") {
                    Text(
                        text = stringResource(R.string.streams_playlists_section),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                    )
                }
                itemsIndexed(
                    items = playlists,
                    key = { _, pl -> "pl_${pl.id}" },
                    contentType = { _, _ -> "iptv_playlist_row" },
                ) { idx, playlist ->
                    val isSelected = selectedPlaylistId == playlist.id
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedPlaylistId = if (isSelected) null else playlist.id
                                selectedGroup = null
                            }
                            .testTag("iptv_playlist_row_$idx"),
                        shape = RoundedCornerShape(20.dp),
                        darkTheme = darkTheme,
                        blurEnabled = false,
                        elevation = 0.dp,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (isSelected) 1.5.dp else 0.dp,
                                    color = if (isSelected) accent else Color.Transparent,
                                    shape = RoundedCornerShape(20.dp),
                                )
                                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSelected) accent else accent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LiveTv,
                                    contentDescription = null,
                                    tint = if (isSelected) Color.White else accent,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(R.string.streams_channels_count, playlist.channelCount),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (!isImporting) {
                                        isImporting = true
                                        scope.launch {
                                            val result = streamRepository.refreshPlaylist(playlist)
                                            isImporting = false
                                            handleImportResult(result)
                                        }
                                    }
                                },
                            ) {
                                Icon(
                                    Icons.Outlined.Refresh,
                                    contentDescription = stringResource(R.string.cd_refresh_playlist, playlist.name),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            IconButton(onClick = { playlistToDelete = playlist }) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_delete_playlist, playlist.name),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }

            // Search & Filter Controls
            if (allStreams.isNotEmpty()) {
                item(key = "streams_search_filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.streams_search_placeholder)) },
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Outlined.Clear, contentDescription = stringResource(R.string.action_clear))
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("streams_search_input"),
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StreamFilterChip(
                                label = stringResource(R.string.streams_filter_all),
                                selected = selectedPlaylistId == null && quickFilter == StreamQuickFilter.ALL,
                                accent = accent,
                                darkTheme = darkTheme,
                                onClick = {
                                    selectedPlaylistId = null
                                    selectedGroup = null
                                    quickFilter = StreamQuickFilter.ALL
                                },
                            )
                            StreamFilterChip(
                                label = stringResource(R.string.streams_filter_favorites),
                                selected = selectedPlaylistId == null && quickFilter == StreamQuickFilter.FAVORITES,
                                accent = accent,
                                darkTheme = darkTheme,
                                onClick = {
                                    selectedPlaylistId = null
                                    selectedGroup = null
                                    quickFilter = StreamQuickFilter.FAVORITES
                                },
                            )
                            StreamFilterChip(
                                label = stringResource(R.string.streams_filter_direct),
                                selected = selectedPlaylistId == null && quickFilter == StreamQuickFilter.DIRECT,
                                accent = accent,
                                darkTheme = darkTheme,
                                onClick = {
                                    selectedPlaylistId = null
                                    selectedGroup = null
                                    quickFilter = StreamQuickFilter.DIRECT
                                },
                            )
                        }

                        if (availableGroups.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                StreamFilterChip(
                                    label = stringResource(R.string.streams_group_all),
                                    selected = selectedGroup == null,
                                    accent = accent,
                                    darkTheme = darkTheme,
                                    onClick = { selectedGroup = null },
                                )
                                availableGroups.forEach { group ->
                                    StreamFilterChip(
                                        label = group,
                                        selected = selectedGroup.equals(group, ignoreCase = true),
                                        accent = accent,
                                        darkTheme = darkTheme,
                                        onClick = {
                                            selectedGroup = if (selectedGroup == group) null else group
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Stream & Channel List
            if (allStreams.isEmpty()) {
                item(key = "streams_empty") {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        darkTheme = darkTheme,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LiveTv,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(36.dp),
                            )
                            Text(
                                text = stringResource(R.string.streams_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.streams_empty_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else if (filteredStreams.isEmpty()) {
                item(key = "streams_no_results") {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        darkTheme = darkTheme,
                    ) {
                        Text(
                            text = stringResource(R.string.streams_no_results),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = filteredStreams,
                    key = { _, item -> "st_${item.id}" },
                    contentType = { _, _ -> "stream_channel_row" },
                ) { index, item ->
                    StreamChannelRow(
                        item = item,
                        darkTheme = darkTheme,
                        accent = accent,
                        onPlay = {
                            val queueUrls = filteredStreams.map { it.url }
                            val titlesMap = filteredStreams.associate { it.url to it.title }
                            onPlayStreamQueue(queueUrls, index, titlesMap)
                        },
                        onToggleFavorite = {
                            scope.launch { streamRepository.toggleFavorite(item) }
                        },
                        onCopyUrl = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Stream URL", item.url))
                            onShowMessage(context.getString(R.string.streams_url_copied))
                        },
                        onRemove = {
                            scope.launch {
                                streamRepository.deleteStream(item)
                                onShowMessage(context.getString(R.string.streams_channel_removed, item.title))
                            }
                        },
                    )
                }
            }
            }
        }
    }

    TorrentDialogsHost(
        uiState = torrentUiState,
        darkTheme = darkTheme,
        accent = accent,
        onPlayLocalVideo = onPlayLocalVideo,
        onPlayLocalAudio = onPlayLocalAudio,
    )

    playlistToDelete?.let { target ->
        GlassDialog(
            onDismissRequest = { playlistToDelete = null },
            darkTheme = darkTheme,
            title = { Text(stringResource(R.string.streams_playlist_delete_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.streams_playlist_delete_message,
                        target.name,
                        target.channelCount,
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val removedName = target.name
                        if (selectedPlaylistId == target.id) {
                            selectedPlaylistId = null
                            selectedGroup = null
                        }
                        playlistToDelete = null
                        scope.launch {
                            streamRepository.deletePlaylist(target)
                            onShowMessage(context.getString(R.string.streams_playlist_deleted, removedName))
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.action_remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistToDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun StreamsSectionSwitcher(
    selected: StreamsSection,
    darkTheme: Boolean,
    accent: Color,
    onSelect: (StreamsSection) -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val animMs = if (reduceMotion) 0 else 180
    val items = listOf(
        StreamsSection.LIVE to R.string.streams_section_live,
        StreamsSection.TORRENTS to R.string.streams_section_torrents,
    )

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = CircleShape,
        darkTheme = darkTheme,
        elevation = if (darkTheme) 0.dp else 4.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { (section, labelRes) ->
                val isSelected = selected == section
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        accent.copy(alpha = if (darkTheme) 0.34f else 0.22f)
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(animMs),
                    label = "streams_section_bg",
                )
                val borderColor by animateColorAsState(
                    targetValue = if (isSelected) accent.copy(alpha = 0.65f) else Color.Transparent,
                    animationSpec = tween(animMs),
                    label = "streams_section_border",
                )
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        if (darkTheme) Color.White else MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = tween(animMs),
                    label = "streams_section_text",
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(bgColor, CircleShape)
                        .border(1.dp, borderColor, CircleShape)
                        .clickable { onSelect(section) }
                        .testTag("streams_section_${section.name.lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun StreamFilterChip(
    label: String,
    selected: Boolean,
    accent: Color,
    darkTheme: Boolean,
    onClick: () -> Unit,
) {
    val bg = when {
        selected -> accent
        darkTheme -> Color.White.copy(alpha = 0.10f)
        else -> Color.White.copy(alpha = 0.50f)
    }
    val border = when {
        selected -> Color.White.copy(alpha = 0.45f)
        darkTheme -> Color.White.copy(alpha = 0.18f)
        else -> Color.White.copy(alpha = 0.65f)
    }
    val textColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
    Box(
        modifier = Modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StreamChannelRow(
    item: StreamItemEntity,
    darkTheme: Boolean,
    accent: Color,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCopyUrl: () -> Unit,
    onRemove: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val monogram = remember(item.title) {
        item.title.trim().take(2).uppercase(Locale.US).ifBlank { "TV" }
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .testTag("stream_item_row"),
        shape = RoundedCornerShape(20.dp),
        darkTheme = darkTheme,
        blurEnabled = false,
        elevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = monogram,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = accent,
                    maxLines = 1,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (item.isLive) {
                        Text(
                            text = stringResource(R.string.streams_live_badge),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFFDC2626))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                    Text(
                        text = item.protocolBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(accent.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                    if (!item.groupTitle.isNullOrBlank()) {
                        Text(
                            text = item.groupTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (item.isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = stringResource(
                        if (item.isFavorite) R.string.cd_favorite_remove else R.string.cd_favorite_add
                    ),
                    tint = if (item.isFavorite) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = stringResource(R.string.cd_stream_options),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = glassMenuContainerColor(darkTheme),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.streams_play_button)) },
                        leadingIcon = { Icon(Icons.Outlined.PlayArrow, null) },
                        onClick = {
                            menuExpanded = false
                            onPlay()
                        },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    if (item.isFavorite) R.string.cd_favorite_remove else R.string.cd_favorite_add
                                )
                            )
                        },
                        leadingIcon = {
                            Icon(
                                if (item.isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                                null,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleFavorite()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.streams_copy_url)) },
                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                        onClick = {
                            menuExpanded = false
                            onCopyUrl()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_remove)) },
                        leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null) },
                        onClick = {
                            menuExpanded = false
                            onRemove()
                        },
                    )
                }
            }
        }
    }
}

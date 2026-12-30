package com.example.ui.folders

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.FolderRepository
import com.example.data.MediaFolderEntity
import com.example.data.MusicTrackEntity
import com.example.data.RecentVideoEntity
import com.example.player.TimeFormatter
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassCircleSurface
import com.example.ui.theme.GlassDialog
import com.example.ui.theme.LocalGlassAccent
import com.example.ui.theme.LocalIsDarkTheme
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FoldersTabContent(
    folderRepository: FolderRepository,
    bottomInsetPadding: Dp,
    onAddFolder: () -> Unit,
    onScanDeviceStorage: () -> Unit = {},
    onPlayAudioTrack: (track: MusicTrackEntity, folderTracks: List<MusicTrackEntity>) -> Unit,
    onPlayAudioList: (tracks: List<MusicTrackEntity>, shuffle: Boolean) -> Unit,
    onPlayVideoQueue: (uris: List<String>, startIndex: Int, shuffle: Boolean) -> Unit,
    onFolderRemoved: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val darkTheme = LocalIsDarkTheme.current
    val accent = LocalGlassAccent.current
    val folders by folderRepository.folders.collectAsStateWithLifecycle(initialValue = emptyList())

    var selectedFolder by remember { mutableStateOf<MediaFolderEntity?>(null) }
    var folderToRemove by remember { mutableStateOf<MediaFolderEntity?>(null) }

    val coroutineScope = rememberCoroutineScope()
    val activeFolder = selectedFolder
    if (activeFolder != null) {
        BackHandler { selectedFolder = null }
        FolderDetailContent(
            folder = activeFolder,
            folderRepository = folderRepository,
            bottomInsetPadding = bottomInsetPadding,
            darkTheme = darkTheme,
            accent = accent,
            onBack = { selectedFolder = null },
            onRescan = { folderRepository.rescanFolder(activeFolder.treeUri) },
            onRequestRemove = { folderToRemove = activeFolder },
            onPlayAudioTrack = onPlayAudioTrack,
            onPlayAudioList = onPlayAudioList,
            onPlayVideoQueue = onPlayVideoQueue,
            modifier = modifier,
        )
    } else {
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
                item(key = "folders_header_card") {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        darkTheme = darkTheme,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Folder,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(36.dp),
                            )
                            Text(
                                text = stringResource(R.string.folders_tab_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.folders_tab_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                GlassButton(
                                    onClick = onScanDeviceStorage,
                                    darkTheme = darkTheme,
                                    blurEnabled = false,
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                                    modifier = Modifier.testTag("folders_tab_scan_device_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.device_scan_dialog_confirm),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                GlassButton(
                                    onClick = onAddFolder,
                                    primary = true,
                                    darkTheme = darkTheme,
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                                    modifier = Modifier.testTag("folders_tab_add_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CreateNewFolder,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.welcome_add_folder_button),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                    }
                }

                if (folders.isEmpty()) {
                    item(key = "folders_empty") {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            darkTheme = darkTheme,
                        ) {
                            Text(
                                text = stringResource(R.string.settings_folders_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp, horizontal = 20.dp),
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = folders,
                        key = { _, folder -> folder.treeUri },
                        contentType = { _, _ -> "folder_row" },
                    ) { index, folder ->
                        val lastScannedText = remember(folder.lastScannedAt) {
                            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                .format(Date(folder.lastScannedAt))
                        }
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedFolder = folder }
                                .testTag("folder_row_$index"),
                            shape = RoundedCornerShape(20.dp),
                            darkTheme = darkTheme,
                            blurEnabled = false,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(accent.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Folder,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = folder.displayName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.folder_item_counts,
                                            folder.audioCount,
                                            folder.videoCount,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = stringResource(R.string.folder_last_scanned, lastScannedText),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    )
                                }
                                IconButton(
                                    onClick = { folderRepository.rescanFolder(folder.treeUri) },
                                    modifier = Modifier.testTag("folder_rescan_$index"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = stringResource(R.string.cd_rescan_folder, folder.displayName),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                IconButton(
                                    onClick = { folderToRemove = folder },
                                    modifier = Modifier.testTag("folder_remove_$index"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = stringResource(R.string.cd_remove_folder, folder.displayName),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    folderToRemove?.let { target ->
        GlassDialog(
            onDismissRequest = { folderToRemove = null },
            darkTheme = darkTheme,
            title = { Text(stringResource(R.string.settings_folders_remove_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.settings_folders_remove_message,
                        target.displayName,
                        target.totalCount,
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val removedName = target.displayName
                        if (selectedFolder?.treeUri == target.treeUri) {
                            selectedFolder = null
                        }
                        folderToRemove = null
                        coroutineScope.launch {
                            folderRepository.removeFolder(target.treeUri)
                            onFolderRemoved(removedName)
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.action_remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { folderToRemove = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun FolderDetailContent(
    folder: MediaFolderEntity,
    folderRepository: FolderRepository,
    bottomInsetPadding: Dp,
    darkTheme: Boolean,
    accent: Color,
    onBack: () -> Unit,
    onRescan: () -> Unit,
    onRequestRemove: () -> Unit,
    onPlayAudioTrack: (track: MusicTrackEntity, folderTracks: List<MusicTrackEntity>) -> Unit,
    onPlayAudioList: (tracks: List<MusicTrackEntity>, shuffle: Boolean) -> Unit,
    onPlayVideoQueue: (uris: List<String>, startIndex: Int, shuffle: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val audioTracks by folderRepository.observeFolderAudio(folder.treeUri)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val videos by folderRepository.observeFolderVideos(folder.treeUri)
        .collectAsStateWithLifecycle(initialValue = emptyList())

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
                top = 10.dp,
                bottom = bottomInsetPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "detail_header") {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    darkTheme = darkTheme,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GlassCircleSurface(
                            onClick = onBack,
                            darkGlass = darkTheme,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("folder_detail_back"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = folder.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(R.string.folder_item_counts, audioTracks.size, videos.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = onRescan) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = stringResource(R.string.cd_rescan_folder, folder.displayName),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        IconButton(onClick = onRequestRemove) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_remove_folder, folder.displayName),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }

            if (audioTracks.isNotEmpty()) {
                item(key = "audio_header") {
                    FolderSectionHeader(
                        icon = Icons.Outlined.MusicNote,
                        title = stringResource(R.string.tab_music) + " (${audioTracks.size})",
                        accent = accent,
                        darkTheme = darkTheme,
                        onPlayAll = { onPlayAudioList(audioTracks, false) },
                        onShuffle = { onPlayAudioList(audioTracks, true) },
                    )
                }
                itemsIndexed(
                    items = audioTracks,
                    key = { _, t -> "fa_${t.uri}" },
                    contentType = { _, _ -> "folder_audio_row" },
                ) { _, track ->
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayAudioTrack(track, audioTracks) },
                        shape = RoundedCornerShape(20.dp),
                        darkTheme = darkTheme,
                        blurEnabled = false,
                        elevation = 0.dp,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MusicNote,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp),
                            )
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
                            if (track.durationMs > 0L) {
                                Text(
                                    text = TimeFormatter.formatDuration(track.durationMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            if (videos.isNotEmpty()) {
                item(key = "video_header") {
                    Spacer(modifier = Modifier.height(6.dp))
                    FolderSectionHeader(
                        icon = Icons.Outlined.Movie,
                        title = stringResource(R.string.tab_video) + " (${videos.size})",
                        accent = accent,
                        darkTheme = darkTheme,
                        onPlayAll = { onPlayVideoQueue(videos.map { it.uri }, 0, false) },
                        onShuffle = { onPlayVideoQueue(videos.map { it.uri }, 0, true) },
                    )
                }
                itemsIndexed(
                    items = videos,
                    key = { _, v -> "fv_${v.uri}" },
                    contentType = { _, _ -> "folder_video_row" },
                ) { index, video ->
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayVideoQueue(videos.map { it.uri }, index, false) },
                        shape = RoundedCornerShape(20.dp),
                        darkTheme = darkTheme,
                        blurEnabled = false,
                        elevation = 0.dp,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Movie,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = video.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (video.shouldOfferResume) {
                                    Text(
                                        text = stringResource(
                                            R.string.video_left_at,
                                            TimeFormatter.formatDuration(video.positionMs),
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                    )
                                }
                            }
                            if (video.durationMs > 0L) {
                                Text(
                                    text = TimeFormatter.formatDuration(video.durationMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            if (audioTracks.isEmpty() && videos.isEmpty()) {
                item(key = "detail_empty") {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        darkTheme = darkTheme,
                    ) {
                        Text(
                            text = stringResource(R.string.folders_empty_detail),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp, horizontal = 20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderSectionHeader(
    icon: ImageVector,
    title: String,
    accent: Color,
    darkTheme: Boolean,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassButton(
                onClick = onPlayAll,
                primary = true,
                darkTheme = darkTheme,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Outlined.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.music_play_all), style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
            GlassButton(
                onClick = onShuffle,
                darkTheme = darkTheme,
                blurEnabled = false,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Outlined.Shuffle, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                Text(
                    stringResource(R.string.music_shuffle_all),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

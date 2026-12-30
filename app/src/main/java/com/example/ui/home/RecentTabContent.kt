package com.example.ui.home

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MusicTrackEntity
import com.example.data.RecentVideoEntity
import com.example.player.TimeFormatter
import com.example.ui.theme.GlassCard
import com.example.ui.theme.LocalGlassAccent
import com.example.ui.theme.LocalIsDarkTheme
import java.io.File

@Composable
fun RecentTabContent(
    allVideos: List<RecentVideoEntity>,
    allTracks: List<MusicTrackEntity>,
    bottomInsetPadding: Dp,
    onOpenVideo: (String) -> Unit,
    onPlayTrack: (MusicTrackEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val darkTheme = LocalIsDarkTheme.current
    val accent = LocalGlassAccent.current

    val recentVideos = remember(allVideos) {
        allVideos.filter { it.lastPlayedAt > 0L }.sortedByDescending { it.lastPlayedAt }.take(40)
    }
    val recentTracks = remember(allTracks) {
        allTracks.filter { it.lastPlayedAt > 0L && it.playCount > 0 }.sortedByDescending { it.lastPlayedAt }.take(40)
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (recentVideos.isEmpty() && recentTracks.isEmpty()) {
                item(key = "recent_empty") {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        darkTheme = darkTheme,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.History,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(40.dp),
                            )
                            Text(
                                text = stringResource(R.string.recent_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.recent_empty_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else {
                if (recentVideos.isNotEmpty()) {
                    item(key = "recent_videos_header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                        ) {
                            Icon(Icons.Outlined.Movie, null, tint = accent, modifier = Modifier.size(18.dp))
                            Text(
                                text = stringResource(R.string.recent_videos_section),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                    items(
                        items = recentVideos,
                        key = { "rv_${it.uri}" },
                    ) { video ->
                        RecentVideoMiniCard(
                            video = video,
                            darkTheme = darkTheme,
                            accent = accent,
                            onClick = { onOpenVideo(video.uri) },
                        )
                    }
                }

                if (recentTracks.isNotEmpty()) {
                    item(key = "recent_music_header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(start = 4.dp, top = 10.dp),
                        ) {
                            Icon(Icons.Outlined.MusicNote, null, tint = accent, modifier = Modifier.size(18.dp))
                            Text(
                                text = stringResource(R.string.recent_music_section),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                    items(
                        items = recentTracks,
                        key = { "rm_${it.uri}" },
                    ) { track ->
                        RecentTrackMiniCard(
                            track = track,
                            darkTheme = darkTheme,
                            accent = accent,
                            onClick = { onPlayTrack(track) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentVideoMiniCard(
    video: RecentVideoEntity,
    darkTheme: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val thumb = remember(video.thumbnailPath) {
        val path = video.thumbnailPath ?: return@remember null
        val file = File(path)
        if (file.exists()) runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull() else null
    }
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("recent_tab_video"),
        shape = RoundedCornerShape(20.dp),
        darkTheme = darkTheme,
        blurEnabled = false,
        elevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(width = 72.dp, height = 46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)),
                contentAlignment = Alignment.Center,
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb,
                        contentDescription = stringResource(R.string.cd_video_thumbnail, video.displayName),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(Icons.Outlined.Movie, null, tint = accent, modifier = Modifier.size(22.dp))
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = video.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (video.shouldOfferResume) {
                    Text(
                        text = stringResource(R.string.video_left_at, TimeFormatter.formatDuration(video.positionMs)),
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                    )
                    LinearProgressIndicator(
                        progress = { video.progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(2.dp)),
                        color = accent,
                        trackColor = accent.copy(alpha = 0.18f),
                    )
                } else if (video.durationMs > 0L) {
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

@Composable
private fun RecentTrackMiniCard(
    track: MusicTrackEntity,
    darkTheme: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val art = remember(track.albumArtPath) {
        val path = track.albumArtPath ?: return@remember null
        val file = File(path)
        if (file.exists()) runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull() else null
    }
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("recent_tab_music"),
        shape = RoundedCornerShape(20.dp),
        darkTheme = darkTheme,
        blurEnabled = false,
        elevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                if (art != null) {
                    Image(
                        bitmap = art,
                        contentDescription = stringResource(R.string.cd_album_art, track.title),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(Icons.Outlined.MusicNote, null, tint = accent, modifier = Modifier.size(22.dp))
                }
            }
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

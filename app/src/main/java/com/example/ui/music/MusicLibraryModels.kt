package com.example.ui.music

import com.example.data.MusicTrackEntity

enum class MusicSection {
    SONGS,
    ALBUMS,
    LIBRARIES,
}

sealed interface SelectedLibrary {
    data object Favorites : SelectedLibrary
    data object MostPlayed : SelectedLibrary
    data object RecentlyPlayed : SelectedLibrary
    data class CustomPlaylist(val playlistId: Long) : SelectedLibrary
}

data class MusicAlbumGroup(
    val key: String,
    val title: String,
    val artist: String?,
    val artworkPath: String?,
    val totalDurationMs: Long,
    val tracks: List<MusicTrackEntity>,
) {
    val trackCount: Int get() = tracks.size
}

object MusicAlbumGrouper {
    private const val UNKNOWN_KEY = "__unknown_album__"

    fun group(
        tracks: List<MusicTrackEntity>,
        query: String = "",
        unknownAlbumLabel: String = "Unknown album",
    ): List<MusicAlbumGroup> {
        if (tracks.isEmpty()) return emptyList()
        val normalizedQuery = query.trim().lowercase()

        val grouped = tracks.groupBy { track ->
            val albumName = track.album?.trim().orEmpty()
            if (albumName.isEmpty()) UNKNOWN_KEY else albumName.lowercase()
        }

        val albums = grouped.entries.map { (key, albumTracks) ->
            val sortedTracks = albumTracks.sortedBy { it.title.lowercase() }
            val isUnknown = key == UNKNOWN_KEY
            val title = if (isUnknown) {
                unknownAlbumLabel
            } else {
                val names = albumTracks.mapNotNull { it.album?.trim()?.takeIf(String::isNotEmpty) }
                names.firstOrNull { name -> name.any(Char::isUpperCase) }
                    ?: names.firstOrNull()
                    ?: unknownAlbumLabel
            }
            val artists = sortedTracks
                .mapNotNull { it.artist?.trim()?.takeIf(String::isNotEmpty) }
                .distinct()
            val displayArtist = when {
                artists.isEmpty() -> null
                artists.size == 1 -> artists.first()
                else -> "${artists.first()} +${artists.size - 1}"
            }
            val artPath = sortedTracks.firstNotNullOfOrNull {
                it.albumArtPath?.takeIf(String::isNotBlank)
            }
            val totalDuration = sortedTracks.sumOf { it.durationMs.coerceAtLeast(0L) }
            MusicAlbumGroup(
                key = key,
                title = title,
                artist = displayArtist,
                artworkPath = artPath,
                totalDurationMs = totalDuration,
                tracks = sortedTracks,
            )
        }

        val filtered = if (normalizedQuery.isEmpty()) {
            albums
        } else {
            albums.filter { album ->
                album.title.lowercase().contains(normalizedQuery) ||
                    album.artist?.lowercase()?.contains(normalizedQuery) == true ||
                    album.tracks.any { it.title.lowercase().contains(normalizedQuery) }
            }
        }

        return filtered.sortedWith(
            compareBy<MusicAlbumGroup> { it.key == UNKNOWN_KEY }
                .thenBy { it.title.lowercase() }
        )
    }
}

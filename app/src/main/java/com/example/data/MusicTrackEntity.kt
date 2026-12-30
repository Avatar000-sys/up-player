package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "music_tracks",
    indices = [Index(value = ["folderUri"])],
)
data class MusicTrackEntity(
    @PrimaryKey val uri: String,
    val title: String,
    val artist: String? = null,
    val album: String? = null,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val albumArtPath: String? = null,
    val lastPlayedAt: Long = System.currentTimeMillis(),
    val addedAt: Long = System.currentTimeMillis(),
    val fileSizeBytes: Long? = null,
    val mimeType: String? = null,
    val codec: String? = null,
    val bitrateBps: Int = 0,
    val sampleRateHz: Int = 0,
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val folderUri: String? = null,
) {
    val displayArtist: String
        get() = artist?.takeIf { it.isNotBlank() } ?: "Unknown artist"

    val displayAlbum: String
        get() = album?.takeIf { it.isNotBlank() } ?: "Unknown album"

    val formatBadge: String?
        get() {
            val parts = mutableListOf<String>()
            codec?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
            if (bitrateBps >= 1000) {
                parts.add("${bitrateBps / 1000} kbps")
            } else if (sampleRateHz >= 1000) {
                parts.add("${sampleRateHz / 1000} kHz")
            }
            return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
        }
}

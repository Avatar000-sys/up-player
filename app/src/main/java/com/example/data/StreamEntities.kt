package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "iptv_playlists")
data class IptvPlaylistEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val sourceUri: String,
    val isRemote: Boolean,
    val channelCount: Int = 0,
    val lastUpdatedAt: Long = System.currentTimeMillis(),
    val addedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "stream_items",
    foreignKeys = [
        ForeignKey(
            entity = IptvPlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["playlistId"]),
        Index(value = ["url"]),
    ],
)
data class StreamItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val url: String,
    val groupTitle: String? = null,
    val logoUrl: String? = null,
    val playlistId: Long? = null,
    val isFavorite: Boolean = false,
    val isLive: Boolean = true,
    val lastPlayedAt: Long = 0L,
    val addedAt: Long = System.currentTimeMillis(),
) {
    val protocolBadge: String
        get() = StreamUrlValidator.detectProtocolBadge(url)
}

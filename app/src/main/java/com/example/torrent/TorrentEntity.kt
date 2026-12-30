package com.example.torrent

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

enum class TorrentStatus {
    QUEUED,
    FETCHING_METADATA,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    ERROR,
    ;

    val isActive: Boolean
        get() = this == QUEUED || this == FETCHING_METADATA || this == DOWNLOADING

    val isTerminal: Boolean
        get() = this == COMPLETED || this == ERROR
}

enum class TorrentSourceType {
    MAGNET,
    REMOTE_URL,
    LOCAL_FILE,
}

@Serializable
data class TorrentMediaFile(
    val absolutePath: String,
    val displayName: String,
    val sizeBytes: Long,
    val isAudio: Boolean,
)

@Entity(
    tableName = "torrent_downloads",
    indices = [
        Index(value = ["infoHash"]),
        Index(value = ["status"]),
    ],
)
data class TorrentDownloadEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val sourceUri: String,
    val sourceType: String,
    val infoHash: String? = null,
    val saveDirPath: String,
    val status: String = TorrentStatus.QUEUED.name,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadSpeedBps: Long = 0L,
    val uploadSpeedBps: Long = 0L,
    val peers: Int = 0,
    val seeds: Int = 0,
    val mediaFilesJson: String? = null,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val parsedStatus: TorrentStatus
        get() = runCatching { TorrentStatus.valueOf(status) }.getOrDefault(TorrentStatus.ERROR)

    val parsedSourceType: TorrentSourceType
        get() = runCatching { TorrentSourceType.valueOf(sourceType) }.getOrDefault(TorrentSourceType.MAGNET)

    val remainingBytes: Long
        get() = (totalBytes - downloadedBytes).coerceAtLeast(0L)
}

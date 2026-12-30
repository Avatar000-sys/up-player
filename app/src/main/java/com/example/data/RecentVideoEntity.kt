package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "recent_videos",
    indices = [Index(value = ["folderUri"])],
)
data class RecentVideoEntity(
    @PrimaryKey val uri: String,
    val displayName: String,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val thumbnailPath: String? = null,
    val lastPlayedAt: Long = System.currentTimeMillis(),
    val addedAt: Long = System.currentTimeMillis(),
    val fileSizeBytes: Long? = null,
    val width: Int = 0,
    val height: Int = 0,
    val mimeType: String? = null,
    val isFavorite: Boolean = false,
    val isWatchLater: Boolean = false,
    val playCount: Int = 0,
    val folderUri: String? = null,
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val isFinished: Boolean
        get() = durationMs > 0L && progressFraction >= FINISHED_THRESHOLD

    val shouldOfferResume: Boolean
        get() = durationMs > 0L && positionMs >= MIN_RESUME_MS && !isFinished

    companion object {
        const val FINISHED_THRESHOLD = 0.95f
        const val MIN_RESUME_MS = 2_000L
    }
}

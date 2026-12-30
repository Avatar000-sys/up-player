package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RecentVideoDao {
    @Query("SELECT * FROM recent_videos ORDER BY lastPlayedAt DESC")
    fun observeAll(): Flow<List<RecentVideoEntity>>

    @Query("SELECT * FROM recent_videos WHERE uri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): RecentVideoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(video: RecentVideoEntity)

    @Query(
        "UPDATE recent_videos SET positionMs = :positionMs, durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END, lastPlayedAt = :timestamp WHERE uri = :uri"
    )
    suspend fun updateProgress(
        uri: String,
        positionMs: Long,
        durationMs: Long,
        timestamp: Long = System.currentTimeMillis(),
    )

    @Query("UPDATE recent_videos SET isFavorite = :favorite WHERE uri = :uri")
    suspend fun setFavorite(uri: String, favorite: Boolean)

    @Query("UPDATE recent_videos SET isWatchLater = :watchLater WHERE uri = :uri")
    suspend fun setWatchLater(uri: String, watchLater: Boolean)

    @Query("UPDATE recent_videos SET positionMs = :positionMs WHERE uri = :uri")
    suspend fun setPositionMs(uri: String, positionMs: Long)

    @Query("UPDATE recent_videos SET playCount = playCount + 1 WHERE uri = :uri")
    suspend fun incrementPlayCount(uri: String)

    @Query("SELECT uri FROM recent_videos")
    suspend fun getAllUris(): List<String>

    @Query("SELECT * FROM recent_videos WHERE folderUri = :folderUri ORDER BY displayName COLLATE NOCASE ASC")
    fun observeByFolder(folderUri: String): Flow<List<RecentVideoEntity>>

    @Query("SELECT * FROM recent_videos WHERE folderUri = :folderUri")
    suspend fun getByFolder(folderUri: String): List<RecentVideoEntity>

    @Query("SELECT COUNT(*) FROM recent_videos WHERE folderUri = :folderUri")
    suspend fun countByFolder(folderUri: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoreAll(videos: List<RecentVideoEntity>)

    @Query("DELETE FROM recent_videos WHERE folderUri = :folderUri")
    suspend fun deleteByFolderUri(folderUri: String)

    @Query("DELETE FROM recent_videos WHERE uri = :uri")
    suspend fun deleteByUri(uri: String)

    @Query("DELETE FROM recent_videos WHERE uri IN (:uris)")
    suspend fun deleteByUris(uris: List<String>)

    @Query("DELETE FROM recent_videos")
    suspend fun clearAll()
}

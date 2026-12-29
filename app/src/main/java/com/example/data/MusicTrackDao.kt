package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MusicTrackDao {
    @Query("SELECT * FROM music_tracks ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<MusicTrackEntity>>

    @Query("SELECT * FROM music_tracks WHERE uri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): MusicTrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(track: MusicTrackEntity)

    @Query(
        "UPDATE music_tracks SET positionMs = :positionMs, durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END, lastPlayedAt = :timestamp WHERE uri = :uri"
    )
    suspend fun updateProgress(
        uri: String,
        positionMs: Long,
        durationMs: Long,
        timestamp: Long = System.currentTimeMillis(),
    )

    @Query("UPDATE music_tracks SET isFavorite = :favorite WHERE uri = :uri")
    suspend fun setFavorite(uri: String, favorite: Boolean)

    @Query("UPDATE music_tracks SET playCount = playCount + 1, lastPlayedAt = :timestamp WHERE uri = :uri")
    suspend fun incrementPlayCount(uri: String, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM music_tracks WHERE uri = :uri")
    suspend fun deleteByUri(uri: String)

    @Query("DELETE FROM music_tracks")
    suspend fun clearAll()
}

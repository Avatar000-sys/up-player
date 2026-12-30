package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaFolderDao {
    @Query("SELECT * FROM media_folders ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<MediaFolderEntity>>

    @Query("SELECT * FROM media_folders WHERE treeUri = :treeUri LIMIT 1")
    suspend fun getByUri(treeUri: String): MediaFolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(folder: MediaFolderEntity)

    @Query("UPDATE media_folders SET audioCount = :audioCount, videoCount = :videoCount, lastScannedAt = :timestamp WHERE treeUri = :treeUri")
    suspend fun updateCounts(
        treeUri: String,
        audioCount: Int,
        videoCount: Int,
        timestamp: Long = System.currentTimeMillis(),
    )

    @Query("DELETE FROM media_folders WHERE treeUri = :treeUri")
    suspend fun deleteByUri(treeUri: String)
}

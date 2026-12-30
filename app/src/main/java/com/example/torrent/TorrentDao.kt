package com.example.torrent

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TorrentDao {
    @Query("SELECT * FROM torrent_downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<TorrentDownloadEntity>>

    @Query("SELECT * FROM torrent_downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TorrentDownloadEntity?

    @Query("SELECT * FROM torrent_downloads WHERE LOWER(infoHash) = LOWER(:infoHash) LIMIT 1")
    suspend fun getByInfoHash(infoHash: String): TorrentDownloadEntity?

    @Query("SELECT * FROM torrent_downloads WHERE sourceUri = :sourceUri LIMIT 1")
    suspend fun getBySourceUri(sourceUri: String): TorrentDownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TorrentDownloadEntity): Long

    @Query("DELETE FROM torrent_downloads WHERE id = :id")
    suspend fun deleteById(id: Long)
}

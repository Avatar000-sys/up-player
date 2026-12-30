package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface StreamDao {
    @Query("SELECT * FROM iptv_playlists ORDER BY lastUpdatedAt DESC, addedAt DESC")
    fun observePlaylists(): Flow<List<IptvPlaylistEntity>>

    @Query("SELECT * FROM iptv_playlists WHERE id = :id LIMIT 1")
    suspend fun getPlaylistById(id: Long): IptvPlaylistEntity?

    @Query("SELECT * FROM iptv_playlists WHERE sourceUri = :sourceUri LIMIT 1")
    suspend fun getPlaylistBySourceUri(sourceUri: String): IptvPlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: IptvPlaylistEntity): Long

    @Query("UPDATE iptv_playlists SET channelCount = :count, lastUpdatedAt = :updatedAt WHERE id = :id")
    suspend fun updatePlaylistStats(id: Long, count: Int, updatedAt: Long)

    @Query("DELETE FROM iptv_playlists WHERE id = :id")
    suspend fun deletePlaylistById(id: Long)

    @Query("SELECT * FROM stream_items ORDER BY lastPlayedAt DESC, addedAt DESC")
    fun observeAllStreams(): Flow<List<StreamItemEntity>>

    @Query("SELECT * FROM stream_items WHERE url = :url AND playlistId IS NULL LIMIT 1")
    suspend fun getDirectStreamByUrl(url: String): StreamItemEntity?

    @Query("SELECT * FROM stream_items WHERE url = :url LIMIT 1")
    suspend fun getAnyStreamByUrl(url: String): StreamItemEntity?

    @Query("SELECT url FROM stream_items WHERE playlistId = :playlistId AND isFavorite = 1")
    suspend fun getFavoriteUrlsForPlaylist(playlistId: Long): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStream(item: StreamItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStreams(items: List<StreamItemEntity>)

    @Query("UPDATE stream_items SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE stream_items SET lastPlayedAt = :playedAt WHERE url = :url")
    suspend fun markPlayedByUrl(url: String, playedAt: Long)

    @Query("DELETE FROM stream_items WHERE id = :id")
    suspend fun deleteStreamById(id: Long)

    @Query("DELETE FROM stream_items WHERE playlistId = :playlistId")
    suspend fun deleteStreamsByPlaylistId(playlistId: Long)

    @Transaction
    suspend fun replacePlaylistChannels(
        playlistId: Long,
        channels: List<StreamItemEntity>,
        updatedAt: Long,
    ) {
        deleteStreamsByPlaylistId(playlistId)
        if (channels.isNotEmpty()) {
            insertStreams(channels)
        }
        updatePlaylistStats(id = playlistId, count = channels.size, updatedAt = updatedAt)
    }
}

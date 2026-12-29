package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PlaylistRepository(
    private val dao: PlaylistDao,
) {
    val playlists: Flow<List<PlaylistEntity>> = dao.observeAllPlaylists()

    /**
     * Maps each playlistId to its ordered list of track URIs.
     */
    val memberships: Flow<Map<Long, List<String>>> = dao.observeAllMemberships().map { rows ->
        rows.groupBy { it.playlistId }
            .mapValues { (_, list) -> list.map { it.trackUri } }
    }

    suspend fun createPlaylist(rawName: String): Long? {
        val name = rawName.trim()
        if (name.isEmpty()) return null
        return dao.insertPlaylist(PlaylistEntity(name = name))
    }

    suspend fun renamePlaylist(id: Long, rawName: String): Boolean {
        val name = rawName.trim()
        if (name.isEmpty()) return false
        dao.renamePlaylist(id = id, name = name)
        return true
    }

    suspend fun deletePlaylist(id: Long) {
        dao.deletePlaylist(id)
    }

    suspend fun addTrack(playlistId: Long, trackUri: String) {
        val pos = dao.nextPosition(playlistId)
        dao.addTrackToPlaylist(
            PlaylistTrackCrossRef(
                playlistId = playlistId,
                trackUri = trackUri,
                position = pos,
            )
        )
    }

    suspend fun removeTrack(playlistId: Long, trackUri: String) {
        dao.removeTrackFromPlaylist(playlistId, trackUri)
    }

    suspend fun toggleTrack(playlistId: Long, trackUri: String, currentlyMember: Boolean) {
        if (currentlyMember) {
            removeTrack(playlistId, trackUri)
        } else {
            addTrack(playlistId, trackUri)
        }
    }

    suspend fun clearAll() {
        dao.clearAllPlaylists()
    }
}

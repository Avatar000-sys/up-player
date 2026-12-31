package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed class PlaylistImportResult {
    data class Imported(
        val playlistName: String,
        val channelCount: Int,
        val skippedCount: Int,
        val playlistId: Long,
    ) : PlaylistImportResult()

    /** URL turned out to be a single HLS media manifest (.m3u8) rather than a multi-channel IPTV list. */
    data class PlayDirectly(val url: String, val title: String) : PlaylistImportResult()

    data class Failed(val reason: String) : PlaylistImportResult()
}

class StreamRepository(
    private val context: Context,
    private val dao: StreamDao,
) {
    val playlists: Flow<List<IptvPlaylistEntity>> = dao.observePlaylists()
    val streams: Flow<List<StreamItemEntity>> = dao.observeAllStreams()

    suspend fun getStreamByUrl(url: String): StreamItemEntity? = withContext(Dispatchers.IO) {
        dao.getAnyStreamByUrl(url)
    }

    suspend fun hasPlaylistBySourceUri(url: String): Boolean = withContext(Dispatchers.IO) {
        dao.getPlaylistBySourceUri(url) != null
    }

    suspend fun saveDirectStream(
        url: String,
        title: String? = null,
        markPlayed: Boolean = true,
    ): StreamItemEntity? = withContext(Dispatchers.IO) {
        val validUrl = StreamUrlValidator.normalizeAndValidateStreamUrl(url) ?: return@withContext null
        val now = System.currentTimeMillis()
        val existing = dao.getDirectStreamByUrl(validUrl)
        val resolvedTitle = title?.trim()?.takeIf { it.isNotBlank() }
            ?: existing?.title
            ?: StreamUrlValidator.deriveTitleFromUrl(validUrl)
        val entity = if (existing != null) {
            existing.copy(
                title = resolvedTitle,
                lastPlayedAt = if (markPlayed) now else existing.lastPlayedAt,
            )
        } else {
            StreamItemEntity(
                title = resolvedTitle,
                url = validUrl,
                playlistId = null,
                isLive = validUrl.lowercase().let { it.startsWith("rtsp://") || it.contains(".m3u8") || it.contains(".mpd") },
                lastPlayedAt = if (markPlayed) now else 0L,
                addedAt = now,
            )
        }
        val id = dao.upsertStream(entity)
        entity.copy(id = if (existing != null) existing.id else id)
    }

    suspend fun markPlayed(url: String) = withContext(Dispatchers.IO) {
        if (StreamUrlValidator.isNetworkStream(url)) {
            dao.markPlayedByUrl(url, System.currentTimeMillis())
        }
    }

    suspend fun toggleFavorite(item: StreamItemEntity) = withContext(Dispatchers.IO) {
        dao.setFavorite(item.id, !item.isFavorite)
    }

    suspend fun deleteStream(item: StreamItemEntity) = withContext(Dispatchers.IO) {
        dao.deleteStreamById(item.id)
    }

    suspend fun deletePlaylist(playlist: IptvPlaylistEntity) = withContext(Dispatchers.IO) {
        dao.deletePlaylistById(playlist.id)
    }

    suspend fun importRemotePlaylist(
        rawUrl: String,
        customName: String? = null,
    ): PlaylistImportResult = withContext(Dispatchers.IO) {
        val validUrl = StreamUrlValidator.normalizeAndValidatePlaylistUrl(rawUrl)
            ?: return@withContext PlaylistImportResult.Failed("Invalid HTTP/HTTPS playlist link.")

        val content = try {
            downloadPlaylistText(validUrl)
        } catch (e: Exception) {
            return@withContext PlaylistImportResult.Failed(
                e.message?.takeIf { it.isNotBlank() } ?: "Could not load playlist from link."
            )
        }

        val parsed = M3uParser.parse(content)
        if (parsed is M3uParseResult.HlsMediaPlaylist) {
            val title = customName?.trim()?.takeIf { it.isNotBlank() }
                ?: StreamUrlValidator.deriveTitleFromUrl(validUrl)
            saveDirectStream(validUrl, title = title, markPlayed = true)
            return@withContext PlaylistImportResult.PlayDirectly(url = validUrl, title = title)
        }

        val listResult = parsed as M3uParseResult.ChannelList
        if (listResult.channels.isEmpty()) {
            return@withContext PlaylistImportResult.Failed("No playable channels found in this playlist.")
        }

        val name = customName?.trim()?.takeIf { it.isNotBlank() }
            ?: StreamUrlValidator.deriveTitleFromUrl(validUrl)
        persistPlaylist(
            name = name,
            sourceUri = validUrl,
            isRemote = true,
            channels = listResult.channels,
            skippedCount = listResult.skippedCount,
        )
    }

    suspend fun importLocalPlaylist(
        uri: Uri,
        customName: String? = null,
    ): PlaylistImportResult = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val content = try {
            readLocalTextCapped(uri)
        } catch (_: Exception) {
            return@withContext PlaylistImportResult.Failed("Could not read the selected playlist file.")
        }

        val parsed = M3uParser.parse(content)
        if (parsed !is M3uParseResult.ChannelList || parsed.channels.isEmpty()) {
            return@withContext PlaylistImportResult.Failed("No playable IPTV channels found in this file.")
        }

        val resolvedName = customName?.trim()?.takeIf { it.isNotBlank() }
            ?: queryDisplayName(uri)?.substringBeforeLast('.')
            ?: "IPTV Playlist"

        persistPlaylist(
            name = resolvedName,
            sourceUri = uri.toString(),
            isRemote = false,
            channels = parsed.channels,
            skippedCount = parsed.skippedCount,
        )
    }

    suspend fun refreshPlaylist(playlist: IptvPlaylistEntity): PlaylistImportResult = withContext(Dispatchers.IO) {
        if (playlist.isRemote) {
            importRemotePlaylist(playlist.sourceUri, customName = playlist.name)
        } else {
            importLocalPlaylist(Uri.parse(playlist.sourceUri), customName = playlist.name)
        }
    }

    private suspend fun persistPlaylist(
        name: String,
        sourceUri: String,
        isRemote: Boolean,
        channels: List<ParsedM3uChannel>,
        skippedCount: Int,
    ): PlaylistImportResult.Imported {
        val now = System.currentTimeMillis()
        val existing = dao.getPlaylistBySourceUri(sourceUri)
        val playlistId = existing?.id ?: dao.insertPlaylist(
            IptvPlaylistEntity(
                name = name,
                sourceUri = sourceUri,
                isRemote = isRemote,
                channelCount = channels.size,
                lastUpdatedAt = now,
                addedAt = now,
            )
        )
        val favoriteUrls = if (existing != null) {
            dao.getFavoriteUrlsForPlaylist(playlistId).toSet()
        } else {
            emptySet()
        }

        val entities = channels.map { ch ->
            StreamItemEntity(
                title = ch.title,
                url = ch.url,
                groupTitle = ch.groupTitle,
                logoUrl = ch.logoUrl,
                playlistId = playlistId,
                isFavorite = ch.url in favoriteUrls,
                isLive = ch.isLive,
                lastPlayedAt = 0L,
                addedAt = now,
            )
        }

        dao.replacePlaylistChannels(
            playlistId = playlistId,
            channels = entities,
            updatedAt = now,
        )
        return PlaylistImportResult.Imported(
            playlistName = existing?.name ?: name,
            channelCount = entities.size,
            skippedCount = skippedCount,
            playlistId = playlistId,
        )
    }

    private fun downloadPlaylistText(initialUrl: String): String {
        var currentUrl = initialUrl
        var redirects = 0
        while (redirects <= MAX_REDIRECTS) {
            val valid = StreamUrlValidator.normalizeAndValidatePlaylistUrl(currentUrl)
                ?: throw IllegalArgumentException("Unsupported redirect URL.")
            val conn = try {
                (URL(valid).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", BROWSER_USER_AGENT)
                    setRequestProperty("Accept", "*/*")
                }
            } catch (e: Exception) {
                throw IllegalStateException(friendlyNetworkMessage(e), e)
            }
            try {
                val code = try {
                    conn.responseCode
                } catch (e: Exception) {
                    throw IllegalStateException(friendlyNetworkMessage(e), e)
                }
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                        ?: throw IllegalStateException("Playlist redirect missing target URL.")
                    currentUrl = URL(URL(valid), location).toString()
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    throw IllegalStateException(
                        when (code) {
                            401, 403 -> "Access denied by server (HTTP $code)."
                            404 -> "Playlist not found (HTTP 404)."
                            in 500..599 -> "Server error (HTTP $code). Try again later."
                            else -> "Server responded with HTTP $code."
                        }
                    )
                }
                val contentLength = conn.contentLengthLong
                if (contentLength > MAX_PLAYLIST_BYTES) {
                    throw IllegalStateException("Playlist file is larger than 10 MB.")
                }
                return conn.inputStream.use { input ->
                    readStreamCapped(input)
                }
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Too many redirects while loading playlist.")
    }

    private fun friendlyNetworkMessage(error: Exception): String = when (error) {
        is java.net.UnknownHostException -> "Host not found. Check the link and internet connection."
        is java.net.SocketTimeoutException -> "Connection timed out while loading playlist."
        is javax.net.ssl.SSLException -> "Secure connection (SSL/TLS) failed for this server."
        else -> error.message?.takeIf { it.isNotBlank() } ?: "Could not connect to playlist server."
    }

    private fun readLocalTextCapped(uri: Uri): String {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Cannot open playlist file.")
        return stream.use { readStreamCapped(it) }
    }

    private fun readStreamCapped(input: java.io.InputStream): String {
        val buffer = ByteArray(8 * 1024)
        val out = ByteArrayOutputStream()
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > MAX_PLAYLIST_BYTES) {
                throw IllegalStateException("Playlist file exceeds the 10 MB limit.")
            }
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    companion object {
        const val DEFAULT_TELUGU_PLAYLIST_URL = "https://iptv-org.github.io/iptv/languages/tel.m3u"
        const val DEFAULT_TELUGU_PLAYLIST_NAME = "Telugu Live TV"
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        private const val CONNECT_TIMEOUT_MS = 12_000
        private const val READ_TIMEOUT_MS = 18_000
        private const val MAX_PLAYLIST_BYTES = 10L * 1024L * 1024L
        private const val MAX_REDIRECTS = 6
    }
}

package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

class MusicRepository(
    private val context: Context,
    private val dao: MusicTrackDao,
) {
    private val albumArtDir: File by lazy {
        File(context.filesDir, "album_art").apply { mkdirs() }
    }

    val tracks: Flow<List<MusicTrackEntity>> = dao.observeAll()

    suspend fun getByUri(uri: String): MusicTrackEntity? = dao.getByUri(uri)

    fun persistReadPermission(uri: Uri) {
        if (uri.scheme != "content") return
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: SecurityException) {
            // Provider does not support persistable permissions.
        } catch (_: IllegalArgumentException) {
            // Ignored when flag unsupported.
        }
    }

    /**
     * Strictly accepts audio files only — video files are rejected cleanly.
     */
    suspend fun isAudioUri(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
        if (mime.startsWith("audio/")) return@withContext true
        if (mime.startsWith("video/")) return@withContext false

        val name = queryDisplayName(uri)?.lowercase()
            ?: uri.lastPathSegment?.lowercase().orEmpty()
        AUDIO_EXTENSIONS.any { name.endsWith(it) }
    }

    suspend fun addOrUpdateTrack(uri: Uri): MusicTrackEntity? = withContext(Dispatchers.IO) {
        if (!isAudioUri(uri)) return@withContext null
        persistReadPermission(uri)

        val uriString = uri.toString()
        val existing = dao.getByUri(uriString)
        val basic = queryBasicMetadata(uri)
        val extracted = extractAudioMetadata(uri, uriString)

        val fallbackTitle = (basic.displayName ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Audio")
            .substringBeforeLast('.')
            .ifBlank { "Audio" }

        val entity = MusicTrackEntity(
            uri = uriString,
            title = extracted.title?.takeIf { it.isNotBlank() } ?: existing?.title ?: fallbackTitle,
            artist = extracted.artist?.takeIf { it.isNotBlank() } ?: existing?.artist,
            album = extracted.album?.takeIf { it.isNotBlank() } ?: existing?.album,
            durationMs = if (extracted.durationMs > 0L) extracted.durationMs else existing?.durationMs ?: 0L,
            positionMs = existing?.positionMs ?: 0L,
            albumArtPath = extracted.albumArtPath ?: existing?.albumArtPath?.takeIf { File(it).exists() },
            lastPlayedAt = System.currentTimeMillis(),
            addedAt = existing?.addedAt ?: System.currentTimeMillis(),
            fileSizeBytes = basic.sizeBytes ?: existing?.fileSizeBytes,
            mimeType = basic.mimeType ?: existing?.mimeType,
            codec = extracted.codec ?: existing?.codec,
            bitrateBps = if (extracted.bitrateBps > 0) extracted.bitrateBps else existing?.bitrateBps ?: 0,
            sampleRateHz = if (extracted.sampleRateHz > 0) extracted.sampleRateHz else existing?.sampleRateHz ?: 0,
            isFavorite = existing?.isFavorite ?: false,
            playCount = existing?.playCount ?: 0,
            folderUri = existing?.folderUri,
        )
        dao.upsert(entity)
        entity
    }

    suspend fun enrichMetadataIfMissing(uri: Uri) = withContext(Dispatchers.IO) {
        val uriString = uri.toString()
        val existing = dao.getByUri(uriString) ?: return@withContext
        val artExists = existing.albumArtPath?.let { File(it).exists() } == true
        if (existing.durationMs > 0L && !existing.artist.isNullOrBlank() && artExists) {
            return@withContext
        }
        val extracted = extractAudioMetadata(uri, uriString)
        val updated = existing.copy(
            title = extracted.title?.takeIf { it.isNotBlank() } ?: existing.title,
            artist = extracted.artist?.takeIf { it.isNotBlank() } ?: existing.artist,
            album = extracted.album?.takeIf { it.isNotBlank() } ?: existing.album,
            durationMs = if (extracted.durationMs > 0L) extracted.durationMs else existing.durationMs,
            albumArtPath = extracted.albumArtPath ?: existing.albumArtPath?.takeIf { File(it).exists() },
            codec = extracted.codec ?: existing.codec,
            bitrateBps = if (extracted.bitrateBps > 0) extracted.bitrateBps else existing.bitrateBps,
            sampleRateHz = if (extracted.sampleRateHz > 0) extracted.sampleRateHz else existing.sampleRateHz,
        )
        if (updated != existing) {
            dao.upsert(updated)
        }
    }

    suspend fun addMultipleTracks(uris: List<Uri>): AddTracksResult = withContext(Dispatchers.IO) {
        var added = 0
        var rejected = 0
        var firstAdded: MusicTrackEntity? = null
        uris.forEach { uri ->
            val track = addOrUpdateTrack(uri)
            if (track != null) {
                added++
                if (firstAdded == null) firstAdded = track
            } else {
                rejected++
            }
        }
        AddTracksResult(addedCount = added, rejectedCount = rejected, firstTrack = firstAdded)
    }

    suspend fun saveProgress(uri: String, positionMs: Long, durationMs: Long) {
        if (positionMs < 0L) return
        val safePos = if (durationMs > 0L) positionMs.coerceIn(0L, durationMs) else positionMs
        dao.updateProgress(uri = uri, positionMs = safePos, durationMs = durationMs)
    }

    suspend fun setFavorite(uri: String, favorite: Boolean) {
        dao.setFavorite(uri = uri, favorite = favorite)
    }

    suspend fun incrementPlayCount(uri: String) {
        dao.incrementPlayCount(uri = uri)
    }

    suspend fun removeTrack(uri: String) = withContext(Dispatchers.IO) {
        val existing = dao.getByUri(uri)
        existing?.albumArtPath?.let { path ->
            runCatching { File(path).delete() }
        }
        dao.deleteByUri(uri)
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        runCatching {
            albumArtDir.listFiles()?.forEach { it.delete() }
        }
        dao.clearAll()
    }

    suspend fun inspectAccess(uri: Uri): RecentVideoRepository.UriAccessResult = withContext(Dispatchers.IO) {
        when (uri.scheme) {
            "file" -> {
                val path = uri.path ?: return@withContext RecentVideoRepository.UriAccessResult.NotFound
                val file = File(path)
                when {
                    !file.exists() -> RecentVideoRepository.UriAccessResult.NotFound
                    !file.canRead() -> RecentVideoRepository.UriAccessResult.PermissionRevoked
                    else -> RecentVideoRepository.UriAccessResult.Ok
                }
            }
            "content" -> {
                try {
                    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use {
                        RecentVideoRepository.UriAccessResult.Ok
                    } ?: RecentVideoRepository.UriAccessResult.NotFound
                } catch (_: SecurityException) {
                    RecentVideoRepository.UriAccessResult.PermissionRevoked
                } catch (_: java.io.FileNotFoundException) {
                    RecentVideoRepository.UriAccessResult.NotFound
                } catch (_: IllegalArgumentException) {
                    RecentVideoRepository.UriAccessResult.NotFound
                } catch (_: Exception) {
                    RecentVideoRepository.UriAccessResult.Ok
                }
            }
            else -> RecentVideoRepository.UriAccessResult.Ok
        }
    }

    private fun queryDisplayName(uri: Uri): String? = queryBasicMetadata(uri).displayName

    private fun queryBasicMetadata(uri: Uri): RecentVideoRepository.BasicMetadata {
        return try {
            var name: String? = null
            var size: Long? = null
            val mimeType = context.contentResolver.getType(uri)
            if (uri.scheme == "content") {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) name = cursor.getString(nameIdx)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            val raw = cursor.getLong(sizeIdx)
                            if (raw > 0L) size = raw
                        }
                    }
                }
            } else if (uri.scheme == "file") {
                val file = uri.path?.let(::File)
                name = file?.name
                size = file?.length()?.takeIf { it > 0L }
            }
            RecentVideoRepository.BasicMetadata(name, size, mimeType)
        } catch (_: Exception) {
            RecentVideoRepository.BasicMetadata(uri.lastPathSegment?.substringAfterLast('/'), null, null)
        }
    }

    private fun extractAudioMetadata(uri: Uri, key: String): ExtractedAudio {
        val mediaStoreArt = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            uri.scheme == "content" &&
            uri.authority == MediaStore.AUTHORITY
        ) {
            loadThumbnailAlbumArt(uri, key)
        } else {
            null
        }

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toIntOrNull() ?: 0
            val sampleRate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                ?.toIntOrNull() ?: 0
            val mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
            val isMediaStoreUri = uri.scheme == "content" && uri.authority == MediaStore.AUTHORITY
            val artPath = mediaStoreArt ?: if (
                EmbeddedArtPolicy.shouldQueryRetrieverEmbeddedPicture(
                    mimeType = mime,
                    uriString = key,
                    isMediaStoreOnApi29Plus = isMediaStoreUri && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q,
                )
            ) {
                runCatching { retriever.embeddedPicture }
                    .getOrNull()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { bytes -> saveAlbumArt(bytes, key) }
            } else {
                null
            }
            ExtractedAudio(
                title = title,
                artist = artist,
                album = album,
                durationMs = duration,
                bitrateBps = bitrate,
                sampleRateHz = sampleRate,
                codec = friendlyAudioCodec(mime),
                albumArtPath = artPath,
            )
        } catch (_: Exception) {
            ExtractedAudio(albumArtPath = mediaStoreArt)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun loadThumbnailAlbumArt(uri: Uri, key: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return try {
            val bitmap = context.contentResolver.loadThumbnail(uri, Size(512, 512), null)
            saveAlbumArtBitmap(bitmap, key)
        } catch (_: Exception) {
            null
        }
    }

    private fun saveAlbumArt(bytes: ByteArray, key: String): String? {
        return try {
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            saveAlbumArtBitmap(decoded, key)
        } catch (_: Exception) {
            null
        }
    }

    private fun saveAlbumArtBitmap(decoded: Bitmap, key: String): String? {
        return try {
            val maxDim = 512
            val scaled = if (decoded.width > maxDim || decoded.height > maxDim) {
                val ratio = minOf(maxDim.toFloat() / decoded.width, maxDim.toFloat() / decoded.height)
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * ratio).toInt().coerceAtLeast(1),
                    (decoded.height * ratio).toInt().coerceAtLeast(1),
                    true,
                ).also { if (it !== decoded) decoded.recycle() }
            } else {
                decoded
            }
            val file = File(albumArtDir, "${sha256(key)}.jpg")
            FileOutputStream(file).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 86, out)
            }
            scaled.recycle()
            file.absolutePath
        } catch (_: Exception) {
            runCatching { decoded.recycle() }
            null
        }
    }

    private fun friendlyAudioCodec(mime: String?): String? {
        val lower = mime?.lowercase().orEmpty()
        return when {
            lower.contains("mpeg") || lower.contains("mp3") -> "MP3"
            lower.contains("flac") -> "FLAC"
            lower.contains("mp4") || lower.contains("m4a") || lower.contains("aac") -> "AAC"
            lower.contains("opus") -> "Opus"
            lower.contains("ogg") || lower.contains("vorbis") -> "Vorbis"
            lower.contains("wav") -> "WAV"
            lower.contains("webm") -> "WebM Audio"
            !mime.isNullOrBlank() -> mime.substringAfter('/')
            else -> null
        }
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    private data class ExtractedAudio(
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val durationMs: Long = 0L,
        val bitrateBps: Int = 0,
        val sampleRateHz: Int = 0,
        val codec: String? = null,
        val albumArtPath: String? = null,
    )

    data class AddTracksResult(
        val addedCount: Int,
        val rejectedCount: Int,
        val firstTrack: MusicTrackEntity?,
    )

    companion object {
        private val AUDIO_EXTENSIONS = listOf(
            ".mp3", ".m4a", ".aac", ".flac", ".ogg", ".opus", ".wav", ".wma", ".amr", ".mid", ".midi", ".ape", ".alac",
        )
    }
}

object EmbeddedArtPolicy {
    private val UNSUPPORTED_EXTENSIONS = listOf(".wav", ".amr", ".mid", ".midi", ".wma")
    private val UNSUPPORTED_MIMES = listOf("wav", "midi", "amr", "x-ms-wma")

    fun shouldQueryRetrieverEmbeddedPicture(
        mimeType: String?,
        uriString: String,
        isMediaStoreOnApi29Plus: Boolean,
    ): Boolean {
        if (isMediaStoreOnApi29Plus) return false
        val lowerMime = mimeType?.lowercase().orEmpty()
        if (UNSUPPORTED_MIMES.any { lowerMime.contains(it) }) return false
        val lowerPath = uriString.substringBefore('?').substringBefore('#').lowercase()
        if (UNSUPPORTED_EXTENSIONS.any { lowerPath.endsWith(it) }) return false
        return true
    }
}

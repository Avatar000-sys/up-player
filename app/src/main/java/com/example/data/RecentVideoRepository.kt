package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

class RecentVideoRepository(
    private val context: Context,
    private val dao: RecentVideoDao,
) {
    private val thumbnailDir: File by lazy {
        File(context.filesDir, "thumbnails").apply { mkdirs() }
    }

    val recentVideos: Flow<List<RecentVideoEntity>> = dao.observeAll()

    suspend fun getByUri(uri: String): RecentVideoEntity? = dao.getByUri(uri)

    fun persistReadPermission(uri: Uri) {
        if (uri.scheme != "content") return
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: SecurityException) {
            // Some providers (e.g., temporary ACTION_VIEW intents) do not grant persistable access.
        } catch (_: IllegalArgumentException) {
            // Ignored when flag is unsupported by provider.
        }
    }

    suspend fun recordVideoOpened(uri: Uri): RecentVideoEntity = withContext(Dispatchers.IO) {
        val uriString = uri.toString()
        val existing = dao.getByUri(uriString)
        val metadata = queryBasicMetadata(uri)
        val extracted = extractMediaDetails(uri)
        val thumbPath = existing?.thumbnailPath?.takeIf { File(it).exists() }
            ?: generateThumbnail(uri, uriString)

        val resolvedName = metadata.displayName
            ?: existing?.displayName
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "Video"

        val entity = RecentVideoEntity(
            uri = uriString,
            displayName = resolvedName,
            durationMs = if (extracted.durationMs > 0L) extracted.durationMs else existing?.durationMs ?: 0L,
            positionMs = existing?.positionMs ?: 0L,
            thumbnailPath = thumbPath,
            lastPlayedAt = System.currentTimeMillis(),
            addedAt = existing?.addedAt ?: System.currentTimeMillis(),
            fileSizeBytes = metadata.sizeBytes ?: existing?.fileSizeBytes,
            width = if (extracted.width > 0) extracted.width else existing?.width ?: 0,
            height = if (extracted.height > 0) extracted.height else existing?.height ?: 0,
            mimeType = metadata.mimeType ?: existing?.mimeType,
            isFavorite = existing?.isFavorite ?: false,
            isWatchLater = existing?.isWatchLater ?: false,
            playCount = (existing?.playCount ?: 0) + 1,
            folderUri = existing?.folderUri,
        )
        dao.upsert(entity)
        entity
    }

    suspend fun addVideoToLibrary(uri: Uri): RecentVideoEntity = withContext(Dispatchers.IO) {
        persistReadPermission(uri)
        val uriString = uri.toString()
        val existing = dao.getByUri(uriString)
        val metadata = queryBasicMetadata(uri)
        val extracted = extractMediaDetails(uri)
        val thumbPath = existing?.thumbnailPath?.takeIf { File(it).exists() }
            ?: generateThumbnail(uri, uriString)
        val resolvedName = metadata.displayName
            ?: existing?.displayName
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "Video"
        val now = System.currentTimeMillis()
        val entity = RecentVideoEntity(
            uri = uriString,
            displayName = resolvedName,
            durationMs = if (extracted.durationMs > 0L) extracted.durationMs else existing?.durationMs ?: 0L,
            positionMs = existing?.positionMs ?: 0L,
            thumbnailPath = thumbPath,
            lastPlayedAt = existing?.lastPlayedAt ?: 0L,
            addedAt = existing?.addedAt ?: now,
            fileSizeBytes = metadata.sizeBytes ?: existing?.fileSizeBytes,
            width = if (extracted.width > 0) extracted.width else existing?.width ?: 0,
            height = if (extracted.height > 0) extracted.height else existing?.height ?: 0,
            mimeType = metadata.mimeType ?: existing?.mimeType,
            isFavorite = existing?.isFavorite ?: false,
            isWatchLater = existing?.isWatchLater ?: false,
            playCount = existing?.playCount ?: 0,
            folderUri = existing?.folderUri,
        )
        dao.upsert(entity)
        entity
    }

    suspend fun addMultipleVideos(uris: List<Uri>): List<RecentVideoEntity> = withContext(Dispatchers.IO) {
        val result = ArrayList<RecentVideoEntity>(uris.size)
        for (uri in uris) {
            runCatching { addVideoToLibrary(uri) }.getOrNull()?.let { result.add(it) }
        }
        result
    }

    suspend fun enrichMetadataIfMissing(uri: Uri) = withContext(Dispatchers.IO) {
        val uriString = uri.toString()
        val existing = dao.getByUri(uriString) ?: return@withContext
        val thumbExists = existing.thumbnailPath?.let { File(it).exists() } == true
        if (existing.durationMs > 0L && thumbExists) return@withContext
        val extracted = extractMediaDetails(uri)
        val thumb = if (thumbExists) existing.thumbnailPath else generateThumbnail(uri, uriString)
        val updated = existing.copy(
            durationMs = if (extracted.durationMs > 0L) extracted.durationMs else existing.durationMs,
            width = if (extracted.width > 0) extracted.width else existing.width,
            height = if (extracted.height > 0) extracted.height else existing.height,
            thumbnailPath = thumb ?: existing.thumbnailPath,
        )
        if (updated != existing) {
            dao.upsert(updated)
        }
    }

    suspend fun saveProgress(uri: String, positionMs: Long, durationMs: Long) {
        if (positionMs < 0L) return
        val existing = dao.getByUri(uri)
        val safePosition = if (durationMs > 0L) positionMs.coerceIn(0L, durationMs) else positionMs
        if (existing != null) {
            dao.updateProgress(
                uri = uri,
                positionMs = safePosition,
                durationMs = durationMs,
                timestamp = System.currentTimeMillis(),
            )
        } else {
            val parsed = Uri.parse(uri)
            val basic = withContext(Dispatchers.IO) { queryBasicMetadata(parsed) }
            dao.upsert(
                RecentVideoEntity(
                    uri = uri,
                    displayName = basic.displayName ?: parsed.lastPathSegment?.substringAfterLast('/') ?: "Video",
                    durationMs = durationMs.coerceAtLeast(0L),
                    positionMs = safePosition,
                    lastPlayedAt = System.currentTimeMillis(),
                    fileSizeBytes = basic.sizeBytes,
                    mimeType = basic.mimeType,
                )
            )
        }
    }

    suspend fun updateDimensions(uri: String, width: Int, height: Int, durationMs: Long) {
        val existing = dao.getByUri(uri) ?: return
        if (existing.width == width && existing.height == height && (durationMs <= 0L || existing.durationMs == durationMs)) {
            return
        }
        dao.upsert(
            existing.copy(
                width = if (width > 0) width else existing.width,
                height = if (height > 0) height else existing.height,
                durationMs = if (durationMs > 0L) durationMs else existing.durationMs,
            )
        )
    }

    suspend fun ensureThumbnail(uri: String) = withContext(Dispatchers.IO) {
        val existing = dao.getByUri(uri) ?: return@withContext
        if (existing.thumbnailPath != null && File(existing.thumbnailPath).exists()) return@withContext
        val path = generateThumbnail(Uri.parse(uri), uri) ?: return@withContext
        dao.upsert(existing.copy(thumbnailPath = path))
    }

    suspend fun setFavorite(uri: String, favorite: Boolean) {
        dao.setFavorite(uri = uri, favorite = favorite)
    }

    suspend fun setWatchLater(uri: String, watchLater: Boolean) {
        dao.setWatchLater(uri = uri, watchLater = watchLater)
    }

    suspend fun resetProgress(uri: String) {
        dao.setPositionMs(uri = uri, positionMs = 0L)
    }

    suspend fun markAsWatched(uri: String) {
        val existing = dao.getByUri(uri) ?: return
        if (existing.durationMs > 0L) {
            dao.setPositionMs(uri = uri, positionMs = existing.durationMs)
        }
    }

    suspend fun clearWatched(videos: List<RecentVideoEntity>): Int = withContext(Dispatchers.IO) {
        val watched = videos.filter { it.isFinished }
        if (watched.isEmpty()) return@withContext 0
        watched.forEach { video ->
            video.thumbnailPath?.let { path -> runCatching { File(path).delete() } }
        }
        dao.deleteByUris(watched.map { it.uri })
        watched.size
    }

    suspend fun removeRecent(uri: String) = withContext(Dispatchers.IO) {
        val existing = dao.getByUri(uri)
        existing?.thumbnailPath?.let { path ->
            runCatching { File(path).delete() }
        }
        dao.deleteByUri(uri)
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        runCatching {
            thumbnailDir.listFiles()?.forEach { it.delete() }
        }
        dao.clearAll()
    }

    suspend fun inspectAccess(uri: Uri): UriAccessResult = withContext(Dispatchers.IO) {
        when (uri.scheme) {
            "file" -> {
                val path = uri.path ?: return@withContext UriAccessResult.NotFound
                val file = File(path)
                when {
                    !file.exists() -> UriAccessResult.NotFound
                    !file.canRead() -> UriAccessResult.PermissionRevoked
                    else -> UriAccessResult.Ok
                }
            }
            "content" -> {
                try {
                    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use {
                        UriAccessResult.Ok
                    } ?: UriAccessResult.NotFound
                } catch (_: SecurityException) {
                    UriAccessResult.PermissionRevoked
                } catch (_: java.io.FileNotFoundException) {
                    UriAccessResult.NotFound
                } catch (_: IllegalArgumentException) {
                    UriAccessResult.NotFound
                } catch (_: Exception) {
                    UriAccessResult.Ok
                }
            }
            else -> UriAccessResult.Ok
        }
    }

    suspend fun readFileMetadata(uri: Uri): BasicMetadata = withContext(Dispatchers.IO) {
        queryBasicMetadata(uri)
    }

    private fun queryBasicMetadata(uri: Uri): BasicMetadata {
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
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            name = cursor.getString(nameIdx)
                        }
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            val rawSize = cursor.getLong(sizeIdx)
                            if (rawSize > 0L) size = rawSize
                        }
                    }
                }
            } else if (uri.scheme == "file") {
                val file = uri.path?.let(::File)
                name = file?.name
                size = file?.length()?.takeIf { it > 0L }
            }
            BasicMetadata(displayName = name, sizeBytes = size, mimeType = mimeType)
        } catch (_: Exception) {
            BasicMetadata(
                displayName = uri.lastPathSegment?.substringAfterLast('/'),
                sizeBytes = null,
                mimeType = null,
            )
        }
    }

    private fun extractMediaDetails(uri: Uri): ExtractedMediaDetails {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            ExtractedMediaDetails(durationMs = duration, width = width, height = height)
        } catch (_: Exception) {
            ExtractedMediaDetails()
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun generateThumbnail(uri: Uri, key: String): String? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val frameTimeUs = when {
                durationMs > 10_000L -> 3_000_000L
                durationMs > 2_000L -> (durationMs / 3L) * 1_000L
                else -> 0L
            }
            val rawFrame = retriever.getFrameAtTime(frameTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
                ?: return null

            val maxDim = 360
            val scaled = if (rawFrame.width > maxDim || rawFrame.height > maxDim) {
                val ratio = minOf(maxDim.toFloat() / rawFrame.width, maxDim.toFloat() / rawFrame.height)
                val targetW = (rawFrame.width * ratio).toInt().coerceAtLeast(1)
                val targetH = (rawFrame.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(rawFrame, targetW, targetH, true).also {
                    if (it !== rawFrame) rawFrame.recycle()
                }
            } else {
                rawFrame
            }

            val file = File(thumbnailDir, "${sha256(key)}.jpg")
            FileOutputStream(file).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
            scaled.recycle()
            file.absolutePath
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    data class BasicMetadata(
        val displayName: String?,
        val sizeBytes: Long?,
        val mimeType: String?,
    )

    private data class ExtractedMediaDetails(
        val durationMs: Long = 0L,
        val width: Int = 0,
        val height: Int = 0,
    )

    sealed class UriAccessResult {
        data object Ok : UriAccessResult()
        data object NotFound : UriAccessResult()
        data object PermissionRevoked : UriAccessResult()
    }
}

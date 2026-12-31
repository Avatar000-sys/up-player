package com.example.torrent

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

sealed interface AddTorrentResult {
    data class Started(val entity: TorrentDownloadEntity, val alreadyExists: Boolean = false) : AddTorrentResult
    data class Failed(val message: String) : AddTorrentResult
}

class TorrentRepository(
    private val context: Context,
    private val dao: TorrentDao,
) {
    private val json = Json { ignoreUnknownKeys = true }

    val downloads: Flow<List<TorrentDownloadEntity>> = dao.observeAll()

    suspend fun addTorrentLink(rawInput: String): AddTorrentResult = withContext(Dispatchers.IO) {
        when (val parsed = TorrentLinkParser.parse(rawInput)) {
            is TorrentSource.Invalid -> AddTorrentResult.Failed(parsed.reason)

            is TorrentSource.Magnet -> {
                val existing = dao.getByInfoHash(parsed.infoHash)
                    ?: dao.getBySourceUri(parsed.uri)
                if (existing != null) {
                    if (existing.parsedStatus == TorrentStatus.PAUSED || existing.parsedStatus == TorrentStatus.ERROR) {
                        TorrentDownloadService.sendCommand(
                            context,
                            TorrentDownloadService.ACTION_RESUME_TORRENT,
                            existing.id,
                        )
                    }
                    return@withContext AddTorrentResult.Started(existing, alreadyExists = true)
                }

                val folderName = TorrentLinkParser.sanitizeFileName(
                    parsed.displayName ?: "torrent_${parsed.infoHash.take(8)}",
                )
                val saveDir = createUniqueSaveDir(folderName)
                val entity = TorrentDownloadEntity(
                    title = parsed.displayName ?: "Torrent ${parsed.infoHash.take(8)}",
                    sourceUri = parsed.uri,
                    sourceType = TorrentSourceType.MAGNET.name,
                    infoHash = parsed.infoHash,
                    saveDirPath = saveDir.absolutePath,
                    status = TorrentStatus.QUEUED.name,
                )
                val id = dao.upsert(entity)
                val saved = entity.copy(id = id)
                TorrentDownloadService.sendCommand(
                    context,
                    TorrentDownloadService.ACTION_START_TORRENT,
                    id,
                )
                AddTorrentResult.Started(saved)
            }

            is TorrentSource.RemoteTorrentFile -> {
                val existing = dao.getBySourceUri(parsed.url)
                if (existing != null) {
                    if (existing.parsedStatus == TorrentStatus.PAUSED || existing.parsedStatus == TorrentStatus.ERROR) {
                        TorrentDownloadService.sendCommand(
                            context,
                            TorrentDownloadService.ACTION_RESUME_TORRENT,
                            existing.id,
                        )
                    }
                    return@withContext AddTorrentResult.Started(existing, alreadyExists = true)
                }

                val folderName = TorrentLinkParser.sanitizeFileName(
                    parsed.displayName ?: "torrent_${UUID.randomUUID().toString().take(8)}",
                )
                val saveDir = createUniqueSaveDir(folderName)
                val entity = TorrentDownloadEntity(
                    title = parsed.displayName ?: "Remote Torrent",
                    sourceUri = parsed.url,
                    sourceType = TorrentSourceType.REMOTE_URL.name,
                    infoHash = null,
                    saveDirPath = saveDir.absolutePath,
                    status = TorrentStatus.QUEUED.name,
                )
                val id = dao.upsert(entity)
                val saved = entity.copy(id = id)
                TorrentDownloadService.sendCommand(
                    context,
                    TorrentDownloadService.ACTION_START_TORRENT,
                    id,
                )
                AddTorrentResult.Started(saved)
            }
        }
    }

    suspend fun addLocalTorrentFile(uri: Uri): AddTorrentResult = withContext(Dispatchers.IO) {
        val uriString = uri.toString()
        val displayName = queryDisplayName(uri)
            ?.removeSuffix(".torrent")
            ?.removeSuffix(".TORRENT")
            ?.let { TorrentLinkParser.sanitizeFileName(it) }
            ?: "Local Torrent"

        // Copy the .torrent file into internal app storage so temporary SAF grants never expire.
        val localCopyDir = File(context.filesDir, "torrent_files").apply { mkdirs() }
        val localFile = File(localCopyDir, "${System.currentTimeMillis()}_${displayName}.torrent")
        val bytes = try {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext AddTorrentResult.Failed("Could not open the selected .torrent file.")
        } catch (t: Throwable) {
            return@withContext AddTorrentResult.Failed(
                t.message?.takeIf { it.isNotBlank() } ?: "Could not read the selected .torrent file."
            )
        }
        if (bytes.size > 10 * 1024 * 1024) {
            return@withContext AddTorrentResult.Failed("Torrent file exceeds 10 MB limit.")
        }
        if (!TorrentLinkParser.isValidTorrentPayload(bytes)) {
            return@withContext AddTorrentResult.Failed("Selected file is not a valid .torrent file.")
        }
        runCatching { localFile.writeBytes(bytes) }.onFailure {
            return@withContext AddTorrentResult.Failed("Could not save .torrent file locally.")
        }

        val saveDir = createUniqueSaveDir(displayName)
        val localUri = Uri.fromFile(localFile).toString()
        val existing = dao.getBySourceUri(localUri) ?: dao.getBySourceUri(uriString)
        if (existing != null) {
            return@withContext AddTorrentResult.Started(existing, alreadyExists = true)
        }

        val entity = TorrentDownloadEntity(
            title = displayName,
            sourceUri = localUri,
            sourceType = TorrentSourceType.LOCAL_FILE.name,
            infoHash = null,
            saveDirPath = saveDir.absolutePath,
            status = TorrentStatus.QUEUED.name,
        )
        val id = dao.upsert(entity)
        val saved = entity.copy(id = id)
        TorrentDownloadService.sendCommand(
            context,
            TorrentDownloadService.ACTION_START_TORRENT,
            id,
        )
        AddTorrentResult.Started(saved)
    }

    fun pause(id: Long) {
        TorrentDownloadService.sendCommand(context, TorrentDownloadService.ACTION_PAUSE_TORRENT, id)
    }

    fun resume(id: Long) {
        TorrentDownloadService.sendCommand(context, TorrentDownloadService.ACTION_RESUME_TORRENT, id)
    }

    fun retry(entity: TorrentDownloadEntity) {
        TorrentDownloadService.sendCommand(context, TorrentDownloadService.ACTION_START_TORRENT, entity.id)
    }

    fun remove(id: Long, deleteFiles: Boolean) {
        TorrentDownloadService.sendCommand(
            context,
            TorrentDownloadService.ACTION_REMOVE_TORRENT,
            id,
            deleteFiles = deleteFiles,
        )
    }

    fun decodeMediaFiles(entity: TorrentDownloadEntity): List<TorrentMediaFile> {
        val raw = entity.mediaFilesJson ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<TorrentMediaFile>>(raw)
        }.getOrDefault(emptyList())
    }

    private fun createUniqueSaveDir(folderName: String): File {
        val root = TorrentDownloadService.torrentRootDir(context)
        val suffix = System.currentTimeMillis().toString(36)
        val candidate = File(root, "${folderName}_$suffix")
        if (candidate.mkdirs() || candidate.isDirectory) {
            return candidate
        }
        val fallbackRoot = File(context.filesDir, "Torrents").apply { mkdirs() }
        return File(fallbackRoot, "${folderName}_$suffix").apply { mkdirs() }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        } catch (_: Exception) {
            null
        } ?: uri.lastPathSegment?.substringAfterLast('/')
    }
}

package com.example.data

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.ArrayDeque

data class FolderScanProgress(
    val isScanning: Boolean = false,
    val isEnriching: Boolean = false,
    val folderName: String = "",
    val filesFound: Int = 0,
    val audioFound: Int = 0,
    val videoFound: Int = 0,
    val skippedDuplicates: Int = 0,
    val skippedUnreadable: Int = 0,
    val enrichedCount: Int = 0,
    val totalToEnrich: Int = 0,
)

data class FolderScanSummary(
    val folderName: String,
    val addedAudio: Int,
    val addedVideo: Int,
    val skippedDuplicates: Int,
    val skippedUnreadable: Int,
    val wasCancelled: Boolean,
) {
    val totalAdded: Int
        get() = addedAudio + addedVideo
}

class FolderRepository(
    private val context: Context,
    private val folderDao: MediaFolderDao,
    private val musicDao: MusicTrackDao,
    private val videoDao: RecentVideoDao,
    private val musicRepository: MusicRepository,
    private val recentVideoRepository: RecentVideoRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val folders: Flow<List<MediaFolderEntity>> = folderDao.observeAll()

    private val _scanProgress = MutableStateFlow(FolderScanProgress())
    val scanProgress: StateFlow<FolderScanProgress> = _scanProgress.asStateFlow()

    private val _scanSummaries = MutableSharedFlow<FolderScanSummary>(extraBufferCapacity = 4)
    val scanSummaries: SharedFlow<FolderScanSummary> = _scanSummaries.asSharedFlow()

    private var activeScanJob: Job? = null
    private var activeEnrichJob: Job? = null

    fun observeFolderAudio(folderUri: String): Flow<List<MusicTrackEntity>> =
        musicDao.observeByFolder(folderUri)

    fun observeFolderVideos(folderUri: String): Flow<List<RecentVideoEntity>> =
        videoDao.observeByFolder(folderUri)

    fun cancelActiveScan() {
        activeScanJob?.cancel()
    }

    fun importFolder(treeUri: Uri) {
        persistTreePermission(treeUri)
        startScan(treeUri = treeUri, isRescan = false)
    }

    fun rescanFolder(treeUriString: String) {
        if (treeUriString == DEVICE_STORAGE_FOLDER_URI) {
            val status = DeviceMediaPermissions.currentStatus(context)
            if (status.anyGranted) {
                scanDeviceMedia(includeAudio = status.audioGranted, includeVideo = status.videoGranted)
            }
            return
        }
        val uri = Uri.parse(treeUriString)
        startScan(treeUri = uri, isRescan = true)
    }

    fun scanDeviceMedia(includeAudio: Boolean = true, includeVideo: Boolean = true) {
        if (!includeAudio && !includeVideo) return
        activeScanJob?.cancel()
        activeEnrichJob?.cancel()

        activeScanJob = scope.launch {
            val folderName = DEVICE_STORAGE_LABEL
            val now = System.currentTimeMillis()
            val existingFolder = folderDao.getByUri(DEVICE_STORAGE_FOLDER_URI)
            folderDao.upsert(
                MediaFolderEntity(
                    treeUri = DEVICE_STORAGE_FOLDER_URI,
                    displayName = existingFolder?.displayName ?: folderName,
                    audioCount = existingFolder?.audioCount ?: 0,
                    videoCount = existingFolder?.videoCount ?: 0,
                    lastScannedAt = now,
                    addedAt = existingFolder?.addedAt ?: now,
                )
            )

            _scanProgress.value = FolderScanProgress(
                isScanning = true,
                folderName = folderName,
            )

            val existingAudioUris = musicDao.getAllUris().toHashSet()
            val existingVideoUris = videoDao.getAllUris().toHashSet()
            val newAudioBatch = ArrayList<MusicTrackEntity>(100)
            val newVideoBatch = ArrayList<RecentVideoEntity>(100)
            val newAudioUrisToEnrich = ArrayList<Uri>(256)
            val newVideoUrisToEnrich = ArrayList<Uri>(256)

            var audioAdded = 0
            var videoAdded = 0
            var skippedDuplicates = 0
            var skippedUnreadable = 0
            var wasCancelled = false

            try {
                if (includeAudio) {
                    val audioResult = scanMediaStoreAudio(
                        existingAudioUris = existingAudioUris,
                        newAudioBatch = newAudioBatch,
                        newAudioUrisToEnrich = newAudioUrisToEnrich,
                        onProgress = { found ->
                            audioAdded = found
                            val total = audioAdded + videoAdded
                            if (total <= 20 || total % 10 == 0) {
                                _scanProgress.update {
                                    it.copy(
                                        filesFound = total,
                                        audioFound = audioAdded,
                                        videoFound = videoAdded,
                                        skippedDuplicates = skippedDuplicates,
                                        skippedUnreadable = skippedUnreadable,
                                    )
                                }
                            }
                        },
                        onDuplicate = { skippedDuplicates++ },
                        onUnreadable = { skippedUnreadable++ },
                    )
                    audioAdded = audioResult
                }

                if (includeVideo) {
                    val videoResult = scanMediaStoreVideo(
                        existingVideoUris = existingVideoUris,
                        newVideoBatch = newVideoBatch,
                        newVideoUrisToEnrich = newVideoUrisToEnrich,
                        onProgress = { found ->
                            videoAdded = found
                            val total = audioAdded + videoAdded
                            if (total <= 20 || total % 10 == 0) {
                                _scanProgress.update {
                                    it.copy(
                                        filesFound = total,
                                        audioFound = audioAdded,
                                        videoFound = videoAdded,
                                        skippedDuplicates = skippedDuplicates,
                                        skippedUnreadable = skippedUnreadable,
                                    )
                                }
                            }
                        },
                        onDuplicate = { skippedDuplicates++ },
                        onUnreadable = { skippedUnreadable++ },
                    )
                    videoAdded = videoResult
                }
            } catch (_: CancellationException) {
                wasCancelled = true
            } finally {
                if (newAudioBatch.isNotEmpty()) {
                    musicDao.insertIgnoreAll(newAudioBatch.toList())
                    newAudioBatch.clear()
                }
                if (newVideoBatch.isNotEmpty()) {
                    videoDao.insertIgnoreAll(newVideoBatch.toList())
                    newVideoBatch.clear()
                }

                val finalAudioCount = musicDao.countByFolder(DEVICE_STORAGE_FOLDER_URI)
                val finalVideoCount = videoDao.countByFolder(DEVICE_STORAGE_FOLDER_URI)
                folderDao.updateCounts(
                    treeUri = DEVICE_STORAGE_FOLDER_URI,
                    audioCount = finalAudioCount,
                    videoCount = finalVideoCount,
                    timestamp = System.currentTimeMillis(),
                )

                _scanProgress.value = FolderScanProgress(
                    isScanning = false,
                    folderName = folderName,
                    filesFound = audioAdded + videoAdded,
                    audioFound = audioAdded,
                    videoFound = videoAdded,
                    skippedDuplicates = skippedDuplicates,
                    skippedUnreadable = skippedUnreadable,
                )

                _scanSummaries.tryEmit(
                    FolderScanSummary(
                        folderName = folderName,
                        addedAudio = audioAdded,
                        addedVideo = videoAdded,
                        skippedDuplicates = skippedDuplicates,
                        skippedUnreadable = skippedUnreadable,
                        wasCancelled = wasCancelled,
                    )
                )
            }

            if (newAudioUrisToEnrich.isNotEmpty() || newVideoUrisToEnrich.isNotEmpty()) {
                launchEnrichmentPass(
                    folderName = folderName,
                    audioUris = newAudioUrisToEnrich,
                    videoUris = newVideoUrisToEnrich,
                )
            }
        }
    }

    private suspend fun scanMediaStoreAudio(
        existingAudioUris: MutableSet<String>,
        newAudioBatch: MutableList<MusicTrackEntity>,
        newAudioUrisToEnrich: MutableList<Uri>,
        onProgress: (Int) -> Unit,
        onDuplicate: () -> Unit,
        onUnreadable: () -> Unit,
    ): Int {
        var added = 0
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.DATE_MODIFIED)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.IS_MUSIC)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.IS_PENDING)
            }
        }.toTypedArray()

        val cursor = try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Audio.Media.DATE_MODIFIED} DESC",
            )
        } catch (_: SecurityException) {
            onUnreadable()
            null
        } catch (_: Exception) {
            onUnreadable()
            null
        } ?: return 0

        val now = System.currentTimeMillis()
        cursor.use { c ->
            val idIdx = c.getColumnIndex(MediaStore.Audio.Media._ID)
            val nameIdx = c.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
            val titleIdx = c.getColumnIndex(MediaStore.Audio.Media.TITLE)
            val artistIdx = c.getColumnIndex(MediaStore.Audio.Media.ARTIST)
            val albumIdx = c.getColumnIndex(MediaStore.Audio.Media.ALBUM)
            val durIdx = c.getColumnIndex(MediaStore.Audio.Media.DURATION)
            val sizeIdx = c.getColumnIndex(MediaStore.Audio.Media.SIZE)
            val modIdx = c.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
            val mimeIdx = c.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
            val musicIdx = c.getColumnIndex(MediaStore.Audio.Media.IS_MUSIC)
            val pendingIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                c.getColumnIndex(MediaStore.Audio.Media.IS_PENDING)
            } else {
                -1
            }

            while (c.moveToNext()) {
                currentCoroutineContext().ensureActive()
                val id = if (idIdx >= 0 && !c.isNull(idIdx)) c.getLong(idIdx) else continue
                val displayName = if (nameIdx >= 0 && !c.isNull(nameIdx)) c.getString(nameIdx) else ""
                val mime = if (mimeIdx >= 0 && !c.isNull(mimeIdx)) c.getString(mimeIdx) else ""
                val sizeBytes = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx) else null
                val durationMs = if (durIdx >= 0 && !c.isNull(durIdx)) c.getLong(durIdx).coerceAtLeast(0L) else 0L
                val isMusic = if (musicIdx >= 0 && !c.isNull(musicIdx)) c.getInt(musicIdx) != 0 else true
                val isPending = if (pendingIdx >= 0 && !c.isNull(pendingIdx)) c.getInt(pendingIdx) != 0 else false

                if (!DeviceMediaFilter.shouldIncludeAudio(displayName, mime, sizeBytes, durationMs, isMusic, isPending)) {
                    continue
                }

                val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                val uriStr = contentUri.toString()
                if (!existingAudioUris.add(uriStr)) {
                    onDuplicate()
                    continue
                }

                val rawTitle = if (titleIdx >= 0 && !c.isNull(titleIdx)) DeviceMediaFilter.cleanMetadataText(c.getString(titleIdx)) else null
                val title = rawTitle ?: MediaFileClassifier.stripExtension(displayName, "Audio")
                val artist = if (artistIdx >= 0 && !c.isNull(artistIdx)) DeviceMediaFilter.cleanMetadataText(c.getString(artistIdx)) else null
                val album = if (albumIdx >= 0 && !c.isNull(albumIdx)) DeviceMediaFilter.cleanMetadataText(c.getString(albumIdx)) else null
                val dateModSec = if (modIdx >= 0 && !c.isNull(modIdx)) c.getLong(modIdx) else 0L
                val addedAt = DeviceMediaFilter.normalizeMediaStoreTimestampMs(dateModSec, now)

                newAudioBatch.add(
                    MusicTrackEntity(
                        uri = uriStr,
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = durationMs,
                        positionMs = 0L,
                        lastPlayedAt = 0L,
                        addedAt = addedAt,
                        fileSizeBytes = sizeBytes?.takeIf { it > 0L },
                        mimeType = mime.ifBlank { null },
                        folderUri = DEVICE_STORAGE_FOLDER_URI,
                    )
                )
                newAudioUrisToEnrich.add(contentUri)
                added++
                onProgress(added)

                if (newAudioBatch.size >= FLUSH_BATCH_SIZE) {
                    musicDao.insertIgnoreAll(newAudioBatch.toList())
                    newAudioBatch.clear()
                }
            }
        }
        return added
    }

    private suspend fun scanMediaStoreVideo(
        existingVideoUris: MutableSet<String>,
        newVideoBatch: MutableList<RecentVideoEntity>,
        newVideoUrisToEnrich: MutableList<Uri>,
        onProgress: (Int) -> Unit,
        onDuplicate: () -> Unit,
        onUnreadable: () -> Unit,
    ): Int {
        var added = 0
        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.DATE_MODIFIED)
            add(MediaStore.Video.Media.MIME_TYPE)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.IS_PENDING)
            }
        }.toTypedArray()

        val cursor = try {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_MODIFIED} DESC",
            )
        } catch (_: SecurityException) {
            onUnreadable()
            null
        } catch (_: Exception) {
            onUnreadable()
            null
        } ?: return 0

        val now = System.currentTimeMillis()
        cursor.use { c ->
            val idIdx = c.getColumnIndex(MediaStore.Video.Media._ID)
            val nameIdx = c.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
            val durIdx = c.getColumnIndex(MediaStore.Video.Media.DURATION)
            val sizeIdx = c.getColumnIndex(MediaStore.Video.Media.SIZE)
            val modIdx = c.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
            val mimeIdx = c.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
            val widthIdx = c.getColumnIndex(MediaStore.Video.Media.WIDTH)
            val heightIdx = c.getColumnIndex(MediaStore.Video.Media.HEIGHT)
            val pendingIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                c.getColumnIndex(MediaStore.Video.Media.IS_PENDING)
            } else {
                -1
            }

            while (c.moveToNext()) {
                currentCoroutineContext().ensureActive()
                val id = if (idIdx >= 0 && !c.isNull(idIdx)) c.getLong(idIdx) else continue
                val displayName = if (nameIdx >= 0 && !c.isNull(nameIdx)) c.getString(nameIdx) else ""
                val mime = if (mimeIdx >= 0 && !c.isNull(mimeIdx)) c.getString(mimeIdx) else ""
                val sizeBytes = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx) else null
                val durationMs = if (durIdx >= 0 && !c.isNull(durIdx)) c.getLong(durIdx).coerceAtLeast(0L) else 0L
                val width = if (widthIdx >= 0 && !c.isNull(widthIdx)) c.getInt(widthIdx).coerceAtLeast(0) else 0
                val height = if (heightIdx >= 0 && !c.isNull(heightIdx)) c.getInt(heightIdx).coerceAtLeast(0) else 0
                val isPending = if (pendingIdx >= 0 && !c.isNull(pendingIdx)) c.getInt(pendingIdx) != 0 else false

                if (!DeviceMediaFilter.shouldIncludeVideo(displayName, mime, sizeBytes, isPending)) {
                    continue
                }

                val contentUri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                val uriStr = contentUri.toString()
                if (!existingVideoUris.add(uriStr)) {
                    onDuplicate()
                    continue
                }

                val dateModSec = if (modIdx >= 0 && !c.isNull(modIdx)) c.getLong(modIdx) else 0L
                val addedAt = DeviceMediaFilter.normalizeMediaStoreTimestampMs(dateModSec, now)

                newVideoBatch.add(
                    RecentVideoEntity(
                        uri = uriStr,
                        displayName = displayName.ifBlank { "Video" },
                        durationMs = durationMs,
                        positionMs = 0L,
                        lastPlayedAt = 0L,
                        addedAt = addedAt,
                        fileSizeBytes = sizeBytes?.takeIf { it > 0L },
                        width = width,
                        height = height,
                        mimeType = mime.ifBlank { null },
                        folderUri = DEVICE_STORAGE_FOLDER_URI,
                    )
                )
                newVideoUrisToEnrich.add(contentUri)
                added++
                onProgress(added)

                if (newVideoBatch.size >= FLUSH_BATCH_SIZE) {
                    videoDao.insertIgnoreAll(newVideoBatch.toList())
                    newVideoBatch.clear()
                }
            }
        }
        return added
    }

    suspend fun removeFolder(treeUriString: String) = withContext(Dispatchers.IO) {
        val audioItems = musicDao.getByFolder(treeUriString)
        audioItems.forEach { track ->
            track.albumArtPath?.let { path -> runCatching { File(path).delete() } }
        }
        val videoItems = videoDao.getByFolder(treeUriString)
        videoItems.forEach { video ->
            video.thumbnailPath?.let { path -> runCatching { File(path).delete() } }
        }
        musicDao.deleteByFolderUri(treeUriString)
        videoDao.deleteByFolderUri(treeUriString)
        folderDao.deleteByUri(treeUriString)

        if (treeUriString != DEVICE_STORAGE_FOLDER_URI) {
            runCatching {
                val treeUri = Uri.parse(treeUriString)
                context.contentResolver.releasePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
    }

    private fun persistTreePermission(treeUri: Uri) {
        if (treeUri.scheme != "content") return
        try {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: SecurityException) {
            // Provider does not support persistable tree permission.
        } catch (_: IllegalArgumentException) {
            // Ignored when flag is unsupported.
        }
    }

    private fun startScan(treeUri: Uri, isRescan: Boolean) {
        activeScanJob?.cancel()
        activeEnrichJob?.cancel()

        activeScanJob = scope.launch {
            val treeUriString = treeUri.toString()
            val folderName = resolveFolderName(treeUri)
            val now = System.currentTimeMillis()

            val existingFolder = folderDao.getByUri(treeUriString)
            folderDao.upsert(
                MediaFolderEntity(
                    treeUri = treeUriString,
                    displayName = existingFolder?.displayName ?: folderName,
                    audioCount = existingFolder?.audioCount ?: 0,
                    videoCount = existingFolder?.videoCount ?: 0,
                    lastScannedAt = now,
                    addedAt = existingFolder?.addedAt ?: now,
                )
            )

            _scanProgress.value = FolderScanProgress(
                isScanning = true,
                folderName = folderName,
            )

            val existingAudioUris = musicDao.getAllUris().toHashSet()
            val existingVideoUris = videoDao.getAllUris().toHashSet()
            val seenInScan = HashSet<String>(512)
            val newAudioBatch = ArrayList<MusicTrackEntity>(100)
            val newVideoBatch = ArrayList<RecentVideoEntity>(100)
            val newAudioUrisToEnrich = ArrayList<Uri>(256)
            val newVideoUrisToEnrich = ArrayList<Uri>(256)

            var audioAdded = 0
            var videoAdded = 0
            var skippedDuplicates = 0
            var skippedUnreadable = 0
            var wasCancelled = false

            try {
                val rootDocId = try {
                    DocumentsContract.getTreeDocumentId(treeUri)
                } catch (_: Exception) {
                    null
                }
                if (rootDocId == null) {
                    skippedUnreadable++
                } else {
                    val queue = ArrayDeque<String>()
                    val visitedDirs = HashSet<String>()
                    queue.add(rootDocId)
                    visitedDirs.add(rootDocId)

                    val projection = arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                        DocumentsContract.Document.COLUMN_SIZE,
                        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                    )

                    while (queue.isNotEmpty()) {
                        currentCoroutineContext().ensureActive()
                        val currentDocId = queue.removeFirst()
                        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, currentDocId)

                        val cursor = try {
                            context.contentResolver.query(childrenUri, projection, null, null, null)
                        } catch (_: SecurityException) {
                            skippedUnreadable++
                            null
                        } catch (_: IllegalArgumentException) {
                            skippedUnreadable++
                            null
                        } catch (_: Exception) {
                            skippedUnreadable++
                            null
                        } ?: continue

                        cursor.use { c ->
                            val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                            val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                            val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                            val sizeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                            val modIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                            while (c.moveToNext()) {
                                currentCoroutineContext().ensureActive()
                                val docId = if (idIdx >= 0 && !c.isNull(idIdx)) c.getString(idIdx) else continue
                                val name = if (nameIdx >= 0 && !c.isNull(nameIdx)) c.getString(nameIdx) else ""
                                val mime = if (mimeIdx >= 0 && !c.isNull(mimeIdx)) c.getString(mimeIdx) else ""

                                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                                    if (visitedDirs.add(docId)) {
                                        queue.add(docId)
                                    }
                                    continue
                                }

                                val kind = MediaFileClassifier.classify(name, mime) ?: continue
                                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                                val docUriStr = docUri.toString()

                                if (!seenInScan.add(docUriStr)) {
                                    skippedDuplicates++
                                    continue
                                }

                                val isKnown = when (kind) {
                                    MediaFileClassifier.MediaKind.AUDIO -> docUriStr in existingAudioUris
                                    MediaFileClassifier.MediaKind.VIDEO -> docUriStr in existingVideoUris
                                }
                                if (isKnown) {
                                    if (!isRescan) {
                                        skippedDuplicates++
                                    }
                                    continue
                                }

                                val sizeBytes = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) {
                                    c.getLong(sizeIdx).takeIf { it > 0L }
                                } else {
                                    null
                                }
                                val lastModified = if (modIdx >= 0 && !c.isNull(modIdx)) {
                                    c.getLong(modIdx).takeIf { it > 0L } ?: System.currentTimeMillis()
                                } else {
                                    System.currentTimeMillis()
                                }

                                // Skip unreadable zero-byte or inaccessible files quickly
                                if (sizeBytes == 0L || !isReadable(docUri)) {
                                    skippedUnreadable++
                                    continue
                                }

                                when (kind) {
                                    MediaFileClassifier.MediaKind.AUDIO -> {
                                        existingAudioUris.add(docUriStr)
                                        val title = MediaFileClassifier.stripExtension(name, "Audio")
                                        newAudioBatch.add(
                                            MusicTrackEntity(
                                                uri = docUriStr,
                                                title = title,
                                                durationMs = 0L,
                                                positionMs = 0L,
                                                lastPlayedAt = 0L,
                                                addedAt = lastModified,
                                                fileSizeBytes = sizeBytes,
                                                mimeType = mime.ifBlank { null },
                                                folderUri = treeUriString,
                                            )
                                        )
                                        newAudioUrisToEnrich.add(docUri)
                                        audioAdded++
                                        if (newAudioBatch.size >= FLUSH_BATCH_SIZE) {
                                            musicDao.insertIgnoreAll(newAudioBatch.toList())
                                            newAudioBatch.clear()
                                        }
                                    }
                                    MediaFileClassifier.MediaKind.VIDEO -> {
                                        existingVideoUris.add(docUriStr)
                                        val displayName = name.ifBlank { "Video" }
                                        newVideoBatch.add(
                                            RecentVideoEntity(
                                                uri = docUriStr,
                                                displayName = displayName,
                                                durationMs = 0L,
                                                positionMs = 0L,
                                                lastPlayedAt = 0L,
                                                addedAt = lastModified,
                                                fileSizeBytes = sizeBytes,
                                                mimeType = mime.ifBlank { null },
                                                folderUri = treeUriString,
                                            )
                                        )
                                        newVideoUrisToEnrich.add(docUri)
                                        videoAdded++
                                        if (newVideoBatch.size >= FLUSH_BATCH_SIZE) {
                                            videoDao.insertIgnoreAll(newVideoBatch.toList())
                                            newVideoBatch.clear()
                                        }
                                    }
                                }

                                val totalFound = audioAdded + videoAdded
                                if (totalFound <= 20 || totalFound % 10 == 0) {
                                    _scanProgress.update {
                                        it.copy(
                                            filesFound = totalFound,
                                            audioFound = audioAdded,
                                            videoFound = videoAdded,
                                            skippedDuplicates = skippedDuplicates,
                                            skippedUnreadable = skippedUnreadable,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (_: CancellationException) {
                wasCancelled = true
            } finally {
                if (newAudioBatch.isNotEmpty()) {
                    musicDao.insertIgnoreAll(newAudioBatch.toList())
                    newAudioBatch.clear()
                }
                if (newVideoBatch.isNotEmpty()) {
                    videoDao.insertIgnoreAll(newVideoBatch.toList())
                    newVideoBatch.clear()
                }

                val finalAudioCount = musicDao.countByFolder(treeUriString)
                val finalVideoCount = videoDao.countByFolder(treeUriString)
                folderDao.updateCounts(
                    treeUri = treeUriString,
                    audioCount = finalAudioCount,
                    videoCount = finalVideoCount,
                    timestamp = System.currentTimeMillis(),
                )

                _scanProgress.value = FolderScanProgress(
                    isScanning = false,
                    folderName = folderName,
                    filesFound = audioAdded + videoAdded,
                    audioFound = audioAdded,
                    videoFound = videoAdded,
                    skippedDuplicates = skippedDuplicates,
                    skippedUnreadable = skippedUnreadable,
                )

                _scanSummaries.tryEmit(
                    FolderScanSummary(
                        folderName = folderName,
                        addedAudio = audioAdded,
                        addedVideo = videoAdded,
                        skippedDuplicates = skippedDuplicates,
                        skippedUnreadable = skippedUnreadable,
                        wasCancelled = wasCancelled,
                    )
                )
            }

            if (newAudioUrisToEnrich.isNotEmpty() || newVideoUrisToEnrich.isNotEmpty()) {
                launchEnrichmentPass(
                    folderName = folderName,
                    audioUris = newAudioUrisToEnrich,
                    videoUris = newVideoUrisToEnrich,
                )
            }
        }
    }

    private fun launchEnrichmentPass(
        folderName: String,
        audioUris: List<Uri>,
        videoUris: List<Uri>,
    ) {
        activeEnrichJob?.cancel()
        activeEnrichJob = scope.launch {
            val total = audioUris.size + videoUris.size
            var done = 0
            _scanProgress.update {
                it.copy(
                    isEnriching = true,
                    folderName = folderName,
                    enrichedCount = 0,
                    totalToEnrich = total,
                )
            }
            try {
                for (uri in audioUris) {
                    currentCoroutineContext().ensureActive()
                    runCatching { musicRepository.enrichMetadataIfMissing(uri) }
                    done++
                    if (done % 5 == 0 || done == total) {
                        _scanProgress.update {
                            it.copy(enrichedCount = done, totalToEnrich = total)
                        }
                    }
                }
                for (uri in videoUris) {
                    currentCoroutineContext().ensureActive()
                    runCatching { recentVideoRepository.enrichMetadataIfMissing(uri) }
                    done++
                    if (done % 5 == 0 || done == total) {
                        _scanProgress.update {
                            it.copy(enrichedCount = done, totalToEnrich = total)
                        }
                    }
                }
            } finally {
                _scanProgress.update {
                    it.copy(isEnriching = false, enrichedCount = 0, totalToEnrich = 0)
                }
            }
        }
    }

    private fun isReadable(uri: Uri): Boolean {
        return try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        } catch (_: Exception) {
            false
        }
    }

    private fun resolveFolderName(treeUri: Uri): String {
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            var name: String? = null
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) {
                    name = cursor.getString(0)?.takeIf { it.isNotBlank() }
                }
            }
            name ?: docId.substringAfterLast(':').substringAfterLast('/').ifBlank { "Folder" }
        } catch (_: Exception) {
            treeUri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/')?.ifBlank { "Folder" }
                ?: "Folder"
        }
    }

    companion object {
        const val DEVICE_STORAGE_FOLDER_URI = "mediastore://device"
        private const val DEVICE_STORAGE_LABEL = "Device Storage"
        private const val FLUSH_BATCH_SIZE = 60
    }
}

package com.example.torrent

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.MarqueeApp
import com.example.R
import com.example.data.MediaFileClassifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.libtorrent4j.AddTorrentParams
import org.libtorrent4j.AlertListener
import org.libtorrent4j.SessionManager
import org.libtorrent4j.SessionParams
import org.libtorrent4j.SettingsPack
import org.libtorrent4j.TorrentFlags
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.TorrentInfo
import org.libtorrent4j.TorrentStatus as LtTorrentStatus
import org.libtorrent4j.alerts.AddTorrentAlert
import org.libtorrent4j.alerts.Alert
import org.libtorrent4j.alerts.AlertType
import org.libtorrent4j.alerts.MetadataReceivedAlert
import org.libtorrent4j.alerts.TorrentErrorAlert
import org.libtorrent4j.alerts.TorrentFinishedAlert
import org.libtorrent4j.swig.settings_pack
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

class TorrentDownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessionMutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    private var sessionManager: SessionManager? = null
    private var nativeInitError: String? = null
    private var pollJob: Job? = null

    private val handlesById = ConcurrentHashMap<Long, TorrentHandle>()
    private val idByInfoHash = ConcurrentHashMap<String, Long>()
    private val completedIds = ConcurrentHashMap.newKeySet<Long>()

    private val appContainer by lazy { (application as MarqueeApp).container }
    private val notificationManager by lazy {
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: return START_NOT_STICKY
        val torrentId = intent.getLongExtra(EXTRA_TORRENT_ID, -1L)

        startForegroundSafely(
            buildNotification(
                title = getString(R.string.torrent_notif_title),
                text = getString(R.string.torrent_notif_preparing),
                progressPercent = -1,
                indeterminate = true,
                activeId = torrentId.takeIf { it > 0L },
                isPaused = false,
            )
        )

        serviceScope.launch {
            when (action) {
                ACTION_START_TORRENT -> if (torrentId > 0L) handleStartTorrent(torrentId)
                ACTION_PAUSE_TORRENT -> if (torrentId > 0L) handlePauseTorrent(torrentId)
                ACTION_RESUME_TORRENT -> if (torrentId > 0L) handleResumeTorrent(torrentId)
                ACTION_REMOVE_TORRENT -> if (torrentId > 0L) {
                    val deleteFiles = intent.getBooleanExtra(EXTRA_DELETE_FILES, false)
                    handleRemoveTorrent(torrentId, deleteFiles)
                }
            }
            ensurePollingLoop()
            maybeStopIfIdle()
        }

        return START_NOT_STICKY
    }

    private suspend fun ensureSession(): SessionManager? = sessionMutex.withLock {
        sessionManager?.let { if (it.isRunning) return@withLock it }
        if (nativeInitError != null) return@withLock null
        return@withLock try {
            val pack = SettingsPack()
            pack.setBoolean(settings_pack.bool_types.enable_dht.swigValue(), true)
            pack.setBoolean(settings_pack.bool_types.enable_lsd.swigValue(), true)
            pack.setBoolean(settings_pack.bool_types.enable_upnp.swigValue(), true)
            pack.setBoolean(settings_pack.bool_types.enable_natpmp.swigValue(), true)
            pack.setString(
                settings_pack.string_types.dht_bootstrap_nodes.swigValue(),
                DEFAULT_DHT_ROUTERS,
            )
            pack.setInteger(settings_pack.int_types.alert_queue_size.swigValue(), 2000)

            val manager = SessionManager()
            manager.addListener(createAlertListener())
            manager.start(SessionParams(pack))
            sessionManager = manager
            manager
        } catch (t: Throwable) {
            nativeInitError = t.message?.takeIf { it.isNotBlank() }
                ?: "Torrent engine unavailable on this device."
            null
        }
    }

    private fun createAlertListener(): AlertListener = object : AlertListener {
        override fun types(): IntArray = intArrayOf(
            AlertType.ADD_TORRENT.swig(),
            AlertType.METADATA_RECEIVED.swig(),
            AlertType.TORRENT_FINISHED.swig(),
            AlertType.TORRENT_ERROR.swig(),
        )

        override fun alert(alert: Alert<*>?) {
            when (alert) {
                is AddTorrentAlert -> {
                    val handle = alert.handle()
                    if (handle != null && handle.isValid) {
                        val hash = handle.infoHash()?.toHex()?.lowercase()
                        val id = hash?.let { idByInfoHash[it] }
                        if (id != null) {
                            handlesById[id] = handle
                        }
                    }
                }
                is MetadataReceivedAlert -> {
                    val handle = alert.handle()
                    if (handle != null && handle.isValid) {
                        val hash = handle.infoHash()?.toHex()?.lowercase()
                        val id = hash?.let { idByInfoHash[it] }
                        if (id != null) {
                            handlesById[id] = handle
                            serviceScope.launch { updateFromHandle(id, handle) }
                        }
                    }
                }
                is TorrentFinishedAlert -> {
                    val handle = alert.handle()
                    if (handle != null && handle.isValid) {
                        val hash = handle.infoHash()?.toHex()?.lowercase()
                        val id = hash?.let { idByInfoHash[it] }
                        if (id != null) {
                            serviceScope.launch { handleCompleted(id, handle) }
                        }
                    }
                }
                is TorrentErrorAlert -> {
                    val handle = alert.handle()
                    val hash = if (handle != null && handle.isValid) handle.infoHash()?.toHex()?.lowercase() else null
                    val id = hash?.let { idByInfoHash[it] }
                    if (id != null) {
                        val msg = alert.error()?.getMessage()?.takeIf { it.isNotBlank() }
                            ?: "Download error occurred."
                        serviceScope.launch { markError(id, msg) }
                    }
                }
            }
        }
    }

    private suspend fun handleStartTorrent(id: Long) {
        val entity = appContainer.torrentDao.getById(id) ?: return
        if (handlesById[id]?.isValid == true) {
            handlesById[id]?.resume()
            return
        }

        val session = ensureSession()
        if (session == null) {
            markError(id, nativeInitError ?: "Torrent engine unavailable on this device.")
            return
        }

        val saveDir = File(entity.saveDirPath).apply { mkdirs() }
        val dao = appContainer.torrentDao

        when (entity.parsedSourceType) {
            TorrentSourceType.MAGNET -> {
                dao.upsert(
                    entity.copy(
                        status = TorrentStatus.FETCHING_METADATA.name,
                        errorMessage = null,
                        updatedAt = System.currentTimeMillis(),
                    )
                )
                try {
                    val params = AddTorrentParams.parseMagnetUri(entity.sourceUri)
                    params.setSavePath(saveDir.absolutePath)
                    val clearedFlags = params.getFlags()
                        .and_(TorrentFlags.PAUSED.inv())
                        .or_(TorrentFlags.AUTO_MANAGED)
                    params.setFlags(clearedFlags)
                    val hashHex = entity.infoHash?.lowercase()
                        ?: params.getInfoHashes()?.getBest()?.toHex()?.lowercase()
                    if (!hashHex.isNullOrBlank()) {
                        idByInfoHash[hashHex] = id
                    }
                    val ec = org.libtorrent4j.swig.error_code()
                    val swigHandle = session.swig().add_torrent(params.swig(), ec)
                    if (ec.value() != 0) {
                        markError(id, ec.message()?.takeIf { it.isNotBlank() } ?: "Could not start magnet torrent.")
                        return
                    }
                    val wrapped = TorrentHandle(swigHandle)
                    if (wrapped.isValid) {
                        handlesById[id] = wrapped
                        val liveHash = wrapped.infoHash()?.toHex()?.lowercase()
                        if (!liveHash.isNullOrBlank()) {
                            idByInfoHash[liveHash] = id
                        }
                        updateFromHandle(id, wrapped)
                    } else {
                        markError(id, "Could not start magnet torrent.")
                    }
                } catch (t: Throwable) {
                    markError(id, t.message?.takeIf { it.isNotBlank() } ?: "Invalid magnet link.")
                }
            }

            TorrentSourceType.REMOTE_URL -> {
                dao.upsert(
                    entity.copy(
                        status = TorrentStatus.FETCHING_METADATA.name,
                        errorMessage = null,
                        updatedAt = System.currentTimeMillis(),
                    )
                )
                val bytes = try {
                    fetchRemoteTorrentBytes(entity.sourceUri)
                } catch (t: Throwable) {
                    markError(id, t.message?.takeIf { it.isNotBlank() } ?: "Could not fetch .torrent file.")
                    return
                }
                if (!TorrentLinkParser.isValidTorrentPayload(bytes)) {
                    markError(id, "Downloaded file is not a valid .torrent file.")
                    return
                }
                startFromTorrentBytes(id, entity, bytes, saveDir, session)
            }

            TorrentSourceType.LOCAL_FILE -> {
                dao.upsert(
                    entity.copy(
                        status = TorrentStatus.FETCHING_METADATA.name,
                        errorMessage = null,
                        updatedAt = System.currentTimeMillis(),
                    )
                )
                val bytes = try {
                    readLocalTorrentBytes(entity.sourceUri)
                } catch (t: Throwable) {
                    markError(id, t.message?.takeIf { it.isNotBlank() } ?: "Could not read .torrent file.")
                    return
                }
                if (!TorrentLinkParser.isValidTorrentPayload(bytes)) {
                    markError(id, "Selected file is not a valid .torrent file.")
                    return
                }
                startFromTorrentBytes(id, entity, bytes, saveDir, session)
            }
        }
    }

    private suspend fun startFromTorrentBytes(
        id: Long,
        entity: TorrentDownloadEntity,
        bytes: ByteArray,
        saveDir: File,
        session: SessionManager,
    ) {
        try {
            val torrentInfo = TorrentInfo.bdecode(bytes)
            val hashHex = torrentInfo.infoHash()?.toHex()?.lowercase()
            if (!hashHex.isNullOrBlank()) {
                idByInfoHash[hashHex] = id
            }
            val torrentName = torrentInfo.name()?.takeIf { it.isNotBlank() } ?: entity.title
            appContainer.torrentDao.upsert(
                entity.copy(
                    title = torrentName,
                    infoHash = hashHex ?: entity.infoHash,
                    totalBytes = torrentInfo.totalSize().coerceAtLeast(0L),
                    status = TorrentStatus.DOWNLOADING.name,
                    errorMessage = null,
                    updatedAt = System.currentTimeMillis(),
                )
            )
            session.download(torrentInfo, saveDir)
            val sha1 = torrentInfo.infoHash()
            val handle = if (sha1 != null) session.find(sha1) else null
            if (handle != null && handle.isValid) {
                handlesById[id] = handle
                updateFromHandle(id, handle)
            }
        } catch (t: Throwable) {
            markError(id, t.message?.takeIf { it.isNotBlank() } ?: "Failed to parse .torrent file.")
        }
    }

    private suspend fun handlePauseTorrent(id: Long) {
        handlesById[id]?.let { handle ->
            if (handle.isValid) {
                handle.unsetFlags(TorrentFlags.AUTO_MANAGED)
                handle.pause()
            }
        }
        val entity = appContainer.torrentDao.getById(id) ?: return
        if (entity.parsedStatus != TorrentStatus.COMPLETED) {
            appContainer.torrentDao.upsert(
                entity.copy(
                    status = TorrentStatus.PAUSED.name,
                    downloadSpeedBps = 0L,
                    uploadSpeedBps = 0L,
                    updatedAt = System.currentTimeMillis(),
                )
            )
        }
    }

    private suspend fun handleResumeTorrent(id: Long) {
        val handle = handlesById[id]
        if (handle != null && handle.isValid) {
            handle.setFlags(TorrentFlags.AUTO_MANAGED)
            handle.resume()
            updateFromHandle(id, handle)
        } else {
            handleStartTorrent(id)
        }
    }

    private suspend fun handleRemoveTorrent(id: Long, deleteFiles: Boolean) {
        val entity = appContainer.torrentDao.getById(id)
        val handle = handlesById.remove(id)
        entity?.infoHash?.lowercase()?.let { idByInfoHash.remove(it) }
        completedIds.remove(id)

        if (handle != null && handle.isValid) {
            runCatching {
                sessionManager?.remove(handle)
            }
        }
        if (deleteFiles && entity != null) {
            runCatching {
                val baseDir = torrentRootDir(applicationContext)
                val targetDir = File(entity.saveDirPath)
                if (TorrentLinkParser.isPathWithinDirectory(baseDir, targetDir)) {
                    targetDir.deleteRecursively()
                }
            }
        }
        appContainer.torrentDao.deleteById(id)
    }

    private fun ensurePollingLoop() {
        if (pollJob?.isActive == true) return
        pollJob = serviceScope.launch {
            while (isActive) {
                var activeCount = 0
                var notificationEntity: TorrentDownloadEntity? = null

                for ((id, handle) in handlesById.entries.toList()) {
                    if (!handle.isValid) {
                        handlesById.remove(id)
                        continue
                    }
                    val updated = updateFromHandle(id, handle)
                    if (updated != null && updated.parsedStatus.isActive) {
                        activeCount++
                        if (notificationEntity == null) notificationEntity = updated
                    }
                }

                notificationEntity?.let { active ->
                    val pct = (active.progress * 100f).toInt().coerceIn(0, 100)
                    val text = when (active.parsedStatus) {
                        TorrentStatus.FETCHING_METADATA -> getString(R.string.torrent_status_metadata)
                        TorrentStatus.DOWNLOADING -> {
                            val speed = TorrentLinkParser.formatSpeed(active.downloadSpeedBps)
                            val eta = TorrentLinkParser.formatEta(active.remainingBytes, active.downloadSpeedBps)
                            "$pct% · $speed · ${active.peers} peers · ETA $eta"
                        }
                        else -> active.parsedStatus.name
                    }
                    notificationManager.notify(
                        NOTIFICATION_ID,
                        buildNotification(
                            title = active.title,
                            text = text,
                            progressPercent = pct,
                            indeterminate = active.parsedStatus == TorrentStatus.FETCHING_METADATA,
                            activeId = active.id,
                            isPaused = false,
                        ),
                    )
                }

                if (activeCount == 0 && handlesById.none { it.value.isValid && !completedIds.contains(it.key) }) {
                    maybeStopIfIdle()
                    break
                }

                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private suspend fun updateFromHandle(id: Long, handle: TorrentHandle): TorrentDownloadEntity? {
        val entity = appContainer.torrentDao.getById(id) ?: return null
        val ltStatus = try {
            handle.status()
        } catch (_: Throwable) {
            return entity
        }
        val state = ltStatus.state()
        val isPaused = ltStatus.flags().and_(TorrentFlags.PAUSED).non_zero()

        val progress = ltStatus.progress().coerceIn(0f, 1f)
        val totalWanted = ltStatus.totalWanted().coerceAtLeast(0L)
        val totalDone = ltStatus.totalWantedDone().coerceAtLeast(0L)
        val downRate = if (isPaused) 0L else ltStatus.downloadPayloadRate().toLong().coerceAtLeast(0L)
        val upRate = if (isPaused) 0L else ltStatus.uploadPayloadRate().toLong().coerceAtLeast(0L)
        val name = try {
            handle.getName()?.takeIf { it.isNotBlank() } ?: entity.title
        } catch (_: Throwable) {
            entity.title
        }

        val mappedStatus = when {
            ltStatus.isFinished || ltStatus.isSeeding || progress >= 0.9999f && totalWanted > 0L ->
                TorrentStatus.COMPLETED
            isPaused -> TorrentStatus.PAUSED
            !ltStatus.hasMetadata() || state == LtTorrentStatus.State.CHECKING_FILES ||
                state == LtTorrentStatus.State.CHECKING_RESUME_DATA ->
                TorrentStatus.FETCHING_METADATA
            else -> TorrentStatus.DOWNLOADING
        }

        if (mappedStatus == TorrentStatus.COMPLETED) {
            if (completedIds.add(id)) {
                handleCompleted(id, handle)
            }
            return appContainer.torrentDao.getById(id)
        }

        val updated = entity.copy(
            title = name,
            infoHash = handle.infoHash()?.toHex()?.lowercase() ?: entity.infoHash,
            status = mappedStatus.name,
            progress = progress,
            downloadedBytes = totalDone,
            totalBytes = totalWanted.takeIf { it > 0L } ?: entity.totalBytes,
            downloadSpeedBps = downRate,
            uploadSpeedBps = upRate,
            peers = ltStatus.numPeers().coerceAtLeast(0),
            seeds = ltStatus.numSeeds().coerceAtLeast(0),
            errorMessage = null,
            updatedAt = System.currentTimeMillis(),
        )
        appContainer.torrentDao.upsert(updated)
        return updated
    }

    private suspend fun handleCompleted(id: Long, handle: TorrentHandle) {
        completedIds.add(id)
        // Pause seeding immediately after download completes to conserve battery and mobile data.
        runCatching {
            handle.unsetFlags(TorrentFlags.AUTO_MANAGED)
            handle.pause()
        }

        val entity = appContainer.torrentDao.getById(id) ?: return
        val saveDir = File(entity.saveDirPath)
        val mediaFiles = collectCompletedMediaFiles(saveDir)

        // Register downloaded video/audio files into the app's Videos and Music libraries.
        for (media in mediaFiles) {
            val file = File(media.absolutePath)
            if (!file.exists()) continue
            val uri = Uri.fromFile(file)
            runCatching {
                if (media.isAudio) {
                    appContainer.musicRepository.addOrUpdateTrack(uri)
                } else {
                    appContainer.recentVideoRepository.addVideoToLibrary(uri)
                }
            }
        }

        val mediaJson = if (mediaFiles.isNotEmpty()) {
            runCatching { json.encodeToString(mediaFiles) }.getOrNull()
        } else {
            entity.mediaFilesJson
        }

        val totalSize = mediaFiles.sumOf { it.sizeBytes }
            .takeIf { it > 0L }
            ?: entity.totalBytes.takeIf { it > 0L }
            ?: entity.downloadedBytes

        val finishedName = runCatching { handle.getName() }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: entity.title

        appContainer.torrentDao.upsert(
            entity.copy(
                title = finishedName,
                status = TorrentStatus.COMPLETED.name,
                progress = 1f,
                downloadedBytes = totalSize,
                totalBytes = totalSize,
                downloadSpeedBps = 0L,
                uploadSpeedBps = 0L,
                peers = 0,
                seeds = 0,
                mediaFilesJson = mediaJson,
                errorMessage = null,
                updatedAt = System.currentTimeMillis(),
            )
        )

        notificationManager.notify(
            NOTIFICATION_ID + (id.toInt() and 0x3FF) + 1,
            buildNotification(
                title = getString(R.string.torrent_notif_complete_title),
                text = finishedName,
                progressPercent = 100,
                indeterminate = false,
                activeId = null,
                isPaused = false,
                autoCancel = true,
            ),
        )
    }

    private fun collectCompletedMediaFiles(saveDir: File): List<TorrentMediaFile> {
        if (!saveDir.exists() || !saveDir.isDirectory) return emptyList()
        val results = mutableListOf<TorrentMediaFile>()
        saveDir.walkTopDown()
            .onEnter { dir -> TorrentLinkParser.isPathWithinDirectory(saveDir, dir) }
            .filter { it.isFile && it.length() > 0L }
            .forEach { file ->
                if (!TorrentLinkParser.isPathWithinDirectory(saveDir, file)) return@forEach
                val kind = MediaFileClassifier.classify(file.name, null) ?: return@forEach
                results.add(
                    TorrentMediaFile(
                        absolutePath = file.absolutePath,
                        displayName = file.name,
                        sizeBytes = file.length(),
                        isAudio = kind == MediaFileClassifier.MediaKind.AUDIO,
                    )
                )
            }
        return results.sortedByDescending { it.sizeBytes }
    }

    private suspend fun markError(id: Long, message: String) {
        val entity = appContainer.torrentDao.getById(id) ?: return
        appContainer.torrentDao.upsert(
            entity.copy(
                status = TorrentStatus.ERROR.name,
                downloadSpeedBps = 0L,
                uploadSpeedBps = 0L,
                errorMessage = message,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    private suspend fun maybeStopIfIdle() {
        val hasActive = handlesById.entries.any { (id, handle) ->
            handle.isValid && !completedIds.contains(id) &&
                runCatching {
                    val st = handle.status()
                    val paused = st.flags().and_(TorrentFlags.PAUSED).non_zero()
                    !paused && !st.isFinished && !st.isSeeding
                }.getOrDefault(false)
        }
        if (!hasActive) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun fetchRemoteTorrentBytes(startUrl: String): ByteArray {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            if (!TorrentLinkParser.isAllowedRemoteScheme(currentUrl)) {
                throw IllegalArgumentException("Blocked redirect to unsupported URL scheme.")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = HTTP_TIMEOUT_MS
                readTimeout = HTTP_TIMEOUT_MS
                setRequestProperty("User-Agent", "P.U-Player/1.0")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                        ?: throw IllegalStateException("Empty redirect from server.")
                    currentUrl = URL(URL(currentUrl), location).toString()
                    return@repeat
                }
                if (code !in 200..299) {
                    throw IllegalStateException("Server returned HTTP $code.")
                }
                val contentLength = conn.contentLengthLong
                if (contentLength > MAX_TORRENT_BYTES) {
                    throw IllegalArgumentException("Torrent file exceeds 10 MB limit.")
                }
                conn.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        total += read
                        if (total > MAX_TORRENT_BYTES) {
                            throw IllegalArgumentException("Torrent file exceeds 10 MB limit.")
                        }
                        out.write(buf, 0, read)
                    }
                    return out.toByteArray()
                }
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Too many redirects while fetching .torrent file.")
    }

    private fun readLocalTorrentBytes(uriString: String): ByteArray {
        val uri = Uri.parse(uriString)
        val input = contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Could not open the selected .torrent file.")
        input.use { stream ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0L
            while (true) {
                val read = stream.read(buf)
                if (read == -1) break
                total += read
                if (total > MAX_TORRENT_BYTES) {
                    throw IllegalArgumentException("Torrent file exceeds 10 MB limit.")
                }
                out.write(buf, 0, read)
            }
            return out.toByteArray()
        }
    }

    private fun startForegroundSafely(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Throwable) {
            // Avoid crashing if foreground start is throttled on background restriction.
        }
    }

    private fun buildNotification(
        title: String,
        text: String,
        progressPercent: Int,
        indeterminate: Boolean,
        activeId: Long?,
        isPaused: Boolean,
        autoCancel: Boolean = false,
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_TORRENTS_TAB, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openAppIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(!autoCancel && progressPercent in 0..99)
            .setAutoCancel(autoCancel)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (indeterminate) {
            builder.setProgress(0, 0, true)
        } else if (progressPercent in 0..99) {
            builder.setProgress(100, progressPercent, false)
        }

        if (activeId != null && !autoCancel) {
            val toggleAction = if (isPaused) ACTION_RESUME_TORRENT else ACTION_PAUSE_TORRENT
            val toggleLabel = getString(if (isPaused) R.string.torrent_action_resume else R.string.torrent_action_pause)
            val toggleIntent = PendingIntent.getService(
                this,
                (activeId.toInt() shl 2) + 1,
                Intent(this, TorrentDownloadService::class.java).apply {
                    action = toggleAction
                    putExtra(EXTRA_TORRENT_ID, activeId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, toggleLabel, toggleIntent)
        }

        return builder.build()
    }

    private fun ensureNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.torrent_notif_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.torrent_notif_channel_desc)
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        pollJob?.cancel()
        runCatching { sessionManager?.stop() }
        sessionManager = null
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "torrent_downloads_channel"
        const val NOTIFICATION_ID = 4201

        const val ACTION_START_TORRENT = "com.example.torrent.ACTION_START_TORRENT"
        const val ACTION_PAUSE_TORRENT = "com.example.torrent.ACTION_PAUSE_TORRENT"
        const val ACTION_RESUME_TORRENT = "com.example.torrent.ACTION_RESUME_TORRENT"
        const val ACTION_REMOVE_TORRENT = "com.example.torrent.ACTION_REMOVE_TORRENT"

        const val EXTRA_TORRENT_ID = "extra_torrent_id"
        const val EXTRA_DELETE_FILES = "extra_delete_files"
        const val EXTRA_OPEN_TORRENTS_TAB = "extra_open_torrents_tab"

        private const val POLL_INTERVAL_MS = 1_000L
        private const val HTTP_TIMEOUT_MS = 15_000
        private const val MAX_REDIRECTS = 5
        private const val MAX_TORRENT_BYTES = 10L * 1024L * 1024L // 10 MB

        private const val DEFAULT_DHT_ROUTERS =
            "router.bittorrent.com:6881," +
                "router.utorrent.com:6881," +
                "dht.transmissionbt.com:6881," +
                "dht.aelitis.com:6881"

        fun torrentRootDir(context: Context): File {
            val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            return File(base, "Torrents").apply { mkdirs() }
        }

        fun sendCommand(
            context: Context,
            action: String,
            torrentId: Long,
            deleteFiles: Boolean = false,
        ) {
            val intent = Intent(context, TorrentDownloadService::class.java).apply {
                this.action = action
                putExtra(EXTRA_TORRENT_ID, torrentId)
                putExtra(EXTRA_DELETE_FILES, deleteFiles)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Throwable) {
                runCatching { context.startService(intent) }
            }
        }
    }
}

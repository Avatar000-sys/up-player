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
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.MarqueeApp
import com.example.R
import com.example.data.MediaFileClassifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.libtorrent4j.AddTorrentParams
import org.libtorrent4j.AlertListener
import org.libtorrent4j.AnnounceEntry
import org.libtorrent4j.SessionManager
import org.libtorrent4j.SessionParams
import org.libtorrent4j.SettingsPack
import org.libtorrent4j.Sha1Hash
import org.libtorrent4j.TorrentFlags
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.TorrentInfo
import org.libtorrent4j.TorrentStatus as LtTorrentStatus
import org.libtorrent4j.alerts.AddTorrentAlert
import org.libtorrent4j.alerts.Alert
import org.libtorrent4j.alerts.AlertType
import org.libtorrent4j.alerts.FileErrorAlert
import org.libtorrent4j.alerts.ListenFailedAlert
import org.libtorrent4j.alerts.ListenSucceededAlert
import org.libtorrent4j.alerts.MetadataFailedAlert
import org.libtorrent4j.alerts.MetadataReceivedAlert
import org.libtorrent4j.alerts.SessionErrorAlert
import org.libtorrent4j.alerts.TorrentErrorAlert
import org.libtorrent4j.alerts.TorrentFinishedAlert
import org.libtorrent4j.alerts.TrackerErrorAlert
import org.libtorrent4j.swig.error_code
import org.libtorrent4j.swig.settings_pack
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.GZIPInputStream

class TorrentDownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // All libtorrent4j native JNI calls (session & owning TorrentHandle access, add/remove, and stop)
    // are strictly serialized on this single dedicated thread so native memory can never be freed
    // or mutated underneath another thread.
    private val nativeExecutor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "lt4j-worker").apply { isDaemon = true }
    }
    private val nativeDispatcher: ExecutorCoroutineDispatcher = nativeExecutor.asCoroutineDispatcher()
    private val isShuttingDown = AtomicBoolean(false)
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var sessionManager: SessionManager? = null
    @Volatile
    private var nativeInitError: String? = null
    private var alertListener: AlertListener? = null
    private var pollJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    private val handlesById = ConcurrentHashMap<Long, TorrentHandle>()
    private val idByInfoHash = ConcurrentHashMap<String, Long>()
    private val idBySavePath = ConcurrentHashMap<String, Long>()
    private val pendingStartIds = ConcurrentHashMap.newKeySet<Long>()
    private val manuallyPausedIds = ConcurrentHashMap.newKeySet<Long>()
    private val completedIds = ConcurrentHashMap.newKeySet<Long>()
    private val lastReannounceMsById = ConcurrentHashMap<Long, Long>()
    private val metadataFetchJobs = ConcurrentHashMap<Long, Job>()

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

        if (torrentId > 0L && (action == ACTION_START_TORRENT || action == ACTION_RESUME_TORRENT)) {
            pendingStartIds.add(torrentId)
        }

        serviceScope.launch {
            try {
                when (action) {
                    ACTION_START_TORRENT -> if (torrentId > 0L) handleStartTorrent(torrentId)
                    ACTION_PAUSE_TORRENT -> if (torrentId > 0L) handlePauseTorrent(torrentId)
                    ACTION_RESUME_TORRENT -> if (torrentId > 0L) handleResumeTorrent(torrentId)
                    ACTION_REMOVE_TORRENT -> if (torrentId > 0L) {
                        val deleteFiles = intent.getBooleanExtra(EXTRA_DELETE_FILES, false)
                        handleRemoveTorrent(torrentId, deleteFiles)
                    }
                }
            } finally {
                if (torrentId > 0L) {
                    pendingStartIds.remove(torrentId)
                }
            }
            ensurePollingLoop()
            maybeStopIfIdle()
        }

        return START_NOT_STICKY
    }

    private suspend inline fun <T> withNative(crossinline block: () -> T): T? {
        if (isShuttingDown.get()) return null
        return try {
            withContext(nativeDispatcher) {
                if (isShuttingDown.get()) null else block()
            }
        } catch (_: kotlinx.coroutines.CancellationException) {
            null
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            null
        }
    }

    private suspend fun ensureSession(): SessionManager? = withNative {
        sessionManager?.let { if (it.isRunning) return@withNative it }
        nativeInitError = null
        return@withNative try {
            val pack = SettingsPack()
            pack.setBoolean(settings_pack.bool_types.enable_dht.swigValue(), true)
            pack.setBoolean(settings_pack.bool_types.enable_lsd.swigValue(), true)
            pack.setBoolean(settings_pack.bool_types.enable_upnp.swigValue(), true)
            pack.setBoolean(settings_pack.bool_types.enable_natpmp.swigValue(), true)
            pack.setBoolean(settings_pack.bool_types.enable_outgoing_tcp.swigValue(), true)
            pack.setBoolean(settings_pack.bool_types.enable_outgoing_utp.swigValue(), true)
            pack.setBoolean(settings_pack.bool_types.enable_incoming_tcp.swigValue(), true)
            pack.setBoolean(settings_pack.bool_types.enable_incoming_utp.swigValue(), true)
            pack.setBoolean(settings_pack.bool_types.anonymous_mode.swigValue(), false)
            pack.setBoolean(settings_pack.bool_types.announce_to_all_trackers.swigValue(), true)
            pack.setBoolean(settings_pack.bool_types.announce_to_all_tiers.swigValue(), true)
            pack.setBoolean(settings_pack.bool_types.prefer_udp_trackers.swigValue(), true)
            pack.setBoolean(settings_pack.bool_types.use_dht_as_fallback.swigValue(), false)
            pack.setBoolean(settings_pack.bool_types.dht_aggressive_lookups.swigValue(), true)
            pack.setBoolean(settings_pack.bool_types.dht_extended_routing_table.swigValue(), true)
            pack.setBoolean(settings_pack.bool_types.listen_system_port_fallback.swigValue(), true)
            pack.setBoolean(settings_pack.bool_types.always_send_user_agent.swigValue(), false)
            // CRITICAL on Android: libtorrent OpenSSL lacks /etc/ssl/certs/ca-certificates.crt,
            // so validating HTTPS tracker certs causes almost all https:// trackers to fail!
            pack.setBoolean(settings_pack.bool_types.validate_https_trackers.swigValue(), false)
            // Enable MSE/PE encryption with plaintext fallback so ISPs cannot stall BEP-9 metadata or piece traffic.
            pack.setInteger(
                settings_pack.int_types.in_enc_policy.swigValue(),
                settings_pack.enc_policy.pe_enabled.swigValue(),
            )
            pack.setInteger(
                settings_pack.int_types.out_enc_policy.swigValue(),
                settings_pack.enc_policy.pe_enabled.swigValue(),
            )
            pack.setInteger(
                settings_pack.int_types.allowed_enc_level.swigValue(),
                settings_pack.enc_level.pe_both.swigValue(),
            )
            // Prefer TCP on mixed links to avoid uTP throttling downloads on high-latency mobile networks.
            pack.setInteger(
                settings_pack.int_types.mixed_mode_algorithm.swigValue(),
                settings_pack.bandwidth_mixed_algo_t.prefer_tcp.swigValue(),
            )
            pack.setString(
                settings_pack.string_types.listen_interfaces.swigValue(),
                "0.0.0.0:6881,[::]:6881",
            )
            pack.setString(
                settings_pack.string_types.dht_bootstrap_nodes.swigValue(),
                DEFAULT_DHT_ROUTERS,
            )
            pack.setInteger(settings_pack.int_types.alert_queue_size.swigValue(), 4000)
            pack.setInteger(settings_pack.int_types.max_metadata_size.swigValue(), 8 * 1024 * 1024)
            pack.setInteger(settings_pack.int_types.active_downloads.swigValue(), 5)
            pack.setInteger(settings_pack.int_types.active_seeds.swigValue(), 0)
            pack.setInteger(settings_pack.int_types.active_limit.swigValue(), 8)
            pack.setInteger(settings_pack.int_types.active_dht_limit.swigValue(), 160)
            pack.setInteger(settings_pack.int_types.active_tracker_limit.swigValue(), 1600)
            pack.setInteger(settings_pack.int_types.auto_manage_interval.swigValue(), 2)
            pack.setInteger(settings_pack.int_types.auto_manage_startup.swigValue(), 5)
            pack.setInteger(settings_pack.int_types.connections_limit.swigValue(), 300)
            pack.setInteger(settings_pack.int_types.connection_speed.swigValue(), 60)
            pack.setInteger(settings_pack.int_types.torrent_connect_boost.swigValue(), 60)
            pack.setInteger(settings_pack.int_types.max_peerlist_size.swigValue(), 4000)
            pack.setInteger(settings_pack.int_types.max_out_request_queue.swigValue(), 1500)
            pack.setInteger(settings_pack.int_types.request_queue_time.swigValue(), 3)
            pack.setInteger(settings_pack.int_types.peer_connect_timeout.swigValue(), 10)
            pack.setInteger(settings_pack.int_types.handshake_timeout.swigValue(), 10)
            pack.setInteger(settings_pack.int_types.tracker_completion_timeout.swigValue(), 15)
            pack.setInteger(settings_pack.int_types.tracker_receive_timeout.swigValue(), 10)
            pack.setInteger(settings_pack.int_types.stop_tracker_timeout.swigValue(), 2)
            pack.setInteger(settings_pack.int_types.dht_max_fail_count.swigValue(), 20)
            pack.setInteger(settings_pack.int_types.aio_threads.swigValue(), 4)
            pack.setInteger(settings_pack.int_types.download_rate_limit.swigValue(), 0)
            pack.setInteger(settings_pack.int_types.upload_rate_limit.swigValue(), 0)

            val sessionParams = SessionParams(pack)
            runCatching { sessionParams.setPosixDiskIO() }

            val listener = createAlertListener()
            alertListener = listener
            val manager = SessionManager()
            manager.addListener(listener)
            manager.start(sessionParams)
            if (!manager.isDhtRunning) {
                runCatching { manager.startDht() }
            }
            Log.d(TAG, "libtorrent4j session started; dhtRunning=${manager.isDhtRunning} endpoints=${manager.listenEndpoints()}")
            sessionManager = manager
            manager
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize libtorrent4j session", t)
            nativeInitError = t.message?.takeIf { it.isNotBlank() }
                ?: "Torrent engine unavailable on this device."
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun acquireLocks() {
        runCatching {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PUPlayer:TorrentWake")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) wakeLock?.acquire(60 * 60 * 1000L)
        }
        runCatching {
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm?.createWifiLock(mode, "PUPlayer:TorrentWifi")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wifiLock?.isHeld == false) wifiLock?.acquire()
        }
    }

    private fun releaseLocks() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
    }

    private fun resolveTorrentId(handle: TorrentHandle?): Long? {
        if (handle == null || !handle.isValid) return null
        val savePathKey = runCatching { File(handle.savePath()).canonicalPath }.getOrNull()
        if (!savePathKey.isNullOrBlank()) {
            idBySavePath[savePathKey]?.let { return it }
        }
        val hashHex = runCatching { handle.infoHash()?.toHex()?.lowercase() }.getOrNull()
        if (!hashHex.isNullOrBlank() && hashHex.any { it != '0' }) {
            idByInfoHash[hashHex]?.let { return it }
        }
        return null
    }

    private fun createAlertListener(): AlertListener = object : AlertListener {
        override fun types(): IntArray = intArrayOf(
            AlertType.ADD_TORRENT.swig(),
            AlertType.METADATA_RECEIVED.swig(),
            AlertType.METADATA_FAILED.swig(),
            AlertType.TORRENT_FINISHED.swig(),
            AlertType.TORRENT_ERROR.swig(),
            AlertType.FILE_ERROR.swig(),
            AlertType.TRACKER_ERROR.swig(),
            AlertType.LISTEN_SUCCEEDED.swig(),
            AlertType.LISTEN_FAILED.swig(),
            AlertType.SESSION_ERROR.swig(),
        )

        override fun alert(alert: Alert<*>?) {
            if (isShuttingDown.get() || alert == null) return
            // CRITICAL: alert.handle() wraps a NON-OWNING native pointer (swigCMemOwn = false)
            // into libtorrent's alert buffer. It is invalidated as soon as alert() returns!
            // NEVER store alert.handle() in handlesById or capture it in a coroutine lambda.
            // Extract only primitive values synchronously here, then act on the owning handle on lt4j-worker.
            when (alert) {
                is AddTorrentAlert -> {
                    val id = runCatching { resolveTorrentId(alert.handle()) }.getOrNull() ?: return
                    serviceScope.launch {
                        if (isShuttingDown.get()) return@launch
                        withNative {
                            if (id !in manuallyPausedIds) {
                                handlesById[id]?.let { owned ->
                                    if (owned.isValid) activateHandle(id, owned)
                                }
                            }
                        }
                        updateFromOwnedHandle(id)
                    }
                }
                is MetadataReceivedAlert -> {
                    val id = runCatching { resolveTorrentId(alert.handle()) }.getOrNull() ?: return
                    val metaName = runCatching { alert.handle()?.getName() }.getOrNull()
                    metadataFetchJobs.remove(id)?.cancel()
                    Log.d(TAG, "Metadata received for torrent id=$id name=$metaName")
                    serviceScope.launch {
                        if (isShuttingDown.get()) return@launch
                        withNative {
                            if (id !in manuallyPausedIds) {
                                handlesById[id]?.let { owned ->
                                    if (owned.isValid) activateHandle(id, owned)
                                }
                            }
                        }
                        updateFromOwnedHandle(id)
                    }
                }
                is MetadataFailedAlert -> {
                    val id = runCatching { resolveTorrentId(alert.handle()) }.getOrNull()
                    Log.w(TAG, "Metadata failed id=$id: ${alert.getError()?.getMessage()}")
                }
                is TorrentFinishedAlert -> {
                    val id = runCatching { resolveTorrentId(alert.handle()) }.getOrNull() ?: return
                    serviceScope.launch {
                        if (isShuttingDown.get()) return@launch
                        handleCompleted(id)
                    }
                }
                is TorrentErrorAlert -> {
                    val id = runCatching { resolveTorrentId(alert.handle()) }.getOrNull()
                    val msg = alert.error()?.getMessage()?.takeIf { it.isNotBlank() }
                        ?: "Download error occurred."
                    Log.w(TAG, "Torrent error id=$id: $msg")
                    if (id != null) {
                        serviceScope.launch { markError(id, msg) }
                    }
                }
                is FileErrorAlert -> {
                    val id = runCatching { resolveTorrentId(alert.handle()) }.getOrNull()
                    val msg = alert.error()?.getMessage()?.takeIf { it.isNotBlank() }
                        ?: "Storage write error occurred."
                    Log.e(TAG, "File error id=$id: $msg")
                    if (id != null) {
                        serviceScope.launch { markError(id, msg) }
                    }
                }
                is TrackerErrorAlert -> {
                    Log.d(TAG, "Tracker error: ${alert.error()?.getMessage()} ${alert.errorMessage().orEmpty()}")
                }
                is ListenSucceededAlert -> {
                    Log.d(TAG, "Listen succeeded: ${alert.address()}:${alert.port()}")
                }
                is ListenFailedAlert -> {
                    Log.w(TAG, "Listen failed: ${alert.address()}:${alert.port()} ${alert.error()?.getMessage()}")
                }
                is SessionErrorAlert -> {
                    Log.e(TAG, "Session error: ${alert.error()?.getMessage()}")
                }
            }
        }
    }

    private suspend fun handleStartTorrent(id: Long) {
        val entity = appContainer.torrentDao.getById(id) ?: return
        completedIds.remove(id)
        manuallyPausedIds.remove(id)
        lastReannounceMsById.remove(id)

        val existingNeedsMeta = withNative {
            val existingHandle = handlesById[id]
            if (existingHandle != null && existingHandle.isValid) {
                injectFallbackTrackersIfPublic(existingHandle)
                activateHandle(id, existingHandle)
                runCatching { !existingHandle.status().hasMetadata() }.getOrDefault(false)
            } else {
                null
            }
        }
        if (existingNeedsMeta != null) {
            acquireLocks()
            updateFromOwnedHandle(id)
            val hash = entity.infoHash?.takeIf { it.length == 40 }
            if (hash != null && existingNeedsMeta) {
                launchMetadataCacheFetch(id, entity, hash, File(entity.saveDirPath))
            }
            return
        }

        val session = ensureSession()
        if (session == null) {
            markError(id, nativeInitError ?: "Torrent engine unavailable on this device.")
            return
        }
        acquireLocks()

        val saveDir = resolveWritableSaveDir(entity.saveDirPath)
        val canonicalSavePath = runCatching { saveDir.canonicalPath }.getOrDefault(saveDir.absolutePath)
        idBySavePath[canonicalSavePath] = id
        entity.infoHash?.lowercase()?.takeIf { it.isNotBlank() }?.let { idByInfoHash[it] = id }

        val dao = appContainer.torrentDao
        dao.upsert(
            entity.copy(
                saveDirPath = saveDir.absolutePath,
                status = TorrentStatus.FETCHING_METADATA.name,
                errorMessage = null,
                updatedAt = System.currentTimeMillis(),
            )
        )
        setDiagnostic(id, "Connecting to peers & trackers…")

        when (entity.parsedSourceType) {
            TorrentSourceType.MAGNET -> {
                startFromMagnet(id, entity.copy(saveDirPath = saveDir.absolutePath), entity.sourceUri, saveDir, session)
            }

            TorrentSourceType.REMOTE_URL -> {
                val payload = try {
                    fetchRemoteTorrentPayload(entity.sourceUri)
                } catch (t: Throwable) {
                    markError(id, t.message?.takeIf { it.isNotBlank() } ?: "Could not fetch .torrent file.")
                    return
                }
                when (payload) {
                    is RemoteTorrentPayload.MagnetRedirect -> {
                        val updatedEntity = entity.copy(
                            sourceUri = payload.magnetUri,
                            sourceType = TorrentSourceType.MAGNET.name,
                            infoHash = payload.infoHash,
                            title = payload.displayName ?: entity.title,
                            saveDirPath = saveDir.absolutePath,
                        )
                        appContainer.torrentDao.upsert(updatedEntity)
                        startFromMagnet(id, updatedEntity, payload.magnetUri, saveDir, session)
                    }
                    is RemoteTorrentPayload.TorrentBytes -> {
                        if (!TorrentLinkParser.isValidTorrentPayload(payload.bytes)) {
                            markError(id, "Downloaded file is not a valid .torrent file.")
                            return
                        }
                        startFromTorrentBytes(id, entity.copy(saveDirPath = saveDir.absolutePath), payload.bytes, saveDir, session)
                    }
                }
            }

            TorrentSourceType.LOCAL_FILE -> {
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
                startFromTorrentBytes(id, entity.copy(saveDirPath = saveDir.absolutePath), bytes, saveDir, session)
            }
        }
    }

    private sealed interface MagnetAddOutcome {
        data class Added(val needsMetadataCache: Boolean, val cacheHash: String?) : MagnetAddOutcome
        data class Failed(val message: String) : MagnetAddOutcome
    }

    private suspend fun startFromMagnet(
        id: Long,
        entity: TorrentDownloadEntity,
        magnetUri: String,
        saveDir: File,
        session: SessionManager,
    ) {
        val outcome = withNative {
            try {
                if (!session.isRunning) {
                    return@withNative MagnetAddOutcome.Failed("Torrent engine stopped.")
                }
                val params = AddTorrentParams.parseMagnetUri(magnetUri)
                params.setSavePath(saveDir.absolutePath)
                params.setFlags(activeTorrentFlags(params.getFlags()))

                // Merge original magnet trackers with curated healthy public UDP/HTTP trackers so
                // metadata and peers resolve quickly even when a magnet has zero or dead trackers.
                val existingTrackers = runCatching { params.getTrackers() }.getOrDefault(emptyList())
                val mergedTrackers = TorrentLinkParser.mergeTrackers(existingTrackers)
                params.setTrackers(mergedTrackers)
                params.setTrackerTiers(
                    mergedTrackers.indices.map { idx -> if (idx < existingTrackers.size) 0 else 1 }
                )

                val hashHex = entity.infoHash?.lowercase()
                    ?: params.getInfoHashes()?.getBest()?.toHex()?.lowercase()
                if (!hashHex.isNullOrBlank() && hashHex.any { it != '0' }) {
                    idByInfoHash[hashHex] = id
                }

                // Reuse existing session handle if this info-hash is already loaded.
                val existing = findExistingHandle(session, hashHex)
                val wrapped = if (existing != null && existing.isValid) {
                    injectFallbackTrackersIfPublic(existing, mergedTrackers)
                    existing
                } else {
                    val ec = error_code()
                    val swigSession = session.swig()
                        ?: return@withNative MagnetAddOutcome.Failed("Torrent engine stopped.")
                    val swigHandle = swigSession.add_torrent(params.swig(), ec)
                    if (ec.value() != 0) {
                        val errMsg = ec.message()?.takeIf { it.isNotBlank() } ?: "Could not start magnet torrent."
                        Log.e(TAG, "add_torrent magnet failed id=$id: $errMsg")
                        return@withNative MagnetAddOutcome.Failed(errMsg)
                    }
                    TorrentHandle(swigHandle)
                }

                if (wrapped.isValid) {
                    handlesById[id] = wrapped
                    val liveHash = runCatching { wrapped.infoHash()?.toHex()?.lowercase() }.getOrNull()
                    if (!liveHash.isNullOrBlank() && liveHash.any { it != '0' }) {
                        idByInfoHash[liveHash] = id
                    }
                    activateHandle(id, wrapped)
                    Log.d(TAG, "Magnet added id=$id hash=$liveHash trackers=${mergedTrackers.size} dhtNodes=${session.dhtNodes()}")
                    val cacheHash = hashHex?.takeIf { it.length == 40 } ?: liveHash?.takeIf { it.length == 40 }
                    val needsMeta = cacheHash != null && runCatching { !wrapped.status().hasMetadata() }.getOrDefault(false)
                    MagnetAddOutcome.Added(needsMetadataCache = needsMeta, cacheHash = cacheHash)
                } else {
                    MagnetAddOutcome.Failed("Could not start magnet torrent.")
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Invalid magnet or libtorrent exception id=$id", t)
                MagnetAddOutcome.Failed(t.message?.takeIf { it.isNotBlank() } ?: "Invalid magnet link.")
            }
        } ?: return

        when (outcome) {
            is MagnetAddOutcome.Failed -> markError(id, outcome.message)
            is MagnetAddOutcome.Added -> {
                updateFromOwnedHandle(id)
                if (outcome.needsMetadataCache && outcome.cacheHash != null) {
                    launchMetadataCacheFetch(id, entity, outcome.cacheHash, saveDir)
                }
            }
        }
    }

    private fun launchMetadataCacheFetch(
        id: Long,
        entity: TorrentDownloadEntity,
        infoHashHex: String,
        saveDir: File,
    ) {
        metadataFetchJobs.remove(id)?.cancel()
        val cacheUrls = TorrentLinkParser.metadataCacheUrls(infoHashHex)
        if (cacheUrls.isEmpty()) return

        val job = serviceScope.launch {
            for (url in cacheUrls) {
                if (!isActive || isShuttingDown.get() || id in manuallyPausedIds || id in completedIds) return@launch
                val stillNeedsMeta = withNative {
                    val currentHandle = handlesById[id]
                    currentHandle != null && currentHandle.isValid &&
                        runCatching { !currentHandle.status().hasMetadata() }.getOrDefault(false)
                } ?: return@launch
                if (!stillNeedsMeta) return@launch

                val bytes = runCatching { fetchMetadataCacheBytes(url) }.getOrNull() ?: continue
                if (!TorrentLinkParser.isValidTorrentPayload(bytes)) continue
                if (!isActive || isShuttingDown.get() || id in manuallyPausedIds || id in completedIds) return@launch

                // Decode & verify SHA-1 strictly on lt4j-worker, and snapshot magnet trackers before removing.
                val swapPrep = withNative {
                    val torrentInfo = runCatching { TorrentInfo.bdecode(bytes) }.getOrNull() ?: return@withNative null
                    if (!torrentInfo.isValid) return@withNative null
                    val fetchedHash = runCatching { torrentInfo.infoHash()?.toHex()?.lowercase() }.getOrNull()
                    if (fetchedHash != infoHashHex.lowercase()) {
                        Log.w(TAG, "Rejected metadata cache payload with mismatched hash from $url")
                        return@withNative null
                    }
                    val live = handlesById[id]
                    if (id in manuallyPausedIds || id in completedIds) return@withNative Pair(fetchedHash, null)
                    if (live != null && live.isValid && runCatching { live.status().hasMetadata() }.getOrDefault(false)) {
                        return@withNative Pair(fetchedHash, null)
                    }
                    val magnetTrackers = runCatching {
                        live?.trackers()?.mapNotNull { it.url()?.takeIf(String::isNotBlank) }.orEmpty()
                    }.getOrDefault(emptyList())

                    val session = sessionManager
                    if (session != null && session.isRunning && live != null && live.isValid) {
                        Log.d(TAG, "Metadata resolved instantly from cache ($url) for id=$id")
                        handlesById.remove(id)
                        runCatching { session.remove(live) }
                        Pair(fetchedHash, magnetTrackers)
                    } else {
                        null
                    }
                } ?: continue

                val (fetchedHash, magnetTrackers) = swapPrep
                if (magnetTrackers == null) return@launch

                // Wait briefly off-lock for libtorrent to finish async handle removal before re-adding.
                repeat(8) {
                    if (!isActive || isShuttingDown.get()) return@launch
                    val stillPresent = withNative {
                        val session = sessionManager
                        session != null && session.isRunning && findExistingHandle(session, fetchedHash) != null
                    } ?: return@launch
                    if (!stillPresent) return@repeat
                    delay(150L)
                }

                val session = sessionManager ?: return@launch
                startFromTorrentBytes(
                    id = id,
                    entity = entity.copy(saveDirPath = saveDir.absolutePath, infoHash = fetchedHash),
                    bytes = bytes,
                    saveDir = saveDir,
                    session = session,
                    extraTrackers = magnetTrackers,
                )
                return@launch
            }
        }
        metadataFetchJobs[id] = job
        job.invokeOnCompletion { metadataFetchJobs.remove(id, job) }
    }

    private fun fetchMetadataCacheBytes(url: String): ByteArray? {
        var currentUrl = url
        repeat(4) {
            if (!TorrentLinkParser.isAllowedRemoteScheme(currentUrl)) return null
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CACHE_TIMEOUT_MS
                readTimeout = CACHE_TIMEOUT_MS
                setRequestProperty("User-Agent", BROWSER_USER_AGENT)
                setRequestProperty("Accept", "application/x-bittorrent, application/octet-stream, */*")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")?.trim() ?: return null
                    currentUrl = URL(URL(currentUrl), location).toString()
                    return@repeat
                }
                if (code !in 200..299) return null
                val rawBytes = conn.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        total += read
                        if (total > MAX_TORRENT_BYTES) return null
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                }
                if (rawBytes.size >= 2 && rawBytes[0] == 0x1F.toByte() && rawBytes[1] == 0x8B.toByte()) {
                    return runCatching {
                        GZIPInputStream(ByteArrayInputStream(rawBytes)).use { gz ->
                            val out = ByteArrayOutputStream()
                            val buf = ByteArray(8192)
                            var total = 0L
                            while (true) {
                                val read = gz.read(buf)
                                if (read == -1) break
                                total += read
                                if (total > MAX_TORRENT_BYTES) return null
                                out.write(buf, 0, read)
                            }
                            out.toByteArray()
                        }
                    }.getOrNull()
                }
                return rawBytes
            } finally {
                conn.disconnect()
            }
        }
        return null
    }

    private fun activeTorrentFlags(base: org.libtorrent4j.swig.torrent_flags_t): org.libtorrent4j.swig.torrent_flags_t {
        return base
            .and_(TorrentFlags.PAUSED.inv())
            .and_(TorrentFlags.STOP_WHEN_READY.inv())
            .and_(TorrentFlags.DEFAULT_DONT_DOWNLOAD.inv())
            .and_(TorrentFlags.UPLOAD_MODE.inv())
            .and_(TorrentFlags.SHARE_MODE.inv())
            .and_(TorrentFlags.SEED_MODE.inv())
            .and_(TorrentFlags.AUTO_MANAGED.inv())
    }

    private fun activateHandle(id: Long, handle: TorrentHandle) {
        if (!handle.isValid) return
        runCatching {
            handle.unsetFlags(TorrentFlags.AUTO_MANAGED)
            handle.unsetFlags(TorrentFlags.STOP_WHEN_READY)
            handle.unsetFlags(TorrentFlags.UPLOAD_MODE)
            handle.unsetFlags(TorrentFlags.PAUSED)
            handle.resume()
            handle.forceDHTAnnounce()
            handle.forceLSDAnnounce()
            handle.forceReannounce(0, -1, TorrentHandle.IGNORE_MIN_INTERVAL)
            lastReannounceMsById[id] = System.currentTimeMillis()
        }
    }

    private fun injectFallbackTrackersIfPublic(
        handle: TorrentHandle,
        extra: List<String> = TorrentLinkParser.DEFAULT_PUBLIC_TRACKERS,
    ) {
        if (!handle.isValid) return
        runCatching {
            val isPrivate = handle.torrentFile()?.isPrivate == true
            if (isPrivate) return@runCatching
            val existing = handle.trackers()
                .mapNotNull { it.url()?.trim()?.lowercase()?.trimEnd('/') }
                .toHashSet()
            for (url in extra) {
                val key = url.trim().lowercase().trimEnd('/')
                if (existing.add(key)) {
                    handle.addTracker(AnnounceEntry(url))
                }
            }
        }
    }

    private fun findExistingHandle(session: SessionManager, hashHex: String?): TorrentHandle? {
        if (hashHex.isNullOrBlank() || hashHex.length != 40) return null
        return runCatching {
            val found = session.find(Sha1Hash.parseHex(hashHex))
            found?.takeIf { it.isValid }
        }.getOrNull()
    }

    private fun resolveWritableSaveDir(requestedPath: String): File {
        val candidate = File(requestedPath)
        if ((candidate.mkdirs() || candidate.isDirectory) && candidate.canWrite()) {
            return candidate
        }
        val fallbackRoot = File(filesDir, "Torrents").apply { mkdirs() }
        val fallback = File(fallbackRoot, candidate.name.ifBlank { "torrent_${System.currentTimeMillis()}" })
        fallback.mkdirs()
        return fallback
    }

    private sealed interface TorrentBytesOutcome {
        data class Added(val torrentName: String, val hashHex: String?, val totalBytes: Long) : TorrentBytesOutcome
        data class Failed(val message: String) : TorrentBytesOutcome
    }

    private suspend fun startFromTorrentBytes(
        id: Long,
        entity: TorrentDownloadEntity,
        bytes: ByteArray,
        saveDir: File,
        session: SessionManager,
        extraTrackers: List<String> = emptyList(),
    ) {
        val outcome = withNative {
            try {
                if (!session.isRunning) {
                    return@withNative TorrentBytesOutcome.Failed("Torrent engine stopped.")
                }
                val torrentInfo = TorrentInfo.bdecode(bytes)
                if (!torrentInfo.isValid) {
                    return@withNative TorrentBytesOutcome.Failed("Invalid .torrent metadata.")
                }
                val hashHex = runCatching { torrentInfo.infoHash()?.toHex()?.lowercase() }.getOrNull()
                if (!hashHex.isNullOrBlank() && hashHex.any { it != '0' }) {
                    idByInfoHash[hashHex] = id
                }
                val torrentName = runCatching { torrentInfo.name() }.getOrNull()
                    ?.takeIf { it.isNotBlank() } ?: entity.title
                val totalBytes = torrentInfo.totalSize().coerceAtLeast(0L)
                val isPrivate = torrentInfo.isPrivate

                // Add synchronously on lt4j-worker so the handle is immediately registered.
                val params = AddTorrentParams()
                params.setTorrentInfo(torrentInfo)
                params.setSavePath(saveDir.absolutePath)
                params.setFlags(activeTorrentFlags(params.getFlags()))

                val existing = findExistingHandle(session, hashHex)
                val wrapped = if (existing != null && existing.isValid) {
                    existing
                } else {
                    val ec = error_code()
                    val swigSession = session.swig()
                        ?: return@withNative TorrentBytesOutcome.Failed("Torrent engine stopped.")
                    val swigHandle = swigSession.add_torrent(params.swig(), ec)
                    if (ec.value() != 0) {
                        val errMsg = ec.message()?.takeIf { it.isNotBlank() } ?: "Could not add .torrent file."
                        Log.e(TAG, "add_torrent file failed id=$id: $errMsg")
                        return@withNative TorrentBytesOutcome.Failed(errMsg)
                    }
                    TorrentHandle(swigHandle)
                }
                if (wrapped.isValid) {
                    handlesById[id] = wrapped
                    if (!isPrivate) {
                        val extras = TorrentLinkParser.mergeTrackers(extraTrackers)
                        injectFallbackTrackersIfPublic(wrapped, extras)
                    }
                    activateHandle(id, wrapped)
                    Log.d(TAG, "Torrent file added id=$id name=$torrentName private=$isPrivate")
                    TorrentBytesOutcome.Added(torrentName, hashHex, totalBytes)
                } else {
                    TorrentBytesOutcome.Failed("Could not start .torrent download.")
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to parse .torrent file id=$id", t)
                TorrentBytesOutcome.Failed(t.message?.takeIf { it.isNotBlank() } ?: "Failed to parse .torrent file.")
            }
        } ?: return

        when (outcome) {
            is TorrentBytesOutcome.Failed -> markError(id, outcome.message)
            is TorrentBytesOutcome.Added -> {
                appContainer.torrentDao.upsert(
                    entity.copy(
                        title = outcome.torrentName,
                        infoHash = outcome.hashHex ?: entity.infoHash,
                        totalBytes = outcome.totalBytes,
                        status = TorrentStatus.DOWNLOADING.name,
                        errorMessage = null,
                        updatedAt = System.currentTimeMillis(),
                    )
                )
                updateFromOwnedHandle(id)
            }
        }
    }

    private suspend fun handlePauseTorrent(id: Long) {
        manuallyPausedIds.add(id)
        metadataFetchJobs.remove(id)?.cancel()
        setDiagnostic(id, null)
        withNative {
            handlesById[id]?.let { handle ->
                if (handle.isValid) {
                    runCatching {
                        handle.unsetFlags(TorrentFlags.AUTO_MANAGED)
                        handle.pause()
                    }
                }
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
        completedIds.remove(id)
        manuallyPausedIds.remove(id)
        lastReannounceMsById.remove(id)
        val resumeNeedsMeta = withNative {
            val handle = handlesById[id]
            if (handle != null && handle.isValid) {
                injectFallbackTrackersIfPublic(handle)
                activateHandle(id, handle)
                runCatching { !handle.status().hasMetadata() }.getOrDefault(false)
            } else {
                null
            }
        }
        if (resumeNeedsMeta != null) {
            acquireLocks()
            updateFromOwnedHandle(id)
            val entity = appContainer.torrentDao.getById(id)
            val hash = entity?.infoHash?.takeIf { it.length == 40 }
            if (entity != null && hash != null && resumeNeedsMeta) {
                launchMetadataCacheFetch(id, entity, hash, File(entity.saveDirPath))
            }
        } else {
            handleStartTorrent(id)
        }
    }

    private suspend fun handleRemoveTorrent(id: Long, deleteFiles: Boolean) {
        manuallyPausedIds.remove(id)
        lastReannounceMsById.remove(id)
        metadataFetchJobs.remove(id)?.cancel()
        setDiagnostic(id, null)
        val entity = appContainer.torrentDao.getById(id)
        entity?.infoHash?.lowercase()?.let { idByInfoHash.remove(it) }
        entity?.saveDirPath?.let { path ->
            runCatching { File(path).canonicalPath }.getOrNull()?.let { idBySavePath.remove(it) }
        }
        completedIds.remove(id)

        withNative {
            val handle = handlesById.remove(id)
            val mgr = sessionManager
            if (mgr != null && mgr.isRunning && handle != null && handle.isValid) {
                runCatching { mgr.remove(handle) }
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
        if (pollJob?.isActive == true || isShuttingDown.get()) return
        pollJob = serviceScope.launch {
            var tick = 0
            while (isActive && !isShuttingDown.get()) {
                val postDht = tick % 5 == 0
                tick++
                val activeIds = withNative {
                    if (postDht) {
                        sessionManager?.let { mgr ->
                            if (mgr.isRunning && !mgr.isDhtRunning) {
                                runCatching { mgr.startDht() }
                            }
                            runCatching { mgr.postDhtStats() }
                        }
                    }
                    val validIds = mutableListOf<Long>()
                    for ((id, handle) in handlesById.entries.toList()) {
                        if (!handle.isValid) {
                            handlesById.remove(id)
                        } else {
                            validIds.add(id)
                        }
                    }
                    validIds
                } ?: break

                var activeCount = 0
                var notificationEntity: TorrentDownloadEntity? = null

                for (id in activeIds) {
                    if (!isActive || isShuttingDown.get()) break
                    val updated = updateFromOwnedHandle(id)
                    if (updated != null && updated.parsedStatus.isActive) {
                        activeCount++
                        if (notificationEntity == null) notificationEntity = updated
                    }
                }

                notificationEntity?.let { active ->
                    val pct = (active.progress * 100f).toInt().coerceIn(0, 100)
                    val text = when (active.parsedStatus) {
                        TorrentStatus.FETCHING_METADATA -> {
                            val dhtNodes = sessionManager?.dhtNodes() ?: 0L
                            if (active.peers > 0) {
                                "${getString(R.string.torrent_status_metadata)} (${active.peers} peers)"
                            } else if (dhtNodes > 0L) {
                                "${getString(R.string.torrent_status_metadata)} (DHT $dhtNodes)"
                            } else {
                                getString(R.string.torrent_status_metadata)
                            }
                        }
                        TorrentStatus.DOWNLOADING -> {
                            val speed = TorrentLinkParser.formatSpeed(active.downloadSpeedBps)
                            val eta = TorrentLinkParser.formatEta(active.remainingBytes, active.downloadSpeedBps)
                            "$pct% · $speed · ${active.peers} peers · ETA $eta"
                        }
                        else -> active.parsedStatus.name
                    }
                    safeNotify(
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

                if (activeCount == 0 && pendingStartIds.isEmpty()) {
                    maybeStopIfIdle()
                    break
                }

                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private data class HandleSnapshot(
        val state: LtTorrentStatus.State,
        val progress: Float,
        val totalWanted: Long,
        val totalDone: Long,
        val downRate: Long,
        val upRate: Long,
        val peers: Int,
        val seeds: Int,
        val name: String?,
        val infoHashHex: String?,
        val errorCodeValue: Int,
        val errorMessage: String?,
        val isFinished: Boolean,
        val isSeeding: Boolean,
        val hasMetadata: Boolean,
        val trackerCount: Int,
        val connectCandidates: Int,
        val dhtNodes: Long,
    )

    private suspend fun updateFromOwnedHandle(id: Long): TorrentDownloadEntity? {
        val entity = appContainer.torrentDao.getById(id) ?: return null
        val isPaused = id in manuallyPausedIds
        val snap = withNative {
            val handle = handlesById[id] ?: return@withNative null
            if (!handle.isValid) {
                handlesById.remove(id)
                return@withNative null
            }
            val ltStatus = try {
                handle.status()
            } catch (_: Throwable) {
                return@withNative null
            }
            val state = ltStatus.state()
            val progress = ltStatus.progress().coerceIn(0f, 1f)
            val totalWanted = ltStatus.totalWanted().coerceAtLeast(0L)
            val totalDone = ltStatus.totalWantedDone().coerceAtLeast(0L)
            val downRate = if (isPaused) 0L else ltStatus.downloadPayloadRate().toLong().coerceAtLeast(0L)
            val upRate = if (isPaused) 0L else ltStatus.uploadPayloadRate().toLong().coerceAtLeast(0L)
            val peers = ltStatus.numPeers().coerceAtLeast(0)
            val seeds = ltStatus.numSeeds().coerceAtLeast(0)
            val hasMeta = ltStatus.hasMetadata()
            val errCode = runCatching { ltStatus.errorCode() }.getOrNull()
            val errVal = errCode?.value ?: 0
            val errMsg = if (errVal != 0) errCode?.getMessage()?.takeIf { it.isNotBlank() } else null

            val needsBoost = !isPaused && errVal == 0 && !ltStatus.isFinished && !ltStatus.isSeeding && (
                (!hasMeta && peers == 0) || (hasMeta && downRate == 0L && peers < 3)
                )
            if (needsBoost) {
                val nowMs = System.currentTimeMillis()
                val lastReannounce = lastReannounceMsById[id] ?: 0L
                if (nowMs - lastReannounce >= REANNOUNCE_INTERVAL_MS) {
                    lastReannounceMsById[id] = nowMs
                    runCatching {
                        handle.forceDHTAnnounce()
                        handle.forceLSDAnnounce()
                        handle.forceReannounce(0, -1, TorrentHandle.IGNORE_MIN_INTERVAL)
                    }
                }
            }

            HandleSnapshot(
                state = state,
                progress = progress,
                totalWanted = totalWanted,
                totalDone = totalDone,
                downRate = downRate,
                upRate = upRate,
                peers = peers,
                seeds = seeds,
                name = runCatching { handle.getName()?.takeIf { it.isNotBlank() } }.getOrNull(),
                infoHashHex = runCatching { handle.infoHash()?.toHex()?.lowercase() }.getOrNull(),
                errorCodeValue = errVal,
                errorMessage = errMsg,
                isFinished = ltStatus.isFinished,
                isSeeding = ltStatus.isSeeding,
                hasMetadata = hasMeta,
                trackerCount = runCatching { handle.trackers().size }.getOrDefault(0),
                connectCandidates = runCatching { ltStatus.connectCandidates() }.getOrDefault(0),
                dhtNodes = runCatching { sessionManager?.dhtNodes() ?: 0L }.getOrDefault(0L),
            )
        } ?: return entity

        if (snap.errorCodeValue != 0) {
            markError(id, snap.errorMessage ?: "Download error occurred.")
            return appContainer.torrentDao.getById(id)
        }

        val mappedStatus = when {
            snap.isFinished || snap.isSeeding || (snap.progress >= 0.9999f && snap.totalWanted > 0L) ->
                TorrentStatus.COMPLETED
            isPaused -> TorrentStatus.PAUSED
            !snap.hasMetadata || snap.state == LtTorrentStatus.State.CHECKING_FILES ||
                snap.state == LtTorrentStatus.State.CHECKING_RESUME_DATA ->
                TorrentStatus.FETCHING_METADATA
            else -> TorrentStatus.DOWNLOADING
        }

        if (mappedStatus == TorrentStatus.COMPLETED) {
            if (completedIds.add(id)) {
                handleCompleted(id)
            }
            return appContainer.torrentDao.getById(id)
        }

        val diag = when (mappedStatus) {
            TorrentStatus.FETCHING_METADATA -> when {
                snap.state == LtTorrentStatus.State.CHECKING_FILES ||
                    snap.state == LtTorrentStatus.State.CHECKING_RESUME_DATA -> "Checking local files…"
                snap.peers > 0 -> "${snap.peers} peer${if (snap.peers == 1) "" else "s"} connected · Fetching metadata…"
                else -> buildString {
                    if (snap.dhtNodes > 0L) append("DHT ${snap.dhtNodes} nodes") else append("Bootstrapping DHT")
                    if (snap.trackerCount > 0) append(" · ${snap.trackerCount} trackers")
                    if (snap.connectCandidates > 0) {
                        append(" · ${snap.connectCandidates} queued")
                    }
                }
            }
            TorrentStatus.DOWNLOADING -> if (snap.seeds > 0) {
                "${snap.seeds} seed${if (snap.seeds == 1) "" else "s"} · ${snap.peers} peer${if (snap.peers == 1) "" else "s"}"
            } else if (snap.peers > 0) {
                "${snap.peers} peer${if (snap.peers == 1) "" else "s"} connected"
            } else {
                if (snap.dhtNodes > 0L) "Searching peers · DHT ${snap.dhtNodes} nodes" else "Searching peers…"
            }
            else -> null
        }
        setDiagnostic(id, diag)

        val updated = entity.copy(
            title = snap.name ?: entity.title,
            infoHash = snap.infoHashHex?.takeIf { h -> h.any { it != '0' } } ?: entity.infoHash,
            status = mappedStatus.name,
            progress = snap.progress,
            downloadedBytes = snap.totalDone,
            totalBytes = snap.totalWanted.takeIf { it > 0L } ?: entity.totalBytes,
            downloadSpeedBps = snap.downRate,
            uploadSpeedBps = snap.upRate,
            peers = snap.peers,
            seeds = snap.seeds,
            errorMessage = null,
            updatedAt = System.currentTimeMillis(),
        )
        // Skip redundant DB writes when nothing changed (keeps UI Flow buttery smooth!)
        val changed = updated.title != entity.title ||
            updated.status != entity.status ||
            updated.progress != entity.progress ||
            updated.downloadedBytes != entity.downloadedBytes ||
            updated.totalBytes != entity.totalBytes ||
            updated.downloadSpeedBps != entity.downloadSpeedBps ||
            updated.peers != entity.peers ||
            updated.seeds != entity.seeds ||
            updated.errorMessage != entity.errorMessage
        if (changed) {
            appContainer.torrentDao.upsert(updated)
        }
        return updated
    }

    private suspend fun handleCompleted(id: Long) {
        completedIds.add(id)
        manuallyPausedIds.remove(id)
        lastReannounceMsById.remove(id)
        metadataFetchJobs.remove(id)?.cancel()
        setDiagnostic(id, null)
        val handleName = withNative {
            val handle = handlesById[id] ?: return@withNative null
            if (!handle.isValid) return@withNative null
            runCatching {
                handle.unsetFlags(TorrentFlags.AUTO_MANAGED)
                handle.pause()
            }
            runCatching { handle.getName()?.takeIf { it.isNotBlank() } }.getOrNull()
        }

        val entity = appContainer.torrentDao.getById(id) ?: return
        val saveDir = File(entity.saveDirPath)
        val mediaFiles = collectCompletedMediaFiles(saveDir)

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

        val finishedName = handleName ?: entity.title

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

        safeNotify(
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
        metadataFetchJobs.remove(id)?.cancel()
        setDiagnostic(id, null)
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
        if (isShuttingDown.get() || pendingStartIds.isNotEmpty() || metadataFetchJobs.isNotEmpty()) return
        val hasActive = withNative {
            handlesById.entries.any { (id, handle) ->
                handle.isValid && !completedIds.contains(id) && !manuallyPausedIds.contains(id) &&
                    runCatching {
                        val st = handle.status()
                        !st.isFinished && !st.isSeeding
                    }.getOrDefault(false)
            }
        } ?: return
        if (!hasActive && pendingStartIds.isEmpty() && metadataFetchJobs.isEmpty()) {
            releaseLocks()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private sealed interface RemoteTorrentPayload {
        data class TorrentBytes(val bytes: ByteArray) : RemoteTorrentPayload
        data class MagnetRedirect(
            val magnetUri: String,
            val infoHash: String,
            val displayName: String?,
        ) : RemoteTorrentPayload
    }

    private fun fetchRemoteTorrentPayload(startUrl: String): RemoteTorrentPayload {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            if (currentUrl.startsWith("magnet:", ignoreCase = true)) {
                val parsed = TorrentLinkParser.parse(currentUrl)
                if (parsed is TorrentSource.Magnet) {
                    return RemoteTorrentPayload.MagnetRedirect(
                        magnetUri = parsed.uri,
                        infoHash = parsed.infoHash,
                        displayName = parsed.displayName,
                    )
                }
                throw IllegalArgumentException("Invalid magnet redirect from server.")
            }
            if (!TorrentLinkParser.isAllowedRemoteScheme(currentUrl)) {
                throw IllegalArgumentException("Blocked redirect to unsupported URL scheme.")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = HTTP_TIMEOUT_MS
                readTimeout = HTTP_TIMEOUT_MS
                setRequestProperty("User-Agent", BROWSER_USER_AGENT)
                setRequestProperty("Accept", "application/x-bittorrent, application/octet-stream, text/plain, */*")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")?.trim()
                        ?: throw IllegalStateException("Empty redirect from server.")
                    currentUrl = if (location.startsWith("magnet:", ignoreCase = true)) {
                        location
                    } else {
                        URL(URL(currentUrl), location).toString()
                    }
                    return@repeat
                }
                if (code !in 200..299) {
                    throw IllegalStateException("Server returned HTTP $code.")
                }
                val contentLength = conn.contentLengthLong
                if (contentLength > MAX_TORRENT_BYTES) {
                    throw IllegalArgumentException("Torrent file exceeds 10 MB limit.")
                }
                val bytes = conn.inputStream.use { input ->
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
                    out.toByteArray()
                }
                // Some servers return a plain-text magnet URI with HTTP 200.
                if (bytes.size < 8_192) {
                    val maybeText = bytes.toString(Charsets.UTF_8).trim()
                    if (maybeText.startsWith("magnet:", ignoreCase = true)) {
                        val parsed = TorrentLinkParser.parse(maybeText)
                        if (parsed is TorrentSource.Magnet) {
                            return RemoteTorrentPayload.MagnetRedirect(
                                magnetUri = parsed.uri,
                                infoHash = parsed.infoHash,
                                displayName = parsed.displayName,
                            )
                        }
                    }
                }
                return RemoteTorrentPayload.TorrentBytes(bytes)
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

    private fun safeNotify(id: Int, notification: Notification) {
        try {
            notificationManager.notify(id, notification)
        } catch (_: SecurityException) {
            // Ignored when POST_NOTIFICATIONS is denied on API 33+.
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
        } catch (t: Throwable) {
            Log.w(TAG, "startForeground failed: ${t.message}")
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
        isShuttingDown.set(true)
        pollJob?.cancel()
        metadataFetchJobs.values.forEach { it.cancel() }
        metadataFetchJobs.clear()
        releaseLocks()
        serviceScope.cancel()
        val mgr = sessionManager
        val listener = alertListener
        sessionManager = null
        alertListener = null
        // Stop native session on the SAME single lt4j-worker thread so every in-flight
        // libtorrent4j JNI call finishes strictly before session.delete() frees C++ memory.
        runCatching {
            nativeExecutor.execute {
                handlesById.clear()
                if (mgr != null) {
                    if (listener != null) {
                        runCatching { mgr.removeListener(listener) }
                    }
                    runCatching { mgr.stop() }
                }
            }
        }
        nativeExecutor.shutdown()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "TorrentEngine"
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
        private const val REANNOUNCE_INTERVAL_MS = 15_000L
        private const val HTTP_TIMEOUT_MS = 15_000
        private const val CACHE_TIMEOUT_MS = 8_000
        private const val MAX_REDIRECTS = 6
        private const val MAX_TORRENT_BYTES = 10L * 1024L * 1024L // 10 MB
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        private const val DEFAULT_DHT_ROUTERS =
            "dht.libtorrent.org:25401," +
                "router.bittorrent.com:6881," +
                "router.utorrent.com:6881," +
                "dht.transmissionbt.com:6881," +
                "dht.aelitis.com:6881," +
                "router.silotis.us:6881"

        private val _liveDiagnostics = MutableStateFlow<Map<Long, String>>(emptyMap())
        val liveDiagnostics: StateFlow<Map<Long, String>> = _liveDiagnostics.asStateFlow()

        private fun setDiagnostic(id: Long, text: String?) {
            _liveDiagnostics.update { current ->
                if (text == null) {
                    if (id in current) current - id else current
                } else if (current[id] == text) {
                    current
                } else {
                    current + (id to text)
                }
            }
        }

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

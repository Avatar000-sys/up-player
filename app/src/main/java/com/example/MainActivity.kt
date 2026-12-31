package com.example

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.Display
import android.hardware.display.DisplayManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.DeviceMediaPermissions
import com.example.player.MusicPlayerViewModel
import com.example.player.PlayerViewModel
import com.example.settings.AppSettings
import com.example.settings.SettingsViewModel
import com.example.ui.about.AboutScreen
import com.example.ui.help.HelpScreen
import com.example.ui.home.HomeHubScreen
import com.example.ui.home.HomeTab
import com.example.ui.music.MusicPlayerScreen
import com.example.ui.navigation.MarqueeRoute
import com.example.ui.navigation.RouteUriCodec
import com.example.ui.player.PlayerScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassDialog
import com.example.ui.theme.GlassMotion
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MarqueeTheme
import com.example.ui.welcome.WelcomeViewModel

class MainActivity : ComponentActivity() {

    private val appContainer by lazy { (application as MarqueeApp).container }

    private val welcomeViewModel: WelcomeViewModel by viewModels {
        WelcomeViewModel.Factory(appContainer.recentVideoRepository)
    }

    private val settingsViewModel: SettingsViewModel by viewModels {
        SettingsViewModel.Factory(
            settingsRepository = appContainer.settingsRepository,
            recentVideoRepository = appContainer.recentVideoRepository,
            musicRepository = appContainer.musicRepository,
            folderRepository = appContainer.folderRepository,
        )
    }

    private val playerViewModel: PlayerViewModel by viewModels {
        PlayerViewModel.Factory(
            appContext = applicationContext,
            recentVideoRepository = appContainer.recentVideoRepository,
            settingsRepository = appContainer.settingsRepository,
            streamRepository = appContainer.streamRepository,
        )
    }

    private val musicViewModel: MusicPlayerViewModel by viewModels {
        MusicPlayerViewModel.Factory(
            appContext = applicationContext,
            musicRepository = appContainer.musicRepository,
            playlistRepository = appContainer.playlistRepository,
            settingsRepository = appContainer.settingsRepository,
        )
    }

    private var isInPipMode by mutableStateOf(false)
    private var incomingVideoUri by mutableStateOf<String?>(null)
    private var incomingAudioUri by mutableStateOf<Uri?>(null)
    private var incomingMagnetUri by mutableStateOf<String?>(null)
    private var openTorrentsCounter by mutableStateOf(0)
    private var isOnPlayerRoute by mutableStateOf(false)

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_PIP_TOGGLE_PLAY) {
                playerViewModel.togglePlayPause()
                updatePipParams()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        enableHighRefreshRate()

        ContextCompat.registerReceiver(
            this,
            pipReceiver,
            IntentFilter(ACTION_PIP_TOGGLE_PLAY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        handleIncomingIntent(intent)

        setContent {
            val appSettings by settingsViewModel.settings.collectAsStateWithLifecycle()
            val darkTheme = AppSettings.resolveDarkTheme(
                mode = appSettings.themeMode,
                systemIsDark = isSystemInDarkTheme(),
            )
            val isAmoled = appSettings.themeMode == com.example.settings.ThemeMode.AMOLED
            val accentOverride = appSettings.accentColorOption.hexArgb?.let { androidx.compose.ui.graphics.Color(it) }
            MarqueeTheme(
                darkTheme = darkTheme,
                amoledTheme = isAmoled,
                accentOverride = accentOverride,
                glassIntensity = appSettings.glassIntensity,
                reduceTransparency = appSettings.reduceTransparency,
            ) {
                val reduceMotion = LocalReduceMotion.current
                val navDuration = if (reduceMotion) 0 else GlassMotion.NAV_TRANSITION_MS
                val navController = rememberNavController()
                val loadedSettings by settingsViewModel.loadedSettings.collectAsStateWithLifecycle()
                var selectedTab by rememberSaveable { mutableStateOf(HomeTab.VIDEO) }
                var showFirstScanDialog by rememberSaveable { mutableStateOf(false) }
                var firstScanChecked by rememberSaveable { mutableStateOf(false) }
                var defaultPlaylistChecked by rememberSaveable { mutableStateOf(false) }

                val devicePermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions(),
                ) { results ->
                    val status = DeviceMediaPermissions.statusFromResult(results)
                    if (status.anyGranted) {
                        appContainer.folderRepository.scanDeviceMedia(
                            includeAudio = status.audioGranted,
                            includeVideo = status.videoGranted,
                        )
                    } else {
                        Toast.makeText(
                            this@MainActivity,
                            R.string.device_scan_permission_denied,
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }

                val onScanDeviceStorage: () -> Unit = {
                    val status = DeviceMediaPermissions.currentStatus(this@MainActivity)
                    if (status.anyGranted) {
                        appContainer.folderRepository.scanDeviceMedia(
                            includeAudio = status.audioGranted,
                            includeVideo = status.videoGranted,
                        )
                    } else {
                        devicePermissionLauncher.launch(DeviceMediaPermissions.requiredPermissions())
                    }
                }

                LaunchedEffect(loadedSettings) {
                    val settings = loadedSettings ?: return@LaunchedEffect
                    if (!firstScanChecked) {
                        firstScanChecked = true
                        if (!settings.initialDeviceScanDone) {
                            val status = DeviceMediaPermissions.currentStatus(this@MainActivity)
                            if (status.anyGranted) {
                                settingsViewModel.setInitialDeviceScanDone(true)
                                appContainer.folderRepository.scanDeviceMedia(
                                    includeAudio = status.audioGranted,
                                    includeVideo = status.videoGranted,
                                )
                            } else {
                                showFirstScanDialog = true
                            }
                        }
                    }
                    if (!defaultPlaylistChecked) {
                        defaultPlaylistChecked = true
                        if (!settings.defaultTeluguPlaylistSeeded) {
                            lifecycleScope.launch {
                                val defaultUrl = com.example.data.StreamRepository.DEFAULT_TELUGU_PLAYLIST_URL
                                if (appContainer.streamRepository.hasPlaylistBySourceUri(defaultUrl)) {
                                    settingsViewModel.setDefaultTeluguPlaylistSeeded(true)
                                } else {
                                    val result = appContainer.streamRepository.importRemotePlaylist(
                                        rawUrl = defaultUrl,
                                        customName = com.example.data.StreamRepository.DEFAULT_TELUGU_PLAYLIST_NAME,
                                    )
                                    if (result is com.example.data.PlaylistImportResult.Imported) {
                                        settingsViewModel.setDefaultTeluguPlaylistSeeded(true)
                                    }
                                }
                            }
                        }
                    }
                }

                // Collect only PiP-relevant video fields while in PiP mode so the root NavHost never
                // recomposes on playback position ticks.
                LaunchedEffect(isInPipMode) {
                    if (isInPipMode) {
                        playerViewModel.uiState
                            .map { Triple(it.isPlaying, it.videoWidth, it.videoHeight) }
                            .distinctUntilChanged()
                            .collect { updatePipParams() }
                    }
                }

                // Route external ACTION_VIEW video/* intents
                LaunchedEffect(incomingVideoUri) {
                    val uri = incomingVideoUri ?: return@LaunchedEffect
                    incomingVideoUri = null
                    selectedTab = HomeTab.VIDEO
                    musicViewModel.clearVideoTakeover()
                    navController.navigate(MarqueeRoute.Player(RouteUriCodec.encode(uri))) {
                        launchSingleTop = true
                    }
                }

                // Route external ACTION_VIEW audio/* intents strictly to Music tab & Now Playing
                LaunchedEffect(incomingAudioUri) {
                    val uri = incomingAudioUri ?: return@LaunchedEffect
                    incomingAudioUri = null
                    selectedTab = HomeTab.MUSIC
                    musicViewModel.openExternalAudioUri(uri) {
                        navController.navigate(MarqueeRoute.MusicPlayer) {
                            launchSingleTop = true
                        }
                    }
                }

                // Route incoming magnet: links or torrent notification taps to Streams > Torrents
                LaunchedEffect(incomingMagnetUri, openTorrentsCounter) {
                    if (!incomingMagnetUri.isNullOrBlank() || openTorrentsCounter > 0) {
                        selectedTab = HomeTab.STREAMS
                    }
                }

                val openVideoLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments(),
                ) { uris: List<Uri> ->
                    if (uris.size == 1) {
                        val uri = uris.first()
                        appContainer.recentVideoRepository.persistReadPermission(uri)
                        musicViewModel.clearVideoTakeover()
                        playerViewModel.setVideoQueue(emptyList())
                        navController.navigate(MarqueeRoute.Player(RouteUriCodec.encode(uri.toString()))) {
                            launchSingleTop = true
                        }
                    } else if (uris.size > 1) {
                        uris.forEach { appContainer.recentVideoRepository.persistReadPermission(it) }
                        welcomeViewModel.importMultipleVideos(uris) { importedUris ->
                            val firstUri = playerViewModel.setVideoQueue(importedUris, startIndex = 0, shuffle = false)
                            if (firstUri != null) {
                                musicViewModel.clearVideoTakeover()
                                navController.navigate(MarqueeRoute.Player(RouteUriCodec.encode(firstUri))) {
                                    launchSingleTop = true
                                }
                            }
                        }
                    }
                }

                val addFolderLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocumentTree(),
                ) { treeUri: Uri? ->
                    if (treeUri != null) {
                        appContainer.folderRepository.importFolder(treeUri)
                    }
                }

                val addMusicSongsLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments(),
                ) { uris: List<Uri> ->
                    if (uris.isNotEmpty()) {
                        musicViewModel.addSongs(uris)
                    }
                }

                val importM3uFileLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri: Uri? ->
                    if (uri != null) {
                        lifecycleScope.launch {
                            when (val result = appContainer.streamRepository.importLocalPlaylist(uri)) {
                                is com.example.data.PlaylistImportResult.Imported -> {
                                    Toast.makeText(
                                        this@MainActivity,
                                        getString(R.string.streams_imported_playlist, result.channelCount, result.playlistName),
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                                is com.example.data.PlaylistImportResult.PlayDirectly -> {
                                    musicViewModel.clearVideoTakeover()
                                    playerViewModel.setVideoQueue(
                                        uris = listOf(result.url),
                                        startIndex = 0,
                                        shuffle = false,
                                        titlesByUri = mapOf(result.url to result.title),
                                    )
                                    navController.navigate(MarqueeRoute.Player(RouteUriCodec.encode(result.url))) {
                                        launchSingleTop = true
                                    }
                                }
                                is com.example.data.PlaylistImportResult.Failed -> {
                                    Toast.makeText(this@MainActivity, result.reason, Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }
                }

                val openTorrentFileLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri: Uri? ->
                    if (uri != null) {
                        selectedTab = HomeTab.STREAMS
                        openTorrentsCounter++
                        lifecycleScope.launch {
                            when (val result = appContainer.torrentRepository.addLocalTorrentFile(uri)) {
                                is com.example.torrent.AddTorrentResult.Started -> {
                                    Toast.makeText(
                                        this@MainActivity,
                                        if (result.alreadyExists) R.string.torrent_exists_toast else R.string.torrent_started_toast,
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                                is com.example.torrent.AddTorrentResult.Failed -> {
                                    Toast.makeText(this@MainActivity, result.message, Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }
                }

                val openSubtitleLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri: Uri? ->
                    if (uri != null) {
                        playerViewModel.loadExternalSubtitle(uri)
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = MarqueeRoute.Welcome,
                    enterTransition = {
                        fadeIn(tween(navDuration, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(navDuration, easing = FastOutSlowInEasing)) { it / 16 } +
                            scaleIn(tween(navDuration, easing = FastOutSlowInEasing), initialScale = 0.98f)
                    },
                    exitTransition = {
                        fadeOut(tween(navDuration, easing = FastOutSlowInEasing)) +
                            slideOutHorizontally(tween(navDuration, easing = FastOutSlowInEasing)) { -it / 20 }
                    },
                    popEnterTransition = {
                        fadeIn(tween(navDuration, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(navDuration, easing = FastOutSlowInEasing)) { -it / 20 } +
                            scaleIn(tween(navDuration, easing = FastOutSlowInEasing), initialScale = 0.985f)
                    },
                    popExitTransition = {
                        fadeOut(tween(navDuration, easing = FastOutSlowInEasing)) +
                            slideOutHorizontally(tween(navDuration, easing = FastOutSlowInEasing)) { it / 16 }
                    },
                ) {
                    composable<MarqueeRoute.Welcome> {
                        isOnPlayerRoute = false
                        HomeHubScreen(
                            selectedTab = selectedTab,
                            onSelectTab = { selectedTab = it },
                            welcomeViewModel = welcomeViewModel,
                            musicViewModel = musicViewModel,
                            folderRepository = appContainer.folderRepository,
                            streamRepository = appContainer.streamRepository,
                            torrentRepository = appContainer.torrentRepository,
                            openTorrentsRequest = openTorrentsCounter,
                            incomingTorrentLink = incomingMagnetUri,
                            onIncomingTorrentConsumed = { incomingMagnetUri = null },
                            onOpenVideoPicker = { openVideoLauncher.launch(arrayOf("video/*")) },
                            onAddFolder = { addFolderLauncher.launch(null) },
                            onScanDeviceStorage = onScanDeviceStorage,
                            onImportM3uFile = {
                                importM3uFileLauncher.launch(
                                    arrayOf(
                                        "audio/x-mpegurl",
                                        "application/vnd.apple.mpegurl",
                                        "application/x-mpegurl",
                                        "text/plain",
                                        "application/octet-stream",
                                        "*/*",
                                    )
                                )
                            },
                            onPickTorrentFile = {
                                openTorrentFileLauncher.launch(
                                    arrayOf(
                                        "application/x-bittorrent",
                                        "application/octet-stream",
                                        "*/*",
                                    )
                                )
                            },
                            onOpenRecentVideo = { uri ->
                                musicViewModel.clearVideoTakeover()
                                playerViewModel.setVideoQueue(emptyList())
                                navController.navigate(MarqueeRoute.Player(RouteUriCodec.encode(uri))) {
                                    launchSingleTop = true
                                }
                            },
                            onOpenVideoQueue = { uris, startIdx, shuffle ->
                                val target = playerViewModel.setVideoQueue(uris, startIdx, shuffle)
                                if (target != null) {
                                    musicViewModel.clearVideoTakeover()
                                    navController.navigate(MarqueeRoute.Player(RouteUriCodec.encode(target))) {
                                        launchSingleTop = true
                                    }
                                }
                            },
                            onOpenStreamQueue = { urls, startIdx, titles ->
                                val target = playerViewModel.setVideoQueue(
                                    uris = urls,
                                    startIndex = startIdx,
                                    shuffle = false,
                                    titlesByUri = titles,
                                )
                                if (target != null) {
                                    musicViewModel.clearVideoTakeover()
                                    navController.navigate(MarqueeRoute.Player(RouteUriCodec.encode(target))) {
                                        launchSingleTop = true
                                    }
                                }
                            },
                            onPlayLocalTorrentAudio = { audioUri ->
                                musicViewModel.openExternalAudioUri(audioUri) {
                                    navController.navigate(MarqueeRoute.MusicPlayer) {
                                        launchSingleTop = true
                                    }
                                }
                            },
                            onAddMusicSongs = { addMusicSongsLauncher.launch(arrayOf("audio/*")) },
                            onOpenMusicPlayer = {
                                navController.navigate(MarqueeRoute.MusicPlayer) {
                                    launchSingleTop = true
                                }
                            },
                            onOpenSettings = { navController.navigate(MarqueeRoute.Settings) },
                            onOpenHelp = { navController.navigate(MarqueeRoute.Help) },
                            onOpenAbout = { navController.navigate(MarqueeRoute.About) },
                        )
                    }

                    composable<MarqueeRoute.Player> { backStackEntry ->
                        val route = backStackEntry.toRoute<MarqueeRoute.Player>()
                        isOnPlayerRoute = true
                        PlayerScreen(
                            viewModel = playerViewModel,
                            videoUri = RouteUriCodec.decode(route.videoUri),
                            isInPipMode = isInPipMode,
                            onBack = { navController.popBackStack() },
                            onOpenVideoPicker = { openVideoLauncher.launch(arrayOf("video/*")) },
                            onOpenSubtitlePicker = {
                                openSubtitleLauncher.launch(
                                    arrayOf(
                                        "application/x-subrip",
                                        "text/vtt",
                                        "text/plain",
                                        "application/octet-stream",
                                        "*/*",
                                    )
                                )
                            },
                            onOpenSettings = { navController.navigate(MarqueeRoute.Settings) },
                            onEnterPip = { enterPipIfPossible() },
                        )
                    }

                    composable<MarqueeRoute.MusicPlayer>(
                        enterTransition = {
                            fadeIn(tween(navDuration)) + slideInVertically(tween(navDuration)) { it / 6 }
                        },
                        popExitTransition = {
                            fadeOut(tween(navDuration)) + slideOutVertically(tween(navDuration)) { it / 5 }
                        },
                    ) {
                        isOnPlayerRoute = false
                        MusicPlayerScreen(
                            viewModel = musicViewModel,
                            onBack = { navController.popBackStack() },
                            onAddSongs = { addMusicSongsLauncher.launch(arrayOf("audio/*")) },
                            onOpenSettings = { navController.navigate(MarqueeRoute.Settings) },
                        )
                    }

                    composable<MarqueeRoute.Settings> {
                        isOnPlayerRoute = false
                        SettingsScreen(
                            viewModel = settingsViewModel,
                            onBack = { navController.popBackStack() },
                            onScanDeviceStorage = onScanDeviceStorage,
                            onAddSongs = { addMusicSongsLauncher.launch(arrayOf("audio/*")) },
                            onAddVideos = { openVideoLauncher.launch(arrayOf("video/*")) },
                        )
                    }

                    composable<MarqueeRoute.Help> {
                        isOnPlayerRoute = false
                        HelpScreen(
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable<MarqueeRoute.About> {
                        isOnPlayerRoute = false
                        AboutScreen(
                            onBack = { navController.popBackStack() },
                        )
                    }
                }

                if (showFirstScanDialog) {
                    GlassDialog(
                        onDismissRequest = {
                            showFirstScanDialog = false
                            settingsViewModel.setInitialDeviceScanDone(true)
                        },
                        darkTheme = darkTheme,
                        title = {
                            Text(text = stringResource(R.string.device_scan_dialog_title))
                        },
                        text = {
                            Text(text = stringResource(R.string.device_scan_dialog_message))
                        },
                        confirmButton = {
                            GlassButton(
                                onClick = {
                                    showFirstScanDialog = false
                                    settingsViewModel.setInitialDeviceScanDone(true)
                                    devicePermissionLauncher.launch(DeviceMediaPermissions.requiredPermissions())
                                },
                                primary = true,
                                darkTheme = darkTheme,
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                modifier = Modifier.testTag("first_scan_confirm_button"),
                            ) {
                                Text(
                                    text = stringResource(R.string.device_scan_dialog_confirm),
                                    color = Color.White,
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    showFirstScanDialog = false
                                    settingsViewModel.setInitialDeviceScanDone(true)
                                },
                                modifier = Modifier.testTag("first_scan_later_button"),
                            ) {
                                Text(text = stringResource(R.string.device_scan_dialog_later))
                            }
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        // Keep music playing seamlessly in background; only pause video when background audio setting is off.
        if (!isInPictureInPictureMode && !isChangingConfigurations && !musicViewModel.isAudioPlaying()) {
            playerViewModel.pauseIfNotBackgroundAllowed()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isOnPlayerRoute && playerViewModel.uiState.value.isPlaying && !playerViewModel.settings.value.backgroundAudio) {
            enterPipIfPossible()
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(com.example.torrent.TorrentDownloadService.EXTRA_OPEN_TORRENTS_TAB, false)) {
            openTorrentsCounter++
        }
        if (intent.action != Intent.ACTION_VIEW) return
        val data = intent.data ?: return
        if (data.scheme.equals("magnet", ignoreCase = true)) {
            incomingMagnetUri = data.toString()
            openTorrentsCounter++
            return
        }
        val mime = intent.type?.lowercase() ?: contentResolver.getType(data)?.lowercase().orEmpty()
        if (mime.startsWith("audio/")) {
            incomingAudioUri = data
        } else {
            appContainer.recentVideoRepository.persistReadPermission(data)
            incomingVideoUri = data.toString()
        }
    }

    private fun buildPipParams(): PictureInPictureParams {
        val state = playerViewModel.uiState.value
        val aspectRatio = if (state.videoWidth > 0 && state.videoHeight > 0) {
            val rawRatio = state.videoWidth.toFloat() / state.videoHeight.toFloat()
            val clamped = rawRatio.coerceIn(0.42f, 2.38f)
            Rational((clamped * 1000).toInt(), 1000)
        } else {
            Rational(16, 9)
        }

        val toggleIntent = PendingIntent.getBroadcast(
            this,
            if (state.isPlaying) 1 else 2,
            Intent(ACTION_PIP_TOGGLE_PLAY).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val actionIcon = Icon.createWithResource(
            this,
            if (state.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
        )
        val actionTitle = getString(if (state.isPlaying) R.string.cd_pause else R.string.cd_play)

        val remoteAction = RemoteAction(actionIcon, actionTitle, actionTitle, toggleIntent)

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(aspectRatio)
            .setActions(listOf(remoteAction))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setSeamlessResizeEnabled(true)
        }

        return builder.build()
    }

    private fun enterPipIfPossible() {
        runCatching {
            enterPictureInPictureMode(buildPipParams())
        }
    }

    private fun updatePipParams() {
        if (isInPictureInPictureMode) {
            runCatching {
                setPictureInPictureParams(buildPipParams())
            }
        }
    }

    private fun enableHighRefreshRate() {
        runCatching {
            val dm = getSystemService(DisplayManager::class.java) ?: return
            val defaultDisplay = dm.getDisplay(Display.DEFAULT_DISPLAY) ?: return
            val currentMode = defaultDisplay.mode
            val bestMode = defaultDisplay.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }
                ?: return
            if (bestMode.modeId != currentMode.modeId && bestMode.refreshRate > currentMode.refreshRate) {
                val attrs = window.attributes
                attrs.preferredDisplayModeId = bestMode.modeId
                window.attributes = attrs
            }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipReceiver) }
        super.onDestroy()
    }

    companion object {
        private const val ACTION_PIP_TOGGLE_PLAY = "com.example.marquee.ACTION_PIP_TOGGLE_PLAY"
    }
}

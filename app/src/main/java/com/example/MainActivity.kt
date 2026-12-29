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
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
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
import com.example.ui.player.PlayerScreen
import com.example.ui.settings.SettingsScreen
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
        )
    }

    private val playerViewModel: PlayerViewModel by viewModels {
        PlayerViewModel.Factory(
            appContext = applicationContext,
            recentVideoRepository = appContainer.recentVideoRepository,
            settingsRepository = appContainer.settingsRepository,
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
            MarqueeTheme(darkTheme = darkTheme) {
                val reduceMotion = LocalReduceMotion.current
                val navDuration = if (reduceMotion) 0 else GlassMotion.NAV_TRANSITION_MS
                val navController = rememberNavController()
                val playerState by playerViewModel.uiState.collectAsStateWithLifecycle()
                var selectedTab by rememberSaveable { mutableStateOf(HomeTab.VIDEO) }

                LaunchedEffect(playerState.isPlaying, playerState.videoWidth, playerState.videoHeight, isInPipMode) {
                    if (isInPipMode) {
                        updatePipParams()
                    }
                }

                // Route external ACTION_VIEW video/* intents
                LaunchedEffect(incomingVideoUri) {
                    val uri = incomingVideoUri ?: return@LaunchedEffect
                    incomingVideoUri = null
                    selectedTab = HomeTab.VIDEO
                    musicViewModel.clearVideoTakeover()
                    navController.navigate(MarqueeRoute.Player(uri)) {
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

                val openVideoLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri: Uri? ->
                    if (uri != null) {
                        appContainer.recentVideoRepository.persistReadPermission(uri)
                        musicViewModel.clearVideoTakeover()
                        navController.navigate(MarqueeRoute.Player(uri.toString())) {
                            launchSingleTop = true
                        }
                    }
                }

                val addMusicSongsLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments(),
                ) { uris: List<Uri> ->
                    if (uris.isNotEmpty()) {
                        musicViewModel.addSongs(uris)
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
                        fadeIn(tween(navDuration)) +
                            slideInHorizontally(tween(navDuration)) { it / 14 } +
                            scaleIn(tween(navDuration), initialScale = 0.97f)
                    },
                    exitTransition = {
                        fadeOut(tween(navDuration)) +
                            slideOutHorizontally(tween(navDuration)) { -it / 18 }
                    },
                    popEnterTransition = {
                        fadeIn(tween(navDuration)) +
                            slideInHorizontally(tween(navDuration)) { -it / 18 } +
                            scaleIn(tween(navDuration), initialScale = 0.98f)
                    },
                    popExitTransition = {
                        fadeOut(tween(navDuration)) +
                            slideOutHorizontally(tween(navDuration)) { it / 14 }
                    },
                ) {
                    composable<MarqueeRoute.Welcome> {
                        isOnPlayerRoute = false
                        HomeHubScreen(
                            selectedTab = selectedTab,
                            onSelectTab = { selectedTab = it },
                            welcomeViewModel = welcomeViewModel,
                            musicViewModel = musicViewModel,
                            onOpenVideoPicker = { openVideoLauncher.launch(arrayOf("video/*")) },
                            onOpenRecentVideo = { uri ->
                                musicViewModel.clearVideoTakeover()
                                navController.navigate(MarqueeRoute.Player(uri)) {
                                    launchSingleTop = true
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
                            videoUri = route.videoUri,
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
        if (intent?.action != Intent.ACTION_VIEW) return
        val data = intent.data ?: return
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

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipReceiver) }
        super.onDestroy()
    }

    companion object {
        private const val ACTION_PIP_TOGGLE_PLAY = "com.example.marquee.ACTION_PIP_TOGGLE_PLAY"
    }
}

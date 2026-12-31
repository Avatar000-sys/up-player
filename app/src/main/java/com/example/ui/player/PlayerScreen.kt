package com.example.ui.player

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.os.Build
import android.util.TypedValue
import android.view.accessibility.AccessibilityManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.VideoScaleMode
import com.example.player.PlayerViewModel
import com.example.player.ScreenshotHelper
import com.example.ui.theme.ArtworkGlassBackdrop
import com.example.ui.theme.LocalGlassAccent
import com.example.ui.theme.LocalGlassSecondary
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalVideoPlaybackActive
import com.example.ui.theme.PlayerBackground
import com.example.ui.theme.PlayerControlSurfaceStrong
import com.example.ui.theme.PlayerGlassPanel
import com.example.ui.theme.PlayerOnControl
import com.example.ui.theme.rememberAnimatedArtworkPalette
import com.example.ui.theme.rememberArtworkBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel,
    videoUri: String,
    isInPipMode: Boolean,
    onBack: () -> Unit,
    onOpenVideoPicker: () -> Unit,
    onOpenSubtitlePicker: () -> Unit,
    onOpenSettings: () -> Unit,
    onEnterPip: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val controller by viewModel.controllerFlow.collectAsStateWithLifecycle()

    var controlsVisible by remember { mutableStateOf(true) }
    var showUnlockButton by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var isDraggingSeek by remember { mutableStateOf(false) }
    var isMenuExpanded by remember { mutableStateOf(false) }
    var showTracksSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showAbLoopSheet by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }

    var gestureOverlay by remember { mutableStateOf<GestureOverlayState>(GestureOverlayState.None) }
    var scrubStartMs by remember { mutableLongStateOf(0L) }
    var scrubCurrentMs by remember { mutableLongStateOf(0L) }
    var windowBrightness by remember { mutableFloatStateOf(-1f) }
    var overlayClearToken by remember { mutableIntStateOf(0) }
    var manualRotateOverrideLandscape by remember { mutableStateOf<Boolean?>(null) }
    val seekAccumulator = remember { DoubleTapSeekAccumulator() }
    val currentPositionMs by rememberUpdatedState(state.positionMs)
    val currentDurationMs by rememberUpdatedState(state.durationMs)
    val currentScaleMode by rememberUpdatedState(state.scaleMode)
    val currentIsLocked by rememberUpdatedState(state.isLocked)
    val currentGesturesEnabled by rememberUpdatedState(settings.gesturesEnabled)
    val currentSkipDurationSec by rememberUpdatedState(settings.skipDurationSec)

    val triggerRelativeSeek: (isForward: Boolean, stepSeconds: Int) -> Unit = { isForward, stepSeconds ->
        val safeStep = stepSeconds.coerceAtLeast(1)
        viewModel.skipBySeconds(if (isForward) safeStep else -safeStep)
        val accumulated = seekAccumulator.registerSeek(
            isForward = isForward,
            stepSeconds = safeStep,
            nowMs = System.currentTimeMillis(),
        )
        gestureOverlay = GestureOverlayState.DoubleTapSeek(
            isForward = accumulated.isForward,
            seconds = accumulated.totalSeconds,
            pulse = accumulated.pulse,
        )
        overlayClearToken++
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val focusRequester = remember { FocusRequester() }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    val isTalkBackActive = remember(context) {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        am?.isTouchExplorationEnabled == true
    }

    val savedMsg = stringResource(R.string.screenshot_saved)
    val failedMsg = stringResource(R.string.screenshot_failed)
    val deniedMsg = stringResource(R.string.screenshot_permission_denied)

    val triggerScreenshot: () -> Unit = {
        scope.launch {
            val ok = ScreenshotHelper.captureAndSave(
                context = context,
                playerView = playerViewRef,
                videoTitle = state.title,
            )
            snackbarHostState.showSnackbar(if (ok) savedMsg else failedMsg)
        }
    }

    val legacyStoragePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            triggerScreenshot()
        } else {
            scope.launch { snackbarHostState.showSnackbar(deniedMsg) }
        }
    }

    val requestScreenshot: () -> Unit = {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                triggerScreenshot()
            } else {
                legacyStoragePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        } else {
            triggerScreenshot()
        }
    }

    // Load video on launch / URI change
    LaunchedEffect(videoUri) {
        viewModel.openVideo(videoUri)
    }

    // Collect one-shot messages (subtitle loaded, validation error, etc.)
    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Focus keyboard shortcut container
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    // Keep screen on ONLY while playing
    DisposableEffect(activity, state.isPlaying) {
        if (activity != null) {
            if (state.isPlaying) {
                activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Sync mobile navigation buttons & status bar with video player controls auto-hide
    val shouldHideSystemBars = !isInPipMode &&
        state.error == null &&
        (state.isLocked || !controlsVisible)
    ImmersiveSystemBarsEffect(
        hideBars = shouldHideSystemBars,
        onSystemBarsRevealed = {
            if (state.isLocked) {
                showUnlockButton = true
            } else {
                controlsVisible = true
                interactionTick++
            }
        },
    )

    // Automatically rotate video according to physical device position (paused when locked or in PiP)
    DeviceAutoRotateEffect(
        activity = activity,
        enabled = settings.autoRotateVideo,
        isLocked = state.isLocked,
        isInPipMode = isInPipMode,
        manualOverrideLandscape = manualRotateOverrideLandscape,
        onClearManualOverride = { manualRotateOverrideLandscape = null },
    )

    // Restore brightness and orientation on leaving player
    DisposableEffect(activity) {
        onDispose {
            viewModel.saveCurrentProgress()
            activity?.let { act ->
                val lp = act.window.attributes
                if (lp.screenBrightness >= 0f) {
                    lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    act.window.attributes = lp
                }
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    // Always reveal controls when paused, ended, or TalkBack active
    LaunchedEffect(state.isPlaying, state.isEnded, state.isLocked) {
        if (state.isLocked) {
            controlsVisible = false
        } else if (!state.isPlaying || state.isEnded || isTalkBackActive) {
            controlsVisible = true
        }
    }

    // Auto-hide controls after configured playback delay unless interacting, paused, or TalkBack is on
    LaunchedEffect(
        controlsVisible,
        state.isPlaying,
        state.isEnded,
        isDraggingSeek,
        isMenuExpanded,
        showTracksSheet,
        showSpeedSheet,
        showAbLoopSheet,
        showSleepSheet,
        showInfoDialog,
        interactionTick,
        isTalkBackActive,
        state.isLocked,
        settings.controlsAutoHideSec,
    ) {
        if (
            controlsVisible &&
            state.isPlaying &&
            !state.isEnded &&
            !isDraggingSeek &&
            !isMenuExpanded &&
            !showTracksSheet &&
            !showSpeedSheet &&
            !showAbLoopSheet &&
            !showSleepSheet &&
            !showInfoDialog &&
            !isTalkBackActive &&
            !state.isLocked
        ) {
            delay(settings.controlsAutoHideSec * 1_000L)
            controlsVisible = false
        }
    }

    // Auto-hide brief unlock pill when locked
    LaunchedEffect(showUnlockButton, state.isLocked) {
        if (showUnlockButton && state.isLocked) {
            delay(3_000L)
            showUnlockButton = false
        }
    }

    // Auto-clear transient gesture overlays
    LaunchedEffect(overlayClearToken) {
        if (overlayClearToken > 0) {
            delay(950L)
            if (gestureOverlay !is GestureOverlayState.SpeedBoost &&
                gestureOverlay !is GestureOverlayState.ScrubPreview
            ) {
                gestureOverlay = GestureOverlayState.None
                seekAccumulator.reset()
            }
        }
    }

    // Hardware back handling: exit fullscreen first, otherwise save and go back
    BackHandler {
        if (state.isFullscreen) {
            viewModel.setFullscreen(false)
        } else {
            viewModel.saveCurrentProgress()
            onBack()
        }
    }

    val adjustVolumeByStep: (Int) -> Unit = { direction ->
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val nextVol = (currentVol + direction).coerceIn(0, maxVol)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
        gestureOverlay = GestureOverlayState.Volume(nextVol.toFloat() / maxVol.toFloat())
        overlayClearToken++
    }

    val edgeGuardPx = with(density) { 24.dp.toPx() }
    val fadeDuration = if (reduceMotion) 0 else 200
    val posterBackdrop = rememberArtworkBackdrop(artworkPath = state.posterPath, darkTheme = true)
    val posterPalette = rememberAnimatedArtworkPalette(posterBackdrop.palette)
    val showPosterGlass = !isInPipMode && (state.error != null || state.playbackState == Player.STATE_IDLE)

    CompositionLocalProvider(
        LocalGlassAccent provides posterPalette.primary,
        LocalGlassSecondary provides posterPalette.secondary,
        LocalVideoPlaybackActive provides true,
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PlayerBackground)
            .detectEdgeBarReveal(
                active = shouldHideSystemBars,
                onReveal = {
                    if (currentIsLocked) {
                        showUnlockButton = true
                    } else {
                        controlsVisible = true
                        interactionTick++
                    }
                },
            )
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    keyEvent.isCtrlPressed && keyEvent.key == Key.O -> {
                        onOpenVideoPicker()
                        true
                    }
                    keyEvent.key == Key.Spacebar -> {
                        viewModel.togglePlayPause()
                        controlsVisible = true
                        interactionTick++
                        true
                    }
                    keyEvent.key == Key.DirectionLeft || keyEvent.key == Key.J -> {
                        triggerRelativeSeek(false, if (keyEvent.key == Key.J) DoubleTapSeekZones.DOUBLE_TAP_SEEK_SECONDS else currentSkipDurationSec)
                        true
                    }
                    keyEvent.key == Key.DirectionRight || keyEvent.key == Key.L -> {
                        triggerRelativeSeek(true, if (keyEvent.key == Key.L) DoubleTapSeekZones.DOUBLE_TAP_SEEK_SECONDS else currentSkipDurationSec)
                        true
                    }
                    keyEvent.key == Key.DirectionUp -> {
                        adjustVolumeByStep(1)
                        true
                    }
                    keyEvent.key == Key.DirectionDown -> {
                        adjustVolumeByStep(-1)
                        true
                    }
                    keyEvent.key == Key.M -> {
                        viewModel.toggleMute()
                        controlsVisible = true
                        interactionTick++
                        true
                    }
                    keyEvent.key == Key.F -> {
                        viewModel.setFullscreen(!state.isFullscreen)
                        true
                    }
                    keyEvent.key == Key.Comma -> {
                        viewModel.stepFrame(-1)
                        controlsVisible = true
                        interactionTick++
                        true
                    }
                    keyEvent.key == Key.Period -> {
                        viewModel.stepFrame(1)
                        controlsVisible = true
                        interactionTick++
                        true
                    }
                    keyEvent.key == Key.A -> {
                        viewModel.setLoopPointA()
                        controlsVisible = true
                        interactionTick++
                        true
                    }
                    keyEvent.key == Key.B -> {
                        viewModel.setLoopPointB()
                        controlsVisible = true
                        interactionTick++
                        true
                    }
                    keyEvent.key == Key.C -> {
                        viewModel.clearAbLoop()
                        controlsVisible = true
                        interactionTick++
                        true
                    }
                    keyEvent.key == Key.Escape -> {
                        if (state.isFullscreen) {
                            viewModel.setFullscreen(false)
                        } else {
                            viewModel.saveCurrentProgress()
                            onBack()
                        }
                        true
                    }
                    else -> false
                }
            },
    ) {
        // Video Surface via Media3 PlayerView (no default controller)
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    setShutterBackgroundColor(AndroidColor.BLACK)
                    keepScreenOn = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    playerViewRef = this
                }
            },
            update = { playerView ->
                playerViewRef = playerView
                if (playerView.player !== controller) {
                    playerView.player = controller
                }
                playerView.resizeMode = when (state.scaleMode) {
                    VideoScaleMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    VideoScaleMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                }
                playerView.subtitleView?.let { subView ->
                    val bgAlpha = (settings.subtitleBgOpacity.coerceIn(0f, 1f) * 255f).roundToInt()
                    val style = CaptionStyleCompat(
                        AndroidColor.WHITE,
                        AndroidColor.argb(bgAlpha, 0, 0, 0),
                        AndroidColor.TRANSPARENT,
                        CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                        AndroidColor.BLACK,
                        null,
                    )
                    subView.setStyle(style)
                    subView.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, settings.subtitleSizeSp)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(currentIsLocked, currentGesturesEnabled) {
                    detectPlayerGestures(
                        isLocked = currentIsLocked,
                        gesturesEnabled = currentGesturesEnabled,
                        edgeGuardPx = edgeGuardPx,
                        onSingleTap = {
                            if (currentIsLocked) {
                                showUnlockButton = !showUnlockButton
                            } else {
                                controlsVisible = !controlsVisible
                                interactionTick++
                            }
                        },
                        onDoubleTapLeft = {
                            triggerRelativeSeek(false, DoubleTapSeekZones.DOUBLE_TAP_SEEK_SECONDS)
                        },
                        onDoubleTapCenter = {
                            viewModel.togglePlayPause()
                            controlsVisible = true
                            interactionTick++
                        },
                        onDoubleTapRight = {
                            triggerRelativeSeek(true, DoubleTapSeekZones.DOUBLE_TAP_SEEK_SECONDS)
                        },
                        onLongPressStart = {
                            viewModel.beginSpeedBoost()
                            gestureOverlay = GestureOverlayState.SpeedBoost
                        },
                        onLongPressEnd = {
                            viewModel.endSpeedBoost()
                            gestureOverlay = GestureOverlayState.None
                        },
                        onHorizontalDragStart = {
                            scrubStartMs = currentPositionMs
                            scrubCurrentMs = currentPositionMs
                            gestureOverlay = GestureOverlayState.ScrubPreview(scrubCurrentMs, 0L)
                        },
                        onHorizontalDragDelta = { deltaPx, widthPx ->
                            val dur = currentDurationMs
                            val spanMs = if (dur > 0L) {
                                minOf(dur, 180_000L).toFloat()
                            } else {
                                120_000f
                            }
                            val deltaMs = ((deltaPx / widthPx) * spanMs).toLong()
                            scrubCurrentMs = (scrubCurrentMs + deltaMs).let { candidate ->
                                if (dur > 0L) {
                                    candidate.coerceIn(0L, dur)
                                } else {
                                    candidate.coerceAtLeast(0L)
                                }
                            }
                            gestureOverlay = GestureOverlayState.ScrubPreview(
                                targetMs = scrubCurrentMs,
                                deltaMs = scrubCurrentMs - scrubStartMs,
                            )
                        },
                        onHorizontalDragEnd = {
                            viewModel.seekTo(scrubCurrentMs)
                            gestureOverlay = GestureOverlayState.None
                        },
                        onVerticalLeftDrag = { fractionDelta ->
                            val act = activity ?: return@detectPlayerGestures
                            val lp = act.window.attributes
                            val current = if (windowBrightness >= 0f) {
                                windowBrightness
                            } else if (lp.screenBrightness >= 0f) {
                                lp.screenBrightness
                            } else {
                                0.5f
                            }
                            val next = (current + fractionDelta).coerceIn(0.02f, 1f)
                            windowBrightness = next
                            lp.screenBrightness = next
                            act.window.attributes = lp
                            gestureOverlay = GestureOverlayState.Brightness(next)
                        },
                        onVerticalRightDrag = { fractionDelta ->
                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val curFrac = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol
                            val nextFrac = (curFrac + fractionDelta).coerceIn(0f, 1f)
                            val targetInt = (nextFrac * maxVol).roundToInt().coerceIn(0, maxVol)
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetInt, 0)
                            gestureOverlay = GestureOverlayState.Volume(nextFrac)
                        },
                        onVerticalDragEnd = {
                            overlayClearToken++
                        },
                        onPinchToggle = {
                            val nextMode = if (currentScaleMode == VideoScaleMode.FIT) {
                                VideoScaleMode.FILL
                            } else {
                                VideoScaleMode.FIT
                            }
                            viewModel.toggleScaleMode()
                            gestureOverlay = GestureOverlayState.ScaleChanged(nextMode)
                            overlayClearToken++
                        },
                    )
                },
        )

        // Subtle full-screen poster-reactive glass backdrop while idle or displaying an error
        AnimatedVisibility(
            visible = showPosterGlass && state.posterPath != null,
            enter = fadeIn(tween(fadeDuration)),
            exit = fadeOut(tween(fadeDuration)),
            modifier = Modifier.fillMaxSize(),
        ) {
            ArtworkGlassBackdrop(
                backdrop = posterBackdrop,
                palette = posterPalette,
                darkTheme = true,
                intensity = 0.72f,
            )
        }

        // Buffering spinner (hidden in PiP)
        if (!isInPipMode && state.isBuffering && state.error == null) {
            CircularProgressIndicator(
                color = posterPalette.primary,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp),
            )
        }

        // Gesture feedback overlays (hidden in PiP)
        if (!isInPipMode) {
            GestureFeedbackOverlay(overlayState = gestureOverlay)
        }

        // Controls overlay (hidden in PiP or when locked or showing error)
        if (!isInPipMode && state.error == null) {
            AnimatedVisibility(
                visible = controlsVisible && !state.isLocked,
                enter = fadeIn(tween(fadeDuration)) + scaleIn(tween(fadeDuration), initialScale = 0.985f),
                exit = fadeOut(tween(fadeDuration)) + scaleOut(tween(fadeDuration), targetScale = 0.985f),
                modifier = Modifier.fillMaxSize(),
            ) {
                PlayerControlsOverlay(
                    state = state,
                    skipDurationSec = settings.skipDurationSec,
                    onMenuExpandedChange = { isMenuExpanded = it },
                    onDragStateChange = { isDraggingSeek = it },
                    onBack = {
                        viewModel.saveCurrentProgress()
                        onBack()
                    },
                    onOpenFile = onOpenVideoPicker,
                    onScreenshot = requestScreenshot,
                    onShowVideoInfo = { showInfoDialog = true },
                    onOpenSettings = onOpenSettings,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onReplay = viewModel::replay,
                    onSkipBack = { triggerRelativeSeek(false, currentSkipDurationSec) },
                    onSkipForward = { triggerRelativeSeek(true, currentSkipDurationSec) },
                    onSeekTo = viewModel::seekTo,
                    onToggleRemainingTime = viewModel::toggleRemainingTime,
                    onToggleMute = viewModel::toggleMute,
                    onOpenTracks = { showTracksSheet = true },
                    onOpenSpeed = { showSpeedSheet = true },
                    onToggleLoop = viewModel::toggleLoop,
                    onRotate = {
                        val act = activity ?: return@PlayerControlsOverlay
                        val isCurrentlyLandscape = view.width > view.height
                        val targetLandscape = !isCurrentlyLandscape
                        manualRotateOverrideLandscape = if (settings.autoRotateVideo) targetLandscape else null
                        act.requestedOrientation = if (targetLandscape) {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        } else {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                        }
                    },
                    onEnterPip = onEnterPip,
                    onToggleFullscreen = { viewModel.setFullscreen(!state.isFullscreen) },
                    onToggleScaleMode = {
                        viewModel.toggleScaleMode()
                        val nextMode = if (state.scaleMode == VideoScaleMode.FIT) {
                            VideoScaleMode.FILL
                        } else {
                            VideoScaleMode.FIT
                        }
                        gestureOverlay = GestureOverlayState.ScaleChanged(nextMode)
                        overlayClearToken++
                    },
                    onToggleLock = {
                        viewModel.toggleLock()
                        showUnlockButton = true
                    },
                    onPlayFromStart = viewModel::playFromStart,
                    onDismissResumePrompt = viewModel::dismissResumePrompt,
                    onOpenAbLoop = { showAbLoopSheet = true },
                    onClearAbLoop = viewModel::clearAbLoop,
                    onOpenSleepTimer = { showSleepSheet = true },
                    onStepFrameBack = { viewModel.stepFrame(-1) },
                    onStepFrameForward = { viewModel.stepFrame(1) },
                    onPreviousVideo = viewModel::skipToPreviousVideo,
                    onNextVideo = viewModel::skipToNextVideo,
                    onUserInteraction = { interactionTick++ },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Unlock button when locked
            if (state.isLocked) {
                PlayerLockedOverlay(
                    showUnlockButton = showUnlockButton,
                    onUnlock = {
                        viewModel.toggleLock()
                        controlsVisible = true
                        showUnlockButton = false
                        interactionTick++
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Error overlay with clear next actions
        state.error?.let { error ->
            if (!isInPipMode) {
                PlayerErrorOverlay(
                    error = error,
                    onRetry = viewModel::retryCurrentVideo,
                    onOpenAnother = onOpenVideoPicker,
                    onRemoveFromRecent = viewModel::removeBrokenCurrentFromRecent,
                    onBack = onBack,
                )
            }
        }

        // Snackbar notifications (screenshot saved, subtitle loaded, invalid subtitle)
        if (!isInPipMode) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 128.dp, start = 16.dp, end = 16.dp),
            ) { data ->
                PlayerGlassPanel(
                    shape = RoundedCornerShape(18.dp),
                    strong = true,
                    accentGlow = true,
                ) {
                    Text(
                        text = data.visuals.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = PlayerOnControl,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    )
                }
            }
        }
    }

    if (showTracksSheet && !isInPipMode) {
        TracksSheet(
            videoTracks = state.videoTracks,
            isVideoQualityAuto = state.isVideoQualityAuto,
            activeVideoQualityLabel = state.activeVideoQualityLabel,
            audioTracks = state.audioTracks,
            subtitleTracks = state.subtitleTracks,
            subtitlesDisabled = state.subtitlesDisabled,
            onSelectVideoQuality = viewModel::selectVideoQuality,
            onSelectAudio = viewModel::selectAudioTrack,
            onSelectSubtitle = viewModel::selectSubtitleTrack,
            onLoadExternalSubtitle = onOpenSubtitlePicker,
            onDismiss = { showTracksSheet = false },
        )
    }

    if (showSpeedSheet && !isInPipMode) {
        SpeedSheet(
            currentSpeed = state.playbackSpeed,
            onSelectSpeed = viewModel::setPlaybackSpeed,
            onDismiss = { showSpeedSheet = false },
        )
    }

    if (showAbLoopSheet && !isInPipMode) {
        AbLoopSheet(
            abLoop = state.abLoop,
            currentPositionMs = state.positionMs,
            onSetA = viewModel::setLoopPointA,
            onSetB = viewModel::setLoopPointB,
            onJumpA = viewModel::jumpToLoopPointA,
            onClear = viewModel::clearAbLoop,
            onDismiss = { showAbLoopSheet = false },
        )
    }

    if (showSleepSheet && !isInPipMode) {
        VideoSleepTimerSheet(
            selected = state.sleepTimerOption,
            onSelect = viewModel::setSleepTimer,
            onDismiss = { showSleepSheet = false },
        )
    }

    if (showInfoDialog && !isInPipMode) {
        state.videoInfo?.let { info ->
            VideoInfoDialog(
                info = info,
                onDismiss = { showInfoDialog = false },
            )
        }
    }
    }
}

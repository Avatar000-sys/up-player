package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.R
import com.example.data.RecentVideoEntity
import com.example.data.RecentVideoRepository
import com.example.data.StreamRepository
import com.example.data.StreamUrlValidator
import com.example.data.SubtitleValidator
import com.example.data.TrackOption
import com.example.data.VideoError
import com.example.data.VideoErrorKind
import com.example.data.VideoInfo
import com.example.data.VideoScaleMode
import com.example.settings.AppSettings
import com.example.settings.SettingsRepository
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import java.io.FileNotFoundException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import javax.net.ssl.SSLException

class PlayerViewModel(
    private val appContext: Context,
    private val recentVideoRepository: RecentVideoRepository,
    private val settingsRepository: SettingsRepository,
    private val streamRepository: StreamRepository? = null,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppSettings(),
    )

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val _controllerFlow = MutableStateFlow<MediaController?>(null)
    val controllerFlow: StateFlow<MediaController?> = _controllerFlow.asStateFlow()

    private val _messages = MutableSharedFlow<String>()
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingUriToOpen: String? = null
    private var progressJob: Job? = null
    private var sleepJob: Job? = null
    private var autoSaveCounter = 0
    private var previousVolume = 1f
    private var speedBeforeBoost = 1f
    private var currentExternalSubConfig: MediaItem.SubtitleConfiguration? = null
    private var cachedFileSize: Long? = null
    private var cachedMimeType: String? = null
    private var retriedStreamWithoutMimeHint = false
    private val queueTitles = mutableMapOf<String, String>()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying) }
            if (!isPlaying) {
                saveCurrentProgress()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val controller = mediaController
            val duration = controller?.duration?.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
            val unknownDuration = playbackState == Player.STATE_READY && duration <= 0L
            _uiState.update {
                it.copy(
                    playbackState = playbackState,
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    isEnded = playbackState == Player.STATE_ENDED,
                    durationMs = if (duration > 0L) duration else it.durationMs,
                    hasUnknownDuration = unknownDuration,
                )
            }
            if (playbackState == Player.STATE_READY) {
                val uri = _uiState.value.currentUri
                if (uri != null && duration > 0L && !StreamUrlValidator.isNetworkStream(uri)) {
                    viewModelScope.launch {
                        recentVideoRepository.updateDimensions(
                            uri = uri,
                            width = _uiState.value.videoWidth,
                            height = _uiState.value.videoHeight,
                            durationMs = duration,
                        )
                    }
                }
                refreshVideoInfo()
            }
            if (playbackState == Player.STATE_ENDED) {
                saveCurrentProgress()
                if (_uiState.value.sleepTimerOption == SleepTimerOption.END_OF_TRACK) {
                    clearSleepTimer()
                } else if (!_uiState.value.isLooping && _uiState.value.hasNextVideo) {
                    skipToNextVideo()
                }
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _uiState.update {
                    it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height)
                }
                val uri = _uiState.value.currentUri
                val dur = _uiState.value.durationMs
                if (uri != null && !StreamUrlValidator.isNetworkStream(uri)) {
                    viewModelScope.launch {
                        recentVideoRepository.updateDimensions(
                            uri = uri,
                            width = videoSize.width,
                            height = videoSize.height,
                            durationMs = dur,
                        )
                    }
                }
                refreshVideoInfo()
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            updateTracksFromController(tracks)
            refreshVideoInfo()
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            if (!_uiState.value.isSpeedBoostActive) {
                _uiState.update { it.copy(playbackSpeed = playbackParameters.speed) }
            }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _uiState.update { it.copy(isLooping = repeatMode == Player.REPEAT_MODE_ONE) }
        }

        override fun onVolumeChanged(volume: Float) {
            _uiState.update { it.copy(isMuted = volume == 0f) }
        }

        override fun onPlayerError(error: PlaybackException) {
            handlePlaybackError(error)
        }
    }

    init {
        connectToService()
        startProgressLoop()
    }

    private fun connectToService() {
        val sessionToken = SessionToken(
            appContext,
            ComponentName(appContext, PlaybackService::class.java),
        )
        val future = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                val controller = runCatching { future.get() }.getOrNull() ?: return@addListener
                mediaController = controller
                _controllerFlow.value = controller
                controller.addListener(playerListener)
                syncStateFromController(controller)

                val pending = pendingUriToOpen
                if (pending != null) {
                    pendingUriToOpen = null
                    openVideo(pending, forceReload = true)
                }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    private fun syncStateFromController(controller: MediaController) {
        val duration = controller.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        _uiState.update {
            it.copy(
                isPlaying = controller.isPlaying,
                isBuffering = controller.playbackState == Player.STATE_BUFFERING,
                isEnded = controller.playbackState == Player.STATE_ENDED,
                playbackState = controller.playbackState,
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                bufferedPositionMs = controller.bufferedPosition.coerceAtLeast(0L),
                durationMs = duration,
                isLooping = controller.repeatMode == Player.REPEAT_MODE_ONE,
                playbackSpeed = controller.playbackParameters.speed,
                isMuted = controller.volume == 0f,
                videoWidth = controller.videoSize.width,
                videoHeight = controller.videoSize.height,
            )
        }
        updateTracksFromController(controller.currentTracks)
        refreshVideoInfo()
    }

    fun setVideoQueue(
        uris: List<String>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        titlesByUri: Map<String, String> = emptyMap(),
    ): String? {
        queueTitles.clear()
        if (titlesByUri.isNotEmpty()) {
            queueTitles.putAll(titlesByUri)
        }
        if (uris.isEmpty()) {
            _uiState.update { it.copy(videoQueue = emptyList(), videoQueueIndex = -1) }
            return null
        }
        val queue = if (shuffle && uris.size > 1) uris.shuffled() else uris
        val safeIdx = if (shuffle) 0 else startIndex.coerceIn(0, queue.lastIndex)
        _uiState.update { it.copy(videoQueue = queue, videoQueueIndex = safeIdx) }
        return queue[safeIdx]
    }

    fun skipToPreviousVideo() {
        val state = _uiState.value
        val prevIdx = VideoQueueHelper.previousIndex(state.videoQueueIndex, state.videoQueue.size) ?: return
        val targetUri = state.videoQueue[prevIdx]
        _uiState.update { it.copy(videoQueueIndex = prevIdx) }
        openVideo(targetUri, forceReload = true)
    }

    fun skipToNextVideo() {
        val state = _uiState.value
        val nextIdx = VideoQueueHelper.nextIndex(state.videoQueueIndex, state.videoQueue.size) ?: return
        val targetUri = state.videoQueue[nextIdx]
        _uiState.update { it.copy(videoQueueIndex = nextIdx) }
        openVideo(targetUri, forceReload = true)
    }

    fun openVideo(uriString: String, forceReload: Boolean = false) {
        val controller = mediaController
        if (controller == null) {
            pendingUriToOpen = uriString
            return
        }

        if (!forceReload && _uiState.value.currentUri == uriString && controller.mediaItemCount > 0 && _uiState.value.error == null) {
            return
        }

        val currentQueue = _uiState.value.videoQueue
        val queueIdx = currentQueue.indexOf(uriString)
        if (queueIdx >= 0) {
            _uiState.update { it.copy(videoQueueIndex = queueIdx) }
        }

        val isNetworkStream = StreamUrlValidator.isNetworkStream(uriString)
        val uri = Uri.parse(uriString)
        if (!isNetworkStream) {
            recentVideoRepository.persistReadPermission(uri)
        }

        viewModelScope.launch {
            if (isNetworkStream) {
                val validUrl = StreamUrlValidator.normalizeAndValidateStreamUrl(uriString)
                if (validUrl == null) {
                    _uiState.update {
                        it.copy(
                            currentUri = uriString,
                            title = StreamUrlValidator.deriveTitleFromUrl(uriString),
                            error = VideoError(
                                kind = VideoErrorKind.NETWORK_ERROR,
                                title = appContext.getString(R.string.error_title_network),
                                message = appContext.getString(R.string.stream_invalid_url),
                                uri = uriString,
                                canOfferRemoveFromRecent = false,
                            ),
                            isPlaying = false,
                            isBuffering = false,
                            isInRecentHistory = false,
                            posterPath = null,
                        )
                    }
                    return@launch
                }

                if (_uiState.value.currentUri != uriString) {
                    currentExternalSubConfig = null
                }

                val currentSettings = settingsRepository.settings.first()
                val savedStream = streamRepository?.getStreamByUrl(validUrl)
                val displayTitle = queueTitles[validUrl]
                    ?: savedStream?.title
                    ?: StreamUrlValidator.deriveTitleFromUrl(validUrl)
                val mimeHint = StreamUrlValidator.inferMimeType(validUrl)
                retriedStreamWithoutMimeHint = false
                cachedFileSize = null
                cachedMimeType = mimeHint

                _uiState.update {
                    it.copy(
                        currentUri = validUrl,
                        title = displayTitle,
                        error = null,
                        isEnded = false,
                        positionMs = 0L,
                        durationMs = 0L,
                        hasUnknownDuration = false,
                        externalSubtitleName = currentExternalSubConfig?.label,
                        resumePromptPositionMs = null,
                        isInRecentHistory = false,
                        isLocked = false,
                        scaleMode = VideoScaleMode.FIT,
                        isSpeedBoostActive = false,
                        abLoop = AbLoopState(),
                        videoFrameRateHz = 0f,
                        posterPath = null,
                    )
                }

                val mediaItem = buildMediaItem(
                    uri = Uri.parse(validUrl),
                    title = displayTitle,
                    subtitleConfig = currentExternalSubConfig,
                    mimeTypeHint = mimeHint,
                )
                controller.repeatMode = if (currentSettings.loopByDefault) {
                    Player.REPEAT_MODE_ONE
                } else {
                    Player.REPEAT_MODE_OFF
                }
                resetVideoQualityToAuto(controller)
                controller.setMediaItem(mediaItem, 0L)
                controller.prepare()
                controller.playWhenReady = true
                speedBeforeBoost = controller.playbackParameters.speed

                streamRepository?.markPlayed(validUrl)
                refreshVideoInfo()
                return@launch
            }

            val existingRecent = recentVideoRepository.getByUri(uriString)
            val access = recentVideoRepository.inspectAccess(uri)
            if (access != RecentVideoRepository.UriAccessResult.Ok) {
                val error = when (access) {
                    RecentVideoRepository.UriAccessResult.PermissionRevoked -> VideoError(
                        kind = VideoErrorKind.PERMISSION_REVOKED,
                        title = appContext.getString(R.string.error_title_permission),
                        message = appContext.getString(R.string.error_msg_permission),
                        uri = uriString,
                        canOfferRemoveFromRecent = existingRecent != null,
                    )
                    else -> VideoError(
                        kind = VideoErrorKind.FILE_NOT_FOUND,
                        title = appContext.getString(R.string.error_title_missing),
                        message = appContext.getString(R.string.error_msg_missing),
                        uri = uriString,
                        canOfferRemoveFromRecent = existingRecent != null,
                    )
                }
                _uiState.update {
                    it.copy(
                        currentUri = uriString,
                        title = existingRecent?.displayName ?: uri.lastPathSegment ?: "Video",
                        error = error,
                        isPlaying = false,
                        isBuffering = false,
                        isInRecentHistory = existingRecent != null,
                        posterPath = existingRecent?.thumbnailPath,
                    )
                }
                return@launch
            }

            // Reset external subtitle when switching to a new video
            if (_uiState.value.currentUri != uriString) {
                currentExternalSubConfig = null
            }

            val currentSettings = settingsRepository.settings.first()
            val metadata = recentVideoRepository.readFileMetadata(uri)
            cachedFileSize = metadata.sizeBytes
            cachedMimeType = metadata.mimeType

            val displayTitle = metadata.displayName
                ?: existingRecent?.displayName
                ?: uri.lastPathSegment?.substringAfterLast('/')
                ?: "Video"

            val shouldResume = currentSettings.resumePlayback &&
                existingRecent != null &&
                existingRecent.shouldOfferResume
            val startPositionMs = if (shouldResume) existingRecent.positionMs else 0L

            _uiState.update {
                it.copy(
                    currentUri = uriString,
                    title = displayTitle,
                    error = null,
                    isEnded = false,
                    positionMs = startPositionMs,
                    durationMs = existingRecent?.durationMs ?: 0L,
                    hasUnknownDuration = false,
                    externalSubtitleName = currentExternalSubConfig?.label,
                    resumePromptPositionMs = if (shouldResume) startPositionMs else null,
                    isInRecentHistory = true,
                    isLocked = false,
                    scaleMode = VideoScaleMode.FIT,
                    isSpeedBoostActive = false,
                    abLoop = AbLoopState(),
                    videoFrameRateHz = 0f,
                    posterPath = existingRecent?.thumbnailPath,
                )
            }

            val mediaItem = buildMediaItem(uri, displayTitle, currentExternalSubConfig)
            controller.repeatMode = if (currentSettings.loopByDefault) {
                Player.REPEAT_MODE_ONE
            } else {
                Player.REPEAT_MODE_OFF
            }
            resetVideoQualityToAuto(controller)
            controller.setMediaItem(mediaItem, startPositionMs)
            controller.prepare()
            controller.playWhenReady = true
            speedBeforeBoost = controller.playbackParameters.speed

            // Persist entry & generate thumbnail asynchronously
            recentVideoRepository.recordVideoOpened(uri)
            refreshVideoInfo()
        }
    }

    private fun buildMediaItem(
        uri: Uri,
        title: String,
        subtitleConfig: MediaItem.SubtitleConfiguration?,
        mimeTypeHint: String? = null,
    ): MediaItem {
        val builder = MediaItem.Builder()
            .setUri(uri)
            .setMediaId(uri.toString())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .build()
            )
        if (!mimeTypeHint.isNullOrBlank()) {
            builder.setMimeType(mimeTypeHint)
        }
        if (subtitleConfig != null) {
            builder.setSubtitleConfigurations(listOf(subtitleConfig))
        }
        return builder.build()
    }

    fun playFromStart() {
        val controller = mediaController ?: return
        controller.seekTo(0L)
        controller.play()
        _uiState.update { it.copy(positionMs = 0L, isEnded = false, resumePromptPositionMs = null) }
        saveCurrentProgress(overridePositionMs = 0L)
    }

    fun dismissResumePrompt() {
        _uiState.update { it.copy(resumePromptPositionMs = null) }
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.playbackState == Player.STATE_ENDED) {
            replay()
            return
        }
        if (controller.isPlaying) {
            controller.pause()
        } else {
            controller.play()
        }
    }

    fun pauseIfNotBackgroundAllowed() {
        if (!settings.value.backgroundAudio) {
            mediaController?.pause()
        }
        saveCurrentProgress()
    }

    fun replay() {
        val controller = mediaController ?: return
        controller.seekTo(0L)
        controller.play()
        _uiState.update { it.copy(isEnded = false, positionMs = 0L) }
    }

    fun skipBySeconds(deltaSeconds: Int) {
        val controller = mediaController ?: return
        val target = (controller.currentPosition + deltaSeconds * 1000L).let { pos ->
            val duration = controller.duration
            if (duration != C.TIME_UNSET && duration > 0L) {
                pos.coerceIn(0L, duration)
            } else {
                pos.coerceAtLeast(0L)
            }
        }
        controller.seekTo(target)
        _uiState.update { it.copy(positionMs = target, isEnded = false) }
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val duration = controller.duration
        val clamped = if (duration != C.TIME_UNSET && duration > 0L) {
            positionMs.coerceIn(0L, duration)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        controller.seekTo(clamped)
        _uiState.update { it.copy(positionMs = clamped, isEnded = false) }
    }

    fun toggleRemainingTime() {
        _uiState.update { it.copy(showRemainingTime = !it.showRemainingTime) }
    }

    fun toggleMute() {
        val controller = mediaController ?: return
        if (controller.volume > 0f) {
            previousVolume = controller.volume
            controller.volume = 0f
            _uiState.update { it.copy(isMuted = true) }
        } else {
            controller.volume = if (previousVolume > 0f) previousVolume else 1f
            _uiState.update { it.copy(isMuted = false) }
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val controller = mediaController ?: return
        val clamped = speed.coerceIn(0.25f, 3.0f)
        speedBeforeBoost = clamped
        controller.setPlaybackParameters(PlaybackParameters(clamped))
        _uiState.update { it.copy(playbackSpeed = clamped, isSpeedBoostActive = false) }
    }

    fun beginSpeedBoost() {
        val controller = mediaController ?: return
        if (_uiState.value.isSpeedBoostActive) return
        speedBeforeBoost = controller.playbackParameters.speed
        controller.setPlaybackParameters(PlaybackParameters(2.0f))
        _uiState.update { it.copy(isSpeedBoostActive = true) }
    }

    fun endSpeedBoost() {
        val controller = mediaController ?: return
        if (!_uiState.value.isSpeedBoostActive) return
        val restoreSpeed = speedBeforeBoost
        controller.setPlaybackParameters(PlaybackParameters(restoreSpeed))
        _uiState.update { it.copy(isSpeedBoostActive = false, playbackSpeed = restoreSpeed) }
    }

    fun toggleLoop() {
        val controller = mediaController ?: return
        val enable = controller.repeatMode != Player.REPEAT_MODE_ONE
        controller.repeatMode = if (enable) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        _uiState.update { it.copy(isLooping = enable) }
    }

    fun toggleScaleMode() {
        _uiState.update {
            val next = if (it.scaleMode == VideoScaleMode.FIT) VideoScaleMode.FILL else VideoScaleMode.FIT
            it.copy(scaleMode = next)
        }
    }

    fun setFullscreen(fullscreen: Boolean) {
        _uiState.update { it.copy(isFullscreen = fullscreen) }
    }

    fun toggleLock() {
        _uiState.update { it.copy(isLocked = !it.isLocked) }
    }

    fun setLoopPointA() {
        val pos = mediaController?.currentPosition ?: _uiState.value.positionMs
        val dur = mediaController?.duration?.takeIf { it != C.TIME_UNSET && it > 0L } ?: _uiState.value.durationMs
        _uiState.update { it.copy(abLoop = AbLoopController.setStart(it.abLoop, pos, dur)) }
    }

    fun setLoopPointB() {
        val pos = mediaController?.currentPosition ?: _uiState.value.positionMs
        val dur = mediaController?.duration?.takeIf { it != C.TIME_UNSET && it > 0L } ?: _uiState.value.durationMs
        _uiState.update { it.copy(abLoop = AbLoopController.setEnd(it.abLoop, pos, dur)) }
    }

    fun jumpToLoopPointA() {
        val start = _uiState.value.abLoop.startMs ?: return
        seekTo(start)
    }

    fun clearAbLoop() {
        _uiState.update { it.copy(abLoop = AbLoopState()) }
    }

    fun stepFrame(direction: Int) {
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
        }
        val dur = controller.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: _uiState.value.durationMs
        val target = FrameStepHelper.stepTargetMs(
            positionMs = controller.currentPosition.coerceAtLeast(0L),
            durationMs = dur,
            direction = direction,
            frameRateHz = _uiState.value.videoFrameRateHz,
        )
        controller.seekTo(target)
        _uiState.update { it.copy(positionMs = target, isEnded = false) }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepJob?.cancel()
        if (option == SleepTimerOption.OFF) {
            clearSleepTimer()
            return
        }
        if (option == SleepTimerOption.END_OF_TRACK) {
            _uiState.update { it.copy(sleepTimerOption = option, sleepRemainingSeconds = null) }
            return
        }
        val totalSeconds = (option.minutes ?: return) * 60
        _uiState.update { it.copy(sleepTimerOption = option, sleepRemainingSeconds = totalSeconds) }
        sleepJob = viewModelScope.launch {
            var remaining = totalSeconds
            while (remaining > 0 && isActive) {
                delay(1_000L)
                remaining--
                _uiState.update { it.copy(sleepRemainingSeconds = remaining) }
            }
            if (remaining <= 0) {
                mediaController?.pause()
                clearSleepTimer()
            }
        }
    }

    private fun clearSleepTimer() {
        sleepJob?.cancel()
        _uiState.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepRemainingSeconds = null) }
    }

    private fun resetVideoQualityToAuto(controller: MediaController) {
        val params = controller.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .clearVideoSizeConstraints()
            .setMinVideoSize(0, 0)
            .setMinVideoBitrate(0)
            .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
            .setMaxVideoBitrate(Int.MAX_VALUE)
            .setMaxVideoFrameRate(Int.MAX_VALUE)
            .build()
        controller.trackSelectionParameters = params
    }

    fun selectVideoQuality(option: TrackOption?) {
        val controller = mediaController ?: return
        val builder = controller.trackSelectionParameters.buildUpon()
            .clearVideoSizeConstraints()
            .setMinVideoSize(0, 0)
            .setMinVideoBitrate(0)
            .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
            .setMaxVideoBitrate(Int.MAX_VALUE)
            .setMaxVideoFrameRate(Int.MAX_VALUE)
        if (option == null) {
            builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            _uiState.update { it.copy(isVideoQualityAuto = true) }
        } else {
            val group = controller.currentTracks.groups.getOrNull(option.groupIndex) ?: return
            builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            _uiState.update { it.copy(isVideoQualityAuto = false) }
        }
        controller.trackSelectionParameters = builder.build()
        updateTracksFromController(controller.currentTracks)
    }

    fun selectAudioTrack(option: TrackOption) {
        val controller = mediaController ?: return
        val group = controller.currentTracks.groups.getOrNull(option.groupIndex) ?: return
        val params = controller.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            .build()
        controller.trackSelectionParameters = params
    }

    fun selectSubtitleTrack(option: TrackOption?) {
        val controller = mediaController ?: return
        val builder = controller.trackSelectionParameters.buildUpon()
        if (option == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            _uiState.update { it.copy(subtitlesDisabled = true) }
        } else {
            val group = controller.currentTracks.groups.getOrNull(option.groupIndex) ?: return
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            _uiState.update { it.copy(subtitlesDisabled = false) }
        }
        controller.trackSelectionParameters = builder.build()
    }

    fun loadExternalSubtitle(uri: Uri) {
        val controller = mediaController ?: return
        val currentUriString = _uiState.value.currentUri ?: return

        recentVideoRepository.persistReadPermission(uri)

        viewModelScope.launch {
            val validated = SubtitleValidator.validate(appContext, uri)
            if (validated == null) {
                _messages.emit(appContext.getString(R.string.error_msg_subtitle))
                return@launch
            }

            val currentPos = controller.currentPosition.coerceAtLeast(0L)
            val wasPlaying = controller.playWhenReady

            val subConfig = MediaItem.SubtitleConfiguration.Builder(validated.uri)
                .setMimeType(validated.mimeType)
                .setLabel(validated.displayName)
                .setLanguage("und")
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()

            currentExternalSubConfig = subConfig
            val updatedItem = buildMediaItem(
                uri = Uri.parse(currentUriString),
                title = _uiState.value.title,
                subtitleConfig = subConfig,
            )

            controller.trackSelectionParameters = controller.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .build()

            controller.setMediaItem(updatedItem, currentPos)
            controller.prepare()
            controller.playWhenReady = wasPlaying

            _uiState.update {
                it.copy(
                    externalSubtitleName = validated.displayName,
                    subtitlesDisabled = false,
                )
            }
            _messages.emit(appContext.getString(R.string.tracks_subtitle_loaded, validated.displayName))
        }
    }

    fun removeBrokenCurrentFromRecent() {
        val uri = _uiState.value.error?.uri ?: _uiState.value.currentUri ?: return
        viewModelScope.launch {
            recentVideoRepository.removeRecent(uri)
            _uiState.update {
                it.copy(
                    isInRecentHistory = false,
                    error = it.error?.copy(canOfferRemoveFromRecent = false),
                )
            }
        }
    }

    fun retryCurrentVideo() {
        val uri = _uiState.value.currentUri ?: return
        openVideo(uri, forceReload = true)
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    fun emitMessage(text: String) {
        viewModelScope.launch {
            _messages.emit(text)
        }
    }

    fun saveCurrentProgress(overridePositionMs: Long? = null) {
        val uri = _uiState.value.currentUri ?: return
        if (StreamUrlValidator.isNetworkStream(uri)) return
        val controller = mediaController
        val position = overridePositionMs ?: controller?.currentPosition ?: _uiState.value.positionMs
        val duration = controller?.duration?.takeIf { it != C.TIME_UNSET && it > 0L } ?: _uiState.value.durationMs
        if (position < 0L) return
        viewModelScope.launch {
            recentVideoRepository.saveProgress(
                uri = uri,
                positionMs = position,
                durationMs = duration,
            )
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            while (isActive) {
                delay(250L)
                val controller = mediaController ?: continue
                if (controller.mediaItemCount == 0) continue

                val pos = controller.currentPosition.coerceAtLeast(0L)
                val buf = controller.bufferedPosition.coerceAtLeast(0L)
                val dur = controller.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L

                _uiState.update {
                    it.copy(
                        positionMs = pos,
                        bufferedPositionMs = buf,
                        durationMs = if (dur > 0L) dur else it.durationMs,
                    )
                }

                val abLoop = _uiState.value.abLoop
                if (controller.isPlaying && AbLoopController.shouldLoopBack(abLoop, pos)) {
                    val startMs = abLoop.startMs ?: 0L
                    controller.seekTo(startMs)
                    _uiState.update { it.copy(positionMs = startMs) }
                }

                if (controller.isPlaying) {
                    autoSaveCounter++
                    if (autoSaveCounter >= 20) { // every 5s (20 * 250ms)
                        autoSaveCounter = 0
                        saveCurrentProgress(pos)
                    }
                }
            }
        }
    }

    private fun updateTracksFromController(tracks: Tracks) {
        data class VideoTrackCandidate(
            val option: TrackOption,
            val pixels: Long,
            val bitrate: Int,
            val frameRate: Float,
            val dedupeKey: String,
        )

        val videoCandidates = mutableListOf<VideoTrackCandidate>()
        var activeVideoLabel: String? = null
        val audioList = mutableListOf<TrackOption>()
        val subtitleList = mutableListOf<TrackOption>()
        var anySubtitleSelected = false

        val videoOverrides = mediaController?.trackSelectionParameters?.overrides
            ?.filterKeys { it.type == C.TRACK_TYPE_VIDEO }
            .orEmpty()
        val isAutoVideo = videoOverrides.isEmpty()

        tracks.groups.forEachIndexed { groupIndex, group ->
            when (group.type) {
                C.TRACK_TYPE_VIDEO -> {
                    val overrideForGroup = videoOverrides[group.mediaTrackGroup]
                    for (trackIndex in 0 until group.length) {
                        val format = group.getTrackFormat(trackIndex)
                        val isTrackPlaying = group.isTrackSelected(trackIndex)
                        val isOverridden = overrideForGroup?.trackIndices?.contains(trackIndex) == true
                        val codec = friendlyCodec(format.codecs, format.sampleMimeType)
                        val label = VideoQualityFormatter.buildLabel(
                            width = format.width,
                            height = format.height,
                            frameRate = format.frameRate,
                            bitrateBps = format.bitrate,
                            codec = codec,
                        )
                        if (isTrackPlaying) {
                            activeVideoLabel = VideoQualityFormatter.formatResolution(format.width, format.height)
                        }
                        val fpsKey = if (format.frameRate.isFinite() && format.frameRate >= 48f) {
                            (format.frameRate / 10f).toInt()
                        } else {
                            0
                        }
                        val bitrateKey = if (format.bitrate > 0) format.bitrate / 250_000 else 0
                        val dedupeKey = "${format.width}x${format.height}_${fpsKey}_${bitrateKey}_${codec.orEmpty()}"
                        val pixels = format.width.coerceAtLeast(0).toLong() * format.height.coerceAtLeast(0).toLong()
                        videoCandidates.add(
                            VideoTrackCandidate(
                                option = TrackOption(
                                    id = "v_${groupIndex}_$trackIndex",
                                    groupIndex = groupIndex,
                                    trackIndex = trackIndex,
                                    label = label,
                                    language = null,
                                    isSelected = if (isAutoVideo) false else isOverridden,
                                ),
                                pixels = pixels,
                                bitrate = format.bitrate.coerceAtLeast(0),
                                frameRate = format.frameRate.takeIf { it.isFinite() } ?: 0f,
                                dedupeKey = dedupeKey,
                            )
                        )
                    }
                }
                C.TRACK_TYPE_AUDIO -> {
                    for (trackIndex in 0 until group.length) {
                        val format = group.getTrackFormat(trackIndex)
                        val lang = format.language?.takeIf { it != "und" }
                        val label = buildTrackLabel(
                            rawLabel = format.label,
                            language = lang,
                            codec = friendlyCodec(format.codecs, format.sampleMimeType),
                            fallbackIndex = audioList.size + 1,
                        )
                        audioList.add(
                            TrackOption(
                                id = "a_${groupIndex}_$trackIndex",
                                groupIndex = groupIndex,
                                trackIndex = trackIndex,
                                label = label,
                                language = lang,
                                isSelected = group.isTrackSelected(trackIndex),
                            )
                        )
                    }
                }
                C.TRACK_TYPE_TEXT -> {
                    for (trackIndex in 0 until group.length) {
                        val format = group.getTrackFormat(trackIndex)
                        val lang = format.language?.takeIf { it != "und" }
                        val selected = group.isTrackSelected(trackIndex)
                        if (selected) anySubtitleSelected = true
                        val extName = _uiState.value.externalSubtitleName
                        val isExternal = extName != null && format.label == extName
                        val label = if (isExternal) {
                            appContext.getString(R.string.tracks_external_label, extName)
                        } else {
                            buildTrackLabel(
                                rawLabel = format.label,
                                language = lang,
                                codec = null,
                                fallbackIndex = subtitleList.size + 1,
                            )
                        }
                        subtitleList.add(
                            TrackOption(
                                id = "s_${groupIndex}_$trackIndex",
                                groupIndex = groupIndex,
                                trackIndex = trackIndex,
                                label = label,
                                language = lang,
                                isSelected = selected,
                                isExternal = isExternal,
                            )
                        )
                    }
                }
            }
        }

        val sortedVideoTracks = videoCandidates
            .sortedWith(
                compareByDescending<VideoTrackCandidate> { it.pixels }
                    .thenByDescending { it.bitrate }
                    .thenByDescending { it.frameRate }
                    .thenByDescending { it.option.isSelected }
            )
            .distinctBy { it.dedupeKey }
            .map { it.option }

        val controllerDisabledText = mediaController?.trackSelectionParameters
            ?.disabledTrackTypes
            ?.contains(C.TRACK_TYPE_TEXT) == true

        _uiState.update {
            it.copy(
                videoTracks = sortedVideoTracks,
                isVideoQualityAuto = isAutoVideo,
                activeVideoQualityLabel = activeVideoLabel,
                audioTracks = audioList,
                subtitleTracks = subtitleList,
                subtitlesDisabled = controllerDisabledText || !anySubtitleSelected,
            )
        }
    }

    private fun buildTrackLabel(
        rawLabel: String?,
        language: String?,
        codec: String?,
        fallbackIndex: Int,
    ): String {
        val parts = mutableListOf<String>()
        if (!rawLabel.isNullOrBlank()) {
            parts.add(rawLabel)
        } else if (!language.isNullOrBlank()) {
            val display = Locale.forLanguageTag(language).displayLanguage
            parts.add(display.ifBlank { language.uppercase(Locale.US) })
        } else {
            parts.add(appContext.getString(R.string.tracks_default_track, fallbackIndex))
        }
        if (!codec.isNullOrBlank()) {
            parts.add(codec)
        }
        return parts.joinToString(" • ")
    }

    private fun refreshVideoInfo() {
        val controller = mediaController
        val state = _uiState.value
        var videoCodec: String? = null
        var audioCodec: String? = null
        var width = state.videoWidth
        var height = state.videoHeight
        var frameRateHz = state.videoFrameRateHz

        controller?.currentTracks?.groups?.forEach { group ->
            for (i in 0 until group.length) {
                if (!group.isTrackSelected(i)) continue
                val fmt = group.getTrackFormat(i)
                when (group.type) {
                    C.TRACK_TYPE_VIDEO -> {
                        videoCodec = friendlyCodec(fmt.codecs, fmt.sampleMimeType)
                        if (fmt.width > 0 && fmt.height > 0) {
                            width = fmt.width
                            height = fmt.height
                        }
                        if (fmt.frameRate > 1f) {
                            frameRateHz = fmt.frameRate
                        }
                    }
                    C.TRACK_TYPE_AUDIO -> {
                        audioCodec = friendlyCodec(fmt.codecs, fmt.sampleMimeType)
                    }
                }
            }
        }

        _uiState.update {
            it.copy(
                videoFrameRateHz = frameRateHz,
                videoInfo = VideoInfo(
                    name = state.title,
                    sizeBytes = cachedFileSize,
                    durationMs = state.durationMs,
                    width = width,
                    height = height,
                    videoCodec = videoCodec,
                    audioCodec = audioCodec,
                    mimeType = cachedMimeType,
                )
            )
        }
    }

    private fun friendlyCodec(codecs: String?, mimeType: String?): String? {
        val mime = mimeType?.lowercase().orEmpty()
        return when {
            mime.contains("avc") || mime.contains("h264") -> "H.264 / AVC"
            mime.contains("hevc") || mime.contains("h265") -> "H.265 / HEVC"
            mime.contains("av01") -> "AV1"
            mime.contains("vp9") -> "VP9"
            mime.contains("vp8") -> "VP8"
            mime.contains("mp4a") || mime.contains("aac") -> "AAC"
            mime.contains("opus") -> "Opus"
            mime.contains("vorbis") -> "Vorbis"
            mime.contains("flac") -> "FLAC"
            mime.contains("eac3") -> "E-AC-3"
            mime.contains("ac3") -> "AC-3"
            mime.contains("mpeg") -> "MP3"
            !codecs.isNullOrBlank() -> codecs
            !mimeType.isNullOrBlank() -> mimeType.substringAfter('/')
            else -> null
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun handlePlaybackError(error: PlaybackException) {
        val cause = error.cause
        val currentUri = _uiState.value.currentUri
        val isNetwork = StreamUrlValidator.isNetworkStream(currentUri)

        // If a stream failed parsing with an inferred MIME hint (e.g. a .ts or query-param URL
        // that actually serves MP4/HLS/DASH), retry once letting ExoPlayer auto-sniff the stream.
        val isParsingError = error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED
        if (isNetwork && isParsingError && !retriedStreamWithoutMimeHint && cachedMimeType != null && currentUri != null) {
            val controller = mediaController
            if (controller != null) {
                retriedStreamWithoutMimeHint = true
                cachedMimeType = null
                val fallbackItem = buildMediaItem(
                    uri = Uri.parse(currentUri),
                    title = _uiState.value.title,
                    subtitleConfig = currentExternalSubConfig,
                    mimeTypeHint = null,
                )
                controller.setMediaItem(fallbackItem, 0L)
                controller.prepare()
                controller.playWhenReady = true
                refreshVideoInfo()
                return
            }
        }

        val errorKind = when {
            cause is SecurityException -> VideoErrorKind.PERMISSION_REVOKED
            cause is FileNotFoundException -> VideoErrorKind.FILE_NOT_FOUND
            error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> VideoErrorKind.FILE_NOT_FOUND
            error.errorCode == PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> VideoErrorKind.PERMISSION_REVOKED
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED ||
                (isNetwork && error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED) ->
                VideoErrorKind.NETWORK_ERROR
            error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ->
                VideoErrorKind.UNSUPPORTED_CODEC
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ->
                VideoErrorKind.UNSUPPORTED_CODEC
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ->
                if (isNetwork) VideoErrorKind.NETWORK_ERROR else VideoErrorKind.CORRUPT_FILE
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ->
                VideoErrorKind.CORRUPT_FILE
            isNetwork -> VideoErrorKind.NETWORK_ERROR
            else -> VideoErrorKind.UNKNOWN
        }

        val (titleRes, msgRes) = when (errorKind) {
            VideoErrorKind.UNSUPPORTED_CODEC -> R.string.error_title_unsupported to R.string.error_msg_unsupported
            VideoErrorKind.CORRUPT_FILE -> R.string.error_title_corrupt to R.string.error_msg_corrupt
            VideoErrorKind.FILE_NOT_FOUND -> R.string.error_title_missing to R.string.error_msg_missing
            VideoErrorKind.PERMISSION_REVOKED -> R.string.error_title_permission to R.string.error_msg_permission
            VideoErrorKind.INVALID_SUBTITLE -> R.string.error_title_subtitle to R.string.error_msg_subtitle
            VideoErrorKind.NETWORK_ERROR -> R.string.error_title_network to R.string.error_msg_network
            VideoErrorKind.UNKNOWN -> R.string.error_title_corrupt to R.string.error_msg_corrupt
        }

        val detailedMessage = if (isNetwork) {
            buildNetworkErrorMessage(error, appContext.getString(msgRes))
        } else {
            appContext.getString(msgRes)
        }

        _uiState.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                error = VideoError(
                    kind = errorKind,
                    title = appContext.getString(titleRes),
                    message = detailedMessage,
                    uri = it.currentUri,
                    canOfferRemoveFromRecent = it.isInRecentHistory,
                ),
            )
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun buildNetworkErrorMessage(error: PlaybackException, fallback: String): String {
        val cause = generateSequence<Throwable>(error.cause) { it.cause }.take(6).toList()
        val httpError = cause.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
        if (httpError != null) {
            return when (httpError.responseCode) {
                401, 403 -> "Stream server denied access (HTTP ${httpError.responseCode}). The link may be expired, geo-blocked, or require authentication."
                404 -> "Stream not found on server (HTTP 404). Check the stream link."
                in 500..599 -> "Stream server error (HTTP ${httpError.responseCode}). Try again later."
                else -> "Stream server returned HTTP ${httpError.responseCode}."
            }
        }
        return when {
            cause.any { it is UnknownHostException } ->
                "Host not found. Check the stream URL and your internet connection."
            cause.any { it is SocketTimeoutException } ->
                "Connection timed out while contacting the stream server."
            cause.any { it is SSLException } ->
                "Secure connection (SSL/TLS) failed for this stream server."
            error.errorCode == PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED ->
                "Unencrypted HTTP connection was blocked by the system."
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ->
                "This stream format is not supported."
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ->
                "The stream playlist or manifest could not be parsed."
            else -> fallback
        }
    }

    override fun onCleared() {
        saveCurrentProgress()
        progressJob?.cancel()
        sleepJob?.cancel()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        mediaController = null
        _controllerFlow.value = null
        super.onCleared()
    }

    class Factory(
        private val appContext: Context,
        private val recentVideoRepository: RecentVideoRepository,
        private val settingsRepository: SettingsRepository,
        private val streamRepository: StreamRepository? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PlayerViewModel(
                appContext = appContext.applicationContext,
                recentVideoRepository = recentVideoRepository,
                settingsRepository = settingsRepository,
                streamRepository = streamRepository,
            ) as T
        }
    }
}

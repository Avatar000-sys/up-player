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
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.R
import com.example.data.MusicRepository
import com.example.data.MusicTrackEntity
import com.example.data.PlaylistEntity
import com.example.data.PlaylistRepository
import com.example.data.RecentVideoRepository
import com.example.settings.MusicPlayerTheme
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

enum class MusicRepeatMode {
    OFF,
    ALL,
    ONE,
}

enum class SleepTimerOption(val minutes: Int?) {
    OFF(null),
    MIN_15(15),
    MIN_30(30),
    MIN_45(45),
    MIN_60(60),
    END_OF_TRACK(-1),
}

enum class MusicSortOption {
    RECENT,
    TITLE,
    ARTIST,
    DURATION,
    MOST_PLAYED,
}

enum class MusicQuickFilter {
    ALL,
    FAVORITES,
    MOST_PLAYED,
    RECENTLY_PLAYED,
}

object MusicTrackSorter {
    fun filterAndSort(
        tracks: List<MusicTrackEntity>,
        query: String,
        favoritesOnly: Boolean,
        sortOption: MusicSortOption,
        playlistTrackUris: Set<String>? = null,
        quickFilter: MusicQuickFilter = if (favoritesOnly) MusicQuickFilter.FAVORITES else MusicQuickFilter.ALL,
    ): List<MusicTrackEntity> {
        val q = query.trim().lowercase()
        val effectiveFilter = if (favoritesOnly && quickFilter == MusicQuickFilter.ALL) {
            MusicQuickFilter.FAVORITES
        } else {
            quickFilter
        }
        val filtered = tracks.filter { track ->
            val matchesPlaylist = playlistTrackUris == null || track.uri in playlistTrackUris
            val matchesQuickFilter = when (effectiveFilter) {
                MusicQuickFilter.ALL -> true
                MusicQuickFilter.FAVORITES -> track.isFavorite
                MusicQuickFilter.MOST_PLAYED -> track.playCount > 0
                MusicQuickFilter.RECENTLY_PLAYED -> track.lastPlayedAt > 0L && track.playCount > 0
            }
            val matchesQuery = q.isEmpty() ||
                track.title.lowercase().contains(q) ||
                (track.artist?.lowercase()?.contains(q) == true) ||
                (track.album?.lowercase()?.contains(q) == true)
            matchesPlaylist && matchesQuickFilter && matchesQuery
        }
        return when {
            effectiveFilter == MusicQuickFilter.MOST_PLAYED && sortOption == MusicSortOption.RECENT ->
                filtered.sortedWith(
                    compareByDescending<MusicTrackEntity> { it.playCount }.thenByDescending { it.lastPlayedAt }
                )
            effectiveFilter == MusicQuickFilter.RECENTLY_PLAYED && sortOption == MusicSortOption.RECENT ->
                filtered.sortedByDescending { it.lastPlayedAt }
            sortOption == MusicSortOption.RECENT -> filtered.sortedByDescending { it.addedAt }
            sortOption == MusicSortOption.TITLE -> filtered.sortedBy { it.title.lowercase() }
            sortOption == MusicSortOption.ARTIST -> filtered.sortedWith(
                compareBy({ it.displayArtist.lowercase() }, { it.title.lowercase() })
            )
            sortOption == MusicSortOption.DURATION -> filtered.sortedByDescending { it.durationMs }
            else -> filtered.sortedWith(
                compareByDescending<MusicTrackEntity> { it.playCount }.thenByDescending { it.lastPlayedAt }
            )
        }
    }
}

data class MusicLibraryStats(
    val trackCount: Int = 0,
    val totalDurationMs: Long = 0L,
    val favoritesCount: Int = 0,
    val totalPlays: Int = 0,
) {
    companion object {
        fun from(tracks: List<MusicTrackEntity>): MusicLibraryStats = MusicLibraryStats(
            trackCount = tracks.size,
            totalDurationMs = tracks.sumOf { it.durationMs.coerceAtLeast(0L) },
            favoritesCount = tracks.count { it.isFavorite },
            totalPlays = tracks.sumOf { it.playCount.coerceAtLeast(0) },
        )
    }
}

object QueueReorderHelper {
    fun <T> move(list: List<T>, fromIndex: Int, toIndex: Int): List<T> {
        if (fromIndex == toIndex || fromIndex !in list.indices || toIndex !in list.indices) return list
        val mutable = list.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        return mutable
    }
}

object QueueInsertHelper {
    fun <T> insertNext(queue: List<T>, currentIndex: Int, item: T): Pair<List<T>, Int> {
        if (queue.isEmpty()) return listOf(item) to 0
        val targetIndex = (currentIndex + 1).coerceIn(0, queue.size)
        val mutable = queue.toMutableList()
        mutable.add(targetIndex, item)
        return mutable to targetIndex
    }

    fun <T> append(queue: List<T>, item: T): Pair<List<T>, Int> {
        val mutable = queue.toMutableList()
        mutable.add(item)
        return mutable to mutable.lastIndex
    }
}

data class MusicPlayerUiState(
    val currentTrack: MusicTrackEntity? = null,
    val queue: List<MusicTrackEntity> = emptyList(),
    val isAudioSessionActive: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isEnded: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val showRemainingTime: Boolean = false,
    val isMuted: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val shuffleEnabled: Boolean = false,
    val repeatMode: MusicRepeatMode = MusicRepeatMode.OFF,
    val sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    val sleepRemainingSeconds: Int? = null,
    val searchQuery: String = "",
    val favoritesOnly: Boolean = false,
    val quickFilter: MusicQuickFilter = MusicQuickFilter.ALL,
    val selectedPlaylistId: Long? = null,
    val sortOption: MusicSortOption = MusicSortOption.RECENT,
    val errorMessage: String? = null,
)

class MusicPlayerViewModel(
    private val appContext: Context,
    private val musicRepository: MusicRepository,
    private val playlistRepository: PlaylistRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    val allTracks: StateFlow<List<MusicTrackEntity>> = musicRepository.tracks.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    val playlists: StateFlow<List<PlaylistEntity>> = playlistRepository.playlists.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    val playlistMemberships: StateFlow<Map<Long, List<String>>> = playlistRepository.memberships.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyMap(),
    )

    val libraryStats: StateFlow<MusicLibraryStats> = allTracks.map { tracks ->
        MusicLibraryStats.from(tracks)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MusicLibraryStats(),
    )

    private val _uiState = MutableStateFlow(MusicPlayerUiState())
    val uiState: StateFlow<MusicPlayerUiState> = _uiState.asStateFlow()

    private val equalizerEngine = EqualizerEngine()
    private val _equalizerState = MutableStateFlow(EqualizerUiState())
    val equalizerState: StateFlow<EqualizerUiState> = _equalizerState.asStateFlow()

    val musicPlayerTheme: StateFlow<MusicPlayerTheme> = settingsRepository.settings
        .map { it.musicPlayerTheme }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = MusicPlayerTheme.CLASSIC,
        )

    fun setMusicPlayerTheme(theme: MusicPlayerTheme) {
        viewModelScope.launch {
            settingsRepository.setMusicPlayerTheme(theme)
        }
    }

    val controlsAutoHideSec: StateFlow<Int> = settingsRepository.settings
        .map { it.controlsAutoHideSec }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 4,
        )

    val filteredTracks: StateFlow<List<MusicTrackEntity>> = combine(
        allTracks,
        playlistMemberships,
        _uiState,
    ) { tracks, memberships, state ->
        val playlistUris = state.selectedPlaylistId?.let { id ->
            memberships[id].orEmpty().toSet()
        }
        MusicTrackSorter.filterAndSort(
            tracks = tracks,
            query = state.searchQuery,
            favoritesOnly = state.favoritesOnly,
            sortOption = state.sortOption,
            playlistTrackUris = playlistUris,
            quickFilter = state.quickFilter,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    private val _messages = MutableSharedFlow<String>()
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var progressJob: Job? = null
    private var sleepJob: Job? = null
    private var autoSaveCounter = 0
    private var previousVolume = 1f
    private var pendingPlayAction: (() -> Unit)? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!_uiState.value.isAudioSessionActive) return
            _uiState.update { it.copy(isPlaying = isPlaying) }
            if (!isPlaying) saveCurrentProgress()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (!_uiState.value.isAudioSessionActive) return
            val controller = mediaController ?: return
            val duration = controller.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
            _uiState.update {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    isEnded = playbackState == Player.STATE_ENDED,
                    durationMs = if (duration > 0L) duration else it.durationMs,
                )
            }
            if (playbackState == Player.STATE_ENDED) {
                saveCurrentProgress()
                if (_uiState.value.sleepTimerOption == SleepTimerOption.END_OF_TRACK) {
                    clearSleepTimer()
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (!_uiState.value.isAudioSessionActive) return
            val mediaId = mediaItem?.mediaId ?: return
            val matching = _uiState.value.queue.firstOrNull { it.uri == mediaId }
                ?: allTracks.value.firstOrNull { it.uri == mediaId }
            if (matching != null) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                    _uiState.value.sleepTimerOption == SleepTimerOption.END_OF_TRACK
                ) {
                    mediaController?.pause()
                    clearSleepTimer()
                }
                _uiState.update {
                    it.copy(
                        currentTrack = matching,
                        positionMs = 0L,
                        durationMs = matching.durationMs,
                        isEnded = false,
                        errorMessage = null,
                    )
                }
                viewModelScope.launch {
                    musicRepository.incrementPlayCount(matching.uri)
                }
            } else {
                // Another part of the app (Video player) took over the PlaybackService.
                _uiState.update { it.copy(isAudioSessionActive = false, isPlaying = false) }
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            if (!_uiState.value.isAudioSessionActive) return
            _uiState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            if (!_uiState.value.isAudioSessionActive) return
            val mapped = when (repeatMode) {
                Player.REPEAT_MODE_ALL -> MusicRepeatMode.ALL
                Player.REPEAT_MODE_ONE -> MusicRepeatMode.ONE
                else -> MusicRepeatMode.OFF
            }
            _uiState.update { it.copy(repeatMode = mapped) }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            if (!_uiState.value.isAudioSessionActive) return
            _uiState.update { it.copy(playbackSpeed = playbackParameters.speed) }
        }

        override fun onVolumeChanged(volume: Float) {
            if (!_uiState.value.isAudioSessionActive) return
            _uiState.update { it.copy(isMuted = volume == 0f) }
        }
    }

    init {
        connectToService()
        startProgressLoop()
        viewModelScope.launch {
            val saved = settingsRepository.settings.first()
            val preset = runCatching { EqualizerPreset.valueOf(saved.eqPreset) }
                .getOrDefault(EqualizerPreset.FLAT)
            _equalizerState.value = equalizerEngine.restorePreferences(
                enabled = saved.eqEnabled,
                preset = preset,
                bassBoostStrength = saved.eqBassBoost,
            )
            PlaybackService.audioSessionId.collect { sessionId ->
                _equalizerState.value = equalizerEngine.attach(sessionId)
            }
        }
    }

    private fun connectToService() {
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                val controller = runCatching { future.get() }.getOrNull() ?: return@addListener
                mediaController = controller
                controller.addListener(playerListener)
                pendingPlayAction?.invoke()
                pendingPlayAction = null
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setFavoritesOnly(favoritesOnly: Boolean) {
        setQuickFilter(if (favoritesOnly) MusicQuickFilter.FAVORITES else MusicQuickFilter.ALL)
    }

    fun setQuickFilter(filter: MusicQuickFilter) {
        _uiState.update {
            it.copy(
                quickFilter = filter,
                favoritesOnly = filter == MusicQuickFilter.FAVORITES,
                selectedPlaylistId = if (filter != MusicQuickFilter.ALL) null else it.selectedPlaylistId,
            )
        }
    }

    fun selectPlaylist(playlistId: Long?) {
        _uiState.update {
            it.copy(
                selectedPlaylistId = playlistId,
                favoritesOnly = false,
                quickFilter = if (playlistId != null) MusicQuickFilter.ALL else it.quickFilter,
            )
        }
    }

    fun resetFiltersAndSort() {
        _uiState.update {
            it.copy(
                searchQuery = "",
                favoritesOnly = false,
                quickFilter = MusicQuickFilter.ALL,
                selectedPlaylistId = null,
                sortOption = MusicSortOption.RECENT,
            )
        }
    }

    fun setSortOption(option: MusicSortOption) {
        _uiState.update { it.copy(sortOption = option) }
    }

    fun createPlaylist(name: String) {
        viewModelScope.launch {
            val id = playlistRepository.createPlaylist(name)
            if (id != null) {
                _uiState.update { it.copy(selectedPlaylistId = id, favoritesOnly = false) }
            }
        }
    }

    fun renamePlaylist(id: Long, newName: String) {
        viewModelScope.launch {
            playlistRepository.renamePlaylist(id, newName)
        }
    }

    fun deletePlaylist(id: Long) {
        viewModelScope.launch {
            playlistRepository.deletePlaylist(id)
            _uiState.update {
                if (it.selectedPlaylistId == id) it.copy(selectedPlaylistId = null) else it
            }
        }
    }

    fun toggleTrackInPlaylist(playlist: PlaylistEntity, trackUri: String) {
        val currentlyIn = playlistMemberships.value[playlist.id].orEmpty().contains(trackUri)
        viewModelScope.launch {
            playlistRepository.toggleTrack(playlist.id, trackUri, currentlyIn)
            _messages.emit(
                appContext.getString(
                    if (currentlyIn) R.string.music_playlist_removed else R.string.music_playlist_added,
                    playlist.name,
                )
            )
        }
    }

    private fun persistEqState(state: EqualizerUiState) {
        viewModelScope.launch {
            settingsRepository.setEqualizerPreferences(
                enabled = state.isEnabled,
                presetName = state.preset.name,
                bassBoostStrength = state.bassBoostStrength,
            )
        }
    }

    fun setEqEnabled(enabled: Boolean) {
        val next = equalizerEngine.setEnabled(enabled)
        _equalizerState.value = next
        persistEqState(next)
    }

    fun selectEqPreset(preset: EqualizerPreset) {
        val next = equalizerEngine.applyPreset(preset)
        _equalizerState.value = next
        persistEqState(next)
    }

    fun setEqBandLevel(bandIndex: Int, levelMb: Int) {
        val next = equalizerEngine.setBandLevel(bandIndex, levelMb)
        _equalizerState.value = next
        persistEqState(next)
    }

    fun setBassBoost(strength: Int) {
        val next = equalizerEngine.setBassBoost(strength)
        _equalizerState.value = next
        persistEqState(next)
    }

    fun toggleFavorite(track: MusicTrackEntity) {
        val nextFav = !track.isFavorite
        viewModelScope.launch {
            musicRepository.setFavorite(track.uri, nextFav)
            _uiState.update { state ->
                state.copy(
                    currentTrack = if (state.currentTrack?.uri == track.uri) {
                        state.currentTrack.copy(isFavorite = nextFav)
                    } else {
                        state.currentTrack
                    },
                    queue = state.queue.map {
                        if (it.uri == track.uri) it.copy(isFavorite = nextFav) else it
                    },
                )
            }
        }
    }

    fun addSongs(uris: List<Uri>, autoPlayFirst: Boolean = false, onOpenPlayer: (() -> Unit)? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val result = musicRepository.addMultipleTracks(uris)
            when {
                result.addedCount == 0 && result.rejectedCount > 0 -> {
                    _messages.emit(appContext.getString(R.string.music_rejected_non_audio))
                }
                result.addedCount > 0 && result.rejectedCount > 0 -> {
                    _messages.emit(
                        appContext.getString(
                            R.string.music_partial_rejected,
                            result.addedCount,
                            result.rejectedCount,
                        )
                    )
                }
                result.addedCount == 1 -> {
                    _messages.emit(appContext.getString(R.string.music_added_one))
                }
                result.addedCount > 1 -> {
                    _messages.emit(appContext.getString(R.string.music_added_count, result.addedCount))
                }
            }
            if (autoPlayFirst && result.firstTrack != null) {
                playTrack(result.firstTrack)
                onOpenPlayer?.invoke()
            }
        }
    }

    fun openExternalAudioUri(uri: Uri, onReady: () -> Unit) {
        viewModelScope.launch {
            val track = musicRepository.addOrUpdateTrack(uri)
            if (track == null) {
                _messages.emit(appContext.getString(R.string.music_rejected_non_audio))
                return@launch
            }
            playTrack(track)
            onReady()
        }
    }

    fun playTrack(track: MusicTrackEntity, customQueue: List<MusicTrackEntity>? = null, shuffle: Boolean = false) {
        val action: () -> Unit = {
            viewModelScope.launch {
                val controller = mediaController ?: return@launch
                val access = musicRepository.inspectAccess(Uri.parse(track.uri))
                if (access != RecentVideoRepository.UriAccessResult.Ok) {
                    val msg = if (access == RecentVideoRepository.UriAccessResult.PermissionRevoked) {
                        appContext.getString(R.string.error_title_permission)
                    } else {
                        appContext.getString(R.string.error_title_missing)
                    }
                    _uiState.update { it.copy(errorMessage = msg) }
                    _messages.emit(msg)
                    return@launch
                }

                val queueList = (customQueue ?: allTracks.value).ifEmpty { listOf(track) }
                    .let { list -> if (list.any { it.uri == track.uri }) list else listOf(track) + list }
                val startIndex = queueList.indexOfFirst { it.uri == track.uri }.coerceAtLeast(0)
                val items = queueList.map { buildMediaItem(it) }

                _uiState.update {
                    it.copy(
                        currentTrack = track,
                        queue = queueList,
                        isAudioSessionActive = true,
                        positionMs = 0L,
                        durationMs = track.durationMs,
                        isEnded = false,
                        shuffleEnabled = shuffle || it.shuffleEnabled,
                        errorMessage = null,
                    )
                }

                controller.setMediaItems(items, startIndex, 0L)
                controller.shuffleModeEnabled = shuffle || _uiState.value.shuffleEnabled
                controller.repeatMode = when (_uiState.value.repeatMode) {
                    MusicRepeatMode.ALL -> Player.REPEAT_MODE_ALL
                    MusicRepeatMode.ONE -> Player.REPEAT_MODE_ONE
                    MusicRepeatMode.OFF -> Player.REPEAT_MODE_OFF
                }
                controller.prepare()
                controller.play()
                musicRepository.incrementPlayCount(track.uri)
            }
        }

        if (mediaController == null) {
            pendingPlayAction = action
        } else {
            action()
        }
    }

    fun playAll(shuffle: Boolean = false) {
        val list = filteredTracks.value.ifEmpty { allTracks.value }
        if (list.isEmpty()) return
        val first = if (shuffle) list.random() else list.first()
        playTrack(first, customQueue = list, shuffle = shuffle)
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (!_uiState.value.isAudioSessionActive) {
            _uiState.value.currentTrack?.let { playTrack(it, customQueue = _uiState.value.queue) }
            return
        }
        if (controller.playbackState == Player.STATE_ENDED) {
            controller.seekTo(0L)
            controller.play()
            return
        }
        if (controller.isPlaying) {
            controller.pause()
        } else {
            controller.play()
        }
    }

    fun skipNext() {
        val controller = mediaController ?: return
        if (!_uiState.value.isAudioSessionActive) return
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        } else if (controller.mediaItemCount > 0) {
            controller.seekTo(0, 0L)
        }
    }

    fun skipPrevious() {
        val controller = mediaController ?: return
        if (!_uiState.value.isAudioSessionActive) return
        if (controller.currentPosition > 3_000L || !controller.hasPreviousMediaItem()) {
            controller.seekTo(0L)
        } else {
            controller.seekToPreviousMediaItem()
        }
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        if (!_uiState.value.isAudioSessionActive) return
        val dur = controller.duration
        val clamped = if (dur != C.TIME_UNSET && dur > 0L) {
            positionMs.coerceIn(0L, dur)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        controller.seekTo(clamped)
        _uiState.update { it.copy(positionMs = clamped, isEnded = false) }
    }

    fun toggleShuffle() {
        val next = !_uiState.value.shuffleEnabled
        mediaController?.takeIf { _uiState.value.isAudioSessionActive }?.shuffleModeEnabled = next
        _uiState.update { it.copy(shuffleEnabled = next) }
    }

    fun cycleRepeatMode() {
        val next = when (_uiState.value.repeatMode) {
            MusicRepeatMode.OFF -> MusicRepeatMode.ALL
            MusicRepeatMode.ALL -> MusicRepeatMode.ONE
            MusicRepeatMode.ONE -> MusicRepeatMode.OFF
        }
        val playerMode = when (next) {
            MusicRepeatMode.ALL -> Player.REPEAT_MODE_ALL
            MusicRepeatMode.ONE -> Player.REPEAT_MODE_ONE
            MusicRepeatMode.OFF -> Player.REPEAT_MODE_OFF
        }
        mediaController?.takeIf { _uiState.value.isAudioSessionActive }?.repeatMode = playerMode
        _uiState.update { it.copy(repeatMode = next) }
    }

    fun toggleMute() {
        val controller = mediaController ?: return
        if (!_uiState.value.isAudioSessionActive) return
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
        val clamped = speed.coerceIn(0.25f, 3.0f)
        mediaController?.takeIf { _uiState.value.isAudioSessionActive }
            ?.setPlaybackParameters(PlaybackParameters(clamped))
        _uiState.update { it.copy(playbackSpeed = clamped) }
    }

    fun toggleRemainingTime() {
        _uiState.update { it.copy(showRemainingTime = !it.showRemainingTime) }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepJob?.cancel()
        if (option == SleepTimerOption.OFF) {
            clearSleepTimer()
            return
        }
        if (option == SleepTimerOption.END_OF_TRACK) {
            _uiState.update {
                it.copy(sleepTimerOption = option, sleepRemainingSeconds = null)
            }
            return
        }
        val totalSeconds = (option.minutes ?: return) * 60
        _uiState.update {
            it.copy(sleepTimerOption = option, sleepRemainingSeconds = totalSeconds)
        }
        sleepJob = viewModelScope.launch {
            var remaining = totalSeconds
            while (remaining > 0 && isActive) {
                delay(1_000L)
                remaining--
                _uiState.update { it.copy(sleepRemainingSeconds = remaining) }
            }
            if (remaining <= 0) {
                mediaController?.takeIf { _uiState.value.isAudioSessionActive }?.pause()
                clearSleepTimer()
            }
        }
    }

    private fun clearSleepTimer() {
        sleepJob?.cancel()
        _uiState.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepRemainingSeconds = null) }
    }

    fun jumpToQueueIndex(index: Int) {
        val target = _uiState.value.queue.getOrNull(index) ?: return
        val controller = mediaController ?: return
        if (!_uiState.value.isAudioSessionActive) {
            playTrack(target, customQueue = _uiState.value.queue)
            return
        }
        controller.seekTo(index, 0L)
        controller.play()
    }

    fun playNext(track: MusicTrackEntity) {
        val controller = mediaController
        val state = _uiState.value
        if (controller == null || !state.isAudioSessionActive || state.queue.isEmpty()) {
            playTrack(track)
            viewModelScope.launch {
                _messages.emit(appContext.getString(R.string.music_toast_play_next, track.title))
            }
            return
        }
        val currentIdx = controller.currentMediaItemIndex.takeIf { it >= 0 }
            ?: state.queue.indexOfFirst { it.uri == state.currentTrack?.uri }.coerceAtLeast(0)
        val (updatedQueue, insertIdx) = QueueInsertHelper.insertNext(state.queue, currentIdx, track)
        controller.addMediaItem(insertIdx.coerceIn(0, controller.mediaItemCount), buildMediaItem(track))
        _uiState.update { it.copy(queue = updatedQueue) }
        viewModelScope.launch {
            _messages.emit(appContext.getString(R.string.music_toast_play_next, track.title))
        }
    }

    fun addToQueue(track: MusicTrackEntity) {
        val controller = mediaController
        val state = _uiState.value
        if (controller == null || !state.isAudioSessionActive || state.queue.isEmpty()) {
            playTrack(track)
            viewModelScope.launch {
                _messages.emit(appContext.getString(R.string.music_toast_added_queue, track.title))
            }
            return
        }
        val (updatedQueue, _) = QueueInsertHelper.append(state.queue, track)
        controller.addMediaItem(buildMediaItem(track))
        _uiState.update { it.copy(queue = updatedQueue) }
        viewModelScope.launch {
            _messages.emit(appContext.getString(R.string.music_toast_added_queue, track.title))
        }
    }

    fun removeFromQueue(index: Int) {
        val currentQueue = _uiState.value.queue
        if (index !in currentQueue.indices) return
        val updated = currentQueue.toMutableList().apply { removeAt(index) }
        val controller = mediaController
        if (controller != null && _uiState.value.isAudioSessionActive && index < controller.mediaItemCount) {
            controller.removeMediaItem(index)
        }
        val removedCurrent = currentQueue[index].uri == _uiState.value.currentTrack?.uri
        _uiState.update { state ->
            state.copy(
                queue = updated,
                currentTrack = if (removedCurrent) updated.getOrNull(index.coerceAtMost(updated.lastIndex.coerceAtLeast(0))) else state.currentTrack,
            )
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val currentQueue = _uiState.value.queue
        val updated = QueueReorderHelper.move(currentQueue, fromIndex, toIndex)
        if (updated === currentQueue) return
        val controller = mediaController
        if (controller != null &&
            _uiState.value.isAudioSessionActive &&
            fromIndex < controller.mediaItemCount &&
            toIndex < controller.mediaItemCount
        ) {
            controller.moveMediaItem(fromIndex, toIndex)
        }
        _uiState.update { it.copy(queue = updated) }
    }

    fun removeTrackFromLibrary(track: MusicTrackEntity) {
        viewModelScope.launch {
            musicRepository.removeTrack(track.uri)
            val updatedQueue = _uiState.value.queue.filterNot { it.uri == track.uri }
            val removingCurrent = _uiState.value.currentTrack?.uri == track.uri
            if (removingCurrent) {
                if (_uiState.value.isAudioSessionActive) {
                    mediaController?.stop()
                }
                _uiState.update {
                    it.copy(
                        currentTrack = null,
                        queue = updatedQueue,
                        isPlaying = false,
                        isAudioSessionActive = false,
                    )
                }
            } else {
                _uiState.update { it.copy(queue = updatedQueue) }
            }
        }
    }

    fun clearVideoTakeover() {
        _uiState.update { it.copy(isAudioSessionActive = false, isPlaying = false) }
    }

    fun isAudioPlaying(): Boolean = _uiState.value.isAudioSessionActive && _uiState.value.isPlaying

    private fun buildMediaItem(track: MusicTrackEntity): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.displayArtist)
            .setAlbumTitle(track.displayAlbum)
        track.albumArtPath?.takeIf { File(it).exists() }?.let { artPath ->
            metadataBuilder.setArtworkUri(Uri.fromFile(File(artPath)))
        }
        return MediaItem.Builder()
            .setUri(Uri.parse(track.uri))
            .setMediaId(track.uri)
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    private fun saveCurrentProgress() {
        val current = _uiState.value.currentTrack ?: return
        if (!_uiState.value.isAudioSessionActive) return
        val pos = mediaController?.currentPosition ?: _uiState.value.positionMs
        val dur = mediaController?.duration?.takeIf { it != C.TIME_UNSET && it > 0L } ?: _uiState.value.durationMs
        viewModelScope.launch {
            musicRepository.saveProgress(current.uri, pos, dur)
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            while (isActive) {
                delay(300L)
                if (!_uiState.value.isAudioSessionActive) continue
                val controller = mediaController ?: continue
                val pos = controller.currentPosition.coerceAtLeast(0L)
                val dur = controller.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                _uiState.update {
                    it.copy(
                        positionMs = pos,
                        durationMs = if (dur > 0L) dur else it.durationMs,
                    )
                }
                if (controller.isPlaying) {
                    autoSaveCounter++
                    if (autoSaveCounter >= 16) { // ~5 seconds
                        autoSaveCounter = 0
                        saveCurrentProgress()
                    }
                }
            }
        }
    }

    override fun onCleared() {
        saveCurrentProgress()
        progressJob?.cancel()
        sleepJob?.cancel()
        equalizerEngine.release()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        mediaController = null
        super.onCleared()
    }

    class Factory(
        private val appContext: Context,
        private val musicRepository: MusicRepository,
        private val playlistRepository: PlaylistRepository,
        private val settingsRepository: SettingsRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MusicPlayerViewModel(
                appContext = appContext.applicationContext,
                musicRepository = musicRepository,
                playlistRepository = playlistRepository,
                settingsRepository = settingsRepository,
            ) as T
        }
    }
}

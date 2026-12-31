package com.example.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.FolderRepository
import com.example.data.FolderScanProgress
import com.example.data.MediaFolderEntity
import com.example.data.MusicRepository
import com.example.data.RecentVideoRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val recentVideoRepository: RecentVideoRepository,
    private val musicRepository: MusicRepository,
    private val folderRepository: FolderRepository,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSettings(),
    )

    val loadedSettings: StateFlow<AppSettings?> = settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = null,
    )

    val folders: StateFlow<List<MediaFolderEntity>> = folderRepository.folders.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    val scanProgress: StateFlow<FolderScanProgress> = folderRepository.scanProgress

    private val _events = MutableSharedFlow<SettingsEvent>()
    val events: SharedFlow<SettingsEvent> = _events.asSharedFlow()

    fun setResumePlayback(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setResumePlayback(enabled)
    }

    fun setLoopByDefault(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setLoopByDefault(enabled)
    }

    fun setSkipDurationSec(seconds: Int) = viewModelScope.launch {
        settingsRepository.setSkipDurationSec(seconds)
    }

    fun setBackgroundAudio(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setBackgroundAudio(enabled)
    }

    fun setAutoRotateVideo(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setAutoRotateVideo(enabled)
    }

    fun setGesturesEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setGesturesEnabled(enabled)
    }

    fun setSubtitleSizeSp(sizeSp: Float) = viewModelScope.launch {
        settingsRepository.setSubtitleSizeSp(sizeSp)
    }

    fun setSubtitleBgOpacity(opacity: Float) = viewModelScope.launch {
        settingsRepository.setSubtitleBgOpacity(opacity)
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch {
        settingsRepository.setThemeMode(mode)
    }

    fun setAccentColorOption(option: AccentColorOption) = viewModelScope.launch {
        settingsRepository.setAccentColorOption(option)
    }

    fun setGlassIntensity(intensity: GlassIntensity) = viewModelScope.launch {
        settingsRepository.setGlassIntensity(intensity)
    }

    fun setReduceTransparency(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setReduceTransparency(enabled)
    }

    fun setMusicPlayerTheme(theme: MusicPlayerTheme) = viewModelScope.launch {
        settingsRepository.setMusicPlayerTheme(theme)
    }

    fun setControlsAutoHideSec(seconds: Int) = viewModelScope.launch {
        settingsRepository.setControlsAutoHideSec(seconds)
    }

    fun setInitialDeviceScanDone(done: Boolean) = viewModelScope.launch {
        settingsRepository.setInitialDeviceScanDone(done)
    }

    fun setDefaultTeluguPlaylistSeeded(done: Boolean) = viewModelScope.launch {
        settingsRepository.setDefaultTeluguPlaylistSeeded(done)
    }

    fun scanDeviceStorage(includeAudio: Boolean = true, includeVideo: Boolean = true) {
        folderRepository.scanDeviceMedia(includeAudio = includeAudio, includeVideo = includeVideo)
    }

    fun importFolder(treeUri: Uri) {
        folderRepository.importFolder(treeUri)
    }

    fun rescanFolder(treeUri: String) {
        folderRepository.rescanFolder(treeUri)
    }

    fun cancelFolderScan() {
        folderRepository.cancelActiveScan()
    }

    fun removeFolder(folder: MediaFolderEntity) = viewModelScope.launch {
        folderRepository.removeFolder(folder.treeUri)
        _events.emit(SettingsEvent.FolderRemoved(folder.displayName))
    }

    fun clearRecentHistory() = viewModelScope.launch {
        recentVideoRepository.clearAll()
        _events.emit(SettingsEvent.HistoryCleared)
    }

    fun clearMusicLibrary() = viewModelScope.launch {
        musicRepository.clearAll()
        _events.emit(SettingsEvent.MusicLibraryCleared)
    }

    fun resetPreferences() = viewModelScope.launch {
        settingsRepository.resetToDefaults()
        _events.emit(SettingsEvent.PreferencesReset)
    }

    sealed class SettingsEvent {
        data object HistoryCleared : SettingsEvent()
        data object MusicLibraryCleared : SettingsEvent()
        data object PreferencesReset : SettingsEvent()
        data class FolderRemoved(val folderName: String) : SettingsEvent()
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val recentVideoRepository: RecentVideoRepository,
        private val musicRepository: MusicRepository,
        private val folderRepository: FolderRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                settingsRepository = settingsRepository,
                recentVideoRepository = recentVideoRepository,
                musicRepository = musicRepository,
                folderRepository = folderRepository,
            ) as T
        }
    }
}

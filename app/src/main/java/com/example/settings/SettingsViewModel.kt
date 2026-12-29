package com.example.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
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
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSettings(),
    )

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

    fun setMusicPlayerTheme(theme: MusicPlayerTheme) = viewModelScope.launch {
        settingsRepository.setMusicPlayerTheme(theme)
    }

    fun setControlsAutoHideSec(seconds: Int) = viewModelScope.launch {
        settingsRepository.setControlsAutoHideSec(seconds)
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
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val recentVideoRepository: RecentVideoRepository,
        private val musicRepository: MusicRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(settingsRepository, recentVideoRepository, musicRepository) as T
        }
    }
}

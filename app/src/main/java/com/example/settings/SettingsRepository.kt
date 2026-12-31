package com.example.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.marqueeDataStore: DataStore<Preferences> by preferencesDataStore(name = "marquee_settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val RESUME_PLAYBACK = booleanPreferencesKey("resume_playback")
        val LOOP_BY_DEFAULT = booleanPreferencesKey("loop_by_default")
        val SKIP_DURATION_SEC = intPreferencesKey("skip_duration_sec")
        val BACKGROUND_AUDIO = booleanPreferencesKey("background_audio")
        val AUTO_ROTATE_VIDEO = booleanPreferencesKey("auto_rotate_video")
        val GESTURES_ENABLED = booleanPreferencesKey("gestures_enabled")
        val SUBTITLE_SIZE_SP = floatPreferencesKey("subtitle_size_sp")
        val SUBTITLE_BG_OPACITY = floatPreferencesKey("subtitle_bg_opacity")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val GLASS_INTENSITY = stringPreferencesKey("glass_intensity")
        val REDUCE_TRANSPARENCY = booleanPreferencesKey("reduce_transparency")
        val MUSIC_PLAYER_THEME = stringPreferencesKey("music_player_theme")
        val CONTROLS_AUTO_HIDE_SEC = intPreferencesKey("controls_auto_hide_sec")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BASS_BOOST = intPreferencesKey("eq_bass_boost")
        val INITIAL_DEVICE_SCAN_DONE = booleanPreferencesKey("initial_device_scan_done")
        val DEFAULT_TELUGU_PLAYLIST_SEEDED = booleanPreferencesKey("default_telugu_playlist_seeded")
    }

    val settings: Flow<AppSettings> = context.marqueeDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val skip = prefs[Keys.SKIP_DURATION_SEC] ?: AppSettings.DEFAULT_SKIP_SECONDS
            val themeMode = runCatching {
                prefs[Keys.THEME_MODE]?.let(ThemeMode::valueOf)
            }.getOrNull() ?: ThemeMode.SYSTEM
            AppSettings(
                resumePlayback = prefs[Keys.RESUME_PLAYBACK] ?: true,
                loopByDefault = prefs[Keys.LOOP_BY_DEFAULT] ?: false,
                skipDurationSec = if (skip in AppSettings.SKIP_DURATION_OPTIONS) skip else AppSettings.DEFAULT_SKIP_SECONDS,
                backgroundAudio = prefs[Keys.BACKGROUND_AUDIO] ?: false,
                autoRotateVideo = prefs[Keys.AUTO_ROTATE_VIDEO] ?: true,
                gesturesEnabled = prefs[Keys.GESTURES_ENABLED] ?: true,
                subtitleSizeSp = (prefs[Keys.SUBTITLE_SIZE_SP] ?: AppSettings.DEFAULT_SUBTITLE_SIZE_SP)
                    .coerceIn(AppSettings.MIN_SUBTITLE_SIZE_SP, AppSettings.MAX_SUBTITLE_SIZE_SP),
                subtitleBgOpacity = (prefs[Keys.SUBTITLE_BG_OPACITY] ?: AppSettings.DEFAULT_SUBTITLE_BG_OPACITY)
                    .coerceIn(0f, 1f),
                themeMode = themeMode,
                accentColorOption = AccentColorOption.fromNameOrDefault(prefs[Keys.ACCENT_COLOR]),
                glassIntensity = GlassIntensity.fromNameOrDefault(prefs[Keys.GLASS_INTENSITY]),
                reduceTransparency = prefs[Keys.REDUCE_TRANSPARENCY] ?: false,
                musicPlayerTheme = MusicPlayerTheme.fromNameOrDefault(prefs[Keys.MUSIC_PLAYER_THEME]),
                controlsAutoHideSec = AppSettings.normalizeAutoHideSec(
                    prefs[Keys.CONTROLS_AUTO_HIDE_SEC] ?: AppSettings.DEFAULT_AUTO_HIDE_SECONDS,
                ),
                eqEnabled = prefs[Keys.EQ_ENABLED] ?: false,
                eqPreset = prefs[Keys.EQ_PRESET] ?: "FLAT",
                eqBassBoost = (prefs[Keys.EQ_BASS_BOOST] ?: 0).coerceIn(0, 1000),
                initialDeviceScanDone = prefs[Keys.INITIAL_DEVICE_SCAN_DONE] ?: false,
                defaultTeluguPlaylistSeeded = prefs[Keys.DEFAULT_TELUGU_PLAYLIST_SEEDED] ?: false,
            )
        }

    suspend fun setResumePlayback(enabled: Boolean) {
        context.marqueeDataStore.edit { it[Keys.RESUME_PLAYBACK] = enabled }
    }

    suspend fun setLoopByDefault(enabled: Boolean) {
        context.marqueeDataStore.edit { it[Keys.LOOP_BY_DEFAULT] = enabled }
    }

    suspend fun setSkipDurationSec(seconds: Int) {
        val valid = if (seconds in AppSettings.SKIP_DURATION_OPTIONS) seconds else AppSettings.DEFAULT_SKIP_SECONDS
        context.marqueeDataStore.edit { it[Keys.SKIP_DURATION_SEC] = valid }
    }

    suspend fun setBackgroundAudio(enabled: Boolean) {
        context.marqueeDataStore.edit { it[Keys.BACKGROUND_AUDIO] = enabled }
    }

    suspend fun setAutoRotateVideo(enabled: Boolean) {
        context.marqueeDataStore.edit { it[Keys.AUTO_ROTATE_VIDEO] = enabled }
    }

    suspend fun setGesturesEnabled(enabled: Boolean) {
        context.marqueeDataStore.edit { it[Keys.GESTURES_ENABLED] = enabled }
    }

    suspend fun setSubtitleSizeSp(sizeSp: Float) {
        context.marqueeDataStore.edit {
            it[Keys.SUBTITLE_SIZE_SP] = sizeSp.coerceIn(AppSettings.MIN_SUBTITLE_SIZE_SP, AppSettings.MAX_SUBTITLE_SIZE_SP)
        }
    }

    suspend fun setSubtitleBgOpacity(opacity: Float) {
        context.marqueeDataStore.edit {
            it[Keys.SUBTITLE_BG_OPACITY] = opacity.coerceIn(0f, 1f)
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.marqueeDataStore.edit {
            it[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setAccentColorOption(option: AccentColorOption) {
        context.marqueeDataStore.edit {
            it[Keys.ACCENT_COLOR] = option.name
        }
    }

    suspend fun setGlassIntensity(intensity: GlassIntensity) {
        context.marqueeDataStore.edit {
            it[Keys.GLASS_INTENSITY] = intensity.name
        }
    }

    suspend fun setReduceTransparency(enabled: Boolean) {
        context.marqueeDataStore.edit {
            it[Keys.REDUCE_TRANSPARENCY] = enabled
        }
    }

    suspend fun setMusicPlayerTheme(theme: MusicPlayerTheme) {
        context.marqueeDataStore.edit {
            it[Keys.MUSIC_PLAYER_THEME] = theme.name
        }
    }

    suspend fun setControlsAutoHideSec(seconds: Int) {
        context.marqueeDataStore.edit {
            it[Keys.CONTROLS_AUTO_HIDE_SEC] = AppSettings.normalizeAutoHideSec(seconds)
        }
    }

    suspend fun setEqualizerPreferences(enabled: Boolean, presetName: String, bassBoostStrength: Int) {
        context.marqueeDataStore.edit {
            it[Keys.EQ_ENABLED] = enabled
            it[Keys.EQ_PRESET] = presetName
            it[Keys.EQ_BASS_BOOST] = bassBoostStrength.coerceIn(0, 1000)
        }
    }

    suspend fun setInitialDeviceScanDone(done: Boolean) {
        context.marqueeDataStore.edit {
            it[Keys.INITIAL_DEVICE_SCAN_DONE] = done
        }
    }

    suspend fun setDefaultTeluguPlaylistSeeded(done: Boolean) {
        context.marqueeDataStore.edit {
            it[Keys.DEFAULT_TELUGU_PLAYLIST_SEEDED] = done
        }
    }

    suspend fun resetToDefaults() {
        context.marqueeDataStore.edit { it.clear() }
    }
}

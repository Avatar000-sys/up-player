package com.example.settings

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

enum class MusicPlayerTheme(val artworkBlendAlpha: Float) {
    ARTWORK_GLASS(1.0f),
    VINYL_NOIR(0.20f),
    AURORA_BOREALIS(0.36f),
    SUNSET_VELVET(0.38f),
    OCEANIC_GLASS(0.36f),
    MIDNIGHT_NEON(0.30f),
    PURE_OBSIDIAN(0.0f);

    val usesVinylDisc: Boolean get() = this == VINYL_NOIR
    val usesNeonRim: Boolean get() = this == MIDNIGHT_NEON
    val isPureBlack: Boolean get() = this == PURE_OBSIDIAN

    companion object {
        fun fromNameOrDefault(name: String?): MusicPlayerTheme =
            entries.firstOrNull { it.name == name } ?: ARTWORK_GLASS
    }
}

data class AppSettings(
    val resumePlayback: Boolean = true,
    val loopByDefault: Boolean = false,
    val skipDurationSec: Int = DEFAULT_SKIP_SECONDS,
    val backgroundAudio: Boolean = false,
    val gesturesEnabled: Boolean = true,
    val subtitleSizeSp: Float = DEFAULT_SUBTITLE_SIZE_SP,
    val subtitleBgOpacity: Float = DEFAULT_SUBTITLE_BG_OPACITY,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val musicPlayerTheme: MusicPlayerTheme = MusicPlayerTheme.ARTWORK_GLASS,
    val controlsAutoHideSec: Int = DEFAULT_AUTO_HIDE_SECONDS,
    val eqEnabled: Boolean = false,
    val eqPreset: String = "FLAT",
    val eqBassBoost: Int = 0,
) {
    companion object {
        const val DEFAULT_SKIP_SECONDS = 10
        const val DEFAULT_AUTO_HIDE_SECONDS = 3
        const val DEFAULT_SUBTITLE_SIZE_SP = 18f
        const val DEFAULT_SUBTITLE_BG_OPACITY = 0.7f
        val SKIP_DURATION_OPTIONS = listOf(5, 10, 30)
        val AUTO_HIDE_OPTIONS = listOf(2, 3, 5, 8)
        const val MIN_SUBTITLE_SIZE_SP = 12f
        const val MAX_SUBTITLE_SIZE_SP = 32f

        fun resolveDarkTheme(mode: ThemeMode, systemIsDark: Boolean): Boolean = when (mode) {
            ThemeMode.SYSTEM -> systemIsDark
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }

        fun normalizeAutoHideSec(seconds: Int): Int =
            if (seconds in AUTO_HIDE_OPTIONS) seconds else DEFAULT_AUTO_HIDE_SECONDS
    }
}

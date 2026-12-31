package com.example.settings

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    AMOLED,
}

enum class AccentColorOption(val hexArgb: Long?) {
    BLUE(0xFF3584E4),
    PURPLE(0xFF8B5CF6),
    GREEN(0xFF10B981),
    ORANGE(0xFFF97316),
    RED(0xFFEF4444),
    ARTWORK(null);

    companion object {
        fun fromNameOrDefault(name: String?): AccentColorOption =
            entries.firstOrNull { it.name == name } ?: ARTWORK
    }
}

/**
 * Now Playing themes rendered with Compose Canvas (no copyrighted assets).
 * Includes safe migration mapping for any legacy saved theme names.
 */
enum class MusicPlayerTheme(val artworkBlendAlpha: Float) {
    CLASSIC(0.92f),
    CD(0.68f),
    VINYL(0.45f),
    CASSETTE(0.50f),
    VISUALIZER(0.58f),
    MINIMAL(0.28f);

    val usesVinylDisc: Boolean get() = this == VINYL
    val usesCdDisc: Boolean get() = this == CD
    val isPureBlack: Boolean get() = false

    companion object {
        fun fromNameOrDefault(name: String?): MusicPlayerTheme {
            entries.firstOrNull { it.name == name }?.let { return it }
            return when (name) {
                "VINYL_NOIR" -> VINYL
                "AURORA_BOREALIS", "MIDNIGHT_NEON" -> VISUALIZER
                "PURE_OBSIDIAN" -> MINIMAL
                "OCEANIC_GLASS" -> CD
                "SUNSET_VELVET" -> CASSETTE
                else -> CLASSIC
            }
        }
    }
}

enum class GlassIntensity(
    val blurDp: Float,
    val darkWhiteAlpha: Float,
    val lightWhiteAlpha: Float,
    val darkContrastScrimAlpha: Float,
    val borderAlphaScale: Float,
) {
    CLEAR(
        blurDp = 14f,
        darkWhiteAlpha = 0.08f,
        lightWhiteAlpha = 0.40f,
        darkContrastScrimAlpha = 0.34f,
        borderAlphaScale = 0.85f,
    ),
    BALANCED(
        blurDp = 24f,
        darkWhiteAlpha = 0.11f,
        lightWhiteAlpha = 0.50f,
        darkContrastScrimAlpha = 0.46f,
        borderAlphaScale = 1.0f,
    ),
    FROSTED(
        blurDp = 32f,
        darkWhiteAlpha = 0.15f,
        lightWhiteAlpha = 0.60f,
        darkContrastScrimAlpha = 0.60f,
        borderAlphaScale = 1.15f,
    );

    companion object {
        fun fromNameOrDefault(name: String?): GlassIntensity =
            entries.firstOrNull { it.name == name } ?: BALANCED

        fun fromSliderIndex(index: Int): GlassIntensity = when (index.coerceIn(0, 2)) {
            0 -> CLEAR
            2 -> FROSTED
            else -> BALANCED
        }
    }
}

data class AppSettings(
    val resumePlayback: Boolean = true,
    val loopByDefault: Boolean = false,
    val skipDurationSec: Int = DEFAULT_SKIP_SECONDS,
    val backgroundAudio: Boolean = false,
    val autoRotateVideo: Boolean = true,
    val gesturesEnabled: Boolean = true,
    val subtitleSizeSp: Float = DEFAULT_SUBTITLE_SIZE_SP,
    val subtitleBgOpacity: Float = DEFAULT_SUBTITLE_BG_OPACITY,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentColorOption: AccentColorOption = AccentColorOption.ARTWORK,
    val glassIntensity: GlassIntensity = GlassIntensity.BALANCED,
    val reduceTransparency: Boolean = false,
    val musicPlayerTheme: MusicPlayerTheme = MusicPlayerTheme.CLASSIC,
    val controlsAutoHideSec: Int = DEFAULT_AUTO_HIDE_SECONDS,
    val eqEnabled: Boolean = false,
    val eqPreset: String = "FLAT",
    val eqBassBoost: Int = 0,
    val initialDeviceScanDone: Boolean = false,
    val defaultTeluguPlaylistSeeded: Boolean = false,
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
            ThemeMode.DARK, ThemeMode.AMOLED -> true
        }

        fun normalizeAutoHideSec(seconds: Int): Int =
            if (seconds in AUTO_HIDE_OPTIONS) seconds else DEFAULT_AUTO_HIDE_SECONDS
    }
}

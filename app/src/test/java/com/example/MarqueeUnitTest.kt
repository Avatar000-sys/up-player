package com.example

import com.example.data.DeviceMediaFilter
import com.example.data.EmbeddedArtPolicy
import com.example.data.M3uParseResult
import com.example.data.M3uParser
import com.example.data.MediaFileClassifier
import com.example.data.MusicTrackEntity
import com.example.data.PlaybackSpeeds
import com.example.data.RecentVideoEntity
import com.example.data.StreamRepository
import com.example.data.StreamUrlValidator
import com.example.player.AbLoopController
import com.example.player.AbLoopState
import com.example.player.EqualizerPreset
import com.example.player.EqualizerPresetCurves
import com.example.player.FrameStepHelper
import com.example.player.MusicLibraryStats
import com.example.player.MusicQuickFilter
import com.example.player.MusicSortOption
import com.example.player.MusicTrackSorter
import com.example.player.QueueInsertHelper
import com.example.player.QueueReorderHelper
import com.example.player.TimeFormatter
import com.example.player.VideoQualityFormatter
import com.example.player.VideoQueueHelper
import com.example.player.VisualizerBandMath
import com.example.settings.AccentColorOption
import com.example.settings.AppSettings
import com.example.settings.GlassIntensity
import com.example.settings.MusicPlayerTheme
import com.example.settings.ThemeMode
import com.example.ui.music.MusicAlbumGrouper
import com.example.ui.music.resolvePalette
import kotlin.math.PI
import kotlin.math.sin
import com.example.ui.theme.ArtworkPalette
import com.example.ui.theme.ArtworkPaletteExtractor
import com.example.ui.player.DeviceOrientation
import com.example.ui.player.DeviceOrientationResolver
import com.example.ui.player.DoubleTapSeekAccumulator
import com.example.ui.player.DoubleTapSeekZones
import com.example.ui.player.DoubleTapZone
import com.example.ui.welcome.VideoFilter
import com.example.ui.welcome.VideoLibrarySorter
import com.example.ui.welcome.VideoLibraryStats
import com.example.torrent.TorrentDownloadEntity
import com.example.torrent.TorrentLinkParser
import com.example.torrent.TorrentSource
import com.example.torrent.TorrentStatus
import com.example.ui.welcome.VideoSortOption
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarqueeUnitTest {

    @Test
    fun timeFormatter_formatsDurationsAndTimestamps() {
        assertEquals("--:--", TimeFormatter.formatDuration(0L))
        assertEquals("--:--", TimeFormatter.formatDuration(-500L))
        assertEquals("0:05", TimeFormatter.formatDuration(5_000L))
        assertEquals("3:45", TimeFormatter.formatTimestamp(225_000L))
        assertEquals("1:02:03", TimeFormatter.formatTimestamp(3_723_000L))
        assertEquals("0:00", TimeFormatter.formatTimestamp(-100L))
    }

    @Test
    fun timeFormatter_formatsRemainingAndDeltaAndFileSize() {
        assertEquals("--:--", TimeFormatter.formatRemaining(10_000L, 0L))
        assertEquals("-1:30", TimeFormatter.formatRemaining(30_000L, 120_000L))
        assertEquals("-0:00", TimeFormatter.formatRemaining(150_000L, 120_000L))
        assertEquals("+0:15", TimeFormatter.formatDelta(15_000L))
        assertEquals("-0:10", TimeFormatter.formatDelta(-10_000L))

        assertNull(TimeFormatter.formatFileSize(null))
        assertNull(TimeFormatter.formatFileSize(0L))
        assertEquals("512 B", TimeFormatter.formatFileSize(512L))
        assertEquals("2 KB", TimeFormatter.formatFileSize(2048L))
        assertEquals("1.5 MB", TimeFormatter.formatFileSize((1.5 * 1024 * 1024).toLong()))
        assertEquals("2.00 GB", TimeFormatter.formatFileSize(2L * 1024 * 1024 * 1024))
    }

    @Test
    fun recentVideoEntity_handlesProgressResumeAndFinishedThreshold() {
        val fresh = RecentVideoEntity(uri = "u1", displayName = "a.mp4", durationMs = 100_000L, positionMs = 1_000L)
        assertEquals(0.01f, fresh.progressFraction, 0.0001f)
        assertFalse(fresh.shouldOfferResume)
        assertFalse(fresh.isFinished)

        val mid = RecentVideoEntity(uri = "u2", displayName = "b.mp4", durationMs = 100_000L, positionMs = 42_000L)
        assertEquals(0.42f, mid.progressFraction, 0.0001f)
        assertTrue(mid.shouldOfferResume)
        assertFalse(mid.isFinished)

        val done = RecentVideoEntity(uri = "u3", displayName = "c.mp4", durationMs = 100_000L, positionMs = 95_000L)
        assertTrue(done.isFinished)
        assertFalse(done.shouldOfferResume)

        val unknown = RecentVideoEntity(uri = "u4", displayName = "d.mp4", durationMs = 0L, positionMs = 10_000L)
        assertEquals(0f, unknown.progressFraction, 0.0001f)
        assertFalse(unknown.isFinished)
        assertFalse(unknown.shouldOfferResume)
    }

    @Test
    fun playbackSpeeds_formatsKnownAndCustomValues() {
        assertEquals("0.5×", PlaybackSpeeds.format(0.5f))
        assertEquals("0.75×", PlaybackSpeeds.format(0.75f))
        assertEquals("1×", PlaybackSpeeds.format(1.0f))
        assertEquals("1.25×", PlaybackSpeeds.format(1.25f))
        assertEquals("1.5×", PlaybackSpeeds.format(1.5f))
        assertEquals("2×", PlaybackSpeeds.format(2.0f))
        assertEquals("1.8×", PlaybackSpeeds.format(1.8f))
    }

    @Test
    fun musicTrackEntity_buildsFormatBadge() {
        val mp3 = MusicTrackEntity(uri = "a", title = "Song", codec = "MP3", bitrateBps = 320_000, sampleRateHz = 44_100)
        assertEquals("MP3 · 320 kbps", mp3.formatBadge)

        val flac = MusicTrackEntity(uri = "b", title = "Lossless", codec = "FLAC", bitrateBps = 0, sampleRateHz = 96_000)
        assertEquals("FLAC · 96 kHz", flac.formatBadge)

        val codecOnly = MusicTrackEntity(uri = "c", title = "Clip", codec = "Opus")
        assertEquals("Opus", codecOnly.formatBadge)

        val empty = MusicTrackEntity(uri = "d", title = "Unknown")
        assertNull(empty.formatBadge)
    }

    @Test
    fun musicTrackSorter_filtersAndSortsAllModes() {
        val t1 = MusicTrackEntity(
            uri = "1",
            title = "Zephyr",
            artist = "Charlie",
            album = "Sky",
            durationMs = 300_000L,
            addedAt = 100L,
            lastPlayedAt = 500L,
            isFavorite = false,
            playCount = 2,
        )
        val t2 = MusicTrackEntity(
            uri = "2",
            title = "Aurora",
            artist = "Bravo",
            album = "Night",
            durationMs = 180_000L,
            addedAt = 300L,
            lastPlayedAt = 200L,
            isFavorite = true,
            playCount = 7,
        )
        val t3 = MusicTrackEntity(
            uri = "3",
            title = "Cascade",
            artist = "Alpha",
            album = "Dawn",
            durationMs = 240_000L,
            addedAt = 200L,
            lastPlayedAt = 800L,
            isFavorite = true,
            playCount = 7,
        )
        val all = listOf(t1, t2, t3)

        assertEquals(listOf("2", "3", "1"), MusicTrackSorter.filterAndSort(all, "", false, MusicSortOption.RECENT).map { it.uri })
        assertEquals(listOf("2", "3", "1"), MusicTrackSorter.filterAndSort(all, "", false, MusicSortOption.TITLE).map { it.uri })
        assertEquals(listOf("3", "2", "1"), MusicTrackSorter.filterAndSort(all, "", false, MusicSortOption.ARTIST).map { it.uri })
        assertEquals(listOf("1", "3", "2"), MusicTrackSorter.filterAndSort(all, "", false, MusicSortOption.DURATION).map { it.uri })
        assertEquals(listOf("3", "2", "1"), MusicTrackSorter.filterAndSort(all, "", false, MusicSortOption.MOST_PLAYED).map { it.uri })

        // Favorites filter
        assertEquals(listOf("2", "3"), MusicTrackSorter.filterAndSort(all, "", true, MusicSortOption.TITLE).map { it.uri })

        // Query matches title, artist, or album (case-insensitive)
        assertEquals(listOf("1"), MusicTrackSorter.filterAndSort(all, "SKY", false, MusicSortOption.TITLE).map { it.uri })
        assertEquals(listOf("3"), MusicTrackSorter.filterAndSort(all, "alpha", false, MusicSortOption.TITLE).map { it.uri })
        assertEquals(listOf("3"), MusicTrackSorter.filterAndSort(all, "casc", true, MusicSortOption.TITLE).map { it.uri })

        // Playlist URI filter
        assertEquals(
            listOf("3", "1"),
            MusicTrackSorter.filterAndSort(all, "", false, MusicSortOption.TITLE, playlistTrackUris = setOf("1", "3")).map { it.uri },
        )
        assertTrue(
            MusicTrackSorter.filterAndSort(all, "", false, MusicSortOption.TITLE, playlistTrackUris = emptySet()).isEmpty()
        )
    }

    @Test
    fun appSettings_resolveDarkTheme_honorsAllModes() {
        assertFalse(AppSettings.resolveDarkTheme(ThemeMode.SYSTEM, systemIsDark = false))
        assertTrue(AppSettings.resolveDarkTheme(ThemeMode.SYSTEM, systemIsDark = true))
        assertFalse(AppSettings.resolveDarkTheme(ThemeMode.LIGHT, systemIsDark = true))
        assertTrue(AppSettings.resolveDarkTheme(ThemeMode.DARK, systemIsDark = false))
    }

    @Test
    fun musicLibraryStats_aggregatesTotalsSafely() {
        val empty = MusicLibraryStats.from(emptyList())
        assertEquals(0, empty.trackCount)
        assertEquals(0L, empty.totalDurationMs)
        assertEquals(0, empty.favoritesCount)
        assertEquals(0, empty.totalPlays)

        val tracks = listOf(
            MusicTrackEntity(uri = "1", title = "A", durationMs = 120_000L, isFavorite = true, playCount = 3),
            MusicTrackEntity(uri = "2", title = "B", durationMs = -50L, isFavorite = false, playCount = -2),
            MusicTrackEntity(uri = "3", title = "C", durationMs = 180_000L, isFavorite = true, playCount = 5),
        )
        val stats = MusicLibraryStats.from(tracks)
        assertEquals(3, stats.trackCount)
        assertEquals(300_000L, stats.totalDurationMs)
        assertEquals(2, stats.favoritesCount)
        assertEquals(8, stats.totalPlays)
    }

    @Test
    fun queueReorderHelper_movesValidAndIgnoresInvalid() {
        val items = listOf("A", "B", "C", "D")
        assertEquals(listOf("B", "C", "A", "D"), QueueReorderHelper.move(items, 0, 2))
        assertEquals(listOf("A", "D", "B", "C"), QueueReorderHelper.move(items, 3, 1))
        assertEquals(items, QueueReorderHelper.move(items, 1, 1))
        assertEquals(items, QueueReorderHelper.move(items, -1, 2))
        assertEquals(items, QueueReorderHelper.move(items, 0, 10))
    }

    @Test
    fun equalizerPresetCurves_clampsAndHandlesEdgeBandCounts() {
        assertTrue(EqualizerPresetCurves.curveFor(EqualizerPreset.BASS, 0, -1500, 1500).isEmpty())
        assertEquals(listOf(0, 0, 0, 0, 0), EqualizerPresetCurves.curveFor(EqualizerPreset.FLAT, 5, -1500, 1500))

        EqualizerPreset.entries.forEach { preset ->
            val curve = EqualizerPresetCurves.curveFor(preset, 5, -1500, 1500)
            assertEquals(5, curve.size)
            assertTrue(curve.all { it in -1500..1500 })
        }

        val bass = EqualizerPresetCurves.curveFor(EqualizerPreset.BASS, 5, -1500, 1500)
        assertTrue(bass.first() > bass.last())

        val vocal = EqualizerPresetCurves.curveFor(EqualizerPreset.VOCAL, 5, -1500, 1500)
        assertTrue(vocal[2] > vocal[0])
    }

    @Test
    fun abLoopController_setsPointsSwapsReverseAndChecksSpan() {
        var loop = AbLoopState()
        assertFalse(loop.hasAnyPoint)
        assertFalse(loop.isActive)

        loop = AbLoopController.setStart(loop, 10_000L, 60_000L)
        assertEquals(10_000L, loop.startMs)
        assertNull(loop.endMs)
        assertFalse(loop.isActive)

        // Span shorter than 500ms is ignored
        val tooClose = AbLoopController.setEnd(loop, 10_300L, 60_000L)
        assertEquals(loop, tooClose)

        loop = AbLoopController.setEnd(loop, 25_000L, 60_000L)
        assertTrue(loop.isActive)
        assertEquals(10_000L, loop.startMs)
        assertEquals(25_000L, loop.endMs)
        assertFalse(AbLoopController.shouldLoopBack(loop, 24_999L))
        assertTrue(AbLoopController.shouldLoopBack(loop, 25_000L))

        // Reverse order auto-swaps when >= 500ms apart
        val reversed = AbLoopController.setEnd(AbLoopState(startMs = 20_000L), 5_000L, 60_000L)
        assertEquals(5_000L, reversed.startMs)
        assertEquals(20_000L, reversed.endMs)
        assertTrue(reversed.isActive)

        // Moving A close to or past B clears B
        val resetEnd = AbLoopController.setStart(reversed, 19_800L, 60_000L)
        assertEquals(19_800L, resetEnd.startMs)
        assertNull(resetEnd.endMs)
    }

    @Test
    fun frameStepHelper_computesStepAndClampsBounds() {
        assertEquals(42L, FrameStepHelper.stepDurationMs(24f))
        assertEquals(33L, FrameStepHelper.stepDurationMs(30f))
        assertEquals(17L, FrameStepHelper.stepDurationMs(60f))
        assertEquals(FrameStepHelper.DEFAULT_FRAME_DURATION_MS, FrameStepHelper.stepDurationMs(0f))
        assertEquals(FrameStepHelper.DEFAULT_FRAME_DURATION_MS, FrameStepHelper.stepDurationMs(Float.NaN))

        assertEquals(0L, FrameStepHelper.stepTargetMs(10L, 10_000L, -1, 30f))
        assertEquals(10_000L, FrameStepHelper.stepTargetMs(9_995L, 10_000L, +1, 30f))
        assertEquals(5_017L, FrameStepHelper.stepTargetMs(5_000L, 10_000L, +1, 60f))
    }

    @Test
    fun videoLibrarySorterAndStats_filterSortAndAggregate() {
        val v1 = RecentVideoEntity(uri = "v1", displayName = "Zulu.mp4", durationMs = 200_000L, positionMs = 100_000L, lastPlayedAt = 100L)
        val v2 = RecentVideoEntity(uri = "v2", displayName = "Alpha.mp4", durationMs = 100_000L, positionMs = 96_000L, lastPlayedAt = 300L)
        val v3 = RecentVideoEntity(uri = "v3", displayName = "Middle.mp4", durationMs = 300_000L, positionMs = 0L, lastPlayedAt = 200L)
        val all = listOf(v1, v2, v3)

        assertEquals(listOf("v2", "v3", "v1"), VideoLibrarySorter.filterAndSort(all, "", VideoFilter.ALL, VideoSortOption.RECENT).map { it.uri })
        assertEquals(listOf("v2", "v3", "v1"), VideoLibrarySorter.filterAndSort(all, "", VideoFilter.ALL, VideoSortOption.NAME).map { it.uri })
        assertEquals(listOf("v3", "v1", "v2"), VideoLibrarySorter.filterAndSort(all, "", VideoFilter.ALL, VideoSortOption.DURATION).map { it.uri })
        assertEquals(listOf("v2", "v1", "v3"), VideoLibrarySorter.filterAndSort(all, "", VideoFilter.ALL, VideoSortOption.PROGRESS).map { it.uri })

        assertEquals(listOf("v1"), VideoLibrarySorter.filterAndSort(all, "", VideoFilter.UNFINISHED, VideoSortOption.RECENT).map { it.uri })
        assertEquals(listOf("v2"), VideoLibrarySorter.filterAndSort(all, "", VideoFilter.WATCHED, VideoSortOption.RECENT).map { it.uri })
        assertEquals(listOf("v3"), VideoLibrarySorter.filterAndSort(all, "mid", VideoFilter.ALL, VideoSortOption.RECENT).map { it.uri })

        val stats = VideoLibraryStats.from(all)
        assertEquals(3, stats.videoCount)
        assertEquals(600_000L, stats.totalDurationMs)
        assertEquals(1, stats.unfinishedCount)
    }

    @Test
    fun appSettings_normalizeAutoHideSec_fallsBackToDefault() {
        assertEquals(2, AppSettings.normalizeAutoHideSec(2))
        assertEquals(3, AppSettings.normalizeAutoHideSec(3))
        assertEquals(5, AppSettings.normalizeAutoHideSec(5))
        assertEquals(8, AppSettings.normalizeAutoHideSec(8))
        assertEquals(AppSettings.DEFAULT_AUTO_HIDE_SECONDS, AppSettings.normalizeAutoHideSec(0))
        assertEquals(AppSettings.DEFAULT_AUTO_HIDE_SECONDS, AppSettings.normalizeAutoHideSec(99))
    }

    @Test
    fun videoLibrarySorterAndStats_handleFavoritesWatchLaterAndMostPlayed() {
        val v1 = RecentVideoEntity(
            uri = "v1",
            displayName = "Fav.mp4",
            durationMs = 120_000L,
            positionMs = 60_000L,
            lastPlayedAt = 100L,
            isFavorite = true,
            isWatchLater = false,
            playCount = 2,
        )
        val v2 = RecentVideoEntity(
            uri = "v2",
            displayName = "Saved.mp4",
            durationMs = 180_000L,
            positionMs = 180_000L,
            lastPlayedAt = 300L,
            isFavorite = false,
            isWatchLater = true,
            playCount = 8,
        )
        val v3 = RecentVideoEntity(
            uri = "v3",
            displayName = "Both.mp4",
            durationMs = 90_000L,
            positionMs = 0L,
            lastPlayedAt = 200L,
            isFavorite = true,
            isWatchLater = true,
            playCount = 5,
        )
        val all = listOf(v1, v2, v3)

        assertEquals(listOf("v3", "v1"), VideoLibrarySorter.filterAndSort(all, "", VideoFilter.FAVORITES, VideoSortOption.RECENT).map { it.uri })
        assertEquals(listOf("v2", "v3"), VideoLibrarySorter.filterAndSort(all, "", VideoFilter.WATCH_LATER, VideoSortOption.RECENT).map { it.uri })
        assertEquals(listOf("v2", "v3", "v1"), VideoLibrarySorter.filterAndSort(all, "", VideoFilter.ALL, VideoSortOption.MOST_PLAYED).map { it.uri })

        val stats = VideoLibraryStats.from(all)
        assertEquals(2, stats.favoritesCount)
        assertEquals(2, stats.watchLaterCount)
        assertEquals(1, stats.watchedCount)
        assertEquals(1, stats.unfinishedCount)
    }

    @Test
    fun musicQuickFiltersAndQueueInsertHelper_behaveProperly() {
        val t1 = MusicTrackEntity(uri = "1", title = "Fresh", addedAt = 300L, lastPlayedAt = 0L, playCount = 0)
        val t2 = MusicTrackEntity(uri = "2", title = "Hit", addedAt = 100L, lastPlayedAt = 500L, playCount = 9, isFavorite = true)
        val t3 = MusicTrackEntity(uri = "3", title = "Recent", addedAt = 200L, lastPlayedAt = 900L, playCount = 2)
        val all = listOf(t1, t2, t3)

        assertEquals(
            listOf("2", "3"),
            MusicTrackSorter.filterAndSort(all, "", false, MusicSortOption.RECENT, quickFilter = MusicQuickFilter.MOST_PLAYED).map { it.uri },
        )
        assertEquals(
            listOf("3", "2"),
            MusicTrackSorter.filterAndSort(all, "", false, MusicSortOption.RECENT, quickFilter = MusicQuickFilter.RECENTLY_PLAYED).map { it.uri },
        )
        assertEquals(
            listOf("2"),
            MusicTrackSorter.filterAndSort(all, "", false, MusicSortOption.RECENT, quickFilter = MusicQuickFilter.FAVORITES).map { it.uri },
        )

        val (nextList, nextIdx) = QueueInsertHelper.insertNext(listOf("A", "B", "C"), currentIndex = 0, item = "X")
        assertEquals(listOf("A", "X", "B", "C"), nextList)
        assertEquals(1, nextIdx)

        val (emptyList, emptyIdx) = QueueInsertHelper.insertNext(emptyList(), currentIndex = -1, item = "X")
        assertEquals(listOf("X"), emptyList)
        assertEquals(0, emptyIdx)

        val (appended, appendIdx) = QueueInsertHelper.append(listOf("A", "B"), "Z")
        assertEquals(listOf("A", "B", "Z"), appended)
        assertEquals(2, appendIdx)
    }

    @Test
    fun artworkPaletteExtractor_handlesEmptyNeutralAndVibrantPixels() {
        val fallback = ArtworkPalette.DefaultDark

        // Empty array returns fallback
        val emptyPalette = ArtworkPaletteExtractor.extractFromPixels(IntArray(0), fallback)
        assertEquals(fallback, emptyPalette)

        // Neutral gray pixels return fallback
        val grayPixels = IntArray(16) { 0xFF808080.toInt() }
        val grayPalette = ArtworkPaletteExtractor.extractFromPixels(grayPixels, fallback)
        assertEquals(fallback, grayPalette)

        // Dominant red + secondary cyan produces vivid distinct palette and dark deepBase
        val mixed = IntArray(30) { idx ->
            if (idx < 20) 0xFFE53935.toInt() else 0xFF00ACC1.toInt()
        }
        val palette = ArtworkPaletteExtractor.extractFromPixels(mixed, fallback)
        assertTrue(palette.hasArtwork)
        assertTrue(palette.primary.red > palette.primary.blue)
        assertNotEquals(palette.primary, palette.secondary)
        // deepBase must stay dark for readable light text on dark glass
        assertTrue(palette.deepBase.red < 0.2f && palette.deepBase.green < 0.2f && palette.deepBase.blue < 0.2f)
        // lightTint must stay luminous for readable dark text on light glass
        assertTrue(palette.lightTint.red > 0.8f && palette.lightTint.green > 0.7f && palette.lightTint.blue > 0.7f)
    }

    @Test
    fun musicPlayerTheme_parsesSixThemesLegacyNamesAndAccentOverrides() {
        assertEquals(6, MusicPlayerTheme.entries.size)
        assertEquals(MusicPlayerTheme.CLASSIC, MusicPlayerTheme.fromNameOrDefault(null))
        assertEquals(MusicPlayerTheme.CLASSIC, MusicPlayerTheme.fromNameOrDefault("UNKNOWN_THEME"))
        assertEquals(MusicPlayerTheme.VINYL, MusicPlayerTheme.fromNameOrDefault("VINYL_NOIR"))
        assertEquals(MusicPlayerTheme.VISUALIZER, MusicPlayerTheme.fromNameOrDefault("MIDNIGHT_NEON"))
        assertEquals(MusicPlayerTheme.VISUALIZER, MusicPlayerTheme.fromNameOrDefault("AURORA_BOREALIS"))
        assertEquals(MusicPlayerTheme.MINIMAL, MusicPlayerTheme.fromNameOrDefault("PURE_OBSIDIAN"))
        assertEquals(MusicPlayerTheme.CD, MusicPlayerTheme.fromNameOrDefault("OCEANIC_GLASS"))
        assertEquals(MusicPlayerTheme.CASSETTE, MusicPlayerTheme.fromNameOrDefault("SUNSET_VELVET"))

        val customArtwork = ArtworkPaletteExtractor.extractFromPixels(IntArray(20) { 0xFF43A047.toInt() })
        assertEquals(customArtwork, MusicPlayerTheme.CLASSIC.resolvePalette(customArtwork))

        val overrideColor = androidx.compose.ui.graphics.Color(0xFF8B5CF6)
        assertEquals(overrideColor, MusicPlayerTheme.VINYL.resolvePalette(customArtwork, overrideColor).primary)
        assertTrue(MusicPlayerTheme.VINYL.usesVinylDisc)
        assertTrue(MusicPlayerTheme.CD.usesCdDisc)
        assertFalse(MusicPlayerTheme.CASSETTE.usesVinylDisc)

        assertTrue(AppSettings.resolveDarkTheme(ThemeMode.AMOLED, systemIsDark = false))
        assertTrue(AppSettings.resolveDarkTheme(ThemeMode.AMOLED, systemIsDark = true))
        assertEquals(AccentColorOption.ARTWORK, AccentColorOption.fromNameOrDefault(null))
        assertEquals(AccentColorOption.PURPLE, AccentColorOption.fromNameOrDefault("PURPLE"))
        assertNull(AccentColorOption.ARTWORK.hexArgb)
    }

    @Test
    fun mediaFileClassifier_classifiesSupportedAudioAndVideoFormats() {
        assertEquals(MediaFileClassifier.MediaKind.AUDIO, MediaFileClassifier.classify("song.mp3", null))
        assertEquals(MediaFileClassifier.MediaKind.AUDIO, MediaFileClassifier.classify("track.FLAC", "application/octet-stream"))
        assertEquals(MediaFileClassifier.MediaKind.AUDIO, MediaFileClassifier.classify("voice.opus", null))
        assertEquals(MediaFileClassifier.MediaKind.AUDIO, MediaFileClassifier.classify("track", "audio/mpeg"))

        assertEquals(MediaFileClassifier.MediaKind.VIDEO, MediaFileClassifier.classify("clip.mp4", null))
        assertEquals(MediaFileClassifier.MediaKind.VIDEO, MediaFileClassifier.classify("movie.MKV", null))
        assertEquals(MediaFileClassifier.MediaKind.VIDEO, MediaFileClassifier.classify("demo.webm", null))
        assertEquals(MediaFileClassifier.MediaKind.VIDEO, MediaFileClassifier.classify("old.3gp", null))
        assertEquals(MediaFileClassifier.MediaKind.VIDEO, MediaFileClassifier.classify("film.mov", null))

        assertNull(MediaFileClassifier.classify("notes.txt", "text/plain"))
        assertNull(MediaFileClassifier.classify("photo.jpg", "image/jpeg"))
        assertEquals("my.cool.song", MediaFileClassifier.stripExtension("my.cool.song.mp3", "Untitled"))
    }

    @Test
    fun videoQueueHelper_handlesNextPreviousAndBounds() {
        assertEquals(1, VideoQueueHelper.nextIndex(currentIndex = 0, size = 3))
        assertNull(VideoQueueHelper.nextIndex(currentIndex = 2, size = 3))
        assertNull(VideoQueueHelper.nextIndex(currentIndex = 0, size = 0))

        assertEquals(1, VideoQueueHelper.previousIndex(currentIndex = 2, size = 3))
        assertNull(VideoQueueHelper.previousIndex(currentIndex = 0, size = 3))
        assertNull(VideoQueueHelper.previousIndex(currentIndex = -1, size = 3))
    }

    @Test
    fun visualizerBandMath_distinguishesSineWaveFromSilenceAndSmoothsLevels() {
        val silence = FloatArray(256)
        val silentBands = FloatArray(VisualizerBandMath.BAND_COUNT)
        VisualizerBandMath.computeBands(silence, silence.size, 44_100, silentBands)
        assertTrue(silentBands.all { it == 0f })

        val sine = FloatArray(256) { i -> sin(2.0 * PI * 440.0 * i / 44_100.0).toFloat() * 0.8f }
        val activeBands = FloatArray(VisualizerBandMath.BAND_COUNT)
        VisualizerBandMath.computeBands(sine, sine.size, 44_100, activeBands)
        assertTrue(activeBands.any { it > 0.25f })
        assertTrue(activeBands.all { it in 0f..1f })

        val smoothed = FloatArray(VisualizerBandMath.BAND_COUNT)
        VisualizerBandMath.smooth(silentBands, activeBands, smoothed, attack = 0.5f, decay = 0.1f)
        assertTrue(smoothed.any { it > 0f && it <= 0.5f })
    }

    @Test
    fun glassIntensity_parsesMapsAndRespectsPureGlassAlphaRanges() {
        assertEquals(GlassIntensity.BALANCED, GlassIntensity.fromNameOrDefault(null))
        assertEquals(GlassIntensity.BALANCED, GlassIntensity.fromNameOrDefault("UNKNOWN"))
        assertEquals(GlassIntensity.CLEAR, GlassIntensity.fromNameOrDefault("CLEAR"))
        assertEquals(GlassIntensity.FROSTED, GlassIntensity.fromNameOrDefault("FROSTED"))

        assertEquals(GlassIntensity.CLEAR, GlassIntensity.fromSliderIndex(-1))
        assertEquals(GlassIntensity.CLEAR, GlassIntensity.fromSliderIndex(0))
        assertEquals(GlassIntensity.BALANCED, GlassIntensity.fromSliderIndex(1))
        assertEquals(GlassIntensity.FROSTED, GlassIntensity.fromSliderIndex(2))
        assertEquals(GlassIntensity.FROSTED, GlassIntensity.fromSliderIndex(99))

        GlassIntensity.entries.forEach { level ->
            assertTrue("darkWhiteAlpha out of 8-15% range: ${level.darkWhiteAlpha}", level.darkWhiteAlpha in 0.08f..0.15f)
            assertTrue("lightWhiteAlpha out of 40-60% range: ${level.lightWhiteAlpha}", level.lightWhiteAlpha in 0.40f..0.60f)
        }
        assertTrue(GlassIntensity.CLEAR.blurDp < GlassIntensity.BALANCED.blurDp)
        assertTrue(GlassIntensity.BALANCED.blurDp < GlassIntensity.FROSTED.blurDp)

        val defaults = AppSettings()
        assertEquals(GlassIntensity.BALANCED, defaults.glassIntensity)
        assertFalse(defaults.reduceTransparency)
        assertFalse(defaults.initialDeviceScanDone)
        assertTrue(defaults.autoRotateVideo)
    }

    @Test
    fun deviceOrientationResolver_mapsAnglesHysteresisAndOverrides() {
        assertNull(DeviceOrientationResolver.resolve(DeviceOrientationResolver.ORIENTATION_UNKNOWN, null))
        assertNull(DeviceOrientationResolver.resolve(400, DeviceOrientation.PORTRAIT))

        assertEquals(DeviceOrientation.PORTRAIT, DeviceOrientationResolver.resolve(0, null))
        assertEquals(DeviceOrientation.PORTRAIT, DeviceOrientationResolver.resolve(350, null))
        assertEquals(DeviceOrientation.REVERSE_LANDSCAPE, DeviceOrientationResolver.resolve(90, null))
        assertEquals(DeviceOrientation.REVERSE_PORTRAIT, DeviceOrientationResolver.resolve(180, null))
        assertEquals(DeviceOrientation.LANDSCAPE, DeviceOrientationResolver.resolve(270, null))

        // Inside diagonal zone (45°), keep current orientation to prevent flicker
        assertEquals(DeviceOrientation.PORTRAIT, DeviceOrientationResolver.resolve(45, DeviceOrientation.PORTRAIT))
        assertEquals(DeviceOrientation.REVERSE_LANDSCAPE, DeviceOrientationResolver.resolve(45, DeviceOrientation.REVERSE_LANDSCAPE))
        assertEquals(DeviceOrientation.LANDSCAPE, DeviceOrientationResolver.resolve(225, DeviceOrientation.LANDSCAPE))

        // Manual override holds until physical device axis matches
        assertEquals(true, DeviceOrientationResolver.nextManualOverride(DeviceOrientation.PORTRAIT, manualOverrideLandscape = true))
        assertNull(DeviceOrientationResolver.nextManualOverride(DeviceOrientation.LANDSCAPE, manualOverrideLandscape = true))
        assertNull(DeviceOrientationResolver.nextManualOverride(DeviceOrientation.REVERSE_LANDSCAPE, manualOverrideLandscape = true))
        assertEquals(false, DeviceOrientationResolver.nextManualOverride(DeviceOrientation.LANDSCAPE, manualOverrideLandscape = false))
        assertNull(DeviceOrientationResolver.nextManualOverride(DeviceOrientation.PORTRAIT, manualOverrideLandscape = false))
        assertNull(DeviceOrientationResolver.nextManualOverride(DeviceOrientation.REVERSE_PORTRAIT, manualOverrideLandscape = false))
        assertNull(DeviceOrientationResolver.nextManualOverride(DeviceOrientation.LANDSCAPE, manualOverrideLandscape = null))
    }

    @Test
    fun deviceMediaFilter_filtersAudioVideoTimestampsAndMetadata() {
        // Music flagged tracks included even if short; non-music requires >= 5s
        assertTrue(
            DeviceMediaFilter.shouldIncludeAudio(
                displayName = "intro.mp3",
                mimeType = "audio/mpeg",
                sizeBytes = 1024L,
                durationMs = 2_000L,
                isMusic = true,
                isPending = false,
            )
        )
        assertFalse(
            DeviceMediaFilter.shouldIncludeAudio(
                displayName = "click.ogg",
                mimeType = "audio/ogg",
                sizeBytes = 512L,
                durationMs = 1_000L,
                isMusic = false,
                isPending = false,
            )
        )
        assertTrue(
            DeviceMediaFilter.shouldIncludeAudio(
                displayName = "podcast.m4a",
                mimeType = "audio/mp4",
                sizeBytes = 50_000L,
                durationMs = 6_000L,
                isMusic = false,
                isPending = false,
            )
        )
        // Reject pending, zero-byte, and unsupported files
        assertFalse(DeviceMediaFilter.shouldIncludeAudio("song.mp3", "audio/mpeg", 1024L, 120_000L, true, isPending = true))
        assertFalse(DeviceMediaFilter.shouldIncludeAudio("song.mp3", "audio/mpeg", 0L, 120_000L, true, isPending = false))
        assertFalse(DeviceMediaFilter.shouldIncludeAudio("clip.mp4", "video/mp4", 1024L, 120_000L, true, isPending = false))

        // Video rules
        assertTrue(DeviceMediaFilter.shouldIncludeVideo("movie.mp4", "video/mp4", 10_000L, isPending = false))
        assertTrue(DeviceMediaFilter.shouldIncludeVideo("clip.mkv", "application/octet-stream", null, isPending = false))
        assertFalse(DeviceMediaFilter.shouldIncludeVideo("clip.mp4", "video/mp4", 10_000L, isPending = true))
        assertFalse(DeviceMediaFilter.shouldIncludeVideo("empty.mp4", "video/mp4", 0L, isPending = false))
        assertFalse(DeviceMediaFilter.shouldIncludeVideo("song.mp3", "audio/mpeg", 10_000L, isPending = false))

        // Timestamp normalization (seconds -> ms)
        assertEquals(1_700_000_000_000L, DeviceMediaFilter.normalizeMediaStoreTimestampMs(1_700_000_000L, fallbackMs = 42L))
        assertEquals(42L, DeviceMediaFilter.normalizeMediaStoreTimestampMs(0L, fallbackMs = 42L))
        assertEquals(42L, DeviceMediaFilter.normalizeMediaStoreTimestampMs(-5L, fallbackMs = 42L))

        // Metadata cleaning
        assertNull(DeviceMediaFilter.cleanMetadataText(null))
        assertNull(DeviceMediaFilter.cleanMetadataText("   "))
        assertNull(DeviceMediaFilter.cleanMetadataText("<unknown>"))
        assertEquals("Pink Floyd", DeviceMediaFilter.cleanMetadataText("  Pink Floyd  "))
    }

    @Test
    fun streamUrlValidator_validatesSchemesBadgesAndMimeHints() {
        assertEquals("https://example.com/live/stream.m3u8", StreamUrlValidator.normalizeAndValidateStreamUrl("  https://example.com/live/stream.m3u8  "))
        assertEquals("http://iptv.local:8080/ch1.ts", StreamUrlValidator.normalizeAndValidateStreamUrl("http://iptv.local:8080/ch1.ts"))
        assertEquals("rtsp://cam.local:554/stream1", StreamUrlValidator.normalizeAndValidateStreamUrl("rtsp://cam.local:554/stream1"))

        assertNull(StreamUrlValidator.normalizeAndValidateStreamUrl("javascript:alert(1)"))
        assertNull(StreamUrlValidator.normalizeAndValidateStreamUrl("file:///sdcard/movie.mp4"))
        assertNull(StreamUrlValidator.normalizeAndValidateStreamUrl("content://media/external/video/1"))
        assertNull(StreamUrlValidator.normalizeAndValidateStreamUrl("data:text/html,hi"))
        assertNull(StreamUrlValidator.normalizeAndValidateStreamUrl("not a url"))
        assertNull(StreamUrlValidator.normalizeAndValidatePlaylistUrl("rtsp://cam.local/live"))

        assertTrue(StreamUrlValidator.isNetworkStream("https://example.com/a.m3u8"))
        assertTrue(StreamUrlValidator.isNetworkStream("rtsp://example.com/cam"))
        assertFalse(StreamUrlValidator.isNetworkStream("content://media/1"))

        assertEquals("HLS", StreamUrlValidator.detectProtocolBadge("https://cdn.example.com/master.m3u8?token=abc"))
        assertEquals("DASH", StreamUrlValidator.detectProtocolBadge("https://cdn.example.com/manifest.mpd"))
        assertEquals("RTSP", StreamUrlValidator.detectProtocolBadge("rtsp://10.0.0.2/live"))
        assertEquals("application/x-mpegURL", StreamUrlValidator.inferMimeType("https://cdn.example.com/live.m3u8"))
        assertEquals("application/dash+xml", StreamUrlValidator.inferMimeType("https://cdn.example.com/live.mpd"))
        assertEquals("live news hd", StreamUrlValidator.deriveTitleFromUrl("https://cdn.example.com/streams/live_news-hd.m3u8"))
    }

    @Test
    fun m3uParser_parsesIptvChannelsAndDetectsHlsManifest() {
        val hlsManifest = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-TARGETDURATION:6
            #EXTINF:6.0,
            segment0.ts
            #EXTINF:6.0,
            segment1.ts
        """.trimIndent()
        assertEquals(M3uParseResult.HlsMediaPlaylist, M3uParser.parse(hlsManifest))

        val iptvPlaylist = """
            #EXTM3U
            #EXTINF:-1 tvg-logo="https://example.com/logo1.png" group-title="News, Live",World News HD
            #EXTVLCOPT:network-caching=1000
            https://stream.example.com/news.m3u8
            #EXTINF:-1 tvg-name="Sports One"
            #EXTGRP:Sports
            http://stream.example.com/sports.ts
            #EXTINF:-1,Bad Link
            javascript:alert(1)
            #EXTINF:120,Sample VOD
            https://stream.example.com/movie.mp4
        """.trimIndent()
        val parsed = M3uParser.parse(iptvPlaylist) as M3uParseResult.ChannelList
        assertEquals(3, parsed.channels.size)
        assertEquals(1, parsed.skippedCount)

        assertEquals("World News HD", parsed.channels[0].title)
        assertEquals("News, Live", parsed.channels[0].groupTitle)
        assertEquals("https://example.com/logo1.png", parsed.channels[0].logoUrl)
        assertTrue(parsed.channels[0].isLive)

        assertEquals("Sports One", parsed.channels[1].title)
        assertEquals("Sports", parsed.channels[1].groupTitle)
        assertTrue(parsed.channels[1].isLive)

        assertEquals("Sample VOD", parsed.channels[2].title)
        assertFalse(parsed.channels[2].isLive)
    }

    @Test
    fun doubleTapSeekZones_classifiesLeftCenterRightSafely() {
        assertEquals(DoubleTapZone.CENTER, DoubleTapSeekZones.classify(50f, 0f))
        assertEquals(DoubleTapZone.LEFT, DoubleTapSeekZones.classify(0f, 1000f))
        assertEquals(DoubleTapZone.LEFT, DoubleTapSeekZones.classify(379f, 1000f))
        assertEquals(DoubleTapZone.CENTER, DoubleTapSeekZones.classify(380f, 1000f))
        assertEquals(DoubleTapZone.CENTER, DoubleTapSeekZones.classify(500f, 1000f))
        assertEquals(DoubleTapZone.CENTER, DoubleTapSeekZones.classify(620f, 1000f))
        assertEquals(DoubleTapZone.RIGHT, DoubleTapSeekZones.classify(621f, 1000f))
        assertEquals(DoubleTapZone.RIGHT, DoubleTapSeekZones.classify(1000f, 1000f))
        assertEquals(10, DoubleTapSeekZones.DOUBLE_TAP_SEEK_SECONDS)
    }

    @Test
    fun doubleTapSeekAccumulator_stacksSameDirectionAndResetsOnSwitchOrTimeout() {
        val acc = DoubleTapSeekAccumulator(windowMs = 950L)

        val f1 = acc.registerSeek(isForward = true, stepSeconds = 10, nowMs = 1_000L)
        assertTrue(f1.isForward)
        assertEquals(10, f1.totalSeconds)
        assertEquals(1, f1.pulse)

        val f2 = acc.registerSeek(isForward = true, stepSeconds = 10, nowMs = 1_400L)
        assertEquals(20, f2.totalSeconds)
        assertEquals(2, f2.pulse)

        val f3 = acc.registerSeek(isForward = true, stepSeconds = 10, nowMs = 2_300L)
        assertEquals(30, f3.totalSeconds)
        assertEquals(3, f3.pulse)

        // Switching to backward resets cumulative count immediately
        val b1 = acc.registerSeek(isForward = false, stepSeconds = 10, nowMs = 2_500L)
        assertFalse(b1.isForward)
        assertEquals(10, b1.totalSeconds)

        val b2 = acc.registerSeek(isForward = false, stepSeconds = 10, nowMs = 2_900L)
        assertEquals(20, b2.totalSeconds)

        // Waiting beyond window resets cumulative count
        val bExpired = acc.registerSeek(isForward = false, stepSeconds = 10, nowMs = 4_000L)
        assertEquals(10, bExpired.totalSeconds)

        // Explicit reset clears state
        acc.reset()
        val fReset = acc.registerSeek(isForward = true, stepSeconds = 10, nowMs = 4_100L)
        assertEquals(10, fReset.totalSeconds)
    }

    @Test
    fun embeddedArtPolicy_skipsMediaStoreApi29AndUnsupportedContainers() {
        assertFalse(
            EmbeddedArtPolicy.shouldQueryRetrieverEmbeddedPicture(
                mimeType = "audio/mpeg",
                uriString = "content://media/external/audio/media/42",
                isMediaStoreOnApi29Plus = true,
            )
        )
        assertFalse(
            EmbeddedArtPolicy.shouldQueryRetrieverEmbeddedPicture(
                mimeType = "audio/x-wav",
                uriString = "content://com.android.externalstorage.documents/document/clip.wav",
                isMediaStoreOnApi29Plus = false,
            )
        )
        assertFalse(
            EmbeddedArtPolicy.shouldQueryRetrieverEmbeddedPicture(
                mimeType = "application/octet-stream",
                uriString = "content://com.android.externalstorage.documents/document/ringtone.MID?token=1",
                isMediaStoreOnApi29Plus = false,
            )
        )
        assertTrue(
            EmbeddedArtPolicy.shouldQueryRetrieverEmbeddedPicture(
                mimeType = "audio/mpeg",
                uriString = "content://com.android.externalstorage.documents/document/song.mp3",
                isMediaStoreOnApi29Plus = false,
            )
        )
        assertTrue(
            EmbeddedArtPolicy.shouldQueryRetrieverEmbeddedPicture(
                mimeType = "audio/flac",
                uriString = "content://com.android.externalstorage.documents/document/album.flac",
                isMediaStoreOnApi29Plus = false,
            )
        )
    }

    @Test
    fun musicAlbumGrouper_groupsSortsAndFiltersTracks() {
        val t1 = MusicTrackEntity(uri = "1", title = "Song B", artist = "Alpha", album = "Midnight", durationMs = 120_000L, albumArtPath = "/art/m.jpg")
        val t2 = MusicTrackEntity(uri = "2", title = "Song A", artist = "Alpha", album = "midnight", durationMs = 180_000L)
        val t3 = MusicTrackEntity(uri = "3", title = "Dawn", artist = "Beta", album = "Aurora", durationMs = 200_000L)
        val t4 = MusicTrackEntity(uri = "4", title = "Voice Memo", artist = "Me", album = null, durationMs = 45_000L)
        val t5 = MusicTrackEntity(uri = "5", title = "Clip", artist = "Other", album = "   ", durationMs = 30_000L)
        val all = listOf(t1, t2, t3, t4, t5)

        val grouped = MusicAlbumGrouper.group(all, unknownAlbumLabel = "Unknown album")
        assertEquals(listOf("Aurora", "Midnight", "Unknown album"), grouped.map { it.title })

        val midnight = grouped[1]
        assertEquals(2, midnight.trackCount)
        assertEquals(300_000L, midnight.totalDurationMs)
        assertEquals("Alpha", midnight.artist)
        assertEquals("/art/m.jpg", midnight.artworkPath)
        assertEquals(listOf("Song A", "Song B"), midnight.tracks.map { it.title })

        val unknown = grouped[2]
        assertEquals(2, unknown.trackCount)
        assertEquals("Other +1", unknown.artist)
        assertEquals(75_000L, unknown.totalDurationMs)

        // Filter by album title, artist, or song title
        assertEquals(listOf("Aurora"), MusicAlbumGrouper.group(all, query = "beta").map { it.title })
        assertEquals(listOf("Midnight"), MusicAlbumGrouper.group(all, query = "song b").map { it.title })
        assertTrue(MusicAlbumGrouper.group(all, query = "nonexistent").isEmpty())
    }

    @Test
    fun torrentLinkParser_supportsAllValidLinkTypesAndRejectsUnsafe() {
        // 40-char hex magnet link with URL-encoded display name
        val hexHash = "0123456789abcdef0123456789abcdef01234567"
        val magnetHex = TorrentLinkParser.parse(
            "magnet:?xt=urn:btih:${hexHash.uppercase()}&dn=Big+Buck+Bunny.mp4&tr=udp%3A%2F%2Ftracker.opentrackr.org%3A1337"
        ) as TorrentSource.Magnet
        assertEquals(hexHash, magnetHex.infoHash)
        assertEquals("Big Buck Bunny.mp4", magnetHex.displayName)
        assertFalse(magnetHex.isV2)

        // HTML-escaped &amp; and stray newlines pasted from mobile browsers
        val magnetEscaped = TorrentLinkParser.parse(
            "magnet:?xt=urn:btih:$hexHash\n&amp;dn=Movie+Copy"
        ) as TorrentSource.Magnet
        assertEquals(hexHash, magnetEscaped.infoHash)
        assertEquals("Movie Copy", magnetEscaped.displayName)
        assertFalse(magnetEscaped.uri.contains("&amp;"))

        // 32-char Base32 magnet link (all 'A' => 20 zero bytes)
        val base32Zero = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
        val magnetB32 = TorrentLinkParser.parse("magnet:?xt=urn:btih:$base32Zero") as TorrentSource.Magnet
        assertEquals("0".repeat(40), magnetB32.infoHash)
        assertFalse(magnetB32.isV2)

        // BitTorrent v2 btmh magnet link
        val v2Hash = "a".repeat(64)
        val magnetV2 = TorrentLinkParser.parse("magnet:?xt=urn:btmh:1220$v2Hash&dn=V2+Sample") as TorrentSource.Magnet
        assertEquals(v2Hash, magnetV2.infoHash)
        assertEquals("V2 Sample", magnetV2.displayName)
        assertTrue(magnetV2.isV2)

        // Bare 40-char hex info-hash
        val bareHex = TorrentLinkParser.parse("  $hexHash  ") as TorrentSource.Magnet
        assertEquals(hexHash, bareHex.infoHash)
        assertEquals("magnet:?xt=urn:btih:$hexHash", bareHex.uri)

        // Bare 32-char Base32 info-hash
        val bareB32 = TorrentLinkParser.parse(base32Zero) as TorrentSource.Magnet
        assertEquals("0".repeat(40), bareB32.infoHash)

        // Remote HTTP/HTTPS .torrent URLs
        val remoteHttps = TorrentLinkParser.parse(
            "https://example.org/files/Ubuntu%20ISO.torrent?token=123"
        ) as TorrentSource.RemoteTorrentFile
        assertEquals("https://example.org/files/Ubuntu%20ISO.torrent?token=123", remoteHttps.url)
        assertEquals("Ubuntu ISO", remoteHttps.displayName)
        assertTrue(TorrentLinkParser.isAllowedRemoteScheme(remoteHttps.url))
        assertTrue(TorrentLinkParser.isAllowedRemoteScheme("http://example.org/a.torrent"))

        // Rejected unsafe or malformed inputs
        assertTrue(TorrentLinkParser.parse("") is TorrentSource.Invalid)
        assertTrue(TorrentLinkParser.parse("   ") is TorrentSource.Invalid)
        assertTrue(TorrentLinkParser.parse("javascript:alert(1)") is TorrentSource.Invalid)
        assertTrue(TorrentLinkParser.parse("file:///sdcard/test.torrent") is TorrentSource.Invalid)
        assertTrue(TorrentLinkParser.parse("content://downloads/1") is TorrentSource.Invalid)
        assertTrue(TorrentLinkParser.parse("ftp://example.org/file.torrent") is TorrentSource.Invalid)
        assertTrue(TorrentLinkParser.parse("magnet:?xt=urn:btih:tooshort") is TorrentSource.Invalid)
        assertTrue(TorrentLinkParser.parse("magnet:?dn=NoHash") is TorrentSource.Invalid)
        assertFalse(TorrentLinkParser.isAllowedRemoteScheme("file:///etc/passwd"))
        assertFalse(TorrentLinkParser.isAllowedRemoteScheme("javascript:void(0)"))
    }

    @Test
    fun torrentLinkParser_validatesPayloadFormattingAndPathSafety() {
        val validPayload = "d8:announce15:http://a.b/ann4:infod4:name4:testee".toByteArray(Charsets.US_ASCII)
        assertTrue(TorrentLinkParser.isValidTorrentPayload(validPayload))
        assertFalse(TorrentLinkParser.isValidTorrentPayload("<html>not a torrent</html>".toByteArray()))
        assertFalse(TorrentLinkParser.isValidTorrentPayload("short".toByteArray()))

        assertEquals("0 B", TorrentLinkParser.formatBytes(0L))
        assertEquals("512 B", TorrentLinkParser.formatBytes(512L))
        assertEquals("2.0 KB", TorrentLinkParser.formatBytes(2048L))
        assertEquals("1.5 MB", TorrentLinkParser.formatBytes((1.5 * 1024 * 1024).toLong()))
        assertEquals("0 KB/s", TorrentLinkParser.formatSpeed(0L))
        assertEquals("2.0 MB/s", TorrentLinkParser.formatSpeed(2L * 1024 * 1024))
        assertEquals("--", TorrentLinkParser.formatEta(0L, 1024L))
        assertEquals("--", TorrentLinkParser.formatEta(1024L, 0L))
        assertEquals("1m 40s", TorrentLinkParser.formatEta(100_000L, 1_000L))
        assertEquals("2h 0m", TorrentLinkParser.formatEta(7_200_000L, 1_000L))

        assertEquals("My_Movie_2025", TorrentLinkParser.sanitizeFileName("My/Movie:2025"))
        assertTrue(TorrentLinkParser.isRelativePathSafe("folder/video.mp4"))
        assertFalse(TorrentLinkParser.isRelativePathSafe("../evil.mp4"))
        assertFalse(TorrentLinkParser.isRelativePathSafe("folder/../../evil.mp4"))
        assertFalse(TorrentLinkParser.isRelativePathSafe("/absolute/path.mp4"))

        val baseDir = File(System.getProperty("java.io.tmpdir"), "pu_torrent_test_base")
        val inside = File(baseDir, "sub/movie.mp4")
        val outside = File(baseDir, "../escape/movie.mp4")
        assertTrue(TorrentLinkParser.isPathWithinDirectory(baseDir, inside))
        assertFalse(TorrentLinkParser.isPathWithinDirectory(baseDir, outside))
    }

    @Test
    fun torrentStatusAndEntityHelpers_behaveAsExpected() {
        assertTrue(TorrentStatus.QUEUED.isActive)
        assertTrue(TorrentStatus.FETCHING_METADATA.isActive)
        assertTrue(TorrentStatus.DOWNLOADING.isActive)
        assertFalse(TorrentStatus.PAUSED.isActive)
        assertFalse(TorrentStatus.COMPLETED.isActive)
        assertFalse(TorrentStatus.ERROR.isActive)
        assertTrue(TorrentStatus.COMPLETED.isTerminal)
        assertTrue(TorrentStatus.ERROR.isTerminal)

        val entity = TorrentDownloadEntity(
            title = "Test",
            sourceUri = "magnet:?xt=urn:btih:${"a".repeat(40)}",
            sourceType = "MAGNET",
            saveDirPath = "/tmp/test",
            status = TorrentStatus.DOWNLOADING.name,
            downloadedBytes = 300L,
            totalBytes = 1000L,
        )
        assertEquals(TorrentStatus.DOWNLOADING, entity.parsedStatus)
        assertEquals(700L, entity.remainingBytes)
        assertEquals(0L, entity.copy(downloadedBytes = 1500L).remainingBytes)
    }

    @Test
    fun routeUriCodec_roundTripsComplexStreamAndFileUris() {
        val codec = com.example.ui.navigation.RouteUriCodec
        val uris = listOf(
            "https://cdn.example.com/live/master.m3u8?token=abc&sig=1%202#hd",
            "http://iptv.local:8080/live/user pass/channel 1.ts?output=m3u8&format=hls",
            "file:///storage/emulated/0/Download/Torrents/My%20Movie/video.mkv",
            "rtsps://cam.example.com:322/stream?auth=a=b&c=d",
        )
        for (raw in uris) {
            val encoded = codec.encode(raw)
            assertTrue(encoded.startsWith("b64:"))
            assertFalse(encoded.contains('?'))
            assertFalse(encoded.contains('&'))
            assertFalse(encoded.contains('#'))
            assertFalse(encoded.contains(' '))
            assertEquals(raw, codec.decode(encoded))
        }
        // Raw unencoded values pass through cleanly
        assertEquals("content://media/external/video/1", codec.decode("content://media/external/video/1"))
    }

    @Test
    fun streamUrlValidator_handlesSpacesEntitiesBareDomainsRtspsAndQueryHints() {
        assertEquals(
            "https://iptv.example.com/my%20channel.m3u8?a=1&b=2",
            StreamUrlValidator.normalizeAndValidateStreamUrl("  \"https://iptv.example.com/my channel.m3u8?a=1&amp;b=2\"  "),
        )
        assertEquals(
            "https://stream.example.com/live/index.m3u8",
            StreamUrlValidator.normalizeAndValidateStreamUrl("stream.example.com/live/index.m3u8"),
        )
        assertEquals(
            "rtsps://cam.example.com:322/live",
            StreamUrlValidator.normalizeAndValidateStreamUrl("rtsps://cam.example.com:322/live"),
        )
        assertTrue(StreamUrlValidator.isNetworkStream("rtsps://cam.example.com:322/live"))
        assertTrue(StreamUrlValidator.isM3uPlaylistOnlyUrl("https://iptv.example.com/list.m3u?token=abc"))
        assertFalse(StreamUrlValidator.isM3uPlaylistOnlyUrl("https://iptv.example.com/master.m3u8"))

        assertEquals(
            "application/x-mpegURL",
            StreamUrlValidator.inferMimeType("http://iptv.example.com/get?id=12&output=m3u8"),
        )
        assertEquals(
            "application/dash+xml",
            StreamUrlValidator.inferMimeType("http://cdn.example.com/play?format=dash"),
        )
        assertEquals(
            "video/mp2t",
            StreamUrlValidator.inferMimeType("http://iptv.example.com/live?output=ts"),
        )
        assertEquals(
            "HLS",
            StreamUrlValidator.detectProtocolBadge("http://iptv.example.com/get?id=12&output=hls"),
        )
    }

    @Test
    fun m3uParser_detectsExtendedHlsManifestTags() {
        val initMapHls = """
            #EXTM3U
            #EXT-X-VERSION:7
            #EXT-X-INDEPENDENT-SEGMENTS
            #EXT-X-MAP:URI="init.mp4"
            chunk0.m4s
        """.trimIndent()
        assertEquals(M3uParseResult.HlsMediaPlaylist, M3uParser.parse(initMapHls))
    }

    @Test
    fun torrentLinkParser_supportsEncodedUrnBareV2AndLargeHeaderPayload() {
        val hexHash = "0123456789abcdef0123456789abcdef01234567"
        val encodedMagnet = TorrentLinkParser.parse(
            "magnet:?xt=urn%3Abtih%3A${hexHash.uppercase()}&dn=Encoded%20Movie"
        ) as TorrentSource.Magnet
        assertEquals(hexHash, encodedMagnet.infoHash)
        assertEquals("Encoded Movie", encodedMagnet.displayName)

        val v2Hash = "b".repeat(64)
        val bareV2 = TorrentLinkParser.parse("  $v2Hash  ") as TorrentSource.Magnet
        assertEquals(v2Hash, bareV2.infoHash)
        assertEquals("magnet:?xt=urn:btmh:1220$v2Hash", bareV2.uri)
        assertTrue(bareV2.isV2)

        // Large announce-list (> 64 KB) before 4:info marker must still validate
        val padding = "http://tracker.example.com/announce".repeat(2500)
        val largeHeaderPayload = ("d8:announce${padding.length}:$padding" + "4:infod4:name4:testee")
            .toByteArray(Charsets.US_ASCII)
        assertTrue(largeHeaderPayload.size > 64 * 1024)
        assertTrue(TorrentLinkParser.isValidTorrentPayload(largeHeaderPayload))
    }

    @Test
    fun torrentLinkParser_mergesTrackersAndBuildsMetadataCacheUrls() {
        val merged = TorrentLinkParser.mergeTrackers(
            existing = listOf(
                "udp://custom.tracker:1337/announce",
                "UDP://TRACKER.OPENTRACKR.ORG:1337/announce/",
                "javascript:alert(1)",
                "   ",
            ),
            fallbacks = listOf(
                "udp://tracker.opentrackr.org:1337/announce",
                "https://tracker.tamersunion.org:443/announce",
            ),
        )
        assertEquals(
            listOf(
                "udp://custom.tracker:1337/announce",
                "UDP://TRACKER.OPENTRACKR.ORG:1337/announce/",
                "https://tracker.tamersunion.org:443/announce",
            ),
            merged,
        )
        assertTrue(TorrentLinkParser.DEFAULT_PUBLIC_TRACKERS.size >= 15)

        val v1Hash = "0123456789abcdef0123456789abcdef01234567"
        val caches = TorrentLinkParser.metadataCacheUrls(v1Hash)
        assertEquals(3, caches.size)
        assertTrue(caches.all { it.startsWith("https://") && it.contains(v1Hash.uppercase()) })
        assertTrue(TorrentLinkParser.metadataCacheUrls("b".repeat(64)).isEmpty())
        assertTrue(TorrentLinkParser.metadataCacheUrls("invalid").isEmpty())
    }

    @Test
    fun videoQualityFormatter_formatsAllResolutionsFromLowestToUltraHighest() {
        assertEquals("144p", VideoQualityFormatter.formatResolution(256, 144))
        assertEquals("240p", VideoQualityFormatter.formatResolution(426, 240))
        assertEquals("360p", VideoQualityFormatter.formatResolution(640, 360))
        assertEquals("480p (SD)", VideoQualityFormatter.formatResolution(854, 480))
        assertEquals("720p (HD)", VideoQualityFormatter.formatResolution(1280, 720))
        assertEquals("1080p (FHD)", VideoQualityFormatter.formatResolution(1920, 1080))
        assertEquals("1080p (FHD)", VideoQualityFormatter.formatResolution(1080, 1920))
        assertEquals("800p (FHD)", VideoQualityFormatter.formatResolution(1920, 800))
        assertEquals("1440p (2K)", VideoQualityFormatter.formatResolution(2560, 1440))
        assertEquals("2160p (4K)", VideoQualityFormatter.formatResolution(3840, 2160))
        assertEquals("4320p (8K)", VideoQualityFormatter.formatResolution(7680, 4320))
        assertNull(VideoQualityFormatter.formatResolution(0, 0))

        assertEquals("450 kbps", VideoQualityFormatter.formatBitrate(450_000))
        assertEquals("4.5 Mbps", VideoQualityFormatter.formatBitrate(4_500_000))
        assertEquals("24 Mbps", VideoQualityFormatter.formatBitrate(24_000_000))
        assertNull(VideoQualityFormatter.formatBitrate(0))

        assertEquals(
            "2160p (4K) • 60fps • 18 Mbps • H.265 / HEVC",
            VideoQualityFormatter.buildLabel(3840, 2160, 60f, 18_000_000, "H.265 / HEVC"),
        )
        assertEquals(
            "144p • 220 kbps • H.264 / AVC",
            VideoQualityFormatter.buildLabel(256, 144, 24f, 220_000, "H.264 / AVC"),
        )
        assertEquals(
            "https://iptv-org.github.io/iptv/languages/tel.m3u",
            StreamRepository.DEFAULT_TELUGU_PLAYLIST_URL,
        )
        assertFalse(AppSettings().defaultTeluguPlaylistSeeded)
    }
}




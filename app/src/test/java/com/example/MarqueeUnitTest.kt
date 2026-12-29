package com.example

import com.example.data.MusicTrackEntity
import com.example.data.PlaybackSpeeds
import com.example.data.RecentVideoEntity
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
import com.example.settings.AppSettings
import com.example.settings.MusicPlayerTheme
import com.example.settings.ThemeMode
import com.example.ui.music.resolvePalette
import com.example.ui.theme.ArtworkPalette
import com.example.ui.theme.ArtworkPaletteExtractor
import com.example.ui.welcome.VideoFilter
import com.example.ui.welcome.VideoLibrarySorter
import com.example.ui.welcome.VideoLibraryStats
import com.example.ui.welcome.VideoSortOption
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
    fun musicPlayerTheme_parsesSafelyAndResolvesDistinctPalettes() {
        assertEquals(MusicPlayerTheme.ARTWORK_GLASS, MusicPlayerTheme.fromNameOrDefault(null))
        assertEquals(MusicPlayerTheme.ARTWORK_GLASS, MusicPlayerTheme.fromNameOrDefault("UNKNOWN_THEME"))
        assertEquals(MusicPlayerTheme.VINYL_NOIR, MusicPlayerTheme.fromNameOrDefault("VINYL_NOIR"))
        assertEquals(MusicPlayerTheme.MIDNIGHT_NEON, MusicPlayerTheme.fromNameOrDefault("MIDNIGHT_NEON"))
        assertEquals(MusicPlayerTheme.PURE_OBSIDIAN, MusicPlayerTheme.fromNameOrDefault("PURE_OBSIDIAN"))

        val customArtwork = ArtworkPaletteExtractor.extractFromPixels(IntArray(20) { 0xFF43A047.toInt() })
        assertEquals(customArtwork, MusicPlayerTheme.ARTWORK_GLASS.resolvePalette(customArtwork))

        assertTrue(MusicPlayerTheme.VINYL_NOIR.usesVinylDisc)
        assertFalse(MusicPlayerTheme.AURORA_BOREALIS.usesVinylDisc)
        assertTrue(MusicPlayerTheme.MIDNIGHT_NEON.usesNeonRim)
        assertTrue(MusicPlayerTheme.PURE_OBSIDIAN.isPureBlack)
        assertEquals(0f, MusicPlayerTheme.PURE_OBSIDIAN.artworkBlendAlpha, 0.0001f)

        val resolvedDistinct = MusicPlayerTheme.entries
            .filter { it != MusicPlayerTheme.ARTWORK_GLASS }
            .map { it.resolvePalette(customArtwork).primary }
            .toSet()
        assertEquals(MusicPlayerTheme.entries.size - 1, resolvedDistinct.size)
    }
}

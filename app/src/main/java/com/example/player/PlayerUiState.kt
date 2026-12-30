package com.example.player

import androidx.media3.common.Player
import com.example.data.TrackOption
import com.example.data.VideoError
import com.example.data.VideoInfo
import com.example.data.VideoScaleMode

import kotlin.math.roundToLong

data class AbLoopState(
    val startMs: Long? = null,
    val endMs: Long? = null,
) {
    val hasAnyPoint: Boolean get() = startMs != null || endMs != null
    val isActive: Boolean get() = startMs != null && endMs != null && (endMs - startMs) >= AbLoopController.MIN_SPAN_MS
}

object AbLoopController {
    const val MIN_SPAN_MS = 500L

    fun setStart(current: AbLoopState, positionMs: Long, durationMs: Long): AbLoopState {
        val clamped = clampPosition(positionMs, durationMs)
        val existingEnd = current.endMs
        return if (existingEnd != null && existingEnd - clamped < MIN_SPAN_MS) {
            AbLoopState(startMs = clamped, endMs = null)
        } else {
            current.copy(startMs = clamped)
        }
    }

    fun setEnd(current: AbLoopState, positionMs: Long, durationMs: Long): AbLoopState {
        val clamped = clampPosition(positionMs, durationMs)
        val existingStart = current.startMs
        return when {
            existingStart == null -> AbLoopState(startMs = null, endMs = clamped)
            clamped < existingStart -> {
                // Swap so A is always earlier than B when user sets them in reverse order
                if (existingStart - clamped >= MIN_SPAN_MS) {
                    AbLoopState(startMs = clamped, endMs = existingStart)
                } else {
                    AbLoopState(startMs = clamped, endMs = null)
                }
            }
            clamped - existingStart < MIN_SPAN_MS -> current
            else -> current.copy(endMs = clamped)
        }
    }

    fun shouldLoopBack(loop: AbLoopState, positionMs: Long): Boolean {
        if (!loop.isActive) return false
        val end = loop.endMs ?: return false
        return positionMs >= end
    }

    private fun clampPosition(positionMs: Long, durationMs: Long): Long =
        if (durationMs > 0L) positionMs.coerceIn(0L, durationMs) else positionMs.coerceAtLeast(0L)
}

object FrameStepHelper {
    const val DEFAULT_FRAME_DURATION_MS = 33L

    fun stepDurationMs(frameRateHz: Float): Long {
        if (!frameRateHz.isFinite() || frameRateHz <= 1f) return DEFAULT_FRAME_DURATION_MS
        return (1000.0 / frameRateHz.toDouble()).roundToLong().coerceIn(10L, 100L)
    }

    fun stepTargetMs(positionMs: Long, durationMs: Long, direction: Int, frameRateHz: Float): Long {
        val delta = stepDurationMs(frameRateHz) * if (direction >= 0) 1L else -1L
        val candidate = (positionMs + delta).coerceAtLeast(0L)
        return if (durationMs > 0L) candidate.coerceAtMost(durationMs) else candidate
    }
}

object VideoQueueHelper {
    fun nextIndex(currentIndex: Int, size: Int): Int? {
        if (size <= 1 || currentIndex < 0) return null
        val next = currentIndex + 1
        return if (next in 0 until size) next else null
    }

    fun previousIndex(currentIndex: Int, size: Int): Int? {
        if (size <= 1 || currentIndex < 0) return null
        val prev = currentIndex - 1
        return if (prev in 0 until size) prev else null
    }
}

data class PlayerUiState(
    val currentUri: String? = null,
    val title: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isEnded: Boolean = false,
    val playbackState: Int = Player.STATE_IDLE,
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val hasUnknownDuration: Boolean = false,
    val showRemainingTime: Boolean = false,
    val isMuted: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val isSpeedBoostActive: Boolean = false,
    val isLooping: Boolean = false,
    val abLoop: AbLoopState = AbLoopState(),
    val videoFrameRateHz: Float = 0f,
    val sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    val sleepRemainingSeconds: Int? = null,
    val scaleMode: VideoScaleMode = VideoScaleMode.FIT,
    val isFullscreen: Boolean = false,
    val isLocked: Boolean = false,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val subtitlesDisabled: Boolean = true,
    val externalSubtitleName: String? = null,
    val resumePromptPositionMs: Long? = null,
    val videoInfo: VideoInfo? = null,
    val error: VideoError? = null,
    val isInRecentHistory: Boolean = false,
    val posterPath: String? = null,
    val videoQueue: List<String> = emptyList(),
    val videoQueueIndex: Int = -1,
) {
    val hasVideoQueue: Boolean
        get() = videoQueue.size > 1 && videoQueueIndex in videoQueue.indices
    val hasPreviousVideo: Boolean
        get() = VideoQueueHelper.previousIndex(videoQueueIndex, videoQueue.size) != null
    val hasNextVideo: Boolean
        get() = VideoQueueHelper.nextIndex(videoQueueIndex, videoQueue.size) != null
}

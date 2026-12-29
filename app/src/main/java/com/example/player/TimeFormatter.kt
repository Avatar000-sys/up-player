package com.example.player

import java.util.Locale
import kotlin.math.abs

object TimeFormatter {
    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return "--:--"
        return formatTimestamp(durationMs)
    }

    fun formatTimestamp(ms: Long): String {
        val safeMs = ms.coerceAtLeast(0L)
        val totalSeconds = safeMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun formatRemaining(positionMs: Long, durationMs: Long): String {
        if (durationMs <= 0L) return "--:--"
        val remaining = (durationMs - positionMs).coerceAtLeast(0L)
        return "-${formatTimestamp(remaining)}"
    }

    fun formatDelta(deltaMs: Long): String {
        val sign = if (deltaMs >= 0L) "+" else "-"
        return "$sign${formatTimestamp(abs(deltaMs))}"
    }

    fun formatFileSize(bytes: Long?): String? {
        if (bytes == null || bytes <= 0L) return null
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }
}

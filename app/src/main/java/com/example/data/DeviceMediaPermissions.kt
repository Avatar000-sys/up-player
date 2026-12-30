package com.example.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Runtime permission helpers for least-privilege offline audio/video library scanning.
 * Android 13+ requests READ_MEDIA_AUDIO and READ_MEDIA_VIDEO only.
 * Android 12 and below request READ_EXTERNAL_STORAGE (maxSdkVersion="32").
 */
object DeviceMediaPermissions {
    data class GrantStatus(
        val audioGranted: Boolean,
        val videoGranted: Boolean,
    ) {
        val anyGranted: Boolean get() = audioGranted || videoGranted
        val allGranted: Boolean get() = audioGranted && videoGranted
    }

    fun requiredPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.READ_MEDIA_VIDEO,
        )
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun currentStatus(context: Context): GrantStatus {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            GrantStatus(
                audioGranted = isGranted(context, Manifest.permission.READ_MEDIA_AUDIO),
                videoGranted = isGranted(context, Manifest.permission.READ_MEDIA_VIDEO),
            )
        } else {
            val legacy = isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
            GrantStatus(audioGranted = legacy, videoGranted = legacy)
        }
    }

    fun statusFromResult(results: Map<String, Boolean>): GrantStatus {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            GrantStatus(
                audioGranted = results[Manifest.permission.READ_MEDIA_AUDIO] == true,
                videoGranted = results[Manifest.permission.READ_MEDIA_VIDEO] == true,
            )
        } else {
            val legacy = results[Manifest.permission.READ_EXTERNAL_STORAGE] == true
            GrantStatus(audioGranted = legacy, videoGranted = legacy)
        }
    }

    private fun isGranted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

/**
 * Pure-Kotlin rules for filtering and normalizing MediaStore rows during automatic device scanning.
 */
object DeviceMediaFilter {
    const val MIN_NON_MUSIC_AUDIO_DURATION_MS = 5_000L

    fun shouldIncludeAudio(
        displayName: String?,
        mimeType: String?,
        sizeBytes: Long?,
        durationMs: Long,
        isMusic: Boolean,
        isPending: Boolean,
    ): Boolean {
        if (isPending) return false
        if (sizeBytes != null && sizeBytes <= 0L) return false
        val kind = MediaFileClassifier.classify(displayName, mimeType) ?: return false
        if (kind != MediaFileClassifier.MediaKind.AUDIO) return false
        return isMusic || durationMs >= MIN_NON_MUSIC_AUDIO_DURATION_MS
    }

    fun shouldIncludeVideo(
        displayName: String?,
        mimeType: String?,
        sizeBytes: Long?,
        isPending: Boolean,
    ): Boolean {
        if (isPending) return false
        if (sizeBytes != null && sizeBytes <= 0L) return false
        val kind = MediaFileClassifier.classify(displayName, mimeType) ?: return false
        return kind == MediaFileClassifier.MediaKind.VIDEO
    }

    fun normalizeMediaStoreTimestampMs(dateModifiedSeconds: Long, fallbackMs: Long): Long {
        return if (dateModifiedSeconds > 0L) dateModifiedSeconds * 1_000L else fallbackMs
    }

    fun cleanMetadataText(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.equals("<unknown>", ignoreCase = true)) return null
        return trimmed
    }
}

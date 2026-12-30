package com.example.data

/**
 * Pure-Kotlin media format classifier for folder scanning and multi-file import.
 * Kept free of Android framework types so it can be unit-tested on the JVM.
 */
object MediaFileClassifier {
    enum class MediaKind {
        AUDIO,
        VIDEO,
    }

    val AUDIO_EXTENSIONS: Set<String> = setOf(
        "mp3", "m4a", "aac", "flac", "wav", "ogg", "opus",
    )

    val VIDEO_EXTENSIONS: Set<String> = setOf(
        "mp4", "mkv", "webm", "3gp", "mov",
    )

    fun extensionOf(fileName: String?): String {
        if (fileName.isNullOrBlank()) return ""
        val dotIndex = fileName.lastIndexOf('.')
        if (dotIndex < 0 || dotIndex == fileName.lastIndex) return ""
        return fileName.substring(dotIndex + 1).lowercase()
    }

    fun classify(fileName: String?, mimeType: String?): MediaKind? {
        val ext = extensionOf(fileName)
        if (ext in AUDIO_EXTENSIONS) return MediaKind.AUDIO
        if (ext in VIDEO_EXTENSIONS) return MediaKind.VIDEO

        val mime = mimeType?.lowercase().orEmpty()
        return when {
            mime.startsWith("audio/") -> {
                if (isSupportedAudioMime(mime)) MediaKind.AUDIO else null
            }
            mime.startsWith("video/") -> {
                if (isSupportedVideoMime(mime)) MediaKind.VIDEO else null
            }
            else -> null
        }
    }

    private fun isSupportedAudioMime(mime: String): Boolean {
        return mime.contains("mpeg") ||
            mime.contains("mp3") ||
            mime.contains("mp4") ||
            mime.contains("m4a") ||
            mime.contains("aac") ||
            mime.contains("flac") ||
            mime.contains("wav") ||
            mime.contains("x-wav") ||
            mime.contains("wave") ||
            mime.contains("ogg") ||
            mime.contains("opus") ||
            mime.contains("vorbis")
    }

    private fun isSupportedVideoMime(mime: String): Boolean {
        return mime.contains("mp4") ||
            mime.contains("matroska") ||
            mime.contains("mkv") ||
            mime.contains("webm") ||
            mime.contains("3gpp") ||
            mime.contains("3gp") ||
            mime.contains("quicktime") ||
            mime.contains("mov")
    }

    fun stripExtension(fileName: String, fallback: String): String {
        val trimmed = fileName.trim()
        if (trimmed.isEmpty()) return fallback
        val dotIndex = trimmed.lastIndexOf('.')
        return if (dotIndex > 0) trimmed.substring(0, dotIndex).ifBlank { fallback } else trimmed
    }
}

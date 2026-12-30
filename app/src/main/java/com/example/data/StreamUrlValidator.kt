package com.example.data

import java.net.URI
import java.util.Locale

/**
 * Pure-Kotlin validator and metadata helper for online streams and IPTV playlists.
 * Strictly allows http, https, and rtsp schemes only (rejects file, content, javascript, data).
 */
object StreamUrlValidator {
    private val ALLOWED_STREAM_SCHEMES = setOf("http", "https", "rtsp")
    private val ALLOWED_PLAYLIST_SCHEMES = setOf("http", "https")

    fun normalizeAndValidateStreamUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.any { it == '\n' || it == '\r' || it == '\t' }) return null
        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase(Locale.US) ?: return null
        if (scheme !in ALLOWED_STREAM_SCHEMES) return null
        val host = parsed.host?.takeIf { it.isNotBlank() } ?: return null
        if (host.contains(' ')) return null
        return trimmed
    }

    fun normalizeAndValidatePlaylistUrl(raw: String?): String? {
        val valid = normalizeAndValidateStreamUrl(raw) ?: return null
        val scheme = runCatching { URI(valid).scheme?.lowercase(Locale.US) }.getOrNull() ?: return null
        return if (scheme in ALLOWED_PLAYLIST_SCHEMES) valid else null
    }

    fun isNetworkStream(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        val lower = uriString.trimStart().lowercase(Locale.US)
        return lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("rtsp://")
    }

    fun isPlaylistCandidateUrl(url: String): Boolean {
        val path = extractPathLower(url)
        return path.endsWith(".m3u") || path.endsWith(".m3u8")
    }

    fun inferMimeType(url: String): String? {
        val path = extractPathLower(url)
        return when {
            path.endsWith(".m3u8") -> "application/x-mpegURL"
            path.endsWith(".mpd") -> "application/dash+xml"
            path.endsWith(".ism/manifest") || path.contains(".ism/manifest") -> "application/vnd.ms-sstr+xml"
            path.endsWith(".mp4") || path.endsWith(".m4v") -> "video/mp4"
            path.endsWith(".webm") -> "video/webm"
            path.endsWith(".mkv") -> "video/x-matroska"
            path.endsWith(".ts") -> "video/mp2t"
            path.endsWith(".mp3") -> "audio/mpeg"
            path.endsWith(".aac") -> "audio/aac"
            else -> null
        }
    }

    fun detectProtocolBadge(url: String): String {
        val lower = url.lowercase(Locale.US)
        val path = extractPathLower(url)
        return when {
            lower.startsWith("rtsp://") -> "RTSP"
            path.endsWith(".m3u8") -> "HLS"
            path.endsWith(".mpd") -> "DASH"
            path.contains(".ism/manifest") -> "SS"
            path.endsWith(".m3u") -> "M3U"
            path.endsWith(".ts") -> "TS"
            lower.startsWith("https://") -> "HTTPS"
            lower.startsWith("http://") -> "HTTP"
            else -> "STREAM"
        }
    }

    fun deriveTitleFromUrl(url: String): String {
        val parsed = runCatching { URI(url) }.getOrNull() ?: return "Live Stream"
        val rawSegment = parsed.path
            ?.substringAfterLast('/')
            ?.substringBefore('?')
            ?.takeIf { it.isNotBlank() && it != "/" }
        if (rawSegment != null) {
            val cleaned = rawSegment
                .substringBeforeLast('.')
                .replace('_', ' ')
                .replace('-', ' ')
                .trim()
            if (cleaned.isNotBlank()) return cleaned
        }
        return parsed.host?.takeIf { it.isNotBlank() } ?: "Live Stream"
    }

    private fun extractPathLower(url: String): String {
        val noQuery = url.substringBefore('?').substringBefore('#')
        return noQuery.lowercase(Locale.US)
    }
}

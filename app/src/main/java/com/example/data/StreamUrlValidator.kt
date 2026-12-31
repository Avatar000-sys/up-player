package com.example.data

import java.net.URI
import java.util.Locale

/**
 * Pure-Kotlin validator and metadata helper for online streams and IPTV playlists.
 * Strictly allows http, https, rtsp, and rtsps schemes only (rejects file, content, javascript, data).
 */
object StreamUrlValidator {
    private val ALLOWED_STREAM_SCHEMES = setOf("http", "https", "rtsp", "rtsps")
    private val ALLOWED_PLAYLIST_SCHEMES = setOf("http", "https")

    fun normalizeAndValidateStreamUrl(raw: String?): String? {
        var cleaned = raw?.trim().orEmpty()
            .replace("\r", "")
            .replace("\n", "")
            .replace("\t", "")
            .replace("&amp;", "&")
            .trim()
        if (cleaned.length >= 2 &&
            ((cleaned.startsWith("\"") && cleaned.endsWith("\"")) ||
                (cleaned.startsWith("'") && cleaned.endsWith("'")))
        ) {
            cleaned = cleaned.substring(1, cleaned.length - 1).trim()
        }
        if (cleaned.isEmpty()) return null

        // Auto-prepend https:// when a user pastes a bare domain/path without a scheme
        if (!cleaned.contains("://") && !cleaned.contains(' ') && cleaned.contains('.')) {
            val looksLikeHost = cleaned.substringBefore('/').substringBefore('?').let { host ->
                !host.startsWith('.') && !host.endsWith('.') && host.matches(Regex("^[a-zA-Z0-9._:-]+$"))
            }
            if (looksLikeHost) {
                cleaned = "https://$cleaned"
            }
        }

        // Encode literal spaces in paths/queries so IPTV URLs with spaces validate and play cleanly
        cleaned = cleaned.replace(" ", "%20")

        val parsed = runCatching { URI(cleaned) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase(Locale.US) ?: return null
        if (scheme !in ALLOWED_STREAM_SCHEMES) return null
        val host = parsed.host?.takeIf { it.isNotBlank() } ?: return null
        if (host.contains(' ') || host.contains("%20")) return null
        return cleaned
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
            lower.startsWith("rtsp://") ||
            lower.startsWith("rtsps://")
    }

    fun isPlaylistCandidateUrl(url: String): Boolean {
        val path = extractPathLower(url)
        return path.endsWith(".m3u") || path.endsWith(".m3u8")
    }

    fun isM3uPlaylistOnlyUrl(url: String): Boolean {
        val path = extractPathLower(url)
        return path.endsWith(".m3u") && !path.endsWith(".m3u8")
    }

    fun inferMimeType(url: String): String? {
        val path = extractPathLower(url)
        val query = url.substringAfter('?', "").substringBefore('#').lowercase(Locale.US)
        return when {
            path.endsWith(".m3u8") ||
                query.contains("output=m3u8") ||
                query.contains("output=hls") ||
                query.contains("format=m3u8") ||
                query.contains("format=hls") ||
                query.contains("type=m3u8") ||
                query.contains("type=hls") -> "application/x-mpegURL"
            path.endsWith(".mpd") ||
                query.contains("format=dash") ||
                query.contains("format=mpd") ||
                query.contains("type=mpd") -> "application/dash+xml"
            path.endsWith(".ism/manifest") || path.contains(".ism/manifest") -> "application/vnd.ms-sstr+xml"
            path.endsWith(".mp4") || path.endsWith(".m4v") -> "video/mp4"
            path.endsWith(".webm") -> "video/webm"
            path.endsWith(".mkv") -> "video/x-matroska"
            path.endsWith(".ts") || query.contains("output=ts") || query.contains("output=mpegts") -> "video/mp2t"
            path.endsWith(".mp3") -> "audio/mpeg"
            path.endsWith(".aac") -> "audio/aac"
            else -> null
        }
    }

    fun detectProtocolBadge(url: String): String {
        val lower = url.lowercase(Locale.US)
        val path = extractPathLower(url)
        val mime = inferMimeType(url)
        return when {
            lower.startsWith("rtsp://") || lower.startsWith("rtsps://") -> "RTSP"
            mime == "application/x-mpegURL" || path.endsWith(".m3u8") -> "HLS"
            mime == "application/dash+xml" || path.endsWith(".mpd") -> "DASH"
            path.contains(".ism/manifest") -> "SS"
            path.endsWith(".m3u") -> "M3U"
            mime == "video/mp2t" || path.endsWith(".ts") -> "TS"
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

package com.example.data

/**
 * Represents one channel or media entry extracted from an IPTV M3U/M3U8 playlist.
 */
data class ParsedM3uChannel(
    val title: String,
    val url: String,
    val groupTitle: String? = null,
    val logoUrl: String? = null,
    val isLive: Boolean = true,
)

sealed class M3uParseResult {
    /** Single HLS manifest (contains #EXT-X-TARGETDURATION / #EXT-X-STREAM-INF / segments) — play directly. */
    data object HlsMediaPlaylist : M3uParseResult()

    /** Multi-entry IPTV/media playlist parsed into channels. */
    data class ChannelList(
        val channels: List<ParsedM3uChannel>,
        val skippedCount: Int,
    ) : M3uParseResult()
}

/**
 * Pure-Kotlin M3U / M3U8 parser modeled on IPTV conventions:
 * - Reads #EXTINF metadata (tvg-name, tvg-logo, group-title, duration, display name)
 * - Supports #EXTGRP fallback for channel grouping
 * - Skips #EXTVLCOPT and unsupported/unsafe URL schemes
 * - Distinguishes single HLS media manifests from multi-channel IPTV lists
 */
object M3uParser {
    const val MAX_CHANNELS = 10_000
    private val ATTR_REGEX = Regex("""([a-zA-Z0-9_-]+)="([^"]*)"""")

    fun parse(content: String): M3uParseResult {
        if (content.isBlank()) {
            return M3uParseResult.ChannelList(emptyList(), skippedCount = 0)
        }

        // Remove UTF-8 BOM if present
        val normalized = content.removePrefix("\uFEFF")
        val lines = normalized.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()

        // Detect single HLS streaming manifests so ExoPlayer plays them natively as one adaptive stream
        val isHlsManifest = lines.any { line ->
            line.startsWith("#EXT-X-TARGETDURATION", ignoreCase = true) ||
                line.startsWith("#EXT-X-STREAM-INF", ignoreCase = true) ||
                line.startsWith("#EXT-X-MEDIA-SEQUENCE", ignoreCase = true) ||
                line.startsWith("#EXT-X-ENDLIST", ignoreCase = true) ||
                line.startsWith("#EXT-X-PLAYLIST-TYPE", ignoreCase = true) ||
                line.startsWith("#EXT-X-VERSION", ignoreCase = true) ||
                line.startsWith("#EXT-X-MAP", ignoreCase = true) ||
                line.startsWith("#EXT-X-INDEPENDENT-SEGMENTS", ignoreCase = true)
        }
        if (isHlsManifest) {
            return M3uParseResult.HlsMediaPlaylist
        }

        val channels = ArrayList<ParsedM3uChannel>()
        var skipped = 0
        var pendingTitle: String? = null
        var pendingGroup: String? = null
        var pendingLogo: String? = null
        var pendingIsLive = true

        for (line in lines) {
            when {
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val infoBody = line.substringAfter(':')
                    val commaIdx = findTitleCommaIndex(infoBody)
                    val metaPart = if (commaIdx >= 0) infoBody.substring(0, commaIdx) else infoBody
                    val titlePart = if (commaIdx >= 0) infoBody.substring(commaIdx + 1).trim() else ""

                    val durationToken = metaPart.substringBefore(' ').substringBefore(',').trim().toDoubleOrNull()
                    pendingIsLive = durationToken == null || durationToken <= 0.0

                    val attrs = HashMap<String, String>()
                    ATTR_REGEX.findAll(metaPart).forEach { match ->
                        attrs[match.groupValues[1].lowercase()] = match.groupValues[2].trim()
                    }

                    pendingTitle = titlePart.ifBlank { attrs["tvg-name"].orEmpty() }.ifBlank { null }
                    pendingGroup = attrs["group-title"]?.takeIf { it.isNotBlank() }
                    pendingLogo = attrs["tvg-logo"]
                        ?.takeIf { it.isNotBlank() }
                        ?.let { StreamUrlValidator.normalizeAndValidatePlaylistUrl(it) }
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    val group = line.substringAfter(':').trim()
                    if (group.isNotBlank()) {
                        pendingGroup = group
                    }
                }
                line.startsWith("#") -> {
                    // Ignore #EXTM3U, #EXTVLCOPT, #KODIPROP, and comments
                }
                else -> {
                    if (channels.size >= MAX_CHANNELS) {
                        skipped++
                        continue
                    }
                    val validUrl = StreamUrlValidator.normalizeAndValidateStreamUrl(line)
                    if (validUrl == null) {
                        skipped++
                    } else {
                        val title = pendingTitle ?: StreamUrlValidator.deriveTitleFromUrl(validUrl)
                        channels.add(
                            ParsedM3uChannel(
                                title = title,
                                url = validUrl,
                                groupTitle = pendingGroup,
                                logoUrl = pendingLogo,
                                isLive = pendingIsLive,
                            )
                        )
                    }
                    pendingTitle = null
                    pendingGroup = null
                    pendingLogo = null
                    pendingIsLive = true
                }
            }
        }

        return M3uParseResult.ChannelList(channels = channels, skippedCount = skipped)
    }

    /**
     * Finds the comma separating #EXTINF attributes from the display name,
     * ignoring commas enclosed inside quoted attribute values.
     */
    private fun findTitleCommaIndex(infoBody: String): Int {
        var inQuotes = false
        for (i in infoBody.indices) {
            when (infoBody[i]) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) return i
            }
        }
        return -1
    }
}

package com.example.torrent

import java.io.File
import java.net.URI
import java.net.URLDecoder
import java.util.Locale

sealed interface TorrentSource {
    data class Magnet(
        val uri: String,
        val infoHash: String,
        val displayName: String?,
        val isV2: Boolean,
    ) : TorrentSource

    data class RemoteTorrentFile(
        val url: String,
        val displayName: String?,
    ) : TorrentSource

    data class Invalid(val reason: String) : TorrentSource
}

object TorrentLinkParser {
    private val HEX_40_REGEX = Regex("^[a-fA-F0-9]{40}$")
    private val HEX_64_REGEX = Regex("^[a-fA-F0-9]{64}$")
    private val BASE32_32_REGEX = Regex("^[a-zA-Z2-7]{32}$")
    private val BTIH_REGEX = Regex("urn(?::|%3a)btih(?::|%3a)([a-fA-F0-9]{40}|[a-zA-Z2-7]{32})", RegexOption.IGNORE_CASE)
    private val BTMH_REGEX = Regex("urn(?::|%3a)btmh(?::|%3a)1220([a-fA-F0-9]{64})", RegexOption.IGNORE_CASE)
    private val DN_PARAM_REGEX = Regex("[?&]dn=([^&]+)", RegexOption.IGNORE_CASE)
    private val UNSAFE_FILE_CHARS = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")

    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    fun parse(rawInput: String): TorrentSource {
        val trimmed = rawInput
            .trim()
            .trim('"', '\'')
            .replace("&amp;", "&", ignoreCase = true)
            .replace("\r", "")
            .replace("\n", "")
            .trim()
        if (trimmed.isEmpty()) {
            return TorrentSource.Invalid("Paste a magnet link, .torrent URL, or info-hash.")
        }

        // Bare 40-char SHA-1 hex info-hash
        if (HEX_40_REGEX.matches(trimmed)) {
            val hash = trimmed.lowercase(Locale.US)
            return TorrentSource.Magnet(
                uri = "magnet:?xt=urn:btih:$hash",
                infoHash = hash,
                displayName = null,
                isV2 = false,
            )
        }

        // Bare 32-char Base32 info-hash
        if (BASE32_32_REGEX.matches(trimmed)) {
            val hexHash = base32ToHex(trimmed)
                ?: return TorrentSource.Invalid("Invalid Base32 info-hash.")
            return TorrentSource.Magnet(
                uri = "magnet:?xt=urn:btih:$hexHash",
                infoHash = hexHash,
                displayName = null,
                isV2 = false,
            )
        }

        // Bare 64-char SHA-256 v2 info-hash
        if (HEX_64_REGEX.matches(trimmed)) {
            val hash = trimmed.lowercase(Locale.US)
            return TorrentSource.Magnet(
                uri = "magnet:?xt=urn:btmh:1220$hash",
                infoHash = hash,
                displayName = null,
                isV2 = true,
            )
        }

        // Magnet URI (v1 btih hex/base32 or v2 btmh; normalizes URL-encoded urn%3Abtih%3A)
        if (trimmed.startsWith("magnet:", ignoreCase = true)) {
            val normalizedUri = (if (trimmed.startsWith("magnet:", ignoreCase = false)) {
                trimmed
            } else {
                "magnet:" + trimmed.substring(7)
            })
                .replace("urn%3Abtih%3A", "urn:btih:", ignoreCase = true)
                .replace("urn%3Abtmh%3A", "urn:btmh:", ignoreCase = true)
            val displayName = extractDisplayName(normalizedUri)

            val btihMatch = BTIH_REGEX.find(normalizedUri)
            if (btihMatch != null) {
                val rawHash = btihMatch.groupValues[1]
                val infoHash = when {
                    HEX_40_REGEX.matches(rawHash) -> rawHash.lowercase(Locale.US)
                    BASE32_32_REGEX.matches(rawHash) -> base32ToHex(rawHash)
                        ?: return TorrentSource.Invalid("Invalid Base32 info-hash in magnet link.")
                    else -> return TorrentSource.Invalid("Unsupported magnet info-hash format.")
                }
                return TorrentSource.Magnet(
                    uri = normalizedUri,
                    infoHash = infoHash,
                    displayName = displayName,
                    isV2 = false,
                )
            }

            val btmhMatch = BTMH_REGEX.find(normalizedUri)
            if (btmhMatch != null) {
                val infoHash = btmhMatch.groupValues[1].lowercase(Locale.US)
                return TorrentSource.Magnet(
                    uri = normalizedUri,
                    infoHash = infoHash,
                    displayName = displayName,
                    isV2 = true,
                )
            }

            return TorrentSource.Invalid("Magnet link is missing a valid btih or btmh info-hash.")
        }

        // Remote HTTP/HTTPS .torrent URL
        val parsedUri = try {
            URI(trimmed)
        } catch (_: Exception) {
            null
        }
        val scheme = parsedUri?.scheme?.lowercase(Locale.US)
        if (scheme == "http" || scheme == "https") {
            val host = parsedUri.host
            if (host.isNullOrBlank()) {
                return TorrentSource.Invalid("Torrent URL is missing a valid host.")
            }
            val pathName = parsedUri.path
                ?.substringAfterLast('/')
                ?.takeIf { it.isNotBlank() }
                ?.let { raw ->
                    runCatching { URLDecoder.decode(raw, Charsets.UTF_8.name()) }.getOrDefault(raw)
                }
                ?.removeSuffix(".torrent")
                ?.removeSuffix(".TORRENT")
                ?.takeIf { it.isNotBlank() }
            return TorrentSource.RemoteTorrentFile(
                url = trimmed,
                displayName = pathName?.let(::sanitizeFileName),
            )
        }

        if (scheme != null) {
            return TorrentSource.Invalid("Unsupported link scheme \"$scheme:\". Use magnet:, http://, https://, or a .torrent file.")
        }

        return TorrentSource.Invalid("Enter a valid magnet link, .torrent URL, or info-hash.")
    }

    fun isAllowedRemoteScheme(url: String): Boolean {
        return try {
            val scheme = URI(url).scheme?.lowercase(Locale.US)
            scheme == "http" || scheme == "https"
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Lightweight sanity check verifying the fetched bytes resemble a bencoded torrent dictionary.
     * Scans the full payload so torrents with large tracker/url-list headers are accepted.
     */
    fun isValidTorrentPayload(bytes: ByteArray): Boolean {
        if (bytes.size < 16) return false
        if (bytes[0] != 'd'.code.toByte()) return false
        val marker = "4:info".toByteArray(Charsets.US_ASCII)
        return indexOfBytes(bytes, marker, bytes.size) >= 0
    }

    fun base32ToHex(base32: String): String? {
        val cleaned = base32.trim().trimEnd('=').uppercase(Locale.US)
        if (cleaned.isEmpty()) return null
        var bits = 0
        var bitCount = 0
        val out = ArrayList<Byte>((cleaned.length * 5) / 8)
        for (ch in cleaned) {
            val valIdx = BASE32_ALPHABET.indexOf(ch)
            if (valIdx < 0) return null
            bits = (bits shl 5) or valIdx
            bitCount += 5
            if (bitCount >= 8) {
                bitCount -= 8
                out.add(((bits ushr bitCount) and 0xFF).toByte())
            }
        }
        if (out.size != 20) return null
        return buildString(40) {
            for (b in out) {
                val v = b.toInt() and 0xFF
                append(Character.forDigit(v ushr 4, 16))
                append(Character.forDigit(v and 0x0F, 16))
            }
        }
    }

    private fun extractDisplayName(magnetUri: String): String? {
        val raw = DN_PARAM_REGEX.find(magnetUri)?.groupValues?.getOrNull(1) ?: return null
        return runCatching {
            URLDecoder.decode(raw, Charsets.UTF_8.name())
        }.getOrNull()?.trim()?.takeIf { it.isNotBlank() }?.let(::sanitizeFileName)
    }

    fun sanitizeFileName(raw: String, fallback: String = "Torrent"): String {
        val cleaned = UNSAFE_FILE_CHARS.replace(raw.trim(), "_")
            .replace("..", "_")
            .trim('.', ' ', '_')
        return cleaned.take(120).ifBlank { fallback }
    }

    fun isPathWithinDirectory(baseDir: File, target: File): Boolean {
        return try {
            val basePath = baseDir.canonicalFile.toPath()
            val targetPath = target.canonicalFile.toPath()
            targetPath.startsWith(basePath)
        } catch (_: Exception) {
            false
        }
    }

    fun isRelativePathSafe(relativePath: String): Boolean {
        val normalized = relativePath.replace('\\', '/')
        if (normalized.isBlank()) return false
        if (normalized.startsWith("/")) return false
        if (normalized.contains('\u0000')) return false
        val segments = normalized.split('/')
        return segments.none { it == ".." }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unitIdx = 0
        while (value >= 1024.0 && unitIdx < units.lastIndex) {
            value /= 1024.0
            unitIdx++
        }
        return if (unitIdx == 0) {
            "${bytes} B"
        } else {
            String.format(Locale.US, "%.1f %s", value, units[unitIdx])
        }
    }

    fun formatSpeed(bytesPerSecond: Long): String {
        if (bytesPerSecond <= 0L) return "0 KB/s"
        return "${formatBytes(bytesPerSecond)}/s"
    }

    fun formatEta(remainingBytes: Long, bytesPerSecond: Long): String {
        if (remainingBytes <= 0L || bytesPerSecond <= 0L) return "--"
        val totalSeconds = remainingBytes / bytesPerSecond
        if (totalSeconds <= 0L) return "< 1s"
        if (totalSeconds > 359_999L) return "> 99h"
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            hours > 0L -> "${hours}h ${minutes}m"
            minutes > 0L -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }

    /**
     * Curated public BitTorrent trackers appended to public magnets/torrents (never private torrents)
     * so links with missing or dead trackers immediately discover peers even before DHT bootstraps.
     */
    val DEFAULT_PUBLIC_TRACKERS: List<String> = listOf(
        "udp://tracker.opentrackr.org:1337/announce",
        "udp://open.stealth.si:80/announce",
        "udp://tracker.torrent.eu.org:451/announce",
        "udp://open.demonii.com:1337/announce",
        "udp://exodus.desync.com:6969/announce",
        "udp://tracker.openbittorrent.com:6969/announce",
        "udp://tracker.tiny-vps.com:6969/announce",
        "udp://tracker.cyberia.is:6969/announce",
        "udp://opentracker.i2p.rocks:6969/announce",
        "udp://tracker.dler.org:6969/announce",
        "udp://tracker.moeking.me:6969/announce",
        "udp://explodie.org:6969/announce",
        "udp://tracker1.bt.moack.co.kr:80/announce",
        "udp://tracker.theoks.net:6969/announce",
        "udp://movies.zsw.ca:6969/announce",
        "http://tracker.opentrackr.org:1337/announce",
        "http://tracker.openbittorrent.com:80/announce",
        "https://tracker.tamersunion.org:443/announce",
        "https://tracker.loligirl.cn:443/announce",
        "https://tracker2.ctix.cn:443/announce",
    )

    /**
     * Merges [existing] trackers first (preserving priority order) followed by any missing
     * entries from [fallbacks], deduplicating case-insensitively and dropping blank/unsafe URLs.
     */
    fun mergeTrackers(
        existing: List<String>,
        fallbacks: List<String> = DEFAULT_PUBLIC_TRACKERS,
    ): List<String> {
        val seen = HashSet<String>()
        val merged = ArrayList<String>(existing.size + fallbacks.size)
        for (raw in existing + fallbacks) {
            val cleaned = raw.trim()
            if (cleaned.isEmpty()) continue
            val lower = cleaned.lowercase(Locale.US)
            val allowed = lower.startsWith("udp://") ||
                lower.startsWith("http://") ||
                lower.startsWith("https://") ||
                lower.startsWith("wss://") ||
                lower.startsWith("ws://")
            if (!allowed) continue
            val key = lower.trimEnd('/')
            if (seen.add(key)) {
                merged.add(cleaned)
            }
        }
        return merged
    }

    /**
     * Returns HTTPS torrent metadata cache URLs for a 40-char SHA-1 v1 info-hash.
     * Callers MUST verify the downloaded .torrent info-hash matches [infoHashHex] cryptographically.
     */
    fun metadataCacheUrls(infoHashHex: String): List<String> {
        val cleaned = infoHashHex.trim()
        if (!HEX_40_REGEX.matches(cleaned)) return emptyList()
        val upper = cleaned.uppercase(Locale.US)
        return listOf(
            "https://itorrents.org/torrent/$upper.torrent",
            "https://torcache.net/torrent/$upper.torrent",
            "https://btcache.me/torrent/$upper",
        )
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray, limit: Int): Int {
        if (needle.isEmpty() || limit < needle.size) return -1
        val maxStart = limit - needle.size
        outer@ for (i in 0..maxStart) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }
}


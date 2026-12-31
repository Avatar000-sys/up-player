package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface MarqueeRoute {
    @Serializable
    data object Welcome : MarqueeRoute

    @Serializable
    data class Player(val videoUri: String) : MarqueeRoute

    @Serializable
    data object MusicPlayer : MarqueeRoute

    @Serializable
    data object Settings : MarqueeRoute

    @Serializable
    data object Help : MarqueeRoute

    @Serializable
    data object About : MarqueeRoute
}

/**
 * Navigation Compose URL-encodes route arguments internally, which can corrupt stream URLs
 * containing '?', '&', '#', '%20', spaces, or nested query parameters. Encode route URIs with
 * URL-safe Base64 without padding before navigating and decode when entering the Player route.
 */
object RouteUriCodec {
    private const val PREFIX = "b64:"

    fun encode(rawUri: String): String {
        val encoded = java.util.Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(rawUri.toByteArray(Charsets.UTF_8))
        return PREFIX + encoded
    }

    fun decode(encodedOrRaw: String): String {
        if (!encodedOrRaw.startsWith(PREFIX)) return encodedOrRaw
        val body = encodedOrRaw.removePrefix(PREFIX)
        return runCatching {
            String(java.util.Base64.getUrlDecoder().decode(body), Charsets.UTF_8)
        }.getOrDefault(encodedOrRaw)
    }
}


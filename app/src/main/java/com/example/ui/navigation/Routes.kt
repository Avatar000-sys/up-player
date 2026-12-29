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

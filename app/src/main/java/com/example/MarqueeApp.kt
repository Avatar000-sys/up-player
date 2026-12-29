package com.example

import android.app.Application
import com.example.data.MarqueeDatabase
import com.example.data.MusicRepository
import com.example.data.PlaylistRepository
import com.example.data.RecentVideoRepository
import com.example.settings.SettingsRepository

class MarqueeApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(application: Application) {
    private val database: MarqueeDatabase = MarqueeDatabase.create(application)
    val recentVideoRepository: RecentVideoRepository = RecentVideoRepository(
        context = application,
        dao = database.recentVideoDao(),
    )
    val musicRepository: MusicRepository = MusicRepository(
        context = application,
        dao = database.musicTrackDao(),
    )
    val playlistRepository: PlaylistRepository = PlaylistRepository(
        dao = database.playlistDao(),
    )
    val settingsRepository: SettingsRepository = SettingsRepository(application)
}

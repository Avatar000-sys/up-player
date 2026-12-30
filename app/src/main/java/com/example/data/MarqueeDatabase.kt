package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

import com.example.torrent.TorrentDao
import com.example.torrent.TorrentDownloadEntity

@Database(
    entities = [
        RecentVideoEntity::class,
        MusicTrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        MediaFolderEntity::class,
        IptvPlaylistEntity::class,
        StreamItemEntity::class,
        TorrentDownloadEntity::class,
    ],
    version = 8,
    exportSchema = false,
)
abstract class MarqueeDatabase : RoomDatabase() {
    abstract fun recentVideoDao(): RecentVideoDao
    abstract fun musicTrackDao(): MusicTrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun mediaFolderDao(): MediaFolderDao
    abstract fun streamDao(): StreamDao
    abstract fun torrentDao(): TorrentDao

    companion object {
        private const val DB_NAME = "marquee.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `music_tracks` (
                        `uri` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT,
                        `album` TEXT,
                        `durationMs` INTEGER NOT NULL,
                        `positionMs` INTEGER NOT NULL,
                        `albumArtPath` TEXT,
                        `lastPlayedAt` INTEGER NOT NULL,
                        `addedAt` INTEGER NOT NULL,
                        `fileSizeBytes` INTEGER,
                        `mimeType` TEXT,
                        `codec` TEXT,
                        `bitrateBps` INTEGER NOT NULL,
                        `sampleRateHz` INTEGER NOT NULL,
                        PRIMARY KEY(`uri`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `music_tracks` ADD COLUMN `isFavorite` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `music_tracks` ADD COLUMN `playCount` INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `playlists` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `playlist_tracks` (
                        `playlistId` INTEGER NOT NULL,
                        `trackUri` TEXT NOT NULL,
                        `position` INTEGER NOT NULL DEFAULT 0,
                        `addedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`playlistId`, `trackUri`),
                        FOREIGN KEY(`playlistId`) REFERENCES `playlists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`trackUri`) REFERENCES `music_tracks`(`uri`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_playlist_tracks_trackUri` ON `playlist_tracks` (`trackUri`)"
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `recent_videos` ADD COLUMN `isFavorite` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `recent_videos` ADD COLUMN `isWatchLater` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `recent_videos` ADD COLUMN `playCount` INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `media_folders` (
                        `treeUri` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `audioCount` INTEGER NOT NULL DEFAULT 0,
                        `videoCount` INTEGER NOT NULL DEFAULT 0,
                        `lastScannedAt` INTEGER NOT NULL,
                        `addedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`treeUri`)
                    )
                    """.trimIndent()
                )
                db.execSQL("ALTER TABLE `music_tracks` ADD COLUMN `folderUri` TEXT")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_music_tracks_folderUri` ON `music_tracks` (`folderUri`)"
                )
                db.execSQL("ALTER TABLE `recent_videos` ADD COLUMN `addedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `recent_videos` SET `addedAt` = `lastPlayedAt` WHERE `addedAt` = 0")
                db.execSQL("ALTER TABLE `recent_videos` ADD COLUMN `folderUri` TEXT")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_recent_videos_folderUri` ON `recent_videos` (`folderUri`)"
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `iptv_playlists` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `sourceUri` TEXT NOT NULL,
                        `isRemote` INTEGER NOT NULL,
                        `channelCount` INTEGER NOT NULL DEFAULT 0,
                        `lastUpdatedAt` INTEGER NOT NULL,
                        `addedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `stream_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `groupTitle` TEXT,
                        `logoUrl` TEXT,
                        `playlistId` INTEGER,
                        `isFavorite` INTEGER NOT NULL DEFAULT 0,
                        `isLive` INTEGER NOT NULL DEFAULT 1,
                        `lastPlayedAt` INTEGER NOT NULL DEFAULT 0,
                        `addedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`playlistId`) REFERENCES `iptv_playlists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_stream_items_playlistId` ON `stream_items` (`playlistId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_stream_items_url` ON `stream_items` (`url`)"
                )
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `torrent_downloads` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `sourceUri` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `infoHash` TEXT,
                        `saveDirPath` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `progress` REAL NOT NULL,
                        `downloadedBytes` INTEGER NOT NULL,
                        `totalBytes` INTEGER NOT NULL,
                        `downloadSpeedBps` INTEGER NOT NULL,
                        `uploadSpeedBps` INTEGER NOT NULL,
                        `peers` INTEGER NOT NULL,
                        `seeds` INTEGER NOT NULL,
                        `mediaFilesJson` TEXT,
                        `errorMessage` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_torrent_downloads_infoHash` ON `torrent_downloads` (`infoHash`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_torrent_downloads_status` ON `torrent_downloads` (`status`)"
                )
            }
        }

        fun create(context: Context): MarqueeDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                MarqueeDatabase::class.java,
                DB_NAME,
            )
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                )
                .build()
        }
    }
}

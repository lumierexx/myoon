// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * On-device library: liked songs, local playlists, play history, recent
 * searches, settings and the last queue. Never leaves the device
 * (allowBackup=false); no account data is stored here.
 */
@Database(
    entities = [
        TrackEntity::class,
        LikedEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        PlayHistoryEntity::class,
        SearchEntity::class,
        SettingEntity::class,
        QueueItemEntity::class,
        RelatedEntity::class,
        RelatedFetchEntity::class,
    ],
    version = 2,
    exportSchema = true,
    // 2: related-song cache for Beranda and Auto-DJ (new tables only).
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class MyoonDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao
    abstract fun prefs(): PrefsDao
    abstract fun queue(): QueueDao
    abstract fun discover(): DiscoverDao

    companion object {
        const val NAME = "myoon.db"

        fun open(context: Context): MyoonDatabase =
            Room.databaseBuilder(context, MyoonDatabase::class.java, NAME).build()
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data.db

import android.content.Context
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
    ],
    version = 1,
    exportSchema = true,
)
abstract class MyoonDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao
    abstract fun prefs(): PrefsDao
    abstract fun queue(): QueueDao

    companion object {
        const val NAME = "myoon.db"

        fun open(context: Context): MyoonDatabase =
            Room.databaseBuilder(context, MyoonDatabase::class.java, NAME).build()
    }
}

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
        LyricsEntity::class,
        MusicCheckEntity::class,
        SoundPrintEntity::class,
        NotSuggestedEntity::class,
        LyricsChoiceEntity::class,
    ],
    version = 7,
    exportSchema = true,
    // 2: related-song cache for Beranda and Auto-DJ; 3: lyrics cache; 4: music check; 5: sound prints;
    // 6: what is not to be suggested; 7: lyrics chosen or moved by the listener (new tables only).
    autoMigrations = [
        AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7),
    ],
)
abstract class MyoonDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao
    abstract fun prefs(): PrefsDao
    abstract fun queue(): QueueDao
    abstract fun discover(): DiscoverDao
    abstract fun lyrics(): LyricsDao
    abstract fun backup(): BackupDao
    abstract fun musicCheck(): MusicCheckDao
    abstract fun soundPrints(): SoundPrintDao
    abstract fun notSuggested(): NotSuggestedDao

    companion object {
        const val NAME = "myoon.db"

        fun open(context: Context): MyoonDatabase =
            Room.databaseBuilder(context, MyoonDatabase::class.java, NAME).addCallback(Repair).build()
    }
}

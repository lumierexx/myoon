// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.data.db.MyoonDatabase

/** In-memory database on Robolectric's real SQLite. */
fun testDatabase(): MyoonDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MyoonDatabase::class.java)
        .allowMainThreadQueries()
        .build()

fun track(id: String, durationMs: Long? = 200_000, art: String? = "https://img/$id") =
    Track(TrackId(id), "Title $id", "Artist $id", null, durationMs, art)

/** A clock the tests move by hand. */
class FakeClock(var now: Long = 1_700_000_000_000) {
    fun tick(ms: Long = 1_000): Long {
        now += ms
        return now
    }
}

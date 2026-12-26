// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.security

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Looper
import android.provider.MediaStore.Audio.Media
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.data.device.DeviceMusic
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowContentResolver

/** Audio files come from anywhere, and with them what they say about themselves. */
@RunWith(AndroidJUnit4::class)
class HostileSongTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val graph = app.appGraph
    private val endless = "x".repeat(1_000_000)

    /** The phone's list of audio files, with one in it. */
    private class Files(private val row: Map<String, Any>) : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor =
            MatrixCursor(projection!!).apply { addRow(projection.map { row[it] }) }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
    }

    private fun Track.lengths() = listOf(title.length, artist.length, album!!.length)

    @Test
    fun endlessTagsOfAFileAreCut() = runBlocking {
        val row = mapOf(Media._ID to 7, Media.TITLE to endless, Media.ARTIST to endless, Media.ALBUM to endless, Media.DURATION to Long.MAX_VALUE)
        ShadowContentResolver.registerProviderInternal("media", Files(row))
        shadowOf(app).grantPermissions(DeviceMusic.PERMISSION)
        graph.deviceMusic.refresh()
        val until = System.nanoTime() + 20_000_000_000
        while (graph.deviceMusic.songs.value == null && System.nanoTime() < until) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        val song = graph.deviceMusic.songs.value!!.single().track
        assertEquals(listOf(500, 500, 500), song.lengths())
        assertEquals(null, song.durationMs)
    }

    /** A row too long to read makes every list with it unreadable, at each start. */
    @Test
    fun aSongIsSavedSoThatItCanBeRead() = runBlocking {
        val song = Track(TrackId("odd"), endless, endless, endless, Long.MAX_VALUE, "https://i.ytimg.com/$endless")
        graph.library.setLiked(song, true)
        graph.library.recordPlay(song)
        val liked = graph.library.likedTracks.first().single()
        assertEquals(listOf(500, 500, 500), liked.lengths())
        assertEquals(null to null, liked.durationMs to liked.artworkUrl)
        assertEquals("odd", graph.library.played().first().single().track.id.value)
    }
}

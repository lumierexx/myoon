// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.security

import android.app.Application
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.R
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.data.track
import com.lumierexx.myoon.ui.library.LibraryViewModel
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** "Pulihkan data" with files made to break it: refused with a message, and the collection stays as it was. */
@RunWith(AndroidJUnit4::class)
class HostileFileTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val graph = app.appGraph
    private val start = """{"format":"myoon-backup","version":1,"tracks":[{"id":"a","title":"A","artist":"x"}],"liked":["""

    /** [parts] one after another, each as often as it says; [broken]: then the storage fails. Counts what is read. */
    private class Source(private val parts: List<Pair<String, Int>>, private val broken: Boolean) : InputStream() {
        private var part = 0
        private var round = 0
        private var at = 0
        var read = 0L

        override fun read(): Int {
            while (part < parts.size && (round == parts[part].second || parts[part].first.isEmpty())) {
                part++
                round = 0
            }
            if (part == parts.size) return if (broken) throw IOException("gone") else -1
            val text = parts[part].first
            val c = text[at++].code
            if (at == text.length) {
                at = 0
                round++
            }
            read++
            return c
        }
    }

    @Before
    fun ownSongs() = runBlocking {
        graph.library.setLiked(track("mine"), true)
        graph.library.createPlaylistWith("Malam", listOf(track("mine"), track("mine2")))
        graph.library.recordPlay(track("mine2"))
    }

    private fun own() = runBlocking { graph.backup.export() }.copy(exportedAt = 0)

    private fun restore(vararg parts: Pair<String, Int>, broken: Boolean = false): Pair<String, Long> {
        val uri = Uri.parse("content://files/backup.json")
        val source = Source(parts.toList(), broken)
        shadowOf(app.contentResolver).registerInputStream(uri, source)
        val library = LibraryViewModel(app)
        library.restoreFrom(uri)
        val until = System.nanoTime() + 60_000_000_000
        while (library.dataNotice.value == null && System.nanoTime() < until) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        return library.dataNotice.value?.body.orEmpty() to source.read
    }

    private fun refused(vararg parts: Pair<String, Int>): Long {
        val before = own()
        val (message, read) = restore(*parts)
        assertEquals(app.getString(R.string.restore_bad_file), message)
        assertEquals(before, own())
        return read
    }

    @Test
    fun endlessNestingIsRefused() {
        refused("""{"x":""" to 1, "[" to 1_000_000)
        refused("""{"x":""" to 1, """{"x":""" to 200_000)
        refused("$start]," to 1, """"playlists":[],"more":""" to 1, "[" to 300_000, "]" to 300_000, ""","history":[]}""" to 1)
    }

    @Test
    fun aFloodOfEntriesIsRefusedWithoutReadingItAll() {
        val read = refused("$start]," to 1, """"playlists":[{"name":"P","createdAt":1,"tracks":[""" to 1, "\"a\"," to 4_000_000, """"a"]}],"history":[]}""" to 1)
        assertTrue("read $read", read < 8_000_000)
    }

    /** What a newer Myōon may have added is skipped, but not without an end: neither one long text nor many short ones. */
    @Test
    fun aFileThatIsTooLargeIsNotReadToItsEnd() {
        val rest = """"format":"myoon-backup","version":1,"tracks":[],"liked":[],"playlists":[],"history":[]}"""
        val text = refused("{\"x\":\"" to 1, "a".repeat(1_000) to 30_000, "\",$rest" to 1)
        assertTrue("one text: read $text", text < 5_000_000)
        val many = refused("{" to 1, "\"x\":1,".repeat(100) to 50_000, rest to 1)
        assertTrue("many: read $many", many < 22_000_000)
        // It is the size that is refused.
        val (message, _) = restore("{" to 1, "\"x\":1,".repeat(100) to 500, rest to 1)
        assertTrue(message, message != app.getString(R.string.restore_bad_file) && message.isNotEmpty())
    }

    @Test
    fun aFileDamagedAtItsEndChangesNothing() {
        val rest = """{"trackId":"a","likedAt":1}],"playlists":[{"name":"Malam","createdAt":1,"tracks":["a"]}],"history":[{"trackId":"a","playedAt":1,"playCount":"""
        refused("$start$rest\"tiga\"}]}" to 1)
        refused("$start${rest}1},{\"trackId\":\"b\",\"playedAt\":1,\"playCount\":1}]}" to 1)
        refused("$start${rest}1}]" to 1)
        // The same file, whole.
        assertEquals(app.getString(R.string.restore_done_body, 1, 0, 1, 1), restore("$start${rest}1}]}" to 1).first)
        assertEquals(listOf("mine", "a"), own().liked.map { it.trackId }.sortedDescending())
    }

    @Test
    fun aFileThatCannotBeReadToTheEndSaysSo() {
        val before = own()
        assertEquals(app.getString(R.string.restore_unreadable), restore(start to 1, broken = true).first)
        assertEquals(before, own())
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.importing.MusicLink
import com.lumierexx.myoon.core.importing.RemotePlaylist
import com.lumierexx.myoon.core.model.CatalogCollection
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.ui.browse.BrowseViewModel.Companion.completedBy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppRequestTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val link = "https://music.youtube.com/watch?v=dQw4w9WgXcQ"
    private val song = AppRequest.Link(MusicLink.Song(TrackId("dQw4w9WgXcQ")))

    @Test
    fun ownActionsComeBackAsTheSameRequest() {
        for (r in listOf(AppRequest.Player, AppRequest.Resume, AppRequest.Search, AppRequest.Liked, AppRequest.AutoDj)) {
            assertEquals(r, AppRequest.from(AppRequest.intent(context, r)))
        }
        assertNull(AppRequest.from(Intent(Intent.ACTION_MAIN)))
        assertNull(AppRequest.from(null))
    }

    @Test
    fun linksOpenedOrSharedBecomeSongs() {
        assertEquals(song, AppRequest.from(Intent(Intent.ACTION_VIEW, Uri.parse(link))))
        val shared = Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, "Lagu bagus $link")
        assertEquals(song, AppRequest.from(shared))
        // Styled text is no String.
        assertEquals(song, AppRequest.from(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, android.text.SpannableString(link))))
        // From the recent apps: already handled once.
        assertNull(AppRequest.from(shared.addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)))
        assertEquals(AppRequest.UnknownLink, AppRequest.from(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, "halo")))
        assertEquals(AppRequest.UnknownLink, AppRequest.from(Intent(Intent.ACTION_SEND)))
    }

    @Test
    fun onlySongAndPlaylistLinksOfYouTubeMusicReachTheApp() {
        fun opens(url: String) = context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(context.packageName),
            PackageManager.MATCH_DEFAULT_ONLY,
        ).isNotEmpty()
        assertEquals(true, opens(link))
        assertEquals(true, opens("https://music.youtube.com/playlist?list=PLabcdefghijkl"))
        assertEquals(false, opens("https://music.youtube.com/channel/UCabc"))
        assertEquals(false, opens("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
    }

    @Test
    fun theIconOffersFourShortcuts() {
        // The app sets them itself, in the background right after it starts. The stand-in for the
        // system service here cannot be read while that happens, so wait for all four.
        fun current() = runCatching { ShortcutManagerCompat.getDynamicShortcuts(context) }.getOrDefault(emptyList())
        val until = System.nanoTime() + 5_000_000_000
        while (current().size < 4 && System.nanoTime() < until) Thread.sleep(10)
        val all = current().sortedBy { it.rank }
        assertEquals(listOf("Cari lagu", "Lanjutkan", "Lagu disukai", "Auto-DJ"), all.map { it.shortLabel.toString() })
        assertEquals(AppRequest.Resume, AppRequest.from(all[1].intent))
    }

    @Test
    fun aLinkedAlbumTakesNameArtistAndCoverFromItsSongs() {
        val remote = RemotePlaylist("Judul", listOf(Track(TrackId("a"), "A", "Hindia", artworkUrl = "https://i.ytimg.com/a")), 0)
        val linked = CatalogCollection("OLAK5uy_x", "", "", null, isAlbum = true)
        assertEquals(CatalogCollection("OLAK5uy_x", "Judul", "Hindia", "https://i.ytimg.com/a", true), linked.completedBy(remote))
        assertEquals("", linked.copy(isAlbum = false).completedBy(remote).owner)
        val known = linked.copy(name = "Sudah ada")
        assertEquals(known, known.completedBy(remote))
    }
}

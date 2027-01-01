// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.app.Application
import android.content.Intent
import android.os.Looper
import android.view.KeyEvent
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.discover.AutoDj
import com.lumierexx.myoon.core.model.ResolvedStream
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolver
import com.lumierexx.myoon.data.PlayModes
import com.lumierexx.myoon.provider.RoutingProvider
import com.lumierexx.myoon.replace
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** With "Acak" on, every song of the queue gets its turn, and what is added plays when Myōon says it does. */
@RunWith(AndroidJUnit4::class)
class ShuffleTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val server = SongServer(app)
    private val real = RealPlayer(app)
    private val screen get() = real.screen
    private val player get() = real.player

    /** How often Auto-DJ asked for more songs. */
    @Volatile private var asked = 0

    private val catalog = object : CatalogProvider, StreamResolver {
        override suspend fun search(query: String) = emptyList<Track>()
        override suspend fun track(id: TrackId): Track? = null
        override suspend fun related(id: TrackId): List<Track> {
            asked++
            return (1..8).map { song("more$it", "Artis $it") }
        }
        override suspend fun resolve(id: TrackId) = ResolvedStream(id, server.address(id.value), null)
    }

    // A cover of its own: without one, YouTube's would be asked for.
    private fun song(id: String, artist: String = "Artis") =
        Track(TrackId(id), "Judul $id", artist, durationMs = 200_000, artworkUrl = "file:///android_asset/none.png")

    private val songs = ('a'..'l').map { song("$it") }
    private val all = songs.map { it.id.value }

    @Before
    fun open() {
        app.appGraph.replace("router", RoutingProvider(null, catalog, catalog))
        real.open()
    }

    @After
    fun close() {
        real.close()
        server.close()
    }

    private fun idAt(index: Int) = player.getMediaItemAt(index).mediaId
    private val current get() = player.currentMediaItem?.mediaId
    private val queue get() = List(player.mediaItemCount, ::idAt)

    /** The player and the screen have the same next song. */
    private fun agree() = real.waitFor("the screen knows the next song") {
        with(screen.state.value) {
            this.queue.size == player.mediaItemCount && current?.mediaId == this@ShuffleTest.current && nextIndex == player.nextMediaItemIndex
        }
    }

    private val next: String? get() {
        agree()
        return player.nextMediaItemIndex.takeIf { it >= 0 }?.let(::idAt)
    }

    private fun shuffle() {
        screen.toggleShuffle()
        real.waitFor("shuffled") { player.shuffleModeEnabled && screen.state.value.shuffle }
    }

    private fun play(index: Int, tracks: List<Track> = songs) {
        screen.playTracks(tracks, index)
        real.waitFor("${tracks[index].id.value} plays") { current == tracks[index].id.value && player.mediaItemCount == tracks.size && real.songIsLoaded }
    }

    /** "Berikutnya" until nothing comes any more: what played, the song playing now first. */
    private fun rest(): List<String> {
        val heard = mutableListOf(current!!)
        while (next != null) {
            assertTrue("no end: $heard", heard.size < 40)
            val before = player.currentMediaItemIndex
            screen.next()
            real.waitFor("the next song") { player.currentMediaItemIndex != before }
            heard += current!!
        }
        return heard
    }

    private fun assertEverySongOnce(heard: List<String>, expected: List<String> = all) {
        assertEquals(expected.sorted(), heard.sorted())
    }

    @Test
    fun aTappedSongIsFollowedByAllTheOthers() {
        play(0)
        shuffle()
        val orders = (0..3).map { i ->
            play(index = i * 3)
            rest().also {
                assertEquals(all[i * 3], it.first())
                assertEverySongOnce(it)
            }
        }
        assertTrue("shuffled: $orders", orders.none { it == all.drop(all.indexOf(it.first())) })
    }

    @Test
    fun turnedOnInTheMiddleAllTheOthersAreStillToCome() {
        repeat(3) {
            play(7)
            shuffle()
            assertEverySongOnce(rest())
            screen.toggleShuffle()
            real.waitFor("off") { !player.shuffleModeEnabled }
        }
    }

    @Test
    fun turnedOffTheListGoesOnFromTheSongPlaying() {
        play(2)
        shuffle()
        screen.next()
        real.waitFor("another song") { current != "c" }
        val at = player.currentMediaItemIndex
        screen.toggleShuffle()
        real.waitFor("off") { !player.shuffleModeEnabled && !screen.state.value.shuffle }
        assertEquals(all.drop(at), rest())
    }

    /** Also in the page of the queue: what lies between is not lost. */
    @Test
    fun aSongTappedInTheQueueIsFollowedByAllThatDidNotPlay() {
        play(0)
        shuffle()
        val first = current!!
        val second = next!!
        screen.next()
        real.waitFor("the second song") { current == second }
        // The one that would have been the last.
        val last = all.filter { it != first && it != second }.first { it != next }
        screen.playQueueItem(all.indexOf(last))
        real.waitFor("the tapped song") { current == last }
        assertEverySongOnce(rest(), all - first - second)
    }

    /** The cover swiped back and forth goes through the same songs. */
    @Test
    fun goingBackAndForthKeepsTheOrder() {
        play(4)
        shuffle()
        val second = next!!
        screen.skipTo(screen.state.value.nextIndex)
        real.waitFor("the second song") { current == second }
        val third = next
        agree()
        screen.skipTo(screen.state.value.previousIndex)
        real.waitFor("back") { current == "e" }
        assertEquals(second, next)
        screen.next()
        real.waitFor("the second song again") { current == second }
        assertEquals(third, next)
    }

    @Test
    fun putarBerikutnyaIsNext() {
        // The last of the list: added after it is added at the end, and it must be next all the same.
        for (at in listOf(3, songs.lastIndex)) {
            play(at)
            if (!player.shuffleModeEnabled) shuffle()
            screen.playNext(song("x"))
            real.waitFor("added") { player.mediaItemCount == all.size + 1 }
            assertEquals("x", next)
            screen.playNext(song("y"))
            real.waitFor("added") { player.mediaItemCount == all.size + 2 }
            assertEquals(all.take(at + 1) + listOf("y", "x") + all.drop(at + 1), queue)
            val heard = rest()
            assertEquals(listOf(all[at], "y", "x"), heard.take(3))
            assertEverySongOnce(heard, all + listOf("x", "y"))
        }
    }

    @Test
    fun whatIsAddedToTheQueueGetsItsTurn() {
        repeat(3) { round ->
            play(songs.lastIndex)
            if (round == 0) shuffle()
            screen.enqueue(song("x"))
            real.waitFor("added") { player.mediaItemCount == all.size + 1 }
            val heard = rest()
            assertEquals("x", heard.last())
            assertEverySongOnce(heard, all + "x")
        }
    }

    @Test
    fun theSongsAutoDjAddsGetTheirTurn() {
        // The last of the list, with all the others still to come.
        play(songs.lastIndex)
        shuffle()
        val autoDj = app.appGraph.autoDj
        autoDj.start(songs[0], null, songs)
        autoDj.askAgain()
        real.settle()
        assertEquals("enough are left", 0, asked)
        val heard = rest().toMutableList()
        // More were asked for when few were left. They may have come after the last of them.
        real.waitFor("more songs") { player.mediaItemCount > all.size }
        heard += rest().drop(1)
        val added = queue.drop(all.size)
        assertTrue("$added", added.size >= AutoDj.BATCH / 2)
        assertEverySongOnce(heard, all + added)
        assertEquals(all.toSet(), heard.take(all.size).toSet())
    }

    /** With the fade into the next song and without it, and with a button outside the app. */
    @Test
    fun whateverGoesOnGoesToTheSongTheScreenShowsAsNext() {
        // The fade goes to the next song itself, shortly before the end. Without it, the player does at the end.
        val moves = mutableListOf<Int>()
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                moves += reason
            }
        })
        for (fades in listOf(true, false)) {
            screen.playTracks(songs, 4, collection = !fades)
            real.waitFor("playing") { current == "e" && real.songIsLoaded }
            if (!player.shuffleModeEnabled) shuffle()
            repeat(2) {
                val expected = next
                val before = current
                moves.clear()
                // A song has a minute. In small steps, or its ending is not loaded in time for the fade.
                screen.seekTo(40_000)
                real.waitFor("fades: $fades, $before is over") {
                    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
                    current != before
                }
                assertEquals("fades: $fades", expected, current)
                val how = if (fades) Player.MEDIA_ITEM_TRANSITION_REASON_SEEK else Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
                assertEquals("fades: $fades", listOf(how), moves)
                real.waitFor("playing") { real.songIsLoaded }
            }
        }
        val expected = next
        val key = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_NEXT)
        real.service.onStartCommand(Intent(Intent.ACTION_MEDIA_BUTTON, SessionId.address(app)).putExtra(Intent.EXTRA_KEY_EVENT, key), 0, 1)
        real.waitFor("the next song") { current == expected }
    }

    @Test
    fun removingAndMovingLeaveTheOthersAsTheyWere() {
        play(5)
        shuffle()
        val heard = mutableListOf(current!!)
        // What comes, read without playing it.
        fun coming(): List<String> = buildList {
            var i = player.currentMediaItemIndex
            while (true) {
                i = player.currentTimeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, true)
                if (i < 0) break
                add(idAt(i))
            }
        }
        val before = coming()
        assertEverySongOnce(before + heard)
        val gone = before[4]
        screen.removeQueueItem(queue.indexOf(gone))
        real.waitFor("removed") { gone !in queue }
        assertEquals(before - gone, coming())
        agree()
        screen.putBack()
        real.waitFor("back") { queue == all }
        assertEquals("\"Urungkan\"", before, coming())
        agree()
        screen.moveQueueItem(1, 9)
        real.waitFor("moved") { queue[9] == all[1] }
        assertEquals(before, coming())
        agree()
        assertEverySongOnce(rest())
    }

    /** The song playing is taken out by mistake, here the last of the list. */
    @Test
    fun theSongPlayingComesBackInItsTurn() {
        play(songs.lastIndex)
        shuffle()
        val following = next!!
        screen.removeQueueItem(songs.lastIndex)
        real.waitFor("the next one plays") { current == following && player.mediaItemCount == all.size - 1 }
        agree()
        // Auto-DJ or the person adds something meanwhile.
        screen.enqueue(song("x"))
        real.waitFor("added") { player.mediaItemCount == all.size }
        agree()
        screen.putBack()
        real.waitFor("back") { current == all.last() && player.mediaItemCount == all.size + 1 }
        assertEquals(following, next)
        val heard = rest()
        assertEquals("x", heard.last())
        assertEverySongOnce(heard, all + "x")
    }

    /** Whatever was done since: "Urungkan" never costs a song its turn, and a song that had its turn gets no other. */
    @Test
    fun aSongPutBackStillGetsItsTurn() {
        fun chosen() {
            val other = queue.first { it != current && it != next && it != "b" }
            screen.playQueueItem(queue.indexOf(other))
            real.waitFor("the tapped song") { current == other }
        }
        fun onward() {
            val following = next
            screen.next()
            real.waitFor("the next song") { current == following }
        }
        fun shuffledAgain() {
            screen.toggleShuffle()
            real.waitFor("off") { !player.shuffleModeEnabled }
            shuffle()
        }
        fun another() {
            screen.playNext(song("x"))
            real.waitFor("added") { "x" in queue }
        }
        // The song that begins, the one taken out, and what happens before it comes back.
        val cases = listOf<Triple<Int, String?, () -> Unit>>(
            Triple(0, "b", ::chosen), Triple(0, null, ::onward), Triple(0, null, ::chosen),
            Triple(5, "a", ::shuffledAgain), Triple(songs.lastIndex, "a", ::another),
        )
        for ((i, case) in cases.withIndex()) {
            val (start, named, meanwhile) = case
            play(start)
            if (!player.shuffleModeEnabled) shuffle()
            val gone = named ?: next!!
            screen.removeQueueItem(queue.indexOf(gone))
            real.waitFor("removed") { gone !in queue }
            meanwhile()
            agree()
            screen.putBack()
            real.waitFor("back") { gone in queue }
            val heard = rest()
            assertEquals("case $i: $gone in $heard", 1, heard.count { it == gone })
            assertEverySongOnce(heard.filter { it != "x" } + listOf(all[start]).filter { it !in heard })
        }
        for (meanwhile in listOf(::onward, ::chosen)) {
            play(0)
            onward()
            screen.removeQueueItem(0)
            real.waitFor("removed") { "a" !in queue }
            meanwhile()
            agree()
            screen.putBack()
            real.waitFor("back") { queue == all }
            assertFalse("it had its turn", "a" in rest())
        }
    }

    private fun stored() = runBlocking { app.appGraph.queueStore.modes() }

    private fun repeat(mode: Int) {
        while (player.repeatMode != mode) {
            val before = player.repeatMode
            screen.cycleRepeat()
            real.waitFor("repeat changed") { player.repeatMode != before && screen.state.value.repeatMode == player.repeatMode }
        }
    }

    /** Swiped away from the recent apps and opened again. */
    @Test
    fun shuffleAndRepeatAreStillOnTheNextTime() {
        play(songs.lastIndex)
        shuffle()
        repeat(Player.REPEAT_MODE_ONE)
        screen.togglePlay()
        real.waitFor("paused and stored") { !player.playWhenReady && stored() == PlayModes(shuffle = true, Player.REPEAT_MODE_ONE) }
        real.close()
        real.open()
        real.waitFor("the last queue is back") { queue == all && player.shuffleModeEnabled && player.repeatMode == Player.REPEAT_MODE_ONE }
        real.waitFor("shown") { with(screen.state.value) { shuffle && repeatMode == Player.REPEAT_MODE_ONE } }
        assertEquals("l", current)
        assertFalse(player.playWhenReady)
        // A new order, with the song it goes on with first.
        assertEverySongOnce(rest())

        screen.toggleShuffle()
        repeat(Player.REPEAT_MODE_OFF)
        real.waitFor("stored") { stored() == PlayModes() }
        real.close()
        real.open()
        real.waitFor("the last queue is back") { queue == all }
        assertEquals(false to Player.REPEAT_MODE_OFF, player.shuffleModeEnabled to player.repeatMode)
    }

    @Test
    fun theyAreThereForAButtonOutsideTheAppAndForAnotherQueueToo() {
        runBlocking {
            with(app.appGraph.queueStore) {
                save(songs, songs.lastIndex, 0)
                saveShuffle(true)
                saveRepeat(Player.REPEAT_MODE_ALL)
            }
        }
        real.close()
        real.open(press = SessionId.playButton(app))
        real.waitFor("it plays") { current == "l" && player.shuffleModeEnabled && player.repeatMode == Player.REPEAT_MODE_ALL && real.songIsLoaded }
        repeat(Player.REPEAT_MODE_OFF)
        assertEverySongOnce(rest())

        real.close()
        real.open()
        // At once, before the last queue is back.
        screen.playTracks(songs.take(6), 5)
        real.waitFor("the chosen song plays") { current == "f" && player.shuffleModeEnabled && real.songIsLoaded }
        assertEverySongOnce(rest(), all.take(6))
    }
}

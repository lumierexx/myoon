// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.app.Application
import android.content.Intent
import android.os.Looper
import android.view.KeyEvent
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.model.ResolvedStream
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.CatalogException
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.core.provider.StreamResolver
import com.lumierexx.myoon.data.db.SettingEntity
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

/**
 * The queue played to its end. One press of play goes on with it: with the song shown, or with what was added since.
 * The same for every button, and whether or not Myōon was closed in between.
 */
@RunWith(AndroidJUnit4::class)
class EndedQueueTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val graph = app.appGraph
    private val server = SongServer(app)
    private val real = RealPlayer(app)
    private val screen get() = real.screen
    private val player get() = real.player

    @Volatile private var offline = false

    private val catalog = object : CatalogProvider, StreamResolver {
        override suspend fun search(query: String) = emptyList<Track>()
        override suspend fun track(id: TrackId): Track? = null
        override suspend fun related(id: TrackId): List<Track> {
            if (offline) throw CatalogException(Reason.NETWORK, "offline")
            return (1..8).map { song("more$it").copy(artist = "Artis $it") }
        }
        override suspend fun resolve(id: TrackId) = ResolvedStream(id, server.address(id.value), null)
    }

    // The tone the server gives out has a minute. A cover of its own: without one, YouTube's would be asked for.
    private fun song(id: String) = Track(TrackId(id), "Judul $id", "Artis", durationMs = MINUTE, artworkUrl = "file:///android_asset/none.png")

    private val songs = listOf(song("a"), song("b"), song("c"))

    @Before
    fun open() {
        graph.replace("router", RoutingProvider(null, catalog, catalog))
        real.open()
    }

    @After
    fun close() {
        real.close()
        server.close()
    }

    private val current get() = player.currentMediaItem?.mediaId
    private val queue get() = List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId }
    private fun saved() = runBlocking { graph.queueStore.load() }

    private fun storedPosition() = runBlocking { graph.database.prefs().settingNow("queue.position_ms") }

    private fun playToTheEnd(from: Int = songs.lastIndex) {
        screen.playTracks(songs, from)
        real.waitFor("it plays") { current == songs[from].id.value && player.isPlaying }
        screen.seekTo(MINUTE - 500)
        real.waitFor("the end") { player.playbackState == Player.STATE_ENDED && player.currentPosition > 0 }
        real.waitFor("shown") { !screen.state.value.showsPause }
    }

    /** Swiped away from the recent apps, and opened again or started by a [press] outside the app. */
    private fun reopen(press: Intent? = null) {
        val before = queue
        fun stored() = saved()?.tracks?.map { it.id.value } == before
        real.waitFor("stored") { stored() }
        // Taken away, to see when the service has stored it for the last time.
        runBlocking { graph.database.queue().clear() }
        real.close()
        real.waitFor("stored at the end") { stored() }
        real.open(press)
        real.waitFor("the last queue is back") { queue == before }
    }

    private fun assertPlays(id: String, how: String = "") {
        // From near its beginning: at its very end the player says for an instant that it plays.
        runCatching { real.waitFor("") { current == id && player.isPlaying && player.currentPosition < 20_000 } }.onFailure {
            throw AssertionError("$how: $id plays, not $current, state ${player.playbackState}, play ${player.playWhenReady} ${player.playbackSuppressionReason}, at ${player.currentPosition}, ${player.playerError?.errorCodeName}")
        }
        // And goes on.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))
        Thread.sleep(50)
        real.settle()
        assertEquals("$how: $id still plays", id to true, current to player.isPlaying)
        assertTrue("$how: from its beginning, not ${player.currentPosition}", player.currentPosition in 1_000..20_000)
    }

    private fun nothingStarts() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))
        Thread.sleep(50)
        real.settle()
        assertFalse(player.isPlaying)
    }

    /** As the notification, the media panel, the widget and a headset send it. */
    private fun outside(code: Int = KeyEvent.KEYCODE_MEDIA_PLAY) =
        Intent(Intent.ACTION_MEDIA_BUTTON, SessionId.address(app)).putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, code))

    private val buttons: Map<String, () -> Unit> = mapOf(
        "in the app" to { screen.togglePlay() },
        "play outside" to { real.service.onStartCommand(outside(), 0, 1) },
        "play/pause outside" to { real.service.onStartCommand(outside(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE), 0, 1) },
    )

    @Test
    fun onePressPlaysTheLastSongAgain() {
        for ((how, press) in buttons) {
            playToTheEnd()
            press()
            assertPlays("c", how)
        }
    }

    @Test
    fun onePressIsEnoughAfterMyoonWasClosedToo() {
        for ((how, press) in buttons) {
            playToTheEnd()
            reopen()
            assertEquals("shown from its beginning", 0L, player.currentPosition)
            nothingStarts()
            press()
            assertPlays("c", how)
        }
        playToTheEnd()
        reopen(press = SessionId.playButton(app))
        assertPlays("c", "while closed")
    }

    /** 1.2.1 stored the end of the song as the place to go on from. */
    @Test
    fun aQueueThatAnOlderVersionStoredGoesOnToo() {
        // As long as Myōon thinks, and a little shorter or longer; and a song whose length it does not know.
        // Without one, the place is the one where the player stopped: past the last sound.
        val ends = listOf(MINUTE to MINUTE, MINUTE - 900 to MINUTE, MINUTE to MINUTE - 800, MINUTE + 500 to null)
        for ((position, length) in ends) for ((how, press) in buttons) {
            // Of an empty queue nothing more is stored at the end.
            real.waitFor("nothing is stored") { saved() == null }
            real.close()
            storedBefore(songs.dropLast(1) + songs.last().copy(durationMs = length), position)
            real.open()
            real.waitFor("the last queue is back") { queue.size == 3 && current == "c" }
            press()
            assertPlays("c", "$position of $length, $how")
            real.player.clearMediaItems()
        }
    }

    private fun storedBefore(tracks: List<Track>, position: Long) = runBlocking {
        graph.queueStore.save(tracks, tracks.lastIndex, 0)
        graph.database.openHelper.writableDatabase.execSQL("DELETE FROM settings")
        graph.database.prefs().putSetting(SettingEntity("queue.index", "${tracks.lastIndex}"))
        graph.database.prefs().putSetting(SettingEntity("queue.position_ms", "$position"))
    }

    @Test
    fun whatIsAddedAfterTheEndPlaysNext() {
        val ways: Map<String, () -> Unit> = mapOf("at the end" to { screen.enqueue(song("x")) }, "next" to { screen.playNext(song("x")) })
        for ((where, add) in ways) for (closed in listOf("not closed", "closed before", "closed after")) for ((how, press) in buttons) {
            playToTheEnd()
            if (closed == "closed before") reopen()
            add()
            real.waitFor("added") { queue == listOf("a", "b", "c", "x") }
            nothingStarts()
            if (closed == "closed after") reopen()
            press()
            assertPlays("x", "$where, $closed, $how")
        }
    }

    @Test
    fun theLastOneAddedAsNextPlaysFirst() {
        playToTheEnd()
        screen.playNext(song("x"))
        screen.playNext(song("y"))
        screen.enqueue(song("z"))
        real.waitFor("added") { queue == listOf("a", "b", "c", "y", "x", "z") }
        screen.togglePlay()
        assertPlays("y")
    }

    @Test
    fun shuffledItIsTheSame() {
        screen.toggleShuffle()
        real.waitFor("shuffled") { player.shuffleModeEnabled }
        screen.playTracks(songs, 1)
        real.waitFor("it plays") { current == "b" && player.isPlaying }
        // The others come after it.
        repeat(2) {
            val before = current
            screen.next()
            real.waitFor("the next song") { current != before && player.isPlaying }
        }
        screen.seekTo(MINUTE - 500)
        real.waitFor("the end") { player.playbackState == Player.STATE_ENDED && !screen.state.value.showsPause }
        val last = current!!
        screen.enqueue(song("x"))
        real.waitFor("added") { queue.size == 4 }
        screen.togglePlay()
        assertPlays("x")
        assertTrue(last != "b")
    }

    /** The song shown is the one that plays, if nothing was added. */
    @Test
    fun anotherSongShownMeanwhileIsTheOneThatPlays() {
        playToTheEnd()
        screen.removeQueueItem(2)
        real.waitFor("removed") { queue == listOf("a", "b") }
        val shown = current!!
        screen.togglePlay()
        assertPlays(shown, "another one")

        playToTheEnd()
        screen.toggleShuffle()
        real.waitFor("shuffled") { player.shuffleModeEnabled }
        screen.togglePlay()
        assertPlays("c", "shuffled")
        assertTrue("the others come after it", player.hasNextMediaItem())
    }

    /** Back in the middle of the last song: nothing ended. */
    @Test
    fun aSongThatIsNotOverGoesOnFromItsPlace() {
        playToTheEnd()
        screen.enqueue(song("x"))
        screen.seekTo(MINUTE / 2)
        real.waitFor("back") { player.playbackState == Player.STATE_READY && queue.size == 4 }
        real.waitFor("it plays") { player.isPlaying && screen.state.value.showsPause }
        screen.togglePlay()
        real.waitFor("paused") { !player.isPlaying && !screen.state.value.showsPause }
        screen.togglePlay()
        real.waitFor("it plays again") { player.isPlaying }
        assertEquals("c", current)
        assertTrue("${player.currentPosition}", player.currentPosition in MINUTE / 2..MINUTE / 2 + 5_000)
    }

    /** Paused in its last moment, and "Ulangi semua": another song comes after it. */
    @Test
    fun theLastMomentOfTheLastSongIsNotTheEnd() {
        screen.playTracks(songs, 2)
        real.waitFor("it plays") { current == "c" && player.isPlaying }
        screen.cycleRepeat()
        real.waitFor("repeated") { player.repeatMode == Player.REPEAT_MODE_ALL }
        screen.togglePlay()
        real.waitFor("paused") { !player.playWhenReady && !screen.state.value.showsPause }
        screen.seekTo(MINUTE - 500)
        real.waitFor("moved and stored") { player.playbackState == Player.STATE_READY && storedPosition() == "${MINUTE - 500}" }
        reopen()
        screen.togglePlay()
        assertPlays("a")
    }

    /** The queue of a station ran out, because the internet was gone. */
    private fun stationRunsOut() {
        graph.database.openHelper.writableDatabase.execSQL("DELETE FROM related_fetches")
        graph.database.openHelper.writableDatabase.execSQL("DELETE FROM related_tracks")
        offline = true
        playToTheEnd()
        graph.autoDj.start(songs[0], null, songs)
        graph.autoDj.askAgain()
        nothingStarts()
        assertEquals(3, queue.size)
    }

    /** More songs came too late. The music goes on by itself, unless it was paused, or has been over for long. */
    @Test
    fun songsOfAutoDjGoOnByThemselves() {
        val cases: Map<String, Pair<Boolean, () -> Unit>> = mapOf(
            "soon" to (true to { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(9)) }),
            "paused" to (false to { player.pause() }),
            "late" to (false to { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(10)) }),
        )
        for ((how, case) in cases) {
            val (byThemselves, meanwhile) = case
            stationRunsOut()
            meanwhile()
            offline = false
            graph.autoDj.askAgain()
            real.waitFor("more songs") { queue.size > 3 }
            val first = queue[3]
            if (!byThemselves) {
                nothingStarts()
                screen.togglePlay()
            }
            assertPlays(first, how)
            graph.autoDj.stop()
        }
    }

    /** A song added after the end waits for a press, also if it makes Auto-DJ look for more. */
    @Test
    fun whatIsAddedToAStationThatRanOutWaitsToo() {
        val ways: Map<String, () -> Unit> = mapOf("at the end" to { screen.enqueue(song("x")) }, "next" to { screen.playNext(song("x")) })
        for ((where, add) in ways) {
            stationRunsOut()
            offline = false
            add()
            real.waitFor("$where: more songs") { queue.size > 4 }
            nothingStarts()
            assertEquals(where, "x", queue[3])
            screen.togglePlay()
            assertPlays("x", where)
            graph.autoDj.stop()
        }
    }

    /** "Lanjutkan Mendengarkan" of the song that is only paused: what is loaded of it stays. */
    @Test
    fun theCardOfAPausedSongDoesNotMoveIt() {
        screen.playTracks(songs, 1)
        real.waitFor("it plays") { current == "b" && player.isPlaying }
        screen.seekTo(MINUTE / 2)
        real.waitFor("there") { player.isPlaying && player.currentPosition >= MINUTE / 2 }
        screen.togglePlay()
        real.waitFor("paused") { !player.isPlaying && !screen.state.value.showsPause }
        val at = player.currentPosition
        val seeks = mutableListOf<Long>()
        player.addListener(object : Player.Listener {
            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                seeks += newPosition.positionMs
            }
        })
        screen.resume(songs, 1, 5_000)
        real.waitFor("it plays again") { player.isPlaying }
        assertEquals("moved", emptyList<Long>(), seeks)
        assertEquals("b", current)
        assertTrue("${player.currentPosition} after $at", player.currentPosition in at..at + 5_000)
    }

    /** "Lanjutkan Mendengarkan": its card stays in Beranda after the song is over. */
    @Test
    fun theCardInBerandaPlaysItsSong() {
        val card = { screen.resume(songs, 2, 5_000) }
        playToTheEnd()
        card()
        assertPlays("c", "after the end")
        // Whatever was added: the card names a song.
        playToTheEnd()
        screen.enqueue(song("x"))
        real.waitFor("added") { queue.size == 4 }
        card()
        assertPlays("c", "with a song added")
        playToTheEnd()
        reopen()
        screen.enqueue(song("x"))
        real.waitFor("added") { queue.size == 4 }
        card()
        assertPlays("c", "after Myōon was closed")
    }

    private companion object {
        const val MINUTE = 60_000L
    }
}

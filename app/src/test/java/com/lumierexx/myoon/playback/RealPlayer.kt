// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.os.Process
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.lumierexx.myoon.ui.player.PlayerViewModel
import java.time.Duration
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController

/** The real player service, and the view model of the real screens connected to it. */
class RealPlayer(private val app: Application) {
    private lateinit var running: ServiceController<PlaybackService>
    val service: PlaybackService get() = running.get()
    lateinit var player: Player
        private set
    lateinit var screen: PlayerViewModel
        private set

    /**
     * Starts the service, as when Myōon is opened, and waits until the screen is connected. [press]: the start of a
     * button outside the app, which Android hands over before anything else.
     */
    fun open(press: Intent? = null) {
        running = Robolectric.buildService(PlaybackService::class.java).create()
        if (press != null) service.onStartCommand(press, 0, 1)
        val service = running.get()
        val own = MediaSession.ControllerInfo.createTestOnlyControllerInfo(app.packageName, 0, Process.myUid(), 1, 1, true, Bundle.EMPTY, true)
        player = service.onGetSession(own)!!.player
        for (action in listOf(MediaLibraryService.SERVICE_INTERFACE, MediaSessionService.SERVICE_INTERFACE)) {
            val bound = Intent(action).setClassName(app.packageName, PlaybackService::class.java.name)
            shadowOf(app).setComponentNameAndServiceForBindServiceForIntent(bound, ComponentName(app, PlaybackService::class.java), service.onBind(bound))
        }
        screen = PlayerViewModel(app)
        waitFor("the screen is connected") { screen.state.value.connected }
    }

    fun close() {
        running.destroy()
    }

    fun settle() = shadowOf(Looper.getMainLooper()).idle()

    /** The database and the player work on their own threads, the player by the clock too. */
    fun waitFor(what: String, done: () -> Boolean) {
        repeat(250) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20)); if (done()) return; Thread.sleep(20) }
        throw AssertionError(what)
    }

    /** Whether the file of the current song was opened and read. */
    val songIsLoaded: Boolean
        get() = !player.currentTimeline.isEmpty && !player.currentTimeline.getWindow(player.currentMediaItemIndex, Timeline.Window()).isPlaceholder
}

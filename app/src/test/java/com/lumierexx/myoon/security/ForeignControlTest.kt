// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.security

import android.app.Application
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ServiceInfo
import android.media.browse.MediaBrowser
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.IInterface
import android.os.Looper
import android.os.Parcel
import android.provider.Settings
import android.service.media.MediaBrowserService
import android.view.KeyEvent
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.IMediaController
import androidx.media3.session.IMediaSessionService
import androidx.media3.session.MediaController
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.PlaybackPendingIntentBuilder
import androidx.media3.session.SessionToken
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.util.concurrent.ListenableFuture
import com.lumierexx.myoon.playback.PlayButtonReceiver
import com.lumierexx.myoon.playback.PlaybackService
import com.lumierexx.myoon.playback.SessionContract
import com.lumierexx.myoon.playback.toMediaItem
import com.lumierexx.myoon.provider.testaudio.TestAudioProvider
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBinder

/** The real player service with three test songs, paused, and what other apps can do with it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [26, 31, 36])
class ForeignControlTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val running = Robolectric.buildService(PlaybackService::class.java)
    private val service: PlaybackService get() = running.get()
    private lateinit var session: MediaSession
    private val player: Player get() = session.player

    @Before
    fun start() {
        running.create()
        session = service.onGetSession(caller("com.lumierexx.myoon", android.os.Process.myUid()))!!
        // As with the first controller that connects: from now on the service shows the notification.
        service.addSession(session)
        player.setMediaItems(TestAudioProvider().tracks.map { it.toMediaItem() })
        player.prepare()
        settle()
    }

    @After
    fun stop() {
        ShadowBinder.reset()
        if (!ended) end()
    }

    private var ended = false

    private fun end() {
        ended = true
        running.destroy()
    }

    private fun settle() = shadowOf(Looper.getMainLooper()).idle()

    private fun caller(name: String, uid: Int) =
        MediaSession.ControllerInfo.createTestOnlyControllerInfo(name, 4321, uid, 0, 0, false, Bundle.EMPTY, true)

    /** An installed app, and the service as its process sees it: every call goes through parcels, under its uid. */
    private inner class App(private val name: String, private val uid: Int) : ContextWrapper(context) {
        init {
            shadowOf(packageManager).installPackage(PackageInfo().also { info ->
                info.packageName = name
                info.applicationInfo = ApplicationInfo().also { it.packageName = name; it.uid = uid }
            })
            shadowOf(packageManager).setPackagesForUid(uid, name)
        }

        override fun getPackageName() = name
        override fun getApplicationContext(): Context = this
        override fun getOpPackageName() = name

        private inner class Remote(private val target: IBinder) : Binder() {
            override fun queryLocalInterface(descriptor: String): IInterface? = null
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                ShadowBinder.setCallingUid(uid)
                ShadowBinder.setCallingPid(4321)
                try {
                    return target.transact(code, data, reply, flags)
                } finally {
                    ShadowBinder.reset()
                }
            }
        }

        private fun offer(action: String) {
            val bound = Intent(action).setClassName(context.packageName, PlaybackService::class.java.name)
            shadowOf(context).setComponentNameAndServiceForBindServiceForIntent(bound, bound.component!!, Remote(service.onBind(bound)!!))
        }

        /** Both kinds of connection request, with an object beside what is expected. */
        fun sendsAnObject() {
            val sent = Bundle().apply { putSerializable("x", Planted()) }
            offer(MediaLibraryService.SERVICE_INTERFACE)
            bindService(
                Intent(MediaLibraryService.SERVICE_INTERFACE).setClassName(context.packageName, PlaybackService::class.java.name),
                object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName, binder: IBinder) =
                        IMediaSessionService.Stub.asInterface(binder).connect(Silent(), sent)
                    override fun onServiceDisconnected(name: ComponentName) = Unit
                },
                Context.BIND_AUTO_CREATE,
            )
            settle()
            offer(BROWSER)
            MediaBrowser(this, ComponentName(context, PlaybackService::class.java), object : MediaBrowser.ConnectionCallback() {}, sent).connect()
            settle()
        }

        /** Null when the player does not answer. */
        fun controller(): MediaController? {
            for (action in listOf(MediaLibraryService.SERVICE_INTERFACE, MediaSessionService.SERVICE_INTERFACE)) offer(action)
            val connecting = MediaController.Builder(this, SessionToken(this, ComponentName(context, PlaybackService::class.java))).buildAsync()
            settle()
            return if (connecting.isDone) runCatching { connecting.get() }.getOrNull() else null
        }

        /** The way the phone's media panel looks for the last song. The session's token comes with it. */
        fun browser(): MediaBrowser? {
            offer(BROWSER)
            var connected = false
            val browser = MediaBrowser(this, ComponentName(context, PlaybackService::class.java), object : MediaBrowser.ConnectionCallback() {
                override fun onConnected() { connected = true }
            }, Bundle().apply { putBoolean(MediaBrowserService.BrowserRoot.EXTRA_RECENT, true) })
            browser.connect()
            settle()
            return browser.takeIf { connected }
        }
    }

    /** A controller that only listens. */
    private class Silent : IMediaController.Stub(), IMediaController by IMediaController.Default() {
        override fun asBinder(): IBinder = this
    }

    private val stranger by lazy { App("com.example.stranger", 10_777) }

    /** What [app] asks through the session's token, which Android gives only to system apps and notification listeners. */
    private fun commandsWithToken(name: String, uid: Int): Player.Commands {
        val connect = session.implementation().javaClass.methodNamed("onConnectOnHandler")
        val result = (connect.invoke(session.implementation(), caller(name, uid)) as ListenableFuture<*>).also { settle() }.get() as MediaSession.ConnectionResult
        return if (result.isAccepted) result.availablePlayerCommands else Player.Commands.EMPTY
    }

    // ------------------------------------------------------------ connections

    @Test
    fun aStrangerGetsNoConnection() {
        assertEquals(null, stranger.controller()?.connectedToken)
        assertEquals(null, stranger.browser()?.sessionToken)
    }

    /** Before Android 13, reading one entry of what a caller sends builds every object packed beside it. */
    @Test
    fun nothingAStrangerSendsIsBuilt() {
        Planted.built = 0
        stranger.sendsAnObject()
        assertEquals(0, Planted.built)
    }

    @Test
    fun headsetsWatchesAndCarsStillConnect() {
        Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", "com.example.other/.A:com.example.watch/.Listener")
        shadowOf(context).grantPermissions(4321, 1002, CONTROL)
        for (app in listOf(App("com.google.android.projection.gearhead", 10_500), App("com.android.bluetooth", 1002), App("com.example.watch", 10_600))) {
            val controller = checkNotNull(app.controller()) { app.packageName }
            controller.play()
            settle()
            assertTrue(app.packageName, player.playWhenReady)
            controller.pause()
            settle()
            assertFalse(app.packageName, player.playWhenReady)
            // The queue is the person's, the sleep timer Myōon's own screen's.
            controller.setMediaItem(MediaItem.Builder().setMediaId("other").build())
            controller.sendCustomCommand(SessionContract.PLAY_NEXT, SessionContract.argsOf(TestAudioProvider().tracks[0].toMediaItem()))
            controller.sendCustomCommand(SessionContract.SLEEP_TIMER, Bundle().apply { putInt(SessionContract.ARG_MINUTES, 5) })
            settle()
            assertEquals(app.packageName, 3, player.mediaItemCount)
            assertFalse(app.packageName, session.sessionExtras.containsKey(SessionContract.EXTRA_TIMER_MINUTES))
            controller.release()
            settle()
        }
    }

    @Test
    @Config(sdk = [31, 36])
    fun theMediaPanelStillFindsTheLastSong() {
        // The queue is back, not playing yet: as after a restart.
        player.stop()
        shadowOf(context).grantPermissions(4321, 10_100, CONTROL)
        val panel = checkNotNull(App("com.android.systemui", 10_100).browser())
        assertNotNull(panel.sessionToken)
        val offered = ArrayList<String>()
        panel.subscribe(panel.root, object : MediaBrowser.SubscriptionCallback() {
            override fun onChildrenLoaded(parentId: String, children: List<MediaBrowser.MediaItem>) {
                children.mapTo(offered) { it.description.title.toString() }
            }
        })
        // From the database.
        repeat(250) { if (offered.isEmpty()) { settle(); Thread.sleep(20) } }
        assertEquals(listOf("Nada Uji Satu"), offered)
    }

    /** Some phones control music from an app of their own that Android does not name to Myōon. */
    @Test
    fun whoeverAndroidGaveTheTokenKeepsTheButtons() {
        val commands = commandsWithToken("com.example.lockscreen", 10_900)
        assertTrue(commands.contains(Player.COMMAND_PLAY_PAUSE))
        assertTrue(commands.contains(Player.COMMAND_SEEK_TO_NEXT))
        assertFalse(commands.contains(Player.COMMAND_SET_MEDIA_ITEM))
        assertFalse(commands.contains(Player.COMMAND_CHANGE_MEDIA_ITEMS))
    }

    @Test
    fun myoonsOwnScreenKeepsEverything() {
        for (action in listOf(MediaLibraryService.SERVICE_INTERFACE, MediaSessionService.SERVICE_INTERFACE)) {
            val bound = Intent(action).setClass(context, PlaybackService::class.java)
            shadowOf(context).setComponentNameAndServiceForBindServiceForIntent(bound, bound.component!!, service.onBind(bound)!!)
        }
        val connecting = MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java))).buildAsync()
        settle()
        val own = connecting.get()
        own.setMediaItems(TestAudioProvider().tracks.take(2).map { it.toMediaItem() })
        own.sendCustomCommand(SessionContract.SLEEP_TIMER, Bundle().apply { putInt(SessionContract.ARG_MINUTES, 5) })
        settle()
        assertEquals(2, player.mediaItemCount)
        assertEquals(5, session.sessionExtras.getInt(SessionContract.EXTRA_TIMER_MINUTES))
        own.release()
    }

    // ------------------------------------------------------------ start commands

    private fun key(code: Int) = Intent(Intent.ACTION_MEDIA_BUTTON).putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, code))

    private fun started(intent: Intent) {
        service.onStartCommand(intent, 0, 1)
        settle()
    }

    @Test
    fun aStartCommandOfAStrangerDoesNothing() {
        started(key(KeyEvent.KEYCODE_MEDIA_PLAY))
        assertFalse(player.playWhenReady)
        started(
            Intent("androidx.media3.session.CUSTOM_NOTIFICATION_ACTION")
                .putExtra("androidx.media3.session.EXTRAS_KEY_CUSTOM_NOTIFICATION_ACTION", SessionContract.ACTION_SLEEP_TIMER)
                .putExtra("androidx.media3.session.EXTRAS_KEY_CUSTOM_NOTIFICATION_ACTION_EXTRAS", Bundle().apply { putInt(SessionContract.ARG_MINUTES, 5) }),
        )
        assertFalse(session.sessionExtras.containsKey(SessionContract.EXTRA_TIMER_MINUTES))
    }

    @Test
    fun whatAStrangerPutsInAStartCommandIsNotBuilt() {
        Planted.built = 0
        for (start in listOf(Intent(), Intent(MediaLibraryService.SERVICE_INTERFACE), key(KeyEvent.KEYCODE_MEDIA_PLAY))) {
            start.setClass(context, PlaybackService::class.java).putExtra("x", Planted())
            started(start.fromAnotherApp())
            started(start.fromAnotherApp(unknown = true))
        }
        assertEquals(0, Planted.built)
    }

    /** Android closes an app whose service was started "for the foreground" and does not get there, whoever started it. */
    @Test
    @Config(sdk = [31, 36])
    fun aForegroundStartOfAStrangerIsAnsweredAndOver() {
        val start = Intent(MediaLibraryService.SERVICE_INTERFACE)
        // Android refuses after an ordinary start in the background: nothing breaks.
        shadowOf(service).setThrowInStartForeground(IllegalStateException())
        started(start)
        assertEquals("never there yet", 0, service.foregroundServiceType)

        shadowOf(service).setThrowInStartForeground(null)
        started(start)
        assertEquals("there", ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK, service.foregroundServiceType)
        assertTrue("and over", shadowOf(service).isForegroundStopped)
        assertEquals(null, shadowOf(service).lastForegroundNotification)

        player.play()
        settle()
        val playing = shadowOf(service).lastForegroundNotification
        started(start)
        assertNotNull(playing)
        assertEquals("the player's own stays", playing, shadowOf(service).lastForegroundNotification)
    }

    /** Pressed as Android does: the intent inside the notification's button goes to the service. */
    @Test
    fun theButtonsOfTheNotificationWork() {
        player.play()
        settle()
        fun press(label: String) {
            val shown = shadowOf(service).lastForegroundNotification
            started(shadowOf(shown.actions.first { it.title.toString() == label }.actionIntent).savedIntent)
        }
        press("Pause")
        assertFalse(player.playWhenReady)
        press("Play")
        assertTrue(player.playWhenReady)
        press("Seek to next item")
        assertEquals(1, player.currentMediaItemIndex)
    }

    /** One left over from an earlier run of the service ends it, or Android would. */
    @Test
    fun media3RecognizesItsOwnStart() {
        player.play()
        settle()
        val own = shadowOf(context).nextStartedService
        started(own)
        assertFalse(shadowOf(service).isStoppedBySelf)

        val later = Robolectric.buildService(PlaybackService::class.java)
        end()
        later.create()
        later.get().onStartCommand(own, 0, 1)
        settle()
        assertTrue(shadowOf(later.get()).isStoppedBySelf)
        later.destroy()
    }

    /** From the widget, or from a headset while Myōon is closed. */
    @Test
    fun thePlayButtonOutsideTheAppWorks() {
        PlayButtonReceiver().onReceive(context, key(KeyEvent.KEYCODE_MEDIA_PLAY).setClass(context, PlayButtonReceiver::class.java))
        started(shadowOf(context).nextStartedService)
        assertTrue(player.playWhenReady)
    }

    /** After the phone was restarted, and until something plays, Android 10 and 11 know the service only by its name. */
    @Test
    @Config(sdk = [30])
    fun aHeadsetStillPlaysAfterThePhoneWasRestarted() {
        fun pressed(code: Int) = started(key(code).setClass(context, PlaybackService::class.java).putExtra(Intent.EXTRA_PACKAGE_NAME, "android").fromAnotherApp())
        pressed(KeyEvent.KEYCODE_MEDIA_PAUSE)
        pressed(KeyEvent.KEYCODE_MEDIA_NEXT)
        assertFalse(player.playWhenReady)
        assertEquals(0, player.currentMediaItemIndex)
        assertTrue("Android closes the app otherwise", shadowOf(service).isForegroundStopped)
        // An object beside the key: another app. Nothing is built, nothing plays.
        Planted.built = 0
        for (unknown in listOf(false, true)) started(key(KeyEvent.KEYCODE_MEDIA_PLAY).putExtra("x", Planted()).fromAnotherApp(unknown))
        assertEquals(0, Planted.built)
        assertFalse(player.playWhenReady)

        pressed(KeyEvent.KEYCODE_HEADSETHOOK)
        assertTrue(player.playWhenReady)
        repeat(500) { if (!player.isPlaying) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20)); Thread.sleep(5) } }
        assertTrue(player.isPlaying)
        player.pause()
        settle()
        // From now on Android has the session, so this is another app.
        pressed(KeyEvent.KEYCODE_MEDIA_PLAY)
        assertFalse(player.playWhenReady)
    }

    /** Android 8 to 11 send a headset's button straight to the service, with an intent the session prepared. */
    @Test
    @Config(sdk = [26, 30])
    fun theHeadsetButtonOfAnOlderAndroidWorks() {
        val prepared = PlaybackPendingIntentBuilder.createMediaButtonIntent(context, Player.COMMAND_PLAY_PAUSE, null, session.id, PlaybackService::class.java)
        val button = PendingIntent.getForegroundService(context, 0, prepared, PendingIntent.FLAG_NO_CREATE)
        started(Intent(shadowOf(button).savedIntent).putExtras(key(KeyEvent.KEYCODE_MEDIA_PLAY)))
        assertTrue(player.playWhenReady)
    }

    @Test
    fun onlyAndroidAndMyoonReachTheButtonReceiver() {
        val receiver = ComponentName(context, PlayButtonReceiver::class.java)
        assertFalse(context.packageManager.getReceiverInfo(receiver, 0).exported)
        // Media3 finds it still, and so offers to continue the last song.
        val found = context.packageManager.queryBroadcastReceivers(Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(context.packageName), 0)
        assertEquals(listOf(receiver.className), found.map { it.activityInfo.name })
        assertEquals(true, session.implementation().run { javaClass.methodNamed("canResumePlaybackOnStart").invoke(this) })
    }

    // ------------------------------------------------------------ media keys

    /** A key as Android hands it to the session, with who sent it. */
    private fun pressed(name: String, uid: Int, code: Int) {
        val impl = session.implementation()
        impl.javaClass.methodNamed("onMediaButtonEvent").invoke(impl, caller(name, uid), key(code))
        settle()
    }

    @Test
    fun mediaKeysCountFromTheSystemAndKnownAppsOnly() {
        pressed("com.example.stranger", 10_777, KeyEvent.KEYCODE_MEDIA_PLAY)
        assertFalse(player.playWhenReady)
        Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", "com.example.watch/.Listener")
        val known = listOf("android" to 1000, "com.android.bluetooth" to 1002, "com.example.watch" to 10_600, "android.media.session.MediaController" to -1)
        for ((name, uid) in known) {
            pressed(name, uid, KeyEvent.KEYCODE_MEDIA_PLAY)
            assertTrue(name, player.playWhenReady)
            pressed(name, uid, KeyEvent.KEYCODE_MEDIA_PAUSE)
            assertFalse(name, player.playWhenReady)
        }
    }

    private fun MediaSession.implementation(): Any = MediaSession::class.java.getDeclaredMethod("getImpl").apply { isAccessible = true }.invoke(this)!!

    private companion object {
        const val BROWSER = "android.media.browse.MediaBrowserService"
        const val CONTROL = "android.permission.MEDIA_CONTENT_CONTROL"
    }

    private fun Class<*>.methodNamed(name: String) =
        generateSequence<Class<*>>(this) { it.superclass }.flatMap { it.declaredMethods.asSequence() }.first { it.name == name && !it.isBridge }.apply { isAccessible = true }
}

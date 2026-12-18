// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon

import android.content.Context
import com.lumierexx.myoon.core.discover.Mixer
import com.lumierexx.myoon.core.playback.StreamUrlCache
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolver
import com.lumierexx.myoon.data.AutoDjController
import com.lumierexx.myoon.data.DiscoverRepository
import com.lumierexx.myoon.data.PlaylistImporter
import com.lumierexx.myoon.data.backup.BackupRepository
import com.lumierexx.myoon.data.lyrics.LrclibSource
import com.lumierexx.myoon.data.lyrics.LyricsRepository
import com.lumierexx.myoon.data.LibraryRepository
import com.lumierexx.myoon.data.LocalPrefs
import com.lumierexx.myoon.data.QueueStore
import com.lumierexx.myoon.data.db.MyoonDatabase
import com.lumierexx.myoon.playback.MediaCache
import com.lumierexx.myoon.provider.RoutingProvider
import com.lumierexx.myoon.provider.testaudio.TestAudioProvider
import com.lumierexx.myoon.provider.youtube.YouTubeMusicProvider
import kotlinx.coroutines.CoroutineScope
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first

/** Manual dependency graph. */
class AppGraph(private val app: Context) {
    /** Bundled test tones: debug builds only (null in release). */
    val testAudio: TestAudioProvider? = DevFeatures.testAudio()
    val youTubeMusic by lazy { YouTubeMusicProvider() }
    private val router by lazy { RoutingProvider(testAudio, youTubeMusic, youTubeMusic) }
    val catalog: CatalogProvider get() = router
    val streamResolver: StreamResolver get() = router
    val streamUrlCache by lazy { StreamUrlCache(router) }

    /** Outlives screens and the service: database writes started here always finish. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val database by lazy { MyoonDatabase.open(app) }
    val prefs by lazy { LocalPrefs(database, appScope, LocalPrefs.legacyPrefs(app)) }
    val library by lazy { LibraryRepository(database) }
    val backup by lazy { BackupRepository(database) }
    val importer by lazy { PlaylistImporter(database, router) }
    val queueStore by lazy { QueueStore(database) }
    val discover by lazy { DiscoverRepository(database, catalog) }
    val autoDj by lazy {
        AutoDjController(discover) { base ->
            // Songs-filtered search for the base artist, then liked songs; both pass the Auto-DJ filter.
            val artist = if (discover.blocked) null else runCatching { catalog.search(Mixer.artistOf(base)) }.getOrNull()
            listOfNotNull(artist, library.likedTracks.first())
        }
    }
    private val http by lazy { OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build() }
    val lyrics by lazy {
        val version = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "dev"
        LyricsRepository(database, LrclibSource(http, "Myoon/$version (Android)"))
    }

    /** Media cache: one instance per folder for the whole process (SimpleCache requirement). */
    val mediaCache by lazy { MediaCache.create(app) }
}

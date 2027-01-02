// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon

import android.content.Context
import java.io.File
import com.lumierexx.myoon.playback.SoundPrints
import com.lumierexx.myoon.playback.Tone
import com.lumierexx.myoon.core.discover.Mixer
import com.lumierexx.myoon.core.search.SearchScope
import com.lumierexx.myoon.core.discover.TitleStyle
import com.lumierexx.myoon.core.playback.StreamUrlCache
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolver
import com.lumierexx.myoon.data.AutoDjController
import com.lumierexx.myoon.data.DiscoverRepository
import com.lumierexx.myoon.data.GitHubReleases
import com.lumierexx.myoon.data.MusicCheck
import com.lumierexx.myoon.data.NotSuggestedRepository
import com.lumierexx.myoon.data.OnlineSignal
import com.lumierexx.myoon.data.VersionNews
import com.lumierexx.myoon.data.account.AccountRepository
import com.lumierexx.myoon.data.account.KeystoreCipher
import com.lumierexx.myoon.data.account.SessionStore
import com.lumierexx.myoon.data.account.WebLoginData
import com.lumierexx.myoon.provider.youtube.YouTubeMusicAccount
import com.lumierexx.myoon.data.PlaylistImporter
import com.lumierexx.myoon.data.backup.BackupRepository
import com.lumierexx.myoon.data.lyrics.LrclibSource
import com.lumierexx.myoon.data.lyrics.LyricsRepository
import com.lumierexx.myoon.data.LibraryRepository
import com.lumierexx.myoon.data.LocalPrefs
import com.lumierexx.myoon.data.QueueStore
import com.lumierexx.myoon.widget.NowPlaying
import com.lumierexx.myoon.data.db.MyoonDatabase
import com.lumierexx.myoon.data.device.DeviceMusic
import com.lumierexx.myoon.provider.RoutingProvider
import com.lumierexx.myoon.provider.testaudio.TestAudioProvider
import com.lumierexx.myoon.provider.youtube.YouTubeMusicProvider
import com.lumierexx.myoon.provider.youtube.signOfLife
import kotlinx.coroutines.CoroutineScope
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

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
    /** Home-screen widget: what plays now, for the service to publish. */
    val nowPlaying by lazy {
        NowPlaying(app, appScope) { queueStore.load()?.run { tracks[index] } ?: library.recentTracks(1).first().firstOrNull() }
    }
    val database by lazy { MyoonDatabase.open(app) }
    val prefs by lazy { LocalPrefs(database, appScope, LocalPrefs.legacyPrefs(app), readEqBands = { LocalPrefs.deviceEqBands(app) }) }
    val tone by lazy { Tone() }
    val library by lazy { LibraryRepository(database) }
    /** Shape of each song's sound for the seek bar, and the beats for Pemutar's light. */
    val soundPrints by lazy { SoundPrints(database.soundPrints(), appScope) }
    val backup by lazy { BackupRepository(database) }
    val importer by lazy { PlaylistImporter(database, router) }
    val queueStore by lazy { QueueStore(database) }
    val discover by lazy { DiscoverRepository(database, catalog) }
    /** "Jangan sarankan lagi": left out by Beranda and Auto-DJ. */
    val notSuggested by lazy { NotSuggestedRepository(database.notSuggested()) }
    val webLogin by lazy { WebLoginData(app) }
    /** Optional YouTube Music sign-in (1.1): encrypted session under no_backup. */
    val account by lazy {
        AccountRepository(
            SessionStore(File(app.noBackupFilesDir, "session.bin"), KeystoreCipher()),
            YouTubeMusicAccount(http),
        ) { webLogin.clear() }
    }
    /** Music already on the phone (MediaStore), read only after the person allows it. */
    val deviceMusic by lazy { DeviceMusic(app, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) }
    /** A refusal belongs to the connection it came on. */
    val online by lazy { OnlineSignal(app) { catalog.forgetRefusal() } }
    val musicCheck by lazy { MusicCheck(database, catalog, { discover.blocked }) }
    val autoDj by lazy {
        AutoDjController(
            discover,
            notSuggested = { notSuggested.rules.first() },
            fallback = { base ->
                // Songs-filtered search for the base artist, then liked songs; both pass the Auto-DJ filter.
                // A file on the device: its artist name is not sent to the catalog.
                val artist = if (discover.blocked || base.id.isLocal) null else runCatching { catalog.search(Mixer.artistOf(base)) }.getOrNull()
                listOfNotNull(artist, library.likedTracks.first())
            },
            styleSearch = { base ->
                val styles = TitleStyle.of(base.title, base.artist)
                // A plain song needs no style search; a device song's names stay on the device.
                if (styles.isEmpty() || discover.blocked || base.id.isLocal) emptyList()
                else catalog.search("${Mixer.artistOf(base)} ${TitleStyle.keywords(styles)}", SearchScope.All)
            },
        )
    }
    private val http by lazy { OkHttpClient.Builder().signOfLife().callTimeout(15, TimeUnit.SECONDS).build() }
    private val version by lazy { runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "dev" }
    val versionNews by lazy {
        val releases = GitHubReleases(http, app.getString(R.string.source_url).removePrefix("https://github.com/"))
        VersionNews(prefs, database.prefs(), appScope, version, tags = releases::tags, online = {
            withTimeoutOrNull(10_000) { online.working.first { it } } != null
        })
    }
    val lyrics by lazy {
        // LRCLIB asks apps to say who they are, and where they can be found.
        val name = "Myoon/$version (${app.getString(R.string.source_url)})"
        LyricsRepository(database, LrclibSource(http, name), sidecar = { deviceMusic.lrcFor(it.id) }, rulesSince = LYRICS_RULES_SINCE)
    }

    /** Audio is not cached (1.0.1): removes what older versions stored, once, off the main thread. */
    fun dropOldAudioCache() {
        appScope.launch {
            File(app.cacheDir, "media").takeIf { it.exists() }?.deleteRecursively()
            if (app.getDatabasePath(OLD_CACHE_DB).exists()) app.deleteDatabase(OLD_CACHE_DB)
        }
    }

    private companion object {
        /** 2026-12-25: titles with "| Official Lyric Video" and artists with "and" are matched since. */
        const val LYRICS_RULES_SINCE = 1_798_207_200_000L
        /** Index database of the removed Media3 SimpleCache. */
        const val OLD_CACHE_DB = "exoplayer_internal.db"
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import com.lumierexx.myoon.core.model.ResolvedStream
import com.lumierexx.myoon.core.importing.RemotePlaylist
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.model.TrackKind
import com.lumierexx.myoon.core.provider.CatalogException
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolveException
import com.lumierexx.myoon.core.provider.StreamResolver
import java.util.concurrent.TimeUnit
import com.lumierexx.myoon.core.search.SearchMerge
import com.lumierexx.myoon.core.search.SearchScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.NewPipe
import com.lumierexx.myoon.core.model.CatalogArtist
import com.lumierexx.myoon.core.model.CatalogCollection
import com.lumierexx.myoon.core.model.CatalogItem
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamExtractor
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import com.grack.nanojson.JsonObject
import org.schabi.newpipe.extractor.stream.StreamType

/**
 * YouTube Music catalog via NewPipe Extractor, run on the device without
 * login. Track IDs are YouTube video IDs.
 *
 * Cari searches YouTube Music songs or videos, or ("Semua") songs together with regular
 * YouTube results; see [search].
 *
 * Whatever goes wrong while an answer is read is caught, errors too: nested without end, it
 * overflows the stack of the extractor's parsers.
 */
class YouTubeMusicProvider(
    private val client: OkHttpClient = defaultClient(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
) : CatalogProvider, StreamResolver {

    private val service = ServiceList.YouTube
    private val downloader = OkHttpDownloader(client, clock)
    @Volatile private var warmedAt = 0L
    private val known = object : LinkedHashMap<TrackId, Track>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<TrackId, Track>) = size > 1_000
    }

    /** Related songs per seed, from its YouTube Music radio. */
    private val relatedCache = object : LinkedHashMap<TrackId, List<Track>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<TrackId, List<Track>>) = size > 200
    }

    /** Music or not, per video, from the watch page's category ("Music", "Education", ...). */
    private val musicVerdicts = object : LinkedHashMap<TrackId, Boolean>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<TrackId, Boolean>) = size > 500
    }

    init {
        NewPipe.init(downloader, LOCALIZATION, COUNTRY)
    }

    override val refusing: Boolean get() = downloader.refused

    override fun forgetRefusal() = downloader.forgetRefusal()

    /** Everything [block] sends is for one question of the person's, or of Myōon's own. */
    private suspend fun <T> ask(block: suspend CoroutineScope.() -> T): T = withContext(io + downloader.oneQuestion(), block)

    /**
     * Opens the connections a song needs (DNS, TLS) before one is tapped, so the first play
     * after opening the app does not wait for them. Sends no song, account or device data;
     * failures are ignored. At most once per [QUIET_MS]; what was open before is given up then,
     * because it may have been silent for longer while the app was in the background.
     */
    suspend fun warmUp() {
        val now = clock()
        if (now - warmedAt < QUIET_MS) return
        warmedAt = now
        withContext(io) {
            client.connectionPool.evictAll()
            WARM_HOSTS.map { host ->
                async {
                    runCatching {
                        client.newCall(okhttp3.Request.Builder().url("https://$host/generate_204").build()).execute().close()
                    }
                }
            }.awaitAll()
        }
    }

    /** The song's page without related videos and comments: all that playing or checking it needs. */
    private fun fetchSong(id: TrackId): StreamExtractor =
        service.getStreamExtractor(watchUrl(id)).also { downloader.withoutNext { it.fetchPage() } }

    override suspend fun search(query: String): List<Track> = search(query, SearchScope.Songs)

    /**
     * Songs: the YouTube Music "songs" filter. Videos: its "videos" filter (music videos).
     * All: songs and regular YouTube video results side by side, merged by [SearchMerge]
     * (remixes, slowed versions, DJ edits and covers often exist only as uploads).
     */
    override suspend fun search(query: String, scope: SearchScope): List<Track> = ask {
        try {
            when (scope) {
                SearchScope.Songs -> fetch(query, YoutubeSearchQueryHandlerFactory.MUSIC_SONGS) { TrackKind.Song }
                SearchScope.Videos -> fetch(query, YoutubeSearchQueryHandlerFactory.MUSIC_VIDEOS) { TrackKind.MusicVideo }
                SearchScope.All -> coroutineScope {
                    val songs = async { runCatching { fetch(query, YoutubeSearchQueryHandlerFactory.MUSIC_SONGS) { TrackKind.Song } } }
                    val uploads = async { runCatching { fetch(query, YoutubeSearchQueryHandlerFactory.VIDEOS, ::kindOf) } }
                    val s = songs.await()
                    val u = uploads.await()
                    // One source failing still shows the other; both failing reports the songs' reason.
                    if (s.isFailure && u.isFailure) throw s.exceptionOrNull()!!
                    SearchMerge.merge(s.getOrDefault(emptyList()), u.getOrDefault(emptyList()), query)
                }
                SearchScope.Albums, SearchScope.Artists, SearchScope.Playlists -> emptyList()
            }.also(::remember)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw CatalogException(failureReason(e), "Search failed: ${e.message}", e)
        }
    }

    override suspend fun browse(query: String, scope: SearchScope): List<CatalogItem> = ask {
        val filter = when (scope) {
            SearchScope.Albums -> YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS
            SearchScope.Artists -> YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS
            SearchScope.Playlists -> YoutubeSearchQueryHandlerFactory.MUSIC_PLAYLISTS
            else -> return@ask emptyList()
        }
        try {
            val extractor = service.getSearchExtractor(query, listOf(filter), "")
            extractor.fetchPage()
            extractor.initialPage.items.mapNotNull { toItem(it, isAlbum = scope == SearchScope.Albums) }
                .distinctBy { if (it is CatalogCollection) it.id else it.name.lowercase() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw CatalogException(failureReason(e), "Search failed: ${e.message}", e)
        }
    }

    private fun toItem(item: InfoItem, isAlbum: Boolean): CatalogItem? = when (item) {
        is PlaylistInfoItem -> LIST_ID.find(item.url)?.groupValues?.get(1)?.let { id ->
            // Some playlists carry a link where the maker's name should be.
            val owner = item.uploaderName.orEmpty().takeUnless { it.startsWith("http") }.orEmpty()
            CatalogCollection(id, item.name, owner, bestImage(item.thumbnails), isAlbum)
        }
        is ChannelInfoItem -> CatalogArtist(item.name.removeSuffix(TOPIC_SUFFIX), bestImage(item.thumbnails))
        else -> null
    }

    /** First page of one search filter, as tracks of the kind [kind] gives each item. */
    internal fun fetch(query: String, filter: String, kind: (StreamInfoItem) -> TrackKind): List<Track> {
        val extractor = service.getSearchExtractor(query, listOf(filter), "")
        extractor.fetchPage()
        return extractor.initialPage.items
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull { toTrack(it, kind(it)) }
            .distinctBy { it.id }
    }

    override suspend fun suggestions(query: String): List<String> = ask {
        if (refusing) return@ask emptyList()
        try {
            service.suggestionExtractor.suggestionList(query).distinct().take(MAX_SUGGESTIONS)
        } catch (e: Throwable) {
            emptyList()
        }
    }

    override suspend fun track(id: TrackId): Track? {
        synchronized(known) { known[id] }?.let { return it }
        return ask {
            try {
                val extractor = fetchSong(id)
                Track(
                    id = id,
                    title = extractor.name,
                    artist = extractor.uploaderName.removeSuffix(TOPIC_SUFFIX),
                    durationMs = extractor.length.takeIf { it > 0 }?.times(1000),
                    artworkUrl = bestImage(extractor.thumbnails),
                ).also { remember(listOf(it)) }
            } catch (e: Throwable) {
                null
            }
        }
    }

    /**
     * Songs related to [id], from its YouTube Music radio (the `RDAMVM` mix), without login.
     * The "up next" list of a regular watch page is not used: it mixes in vlogs, episodes
     * and Shorts. Only items that look like songs or music videos are kept.
     */
    override suspend fun related(id: TrackId): List<Track> {
        synchronized(relatedCache) { relatedCache[id] }?.let { return it }
        return ask {
            try {
                val extractor = service.getPlaylistExtractor("https://www.youtube.com/watch?v=${id.value}&list=$MUSIC_RADIO${id.value}")
                extractor.fetchPage()
                val tracks = extractor.initialPage.items
                    .filterIsInstance<StreamInfoItem>()
                    .mapNotNull { item -> toTrack(item, kindOf(item)) }
                    .filter { t -> t.id != id && (t.kind == TrackKind.Song || t.kind == TrackKind.MusicVideo) }
                    .distinctBy { it.id }
                remember(tracks)
                synchronized(relatedCache) { relatedCache[id] = tracks }
                tracks
            } catch (e: Throwable) {
                throw CatalogException(failureReason(e), "Related failed for $id: ${e.message}", e)
            }
        }
    }

    /**
     * Whether [id] is music, from its category or an auto-generated "- Topic" song channel
     * (see [musicFrom]). Free for songs resolved in this session; otherwise one page fetch.
     * Null when the page cannot be read.
     */
    override suspend fun isMusic(id: TrackId): Boolean? {
        synchronized(musicVerdicts) { musicVerdicts[id] }?.let { return it }
        return ask {
            runCatching {
                noteCategory(id, fetchSong(id))
            }.getOrNull()
        }
    }

    private fun noteCategory(id: TrackId, extractor: StreamExtractor): Boolean? {
        val category = runCatching { extractor.category }.getOrNull().orEmpty()
        val topic = runCatching { extractor.uploaderName }.getOrNull().orEmpty().endsWith(TOPIC_SUFFIX)
        val music = musicFrom(category, topic) ?: return null
        synchronized(musicVerdicts) { musicVerdicts[id] = music }
        return music
    }

    /**
     * A public or unlisted playlist, page by page, without login. Songs that cannot be
     * played (private or removed videos, no length, repeats) are counted as skipped.
     */
    override suspend fun playlist(listId: String): RemotePlaylist = ask {
        try {
            val extractor = service.getPlaylistExtractor("https://www.youtube.com/playlist?list=$listId")
            extractor.fetchPage()
            val name = extractor.name.orEmpty().ifBlank { listId }
            val tracks = LinkedHashMap<TrackId, Track>()
            var skipped = 0
            var page = extractor.initialPage
            var pages = 0
            while (true) {
                page.items.forEach { item ->
                    val track = toTrack(item)?.takeIf { (it.durationMs ?: 0L) > 0 && !isUnavailable(item.name) }
                    if (track == null || tracks.containsKey(track.id)) skipped++ else tracks[track.id] = track
                }
                pages++
                if (!page.hasNextPage() || pages >= MAX_PLAYLIST_PAGES || tracks.size >= MAX_PLAYLIST_SONGS) break
                page = extractor.getPage(page.nextPage)
            }
            val kept = tracks.values.take(MAX_PLAYLIST_SONGS)
            remember(kept)
            RemotePlaylist(
                name = name.replace(ALBUM_PREFIX, ""),
                tracks = kept,
                skipped = skipped + (tracks.size - kept.size),
                // Albums have no maker in the page header.
                owner = runCatching { extractor.uploaderName }.getOrNull().orEmpty().removeSuffix(TOPIC_SUFFIX),
                artworkUrl = runCatching { bestImage(extractor.thumbnails) }.getOrNull(),
            )
        } catch (e: Throwable) {
            // Bot checks and login stay as they are; "not available" means private or removed here, in any words.
            val reason = failureReason(e).let {
                val gone = it == StreamResolveException.Reason.UNAVAILABLE || it == StreamResolveException.Reason.UNKNOWN && e is ContentNotAvailableException
                if (gone) StreamResolveException.Reason.NOT_FOUND else it
            }
            throw CatalogException(reason, "Playlist $listId failed: ${e.message}", e)
        }
    }

    override suspend fun resolve(id: TrackId): ResolvedStream = ask {
        var loudness: Float? = null
        val audio = try {
            val extractor = fetchSong(id)
            noteCategory(id, extractor)
            loudness = loudnessOf(extractor)
            extractor.audioStreams
        } catch (e: Throwable) {
            throw StreamResolveException(failureReason(e), "Cannot resolve $id: ${e.message}", e)
        }
        val best = pickAudio(audio)
            // YouTube says that the song is there and keeps its address: nothing that says it is gone.
            ?: throw StreamResolveException(StreamResolveException.Reason.UNKNOWN, "No direct audio stream for $id")
        val light = pickLightAudio(audio)?.takeIf { it !== best }?.let { streamOf(id, it) }
        val stream = streamOf(id, best)
        // The two are kept together, so the address that ends first counts.
        stream.copy(loudnessDb = loudness, light = light, expiresAtMs = listOfNotNull(stream.expiresAtMs, light?.expiresAtMs).minOrNull())
    }

    private fun streamOf(id: TrackId, audio: AudioStream) = ResolvedStream(
        trackId = id,
        url = audio.content,
        expiresAtMs = expiryOf(audio.content),
        mimeType = audio.format?.mimeType,
        headers = streamHeaders(audio.content),
    )

    /**
     * `playerConfig.audioConfig.loudnessDb` of the player response the extractor already
     * fetched (the extractor has no getter for it). Null when absent or unreadable.
     */
    private fun loudnessOf(extractor: StreamExtractor): Float? = runCatching {
        val field = extractor.javaClass.getDeclaredField("playerResponse").apply { isAccessible = true }
        val response = field.get(extractor) as? JsonObject ?: return null
        loudnessFrom(response.getObject("playerConfig").getObject("audioConfig"))
    }.getOrNull()

    /** Kind from what the item carries: Shorts and live flags, then "- Topic" channels for songs. */
    private fun kindOf(item: StreamInfoItem): TrackKind = when {
        item.isShortFormContent || "/shorts/" in item.url -> TrackKind.Short
        item.streamType in LIVE_TYPES -> TrackKind.Live
        item.uploaderName.orEmpty().endsWith(TOPIC_SUFFIX) -> TrackKind.Song
        // Everything else (radio items, uploads in "Semua") counts as a music video.
        else -> TrackKind.MusicVideo
    }

    private fun toTrack(item: StreamInfoItem, kind: TrackKind? = null): Track? {
        val id = runCatching { service.streamLHFactory.getId(item.url) }.getOrNull() ?: return null
        val artist = item.uploaderName.orEmpty().removeSuffix(TOPIC_SUFFIX)
        return Track(
            id = TrackId(id),
            title = cleanTitle(item.name, artist),
            artist = artist,
            durationMs = item.duration.takeIf { it > 0 }?.times(1000),
            artworkUrl = bestImage(item.thumbnails),
            kind = kind,
        )
    }

    private fun remember(tracks: List<Track>) = synchronized(known) { tracks.forEach { known[it.id] = it } }

    /** The stream URL only works with the same client identity that requested it. */
    private fun streamHeaders(url: String): Map<String, String> =
        if (YoutubeParsingHelper.isVisionOsStreamingUrl(url)) {
            mapOf("User-Agent" to YoutubeParsingHelper.getVisionOsUserAgent(LOCALIZATION))
        } else {
            emptyMap()
        }

    private fun expiryOf(url: String): Long? =
        EXPIRE.find(url)?.groupValues?.get(1)?.toLongOrNull()?.times(1000)
            ?: (clock() + FALLBACK_TTL_MS)

    companion object {
        private val LOCALIZATION = Localization("id", "ID")
        private val COUNTRY = ContentCountry("ID")
        private const val TOPIC_SUFFIX = " - Topic"
        private const val MAX_SUGGESTIONS = 6
        private const val FALLBACK_TTL_MS = 60 * 60 * 1000L
        /** Below the usual 128 and 160; YouTube's lighter ones are around 70 and 50. */
        private const val LIGHT_KBPS = 96
        /** "Album – Title" on the page of an album. */
        private val ALBUM_PREFIX = Regex("^Album [–-] ")
        private val LIST_ID = Regex("[?&]list=([A-Za-z0-9_-]+)")
        private val EXPIRE = Regex("[?&]expire=(\\d+)")

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .signOfLife()
            .build()

        /** Songs only: skips shorts, mixes and hour-long compilations among related videos. */
        /** YouTube Music radio of one song. */
        private const val MUSIC_RADIO = "RDAMVM"
        private val WARM_HOSTS = listOf("www.youtube.com", "youtubei.googleapis.com")
        private val NON_MUSIC_CATEGORIES = listOf(
            "Gaming", "News & Politics", "Education", "Howto & Style", "Science & Technology", "Sports",
            "Autos & Vehicles", "Pets & Animals", "Travel & Events", "Nonprofits & Activism",
        )

        /**
         * DJ remixes and covers are often filed under Entertainment or People & Blogs, so only
         * categories that are clearly something else are "not music". Null (ask again later)
         * only when the page gave no category.
         */
        internal fun musicFrom(category: String, topicChannel: Boolean): Boolean? = when {
            topicChannel -> true
            category.isBlank() -> null
            else -> NON_MUSIC_CATEGORIES.none { it.equals(category, ignoreCase = true) }
        }

        private val LIVE_TYPES = setOf(StreamType.LIVE_STREAM, StreamType.AUDIO_LIVE_STREAM, StreamType.POST_LIVE_STREAM, StreamType.POST_LIVE_AUDIO_STREAM)

        /** "Bayu Selatan - Pesta bunga melati" by Bayu Selatan → "Pesta bunga melati". */
        private const val MAX_PLAYLIST_PAGES = 20
        private const val MAX_PLAYLIST_SONGS = 1_000

        /** Placeholders YouTube shows for songs that are gone. */
        internal fun isUnavailable(name: String?): Boolean =
            name == null || name == "[Private video]" || name == "[Deleted video]" || name == "[Video pribadi]" || name == "[Video dihapus]"

        internal fun cleanTitle(title: String, artist: String): String {
            if (artist.isBlank()) return title
            val prefix = Regex("^" + Regex.escape(artist) + "\\s*[-–—:]\\s*", RegexOption.IGNORE_CASE)
            return title.replaceFirst(prefix, "").ifBlank { title }
        }

        internal fun watchUrl(id: TrackId) = "https://www.youtube.com/watch?v=${id.value}"

        /** Direct (progressive HTTP) audio, manifests are skipped. Dubbed audio only when there is nothing else. */
        private fun directAudio(streams: List<AudioStream>): List<AudioStream> {
            val direct = streams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            return direct.filter { it.audioTrackType.let { t -> t == null || t == AudioTrackType.ORIGINAL } }.ifEmpty { direct }
        }

        /** The highest bitrate. */
        internal fun pickAudio(streams: List<AudioStream>): AudioStream? = directAudio(streams).maxByOrNull { it.averageBitrate }

        /** For "Hemat data": the best up to [LIGHT_KBPS] or, when all are above it, the lowest. Unknown bitrates do not count. */
        internal fun pickLightAudio(streams: List<AudioStream>): AudioStream? {
            val known = directAudio(streams).filter { it.averageBitrate > 0 }
            return known.filter { it.averageBitrate <= LIGHT_KBPS }.maxByOrNull { it.averageBitrate } ?: known.minByOrNull { it.averageBitrate }
        }

        /**
         * Loudness against the reference in dB (positive = louder). Older responses carry
         * `loudnessDb`; current ones the song's absolute loudness and the target, in LKFS.
         */
        internal fun loudnessFrom(config: JsonObject): Float? {
            if (config.has("loudnessDb")) return config.getDouble("loudnessDb").toFloat()
            val absolute = when {
                config.has("trackAbsoluteLoudnessLkfs") -> config.getDouble("trackAbsoluteLoudnessLkfs")
                config.has("perceptualLoudnessDb") -> config.getDouble("perceptualLoudnessDb")
                else -> return null
            }
            val target = if (config.has("loudnessTargetLkfs")) config.getDouble("loudnessTargetLkfs") else -14.0
            return (absolute - target).toFloat()
        }

        internal fun bestImage(images: List<Image>): String? =
            images.maxByOrNull { it.height.coerceAtLeast(0) * 10_000 + it.width.coerceAtLeast(0) }?.url
    }
}

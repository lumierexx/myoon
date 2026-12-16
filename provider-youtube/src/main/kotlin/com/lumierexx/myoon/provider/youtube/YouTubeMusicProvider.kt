// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import com.lumierexx.myoon.core.model.ResolvedStream
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.CatalogException
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolveException
import com.lumierexx.myoon.core.provider.StreamResolver
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/**
 * YouTube Music catalog via NewPipe Extractor, run on the device without
 * login. Track IDs are YouTube video IDs.
 *
 * Searches use the YouTube Music "songs" filter, not regular video search.
 */
class YouTubeMusicProvider(
    client: OkHttpClient = defaultClient(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
) : CatalogProvider, StreamResolver {

    private val service = ServiceList.YouTube
    private val known = object : LinkedHashMap<TrackId, Track>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<TrackId, Track>) = size > 1_000
    }

    init {
        NewPipe.init(OkHttpDownloader(client), LOCALIZATION, COUNTRY)
    }

    override suspend fun search(query: String): List<Track> = withContext(io) {
        try {
            val extractor = service.getSearchExtractor(
                query,
                listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
                "",
            )
            extractor.fetchPage()
            extractor.initialPage.items
                .filterIsInstance<StreamInfoItem>()
                .mapNotNull(::toTrack)
                .also(::remember)
        } catch (e: Exception) {
            throw CatalogException(failureReason(e), "Search failed: ${e.message}", e)
        }
    }

    override suspend fun suggestions(query: String): List<String> = withContext(io) {
        try {
            service.suggestionExtractor.suggestionList(query).take(MAX_SUGGESTIONS)
        } catch (e: Exception) {
            emptyList()
        }
    }

    override suspend fun track(id: TrackId): Track? {
        synchronized(known) { known[id] }?.let { return it }
        return withContext(io) {
            try {
                val extractor = service.getStreamExtractor(watchUrl(id))
                extractor.fetchPage()
                Track(
                    id = id,
                    title = extractor.name,
                    artist = extractor.uploaderName.removeSuffix(TOPIC_SUFFIX),
                    durationMs = extractor.length.takeIf { it > 0 }?.times(1000),
                    artworkUrl = bestImage(extractor.thumbnails),
                ).also { remember(listOf(it)) }
            } catch (e: Exception) {
                null
            }
        }
    }

    override suspend fun resolve(id: TrackId): ResolvedStream = withContext(io) {
        val audio = try {
            val extractor = service.getStreamExtractor(watchUrl(id))
            extractor.fetchPage()
            extractor.audioStreams
        } catch (e: Exception) {
            throw StreamResolveException(failureReason(e), "Cannot resolve $id: ${e.message}", e)
        }
        val best = pickAudio(audio)
            ?: throw StreamResolveException(StreamResolveException.Reason.UNAVAILABLE, "No direct audio stream for $id")
        ResolvedStream(
            trackId = id,
            url = best.content,
            expiresAtMs = expiryOf(best.content),
            mimeType = best.format?.mimeType,
            headers = streamHeaders(best.content),
        )
    }

    private fun toTrack(item: StreamInfoItem): Track? {
        val id = runCatching { service.streamLHFactory.getId(item.url) }.getOrNull() ?: return null
        return Track(
            id = TrackId(id),
            title = item.name,
            artist = item.uploaderName.orEmpty().removeSuffix(TOPIC_SUFFIX),
            durationMs = item.duration.takeIf { it > 0 }?.times(1000),
            artworkUrl = bestImage(item.thumbnails),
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
        private val EXPIRE = Regex("[?&]expire=(\\d+)")

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        internal fun watchUrl(id: TrackId) = "https://www.youtube.com/watch?v=${id.value}"

        /** Highest-bitrate direct (progressive HTTP) audio; manifests are skipped. */
        internal fun pickAudio(streams: List<AudioStream>): AudioStream? =
            streams
                .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
                // Original-language track first when a video has dubbed audio.
                .sortedWith(
                    compareByDescending<AudioStream> { it.audioTrackType.let { t -> t == null || t == AudioTrackType.ORIGINAL } }
                        .thenByDescending { it.averageBitrate },
                )
                .firstOrNull()

        internal fun bestImage(images: List<Image>): String? =
            images.maxByOrNull { it.height.coerceAtLeast(0) * 10_000 + it.width.coerceAtLeast(0) }?.url
    }
}

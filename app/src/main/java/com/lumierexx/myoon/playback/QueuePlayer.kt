// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import com.lumierexx.myoon.core.playback.PlayOrder

/**
 * The player as the session has it, so for everyone who presses a button: the screens, the notification, the widget
 * and a headset. It sees to the order in which a shuffled queue plays ([PlayOrder]). Everything that looks for the
 * next song asks Media3, which goes by that order, so all of them agree.
 */
@UnstableApi
class QueuePlayer(private val exo: ExoPlayer) : ForwardingPlayer(exo) {
    /** Where the songs being added right now come in the shuffled order. */
    private var adding: PlayOrder.(at: Int, count: Int) -> PlayOrder = PlayOrder::added

    private var order: PlayOrder
        get() = (exo.shuffleOrder as Shuffled).songs
        set(value) = exo.setShuffleOrder(Shuffled(value))

    init {
        order = PlayOrder.shuffled(exo.mediaItemCount)
    }

    /** What Media3 makes of each change of the queue. */
    private inner class Shuffled(val songs: PlayOrder) : ShuffleOrder {
        override fun getLength() = songs.size
        override fun getNextIndex(index: Int) = songs.after(index)
        override fun getPreviousIndex(index: Int) = songs.before(index)
        override fun getFirstIndex() = songs.first
        override fun getLastIndex() = songs.last
        override fun cloneAndInsert(insertionIndex: Int, insertionCount: Int) = Shuffled(songs.adding(insertionIndex, insertionCount))
        override fun cloneAndMove(indexFrom: Int, indexToExclusive: Int, newIndexFrom: Int) = Shuffled(songs.moved(indexFrom, indexToExclusive, newIndexFrom))
        override fun cloneAndRemove(indexFrom: Int, indexToExclusive: Int) = Shuffled(songs.removed(indexFrom, indexToExclusive))
        // A new queue: the song it starts with is the first, or some would never play.
        override fun cloneAndSet(insertionCount: Int, startIndex: Int) = Shuffled(PlayOrder.shuffled(insertionCount, startIndex))
        override fun cloneAndClear() = Shuffled(PlayOrder.shuffled(0))
    }

    /** From here on shuffled: the song playing was the first, and all the others are still to come. */
    override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) {
        if (shuffleModeEnabled && !exo.shuffleModeEnabled) reshuffle(exo.currentMediaItemIndex)
        super.setShuffleModeEnabled(shuffleModeEnabled)
    }

    private fun reshuffle(first: Int) {
        order = PlayOrder.shuffled(exo.mediaItemCount, first)
    }

    /** "Putar berikutnya". */
    fun playNext(item: MediaItem) = add(PlayOrder::addedNext) {
        exo.addMediaItem(if (exo.mediaItemCount == 0) 0 else exo.currentMediaItemIndex + 1, item)
    }

    /** Only "Urungkan" names a place. What is added without one goes to the end, in the shuffled order too. */
    override fun addMediaItems(index: Int, mediaItems: List<MediaItem>) = add(PlayOrder::putBack) { super.addMediaItems(index, mediaItems) }

    private inline fun add(noinline how: PlayOrder.(at: Int, count: Int) -> PlayOrder, block: () -> Unit) {
        adding = how
        try {
            block()
        } finally {
            adding = PlayOrder::added
        }
    }

    /** A song chosen in the queue. Shuffled, the ones jumped over are still to come; after the end, all the others. */
    override fun seekToDefaultPosition(mediaItemIndex: Int) {
        if (exo.shuffleModeEnabled && mediaItemIndex in 0 until exo.mediaItemCount) {
            if (exo.playbackState == Player.STATE_ENDED) reshuffle(mediaItemIndex) else order = order.withNext(mediaItemIndex, exo.currentMediaItemIndex)
        }
        super.seekToDefaultPosition(mediaItemIndex)
    }
}

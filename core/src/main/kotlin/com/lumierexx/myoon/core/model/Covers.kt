// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.model

/**
 * Catalog covers come in the size of the list that delivered them (often 60–120 px), which
 * looks blurred on Pemutar and in the notification. Google image URLs carry their size
 * after "=", so any of them can be asked for at [px]; other URLs are left as they are.
 */
object Covers {
    private val googleSize = Regex("=(w\\d+-h\\d+|s\\d+)[^/]*$")
    private val googleHosts = listOf("lh3.googleusercontent.com", "yt3.ggpht.com", "yt3.googleusercontent.com")

    fun sized(url: String?, px: Int = DEFAULT_PX): String? {
        if (url == null) return null
        val host = url.substringAfter("://").substringBefore('/')
        if (host !in googleHosts) return url
        return if (googleSize.containsMatchIn(url)) url.replace(googleSize, "=w$px-h$px-l90-rj") else url
    }

    /**
     * Where to look for a cover, best first: a source that fails is followed by the next.
     * Video thumbnails: from [LARGE_PX] on the 1280 px picture is tried first (older videos
     * have none). The plain 4:3 files hold black bars, so the 16:9 "mqdefault" replaces them.
     */
    fun candidates(url: String?, px: Int = DEFAULT_PX): List<String> {
        if (url == null) return emptyList()
        val video = videoThumb.find(url) ?: return listOfNotNull(sized(url, px), url).distinct()
        val base = "https://i.ytimg.com/vi/${video.groupValues[1]}/"
        return buildList {
            if (px >= LARGE_PX) add(base + "hq720.jpg")
            if (!barred.containsMatchIn(url)) add(url)
            add(base + "mqdefault.jpg")
        }.distinct()
    }

    private val videoThumb = Regex("^https?://i\\d?\\.ytimg\\.com/vi(?:_webp)?/([A-Za-z0-9_-]{11})/")
    /** 4:3 files as they are; with a query YouTube has already cropped them. */
    private val barred = Regex("/(hq|sd|)default\\.(jpg|webp)$")

    const val DEFAULT_PX = 544
    const val LARGE_PX = 720
    /** Pemutar's full-width cover. */
    const val HERO_PX = 1080
}

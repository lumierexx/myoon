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

    const val DEFAULT_PX = 544
}

// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon

import android.content.Context
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat

/** Shortcuts shown when the app icon is held. */
object Shortcuts {
    fun publish(context: Context) {
        val all = listOf(
            Triple(AppRequest.Search, R.string.shortcut_search, R.mipmap.ic_shortcut_search),
            Triple(AppRequest.Resume, R.string.shortcut_resume, R.mipmap.ic_shortcut_resume),
            Triple(AppRequest.Liked, R.string.shortcut_liked, R.mipmap.ic_shortcut_liked),
            Triple(AppRequest.AutoDj, R.string.shortcut_auto_dj, R.mipmap.ic_shortcut_auto_dj),
        ).mapIndexed { i, (request, label, icon) ->
            ShortcutInfoCompat.Builder(context, request.toString())
                .setShortLabel(context.getString(label))
                .setIcon(IconCompat.createWithResource(context, icon))
                .setIntent(AppRequest.intent(context, request))
                .setRank(i)
                .build()
        }
        ShortcutManagerCompat.setDynamicShortcuts(context, all)
    }
}

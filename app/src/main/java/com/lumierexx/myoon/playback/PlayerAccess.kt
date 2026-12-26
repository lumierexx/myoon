// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Binder
import android.os.IBinder
import android.os.IInterface
import android.os.Parcel
import android.os.Process
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.PlaybackPendingIntentBuilder
import java.util.UUID

/**
 * The apps that may use the player. Its service is open to every app, because the phone's media controls,
 * headsets, watches and cars are other apps too; these are told apart here.
 */
internal class KnownApps(private val context: Context) {
    /**
     * Myōon itself, the system with its Bluetooth, apps that may control media (a permission for system apps, or
     * notification access given by the person), and Android Auto. [claimed] is the name the caller gave; it only
     * counts where Android does not tell Myōon which app this is.
     */
    fun has(uid: Int, claimed: String? = null): Boolean {
        if (uid == Process.myUid() || uid % UIDS_PER_USER < Process.FIRST_APPLICATION_UID) return true
        // The process ID plays no part in the answer.
        if (context.checkPermission(Manifest.permission.MEDIA_CONTENT_CONTROL, Binder.getCallingPid(), uid) == PackageManager.PERMISSION_GRANTED) return true
        val names = context.packageManager.getPackagesForUid(uid)?.asList() ?: listOfNotNull(claimed)
        return ANDROID_AUTO in names || NotificationManagerCompat.getEnabledListenerPackages(context).any(names::contains)
    }

    private companion object {
        const val UIDS_PER_USER = 100_000
        const val ANDROID_AUTO = "com.google.android.projection.gearhead"
    }
}

/**
 * The session's ID: random, made once per installation, never told to another app. Media3 puts it in every button
 * it makes, for the notification and for headsets, so a start command without it does not come from Myōon.
 */
internal object SessionId {
    private const val KEY = "id"

    fun of(context: Context): String {
        val file = context.getSharedPreferences("session_id", Context.MODE_PRIVATE)
        return file.getString(KEY, null) ?: UUID.randomUUID().toString().also { file.edit { putString(KEY, it) } }
    }

    /** What a button carries. */
    @OptIn(UnstableApi::class)
    fun address(context: Context): Uri =
        PlaybackPendingIntentBuilder.createMediaButtonIntent(context, Player.COMMAND_PLAY_PAUSE, null, of(context), PlaybackService::class.java).data!!

    /** "Play" as one of Myōon's own buttons sends it. */
    @OptIn(UnstableApi::class)
    fun playButton(context: Context): Intent = Intent(Intent.ACTION_MEDIA_BUTTON, address(context), context, PlaybackService::class.java)
        .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
}

/**
 * The way to [inside] for [apps] only; any other app gets no answer. Before Android 13 it takes this much, since
 * reading what a caller sends, even to refuse it, builds every object packed in it.
 */
internal class Door(private val inside: IBinder, private val apps: KnownApps) : Binder() {
    /** Myōon's own screen is in the same process and goes straight in. */
    override fun queryLocalInterface(descriptor: String): IInterface? = inside.queryLocalInterface(descriptor)

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean =
        apps.has(getCallingUid()) && inside.transact(code, data, reply, flags)
}

// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.about

import android.Manifest.permission.ACCESS_NETWORK_STATE
import android.Manifest.permission.FOREGROUND_SERVICE
import android.Manifest.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK
import android.Manifest.permission.INTERNET
import android.Manifest.permission.POST_NOTIFICATIONS
import android.Manifest.permission.READ_EXTERNAL_STORAGE
import android.Manifest.permission.READ_MEDIA_AUDIO
import android.Manifest.permission.WAKE_LOCK
import android.annotation.SuppressLint
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.lumierexx.myoon.R
import com.lumierexx.myoon.data.LibraryRepository
import com.lumierexx.myoon.data.LocalPrefs
import com.lumierexx.myoon.ui.components.BackHeader
import com.lumierexx.myoon.ui.components.SectionHeading
import com.lumierexx.myoon.ui.components.androidxHeading
import com.lumierexx.myoon.ui.components.card
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Space

/** A service that Myōon contacts: what it gets, when, and how to stop that. */
internal enum class Contacted(@param:StringRes val title: Int, @param:StringRes val what: Int, @param:StringRes val whenSent: Int, @param:StringRes val off: Int) {
    YouTube(R.string.privacy_youtube, R.string.privacy_youtube_what, R.string.privacy_youtube_when, R.string.privacy_youtube_off),
    Covers(R.string.privacy_covers, R.string.privacy_covers_what, R.string.privacy_covers_when, R.string.privacy_covers_off),
    Lyrics(R.string.privacy_lyrics, R.string.privacy_lyrics_what, R.string.privacy_lyrics_when, R.string.privacy_lyrics_off),
    GitHub(R.string.privacy_github, R.string.privacy_github_what, R.string.privacy_github_when, R.string.privacy_github_off),
    Login(R.string.privacy_login, R.string.privacy_login_what, R.string.privacy_login_when, R.string.privacy_login_off),
}

/** What Myōon asks Android for, as people know it, and why. The names only serve the test that compares them with the manifest. */
@SuppressLint("InlinedApi")
internal enum class Asked(@param:StringRes val title: Int, @param:StringRes val why: Int, vararg val permissions: String) {
    Internet(R.string.privacy_permission_internet, R.string.privacy_permission_internet_why, INTERNET),
    Network(R.string.privacy_permission_network, R.string.privacy_permission_network_why, ACCESS_NETWORK_STATE),
    Background(R.string.privacy_permission_background, R.string.privacy_permission_background_why, WAKE_LOCK, FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PLAYBACK),
    Notifications(R.string.privacy_permission_notifications, R.string.privacy_permission_notifications_why, POST_NOTIFICATIONS),
    Audio(R.string.privacy_permission_audio, R.string.privacy_permission_audio_why, READ_MEDIA_AUDIO, READ_EXTERNAL_STORAGE),
}

/** Tentang → Privasi: what leaves the phone, what stays on it, and what the permissions are for. */
@Composable
fun PrivacyScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(MyoonColors.Surface)) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = Space.xl),
        ) {
            BackHeader(stringResource(R.string.privacy_title), onBack)
            Column(Modifier.padding(horizontal = Space.page), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                Body(R.string.privacy_intro)

                Heading(R.string.privacy_sent)
                for (service in Contacted.entries) {
                    Column(Modifier.fillMaxWidth().card().padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                        Text(stringResource(service.title), style = MyoonType.SongTitle, color = MyoonColors.TextPrimary, modifier = Modifier.androidxHeading())
                        Labelled(R.string.privacy_what, service.what)
                        Labelled(R.string.privacy_when, service.whenSent)
                        Labelled(R.string.privacy_off, service.off)
                    }
                }

                Heading(R.string.privacy_around)
                Body(R.string.privacy_around_body)

                Heading(R.string.privacy_kept)
                Text(stringResource(R.string.privacy_kept_body, LibraryRepository.MAX_HISTORY, LocalPrefs.MAX_HISTORY), style = MyoonType.BodyMd, color = MyoonColors.TextSecondary)
                Body(R.string.privacy_kept_session)
                Body(R.string.privacy_kept_backup)

                Heading(R.string.privacy_delete)
                Pairs(
                    R.string.privacy_delete_history to R.string.privacy_delete_history_how,
                    R.string.privacy_delete_searches to R.string.privacy_delete_searches_how,
                    R.string.privacy_delete_not_suggested to R.string.privacy_delete_not_suggested_how,
                    R.string.privacy_delete_account to R.string.privacy_delete_account_how,
                    R.string.privacy_delete_all to R.string.privacy_delete_all_how,
                )

                Heading(R.string.privacy_permissions)
                Pairs(*Asked.entries.map { it.title to it.why }.toTypedArray())
                Body(R.string.privacy_permission_none)
                Body(R.string.privacy_limits)
            }
        }
    }
}

@Composable
private fun Heading(@StringRes text: Int) = SectionHeading(stringResource(text), Modifier.padding(top = Space.page))

@Composable
private fun Body(@StringRes text: Int) = Text(stringResource(text), style = MyoonType.BodyMd, color = MyoonColors.TextSecondary)

/** "Kapan: …", the label a little brighter than the sentence. */
@Composable
private fun Labelled(@StringRes label: Int, @StringRes text: Int) = Text(
    buildAnnotatedString {
        withStyle(SpanStyle(MyoonColors.TextPrimary)) { append(stringResource(label) + ": ") }
        append(stringResource(text))
    },
    style = MyoonType.BodyMd,
    color = MyoonColors.TextSecondary,
)

/** One card with short entries; TalkBack reads each as one. */
@Composable
private fun Pairs(vararg entries: Pair<Int, Int>) = Column(Modifier.fillMaxWidth().card().padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
    for ((title, text) in entries) {
        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
            Text(stringResource(title), style = MyoonType.SongTitle, color = MyoonColors.TextPrimary)
            Text(stringResource(text), style = MyoonType.BodyMd, color = MyoonColors.TextSecondary)
        }
    }
}

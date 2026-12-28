// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.library

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.discover.Unwanted
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.card

/** Profil, second page: what is set once or needed rarely. */
@Composable
fun AdvancedScreen(
    state: LibraryUiState,
    crossfade: Boolean,
    crossfadeCollections: Boolean,
    onCrossfadeCollectionsChange: (Boolean) -> Unit,
    versionNews: Boolean,
    onVersionNewsChange: (Boolean) -> Unit,
    notSuggested: List<Unwanted>,
    onNotSuggested: () -> Unit,
    onClearHistory: () -> Unit,
    onBackup: (Uri) -> Unit,
    onRestore: (Uri) -> Unit,
    onBack: () -> Unit,
    bottomPadding: Dp,
    topTint: () -> Color,
) {
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    // Android's own file picker: the person chooses where the backup goes and which file to restore.
    val createFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(onBackup)
    }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(onRestore)
    }
    SettingsPage(stringResource(R.string.profile_advanced), onBack, bottomPadding, topTint) {
        Column(Modifier.fillMaxWidth().card()) {
            SettingRow(Symbols.Upload, stringResource(R.string.profile_backup), stringResource(R.string.profile_backup_sub), { createFile.launch(backupFileName()) })
            SettingRow(
                Symbols.Download, stringResource(R.string.profile_restore), stringResource(R.string.profile_restore_sub),
                { openFile.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
            )
            SettingRow(
                Symbols.DeleteSweep,
                stringResource(R.string.profile_clear_history),
                stringResource(R.string.profile_history_sub, songCount(state.historyCount)),
                { confirmClear = true },
                enabled = state.historyCount > 0,
            )
        }
        Column(Modifier.fillMaxWidth().card()) {
            // Only means something while songs blend at all.
            if (crossfade) {
                ToggleRow(
                    Symbols.QueueMusic, stringResource(R.string.profile_crossfade_collections), stringResource(R.string.profile_crossfade_collections_sub),
                    crossfadeCollections, onCrossfadeCollectionsChange,
                )
            }
            if (notSuggested.isNotEmpty()) SettingRow(Symbols.Block, stringResource(R.string.not_suggested_title), notSuggestedCount(notSuggested), onNotSuggested)
            ToggleRow(Symbols.NewReleases, stringResource(R.string.profile_version_news), stringResource(R.string.profile_version_news_sub), versionNews, onVersionNewsChange)
        }
    }
    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.history_clear_title),
            body = stringResource(R.string.history_clear_body),
            confirm = stringResource(R.string.action_delete),
            onConfirm = onClearHistory,
            onDismiss = { confirmClear = false },
        )
    }
}

/** "myoon-cadangan-2026-12-17.json" */
private fun backupFileName(): String =
    "myoon-cadangan-" + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date()) + ".json"

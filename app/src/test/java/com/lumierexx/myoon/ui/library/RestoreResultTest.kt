// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.library

import android.app.Application
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.R
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.data.track
import com.lumierexx.myoon.ui.theme.MyoonTheme
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast

/** What "Pulihkan data" and "Cadangkan data" say when they are done, on a small screen with the largest text. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w320dp-h480dp-xhdpi")
class RestoreResultTest {
    @get:Rule val rule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val file = Uri.parse("content://files/myoon-cadangan.json")
    private val library = LibraryViewModel(app)

    /** Two likes, two playlists (one is here already), a song played, and a song of a phone that is not this one. */
    private val backup = """
        {"format":"myoon-backup","version":1,"tracks":[{"id":"a","title":"A","artist":"x"},{"id":"b","title":"B","artist":"x"},
        {"id":"local:7","title":"Rekaman","artist":"x","durationMs":60000}],
        "liked":[{"trackId":"a","likedAt":1},{"trackId":"b","likedAt":2},{"trackId":"local:7","likedAt":3}],
        "playlists":[{"name":"Malam","createdAt":1,"tracks":["a"]},{"name":"Pagi","createdAt":1,"tracks":["b"]}],
        "history":[{"trackId":"a","playedAt":1,"playCount":1}]}
    """.trimIndent()

    private fun show() {
        // A dialog takes the size of its text from the phone's settings.
        RuntimeEnvironment.setFontScale(2f)
        rule.setContent { MyoonTheme { DataNoticeDialog(library) } }
    }

    private fun waitForTheResult() {
        repeat(500) { if (library.dataNotice.value == null) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(20) } }
        rule.waitForIdle()
    }

    private fun restore(content: String) {
        shadowOf(app.contentResolver).registerInputStream(file, content.byteInputStream())
        library.restoreFrom(file)
        waitForTheResult()
    }

    private fun words(): List<SemanticsNode> = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes()

    /** Each text is there in full, and can be brought into view as far as its last line. */
    private fun assertAllOfItCanBeRead(title: String, body: String) {
        rule.onNodeWithText(title).assertIsDisplayed()
        for (node in words()) {
            val laid = mutableListOf<TextLayoutResult>().also { node.config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()
            val text = node.config[SemanticsProperties.Text].joinToString()
            assertEquals("the largest text", 2f, laid.layoutInput.density.fontScale)
            val lines = 0 until laid.lineCount
            assertFalse("“$text” is cut", laid.didOverflowHeight || lines.any { laid.isLineEllipsized(it) || laid.getLineRight(it) > laid.size.width + 1 })
        }
        val page = rule.onNode(hasScrollAction())
        page.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 10_000f) }
        rule.waitForIdle()
        val window = page.fetchSemanticsNode().boundsInRoot
        val shown = rule.onNodeWithText(body).fetchSemanticsNode()
        val end = shown.positionInRoot.y + shown.size.height
        assertTrue("the text ends at $end, what is seen of it at ${window.bottom}", end <= window.bottom + 1)
        // The button stays below it, whole.
        val close = rule.onNodeWithText(app.getString(R.string.action_close)).assertIsDisplayed().fetchSemanticsNode()
        assertTrue(close.boundsInRoot.top >= window.bottom)
        assertEquals(close.size.height.toFloat(), close.boundsInRoot.height, 1f)
    }

    @Test
    fun aRestoreSaysAllItDidUntilItIsClosed() {
        runBlocking { app.appGraph.library.createPlaylistWith("Malam", listOf(track("a"))) }
        show()
        rule.onAllNodes(isDialog()).assertCountEquals(0)
        restore(backup)
        val body = app.getString(R.string.restore_done_body, 2, 1, 1, 1) + "\n\n" + app.getString(R.string.restore_device_skipped, 1)
        assertAllOfItCanBeRead(app.getString(R.string.restore_done), body)
        assertNull("nothing ends after two lines", ShadowToast.getLatestToast())

        // Only something to read: one button.
        rule.onAllNodes(hasClickAction()).assertCountEquals(1)
        rule.onNodeWithText(app.getString(R.string.action_close)).performClick()
        rule.waitForIdle()
        rule.onAllNodes(isDialog()).assertCountEquals(0)
        assertNull(library.dataNotice.value)
    }

    @Test
    fun aFileThatIsNoBackupSaysThatNothingChanged() {
        show()
        restore("foto liburan")
        assertAllOfItCanBeRead(app.getString(R.string.restore_failed), app.getString(R.string.restore_bad_file))
    }

    @Test
    fun aBackupSaysWhatIsInIt() {
        val written = ByteArrayOutputStream()
        runBlocking { app.appGraph.library.setLiked(track("a"), true) }
        shadowOf(app.contentResolver).registerOutputStream(file, written)
        show()
        library.backupTo(file)
        waitForTheResult()
        assertAllOfItCanBeRead(app.getString(R.string.backup_done), app.getString(R.string.backup_done_body, 1, 0, 0))
        assertTrue(written.size() > 0)
    }

    @Test
    fun aBackupThatCannotBeWrittenSaysSo() {
        shadowOf(app.contentResolver).registerOutputStreamSupplier(file) { throw IOException("full") }
        show()
        library.backupTo(file)
        waitForTheResult()
        assertAllOfItCanBeRead(app.getString(R.string.backup_failed), app.getString(R.string.backup_failed_body))
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.about

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The licence texts shipped in the APK stay identical to the repository's LICENSE and NOTICE. */
class LicenseAssetsTest {
    private val assets = File("src/main/assets")
    private val root = File("..")

    @Test
    fun bundledGplAndNoticeMatchRepository() {
        assertEquals(File(root, "LICENSE").readText(), File(assets, "licenses/GPL-3.0.txt").readText())
        assertEquals(File(root, "NOTICE").readText(), File(assets, "licenses/NOTICE.txt").readText())
    }

    @Test
    fun everyListedTextExists() {
        LicenseTexts.forEach { (_, path) -> assertTrue(path, File(assets, path).length() > 0) }
    }

    @Test
    fun noticeNamesEveryKyantLibrary() {
        val notice = File(root, "NOTICE").readText()
        assertTrue("Backdrop" in notice && "Shapes" in notice)
        assertTrue(Credits.any { "Backdrop" in it.first && "Shapes" in it.first })
    }
}

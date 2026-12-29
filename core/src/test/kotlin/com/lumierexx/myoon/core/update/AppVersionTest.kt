// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppVersionTest {
    private fun newest(installed: String, vararg tags: String) = AppVersion.newest(tags.toList(), AppVersion.of(installed)!!)?.toString()

    @Test
    fun trialVersionsComeBeforeTheFinishedOne() {
        val inOrder = listOf(
            "0.9.9", "1.0.0", "1.0.1", "1.1.0-beta", "1.1.0", "1.1.1-beta", "1.1.1-beta2", "1.1.1", "1.2.0-alpha2", "1.2.0-alpha16",
            "1.2.0-beta", "1.2.0-rc1", "1.2.0-rc2", "1.2.0", "1.10.0", "2.0.0",
        )
        assertEquals(inOrder, inOrder.shuffled().map { AppVersion.of(it)!! }.sorted().map { it.toString() })
        assertEquals("the tag of a release", AppVersion(1, 1, 0, AppVersion.Stage.Beta), AppVersion.of("v1.1.0-beta"))
    }

    @Test
    fun whatIsNoVersionIsNone() {
        val junk = listOf(
            "", "v", "latest", "1", "1.2", "1.2.3.4", "1.2.0-", "1.2.0-gamma", "1.2.0-alpha16-debug", "1.2.0-alpha16 ", " 1.2.0", "1.2.0\n", "vv1.2.0",
            "1.2.0-ALPHA", "-1.2.0", "99999.0.0", "1.2.0-alpha99999", "٩.٩.٩", "9.0.0 https://example.invalid", "1.2.0/../..", "9".repeat(100_000),
        )
        for (text in junk) assertNull(text.take(40), AppVersion.of(text))
    }

    @Test
    fun onlyWhatIsNewerIsNews() {
        assertEquals("1.2.0-beta", newest("1.1.1-beta", "v1.1.0-beta", "v1.2.0-beta", "v1.1.1-beta"))
        assertEquals("1.2.1-beta", newest("1.2.0-beta", "v1.2.1-beta", "v1.2.0-beta", "v1.1.1-beta"))
        assertNull(newest("1.2.0-alpha17", "v1.1.1-beta", "v1.1.0-beta"))
        assertNull("the same one", newest("1.1.1-beta", "v1.1.1-beta"))
        assertNull(newest("1.1.1-beta"))
        assertEquals("1.1.2", newest("1.1.1-beta", "nightly", "v1.1.2", "<b>v9.0.0</b>"))
    }

    @Test
    fun aFinishedVersionIsNotToldOfTrialOnes() {
        assertNull(newest("1.2.0", "v1.3.0-beta", "v1.2.0"))
        assertEquals("1.2.1", newest("1.2.0", "v1.3.0-beta", "v1.2.1", "v1.2.0"))
        assertEquals("a trial version is told of both", "1.3.0-beta", newest("1.2.0-beta", "v1.3.0-beta", "v1.2.1"))
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.theme

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Durations, icon sizes, radii, gaps and letters come from the theme, not from numbers in a screen. */
class MeasuresTest {
    private val screens = File("src/main/java/com/lumierexx/myoon/ui").walk()
        .filter { it.extension == "kt" && it.parentFile.name != "theme" }.toList()

    private fun loose(pattern: String, except: (String) -> Boolean = { false }): List<String> {
        val regex = Regex(pattern)
        return screens.flatMap { f ->
            f.readLines().withIndex().filter { (_, line) -> regex.containsMatchIn(line) && !line.startsWith("import") && !except(line) }.map { (i, line) -> "${f.name}:${i + 1} ${line.trim()}" }
        }
    }

    @Test
    fun thereAreScreensToLookAt() = assertTrue(screens.size > 40)

    @Test
    fun movements() {
        // What goes round for ever has a length of its own, and a press answers faster than anything.
        assertEquals(emptyList<String>(), loose("""\btween\(\s*[0-9(]""") { "infiniteRepeatable" in it })
        assertEquals(emptyList<String>(), loose("""\bspring\(""") { "pressedScale" in it })
    }

    @Test
    fun icons() {
        // Pemutar's and Lirik's own controls are larger, and an empty page has one of 40 dp.
        assertEquals(emptyList<String>(), loose("""iconSize = [0-9]+""") { "Symbols.PreviousRound" in it || "Symbols.NextRound" in it || "iconSize = 44.dp" in it })
        assertEquals(emptyList<String>(), loose("""\bIcon\(.*\.size\([0-9]+\.dp\)""") { ".size(40.dp)" in it })
    }

    @Test
    fun radiiGapsAndLetters() {
        assertEquals(emptyList<String>(), loose("""RoundedCornerShape\([0-9]"""))
        assertEquals(emptyList<String>(), loose("""(padding|spacedBy)\((?:\w+ = )?[1-9][0-9]*\.dp\)"""))
        assertEquals(emptyList<String>(), loose("""fontSize = [0-9]+|fontWeight = |FontWeight\."""))
    }
}

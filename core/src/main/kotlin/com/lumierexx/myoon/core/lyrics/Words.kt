// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.lyrics

import kotlin.math.abs

/**
 * One sung word, or a part of one, at [start] until [end] in the text of its line. [timeMs] is when it begins in
 * the song and [endMs] when it ends, where someone wrote that down. Neither is ever worked out from anything else.
 */
data class LyricWord(val timeMs: Long, val start: Int, val end: Int, val endMs: Long? = null)

/** The time of every word: whether it can be trusted, and how far the light has come. */
object WordTimes {
    /** This share of the lines must begin when the same line of the timed lyrics does, and as much of the text be the same. */
    const val SAME = 0.85

    /** Two times of the same moment. */
    private const val NEAR_MS = 500L

    /** Nobody sings more letters in a second: such words were not timed one by one. */
    private const val MAX_LETTERS_A_SECOND = 30

    /** How long the light takes for a word whose end is not known. */
    const val SWEEP_MS = 320L

    /** Whether [words] can be the times of [text], which begins at [timeMs]. */
    fun plausible(timeMs: Long, text: String, words: List<LyricWord>): Boolean {
        val first = words.firstOrNull() ?: return false
        if (abs(first.timeMs - timeMs) > NEAR_MS) return false
        var end = 0
        for ((i, w) in words.withIndex()) {
            if (w.start < end || w.end <= w.start || w.end > text.length) return false
            if (i > 0 && w.timeMs < words[i - 1].timeMs) return false
            if (w.endMs != null && w.endMs < w.timeMs) return false
            end = w.end
        }
        val letters = text.substring(first.start, words.last().start).count(Char::isLetterOrDigit)
        return words.size < 3 || letters * 1_000L <= (words.last().timeMs - first.timeMs) * MAX_LETTERS_A_SECOND
    }

    /**
     * How well [sung], with its times for words, goes with [timed], the timed lyrics it came with: the share of
     * lines that begin at the same moment, or null when that or the text is too different to use it.
     */
    fun fit(sung: List<LyricLine>, timed: List<LyricLine>): Double? {
        val lines = timed.filter { it.text.any(Char::isLetterOrDigit) }
        val own = sung.filter { it.text.any(Char::isLetterOrDigit) }
        val starts = own.filter { it.words.isNotEmpty() }.map { it.words.first().timeMs }.sorted()
        if (lines.isEmpty() || starts.isEmpty() || starts.size < own.size * SAME) return null
        val fit = lines.count { l -> near(starts, l.timeMs) }.toDouble() / lines.size
        return fit.takeIf { it >= SAME && alike(own, lines) >= SAME }
    }

    private fun near(sorted: List<Long>, ms: Long): Boolean {
        val i = sorted.binarySearch(ms)
        if (i >= 0) return true
        val after = -i - 1
        return (after < sorted.size && sorted[after] - ms <= NEAR_MS) || (after > 0 && ms - sorted[after - 1] <= NEAR_MS)
    }

    /** The share of letter pairs both have: 0.9 and more for two spellings of one song, under 0.7 for two songs. */
    private fun alike(a: List<LyricLine>, b: List<LyricLine>): Double {
        fun pairs(lines: List<LyricLine>): Map<String, Int> =
            lines.joinToString("") { it.text }.lowercase().filter(Char::isLetterOrDigit).windowedSequence(2).groupingBy { it }.eachCount()
        val one = pairs(a)
        val other = pairs(b)
        val most = maxOf(one.values.sum(), other.values.sum())
        return if (most == 0) 0.0 else one.entries.sumOf { (pair, n) -> minOf(n, other[pair] ?: 0) }.toDouble() / most
    }

    /** The word of [line] the light has reached at [positionMs], or -1 before the first. */
    fun at(line: LyricLine, positionMs: Long): Int = line.words.indexOfLast { it.timeMs <= positionMs }

    /**
     * How much of word [i] is lit at [positionMs], 0..1. A word whose end is known takes as long as it is sung.
     * For any other, only its beginning is certain: it lights up at once, before the next one begins.
     */
    fun lit(line: LyricLine, i: Int, positionMs: Long): Float {
        val w = line.words[i]
        val next = line.words.getOrNull(i + 1)?.timeMs ?: Long.MAX_VALUE
        val end = w.endMs ?: minOf(next, w.timeMs + SWEEP_MS)
        return if (positionMs >= end) 1f else ((positionMs - w.timeMs).toFloat() / (end - w.timeMs)).coerceIn(0f, 1f)
    }
}

/**
 * The part of an LRCLIB record that has the time of every word ("lyricsfile"). It is YAML, of which this reads
 * just the shape LRCLIB writes. Anything else in it means it is not understood, and then there are no words.
 */
object WordFile {
    /** Real ones stay under 30,000 characters. */
    private const val MAX_SIZE = 100_000
    private const val MAX_TIME_MS = 24 * 60 * 60 * 1_000L

    private class Line(val text: String) {
        var startMs: Long? = null
        val words = ArrayList<Word>()
    }

    private class Word(val text: String) {
        var startMs: Long? = null
        var endMs: Long? = null
    }

    /** Lines whose words cannot be right come without them; empty when nothing here can be read. */
    fun parse(file: String): List<LyricLine> {
        if (file.length > MAX_SIZE) return emptyList()
        return lines(file)?.mapNotNull(::line)?.sortedBy { it.timeMs }.orEmpty()
    }

    private fun lines(file: String): List<Line>? {
        val out = ArrayList<Line>()
        var inside = false
        for (raw in file.lineSequence()) {
            val row = raw.trimEnd('\r')
            if (!inside) {
                inside = row == "lines:"
                continue
            }
            if (row.isBlank()) continue
            // The next part of the file.
            if (row[0] != ' ' && row[0] != '-') break
            val at = PREFIXES.firstOrNull { row.startsWith(it) } ?: return null
            val colon = row.indexOf(':', at.length)
            if (colon < 0) return null
            val key = row.substring(at.length, colon)
            if (key.isEmpty() || !key.all { it in 'a'..'z' || it == '_' }) return null
            val value = row.substring(colon + 1).removePrefix(" ")
            when (at) {
                LINE -> if (key == "text") out += Line(scalar(value) ?: return null) else return null
                WORD -> if (key == "text") (out.lastOrNull() ?: return null).words += Word(scalar(value) ?: return null) else return null
                IN_WORD -> {
                    val word = out.lastOrNull()?.words?.lastOrNull() ?: return null
                    when (key) {
                        "start_ms" -> word.startMs = time(value) ?: return null
                        "end_ms" -> word.endMs = time(value) ?: return null
                    }
                }
                IN_LINE -> {
                    val line = out.lastOrNull() ?: return null
                    if (key == "start_ms") line.startMs = time(value) ?: return null
                }
            }
        }
        return out
    }

    private fun line(l: Line): LyricLine? {
        val start = l.startMs ?: return null
        val text = StringBuilder()
        val words = ArrayList<LyricWord>()
        for (w in l.words) {
            val at = w.startMs ?: return LyricLine(start, l.text.trim())
            text.appendWord(w.text)?.let { words += LyricWord(at, it.first, it.last + 1, w.endMs) }
        }
        val sung = text.trimEnd().toString()
        fun letters(s: String) = s.filter(Char::isLetterOrDigit)
        val good = letters(sung) == letters(l.text) && WordTimes.plausible(start, sung, words)
        // The light must not come before its line does.
        return if (good) LyricLine(minOf(start, words.first().timeMs), sung, words) else LyricLine(start, l.text.trim())
    }

    private fun time(value: String): Long? = value.toLongOrNull()?.takeIf { it in 0..MAX_TIME_MS }

    /** A YAML value on one line: as it is, or in quotes. */
    private fun scalar(value: String): String? = when {
        value.startsWith('\'') -> if (value.length >= 2 && value.endsWith('\'')) value.substring(1, value.length - 1).replace("''", "'") else null
        value.startsWith('"') -> if (value.length >= 2 && value.endsWith('"')) unescape(value.substring(1, value.length - 1)) else null
        // Longer texts have forms of their own.
        value.startsWith('|') || value.startsWith('>') -> null
        else -> value
    }

    private fun unescape(s: String): String? {
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i++]
            if (c != '\\') {
                out.append(c)
                continue
            }
            when (val sign = s.getOrNull(i++)) {
                '"', '\\', '/' -> out.append(sign)
                't', 'n', 'r', '_' -> out.append(' ')
                'x', 'u' -> {
                    val digits = if (sign == 'x') 2 else 4
                    if (i + digits > s.length) return null
                    out.append((s.substring(i, i + digits).toIntOrNull(16) ?: return null).toChar())
                    i += digits
                }
                else -> return null
            }
        }
        return out.toString()
    }

    private const val LINE = "- "
    private const val WORD = "  - "
    private const val IN_WORD = "    "
    private const val IN_LINE = "  "

    /** The longer ones first. */
    private val PREFIXES = listOf(IN_WORD, WORD, IN_LINE, LINE)
}

/** Puts [part] at the end, with one space at most between words. Where the word itself is, or null when there is none. */
internal fun StringBuilder.appendWord(part: String): IntRange? {
    val from = part.indexOfFirst { !it.isWhitespace() }
    if (from != 0 && part.isNotEmpty() && isNotEmpty() && !last().isWhitespace()) append(' ')
    if (from < 0) return null
    val word = part.trim()
    val start = length
    append(word)
    if (part.last().isWhitespace()) append(' ')
    return start until start + word.length
}

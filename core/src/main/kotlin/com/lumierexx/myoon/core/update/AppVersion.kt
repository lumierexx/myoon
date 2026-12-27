// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.update

/**
 * A version of Myōon, such as 1.2.0 or 1.2.0-alpha17. The trial versions come before the one they lead to:
 * alpha, beta, candidate, finished.
 */
data class AppVersion(val major: Int, val minor: Int, val patch: Int, val stage: Stage = Stage.Final, val step: Int = 0) : Comparable<AppVersion> {
    enum class Stage { Alpha, Beta, Rc, Final }

    override fun compareTo(other: AppVersion): Int =
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch }, { it.stage }, { it.step })

    /** Put together from the numbers, so it is never more than a version. */
    override fun toString(): String {
        val trial = if (stage == Stage.Final) "" else "-" + stage.name.lowercase() + if (step > 0) "$step" else ""
        return "$major.$minor.$patch$trial"
    }

    companion object {
        private val FORM = Regex("v?([0-9]{1,4})\\.([0-9]{1,4})\\.([0-9]{1,4})(?:-(alpha|beta|rc)([0-9]{1,4})?)?")

        /** Reads "1.2.0-alpha17" and the tags of releases ("v1.1.0-beta"); null for anything else. */
        fun of(text: String): AppVersion? {
            val (major, minor, patch, stage, step) = FORM.matchEntire(text)?.destructured ?: return null
            return AppVersion(
                major.toInt(), minor.toInt(), patch.toInt(),
                Stage.entries.firstOrNull { it.name.lowercase() == stage } ?: Stage.Final,
                step.toIntOrNull() ?: 0,
            )
        }

        /** The newest of [tags] that is newer than [installed]. A finished version is not told of trial ones. */
        fun newest(tags: List<String>, installed: AppVersion): AppVersion? = tags.mapNotNull(::of)
            .filter { it > installed && (it.stage == Stage.Final || installed.stage != Stage.Final) }
            .maxOrNull()
    }
}

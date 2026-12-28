// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.components.SectionHeading

private fun figtree(weight: Int) = Font(
    R.font.figtree,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** Figtree variable font (OFL), see NOTICE. */
val Figtree = FontFamily(figtree(400), figtree(500), figtree(600), figtree(700), figtree(800))

private fun style(size: Int, line: Int, weight: Int, tracking: Double) = TextStyle(
    fontFamily = Figtree,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = FontWeight(weight),
    // Design letter spacing is in px at 1x; sp keeps it proportional to font scale.
    letterSpacing = tracking.sp,
)

/** Type tokens. All in sp so they follow the system font size. */
object MyoonType {
    val PageHeading = style(34, 38, 700, -1.0)
    /** Song title on a full-width cover. */
    val HeroTitle = style(32, 36, 700, -1.0)
    val LyricActive = style(32, 40, 700, -0.6)
    /** Song title of Pemutar: the lyrics below it are larger. */
    val PlayerTitle = style(22, 28, 700, -0.4)
    val PlayerArtist = style(15, 20, 500, 0.0)
    /** The time while Pemutar's seek bar is dragged. */
    val ScrubTime = style(56, 56, 700, -1.5).copy(fontFeatureSettings = "tnum")
    /**
     * The sung lines in Pemutar. Line height in em: they stand in a place of fixed
     * height, and with a large system text size Android grows sp line heights less than the
     * letters, which would cut them.
     */
    val LyricLineLarge = style(30, 36, 700, -0.6).copy(lineHeight = 1.2.em, letterSpacing = (-0.02).em)
    val LyricLine = LyricLineLarge.copy(fontSize = 26.sp)
    val LyricLineSmall = LyricLineLarge.copy(fontSize = 22.sp)
    /** The sung line in Panggung; its size follows the room there is. Rows are as high as their largest word needs. */
    val StageLine = style(42, 0, 800, 0.0).copy(lineHeight = TextUnit.Unspecified, letterSpacing = (-0.02).em)
    val StageNext = style(20, 26, 600, -0.1).copy(lineHeight = 1.25.em)
    val StageArtist = style(18, 24, 400, 0.0)
    val StageTitle = style(15, 19, 600, -0.1)
    val SectionHeading = style(22, 28, 700, -0.5)
    val TitleLg = style(18, 24, 600, -0.1)
    val SongTitle = style(16, 21, 600, -0.1)
    val BodyMd = style(14, 20, 400, 0.0)
    val ArtistName = style(13, 18, 400, 0.0)
    val LabelMd = style(12, 16, 500, 0.1)
    /** Names under the dock's icons. */
    val TabLabel = style(13, 16, 600, 0.1)
    val MetaSm = style(11, 14, 500, 0.2)

    /** Durations use tabular figures. */
    val MetaSmTabular = MetaSm.copy(fontFeatureSettings = "tnum")
    val PlayerTime = LabelMd.copy(fontFeatureSettings = "tnum")
}

internal val MyoonMaterialTypography = Typography().let { t ->
    Typography(
        displayLarge = t.displayLarge.copy(fontFamily = Figtree),
        displayMedium = t.displayMedium.copy(fontFamily = Figtree),
        displaySmall = t.displaySmall.copy(fontFamily = Figtree),
        headlineLarge = MyoonType.PageHeading,
        headlineMedium = t.headlineMedium.copy(fontFamily = Figtree),
        headlineSmall = t.headlineSmall.copy(fontFamily = Figtree),
        titleLarge = MyoonType.SectionHeading,
        titleMedium = MyoonType.TitleLg,
        titleSmall = MyoonType.SongTitle,
        bodyLarge = MyoonType.BodyMd,
        bodyMedium = MyoonType.BodyMd,
        bodySmall = MyoonType.ArtistName,
        labelLarge = MyoonType.LabelMd,
        labelMedium = MyoonType.LabelMd,
        labelSmall = MyoonType.MetaSm,
    )
}

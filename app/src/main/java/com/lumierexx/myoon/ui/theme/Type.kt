// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.lumierexx.myoon.R

private fun figtree(weight: Int) = Font(
    R.font.figtree,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** Figtree variable font (OFL), see NOTICE. */
val Figtree = FontFamily(figtree(400), figtree(500), figtree(600), figtree(700))

private fun style(size: Int, line: Int, weight: Int, tracking: Double) = TextStyle(
    fontFamily = Figtree,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = FontWeight(weight),
    // Design letter spacing is in px at 1x; sp keeps it proportional to font scale.
    letterSpacing = tracking.sp,
)

/** Type tokens of the final design. All in sp so they follow the system font size. */
object MyoonType {
    val PageHeading = style(30, 36, 600, -0.4)
    val LyricActive = style(28, 36, 600, -0.3)
    /** Song title of Pemutar. */
    val PlayerTitle = style(28, 34, 700, -0.7)
    val SectionHeading = style(20, 26, 600, -0.2)
    val TitleLg = style(18, 24, 600, -0.1)
    val SongTitle = style(15, 20, 500, 0.0)
    val BodyMd = style(14, 20, 400, 0.0)
    val ArtistName = style(13, 18, 400, 0.0)
    val LabelMd = style(12, 16, 500, 0.1)
    val MetaSm = style(11, 14, 500, 0.2)

    /** Durations use tabular figures. */
    val MetaSmTabular = MetaSm.copy(fontFeatureSettings = "tnum")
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

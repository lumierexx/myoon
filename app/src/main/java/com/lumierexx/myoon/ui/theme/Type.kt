// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.lumierexx.myoon.R

private fun figtree(weight: Int) = Font(
    R.font.figtree,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** Figtree variable font (OFL), see NOTICE. */
val Figtree = FontFamily(figtree(400), figtree(500), figtree(600), figtree(700))

private val tight = (-0.02).em

/** Type scale from DESIGN.md. All sizes in sp so they follow the system font size. */
object MyoonType {
    val ScreenTitle = TextStyle(fontFamily = Figtree, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = tight)
    val Lyrics = TextStyle(fontFamily = Figtree, fontSize = 29.sp, lineHeight = 33.sp, fontWeight = FontWeight.Bold, letterSpacing = tight)
    val SectionTitle = TextStyle(fontFamily = Figtree, fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = tight)
    val ListTitle = TextStyle(fontFamily = Figtree, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
    val DockTitle = TextStyle(fontFamily = Figtree, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
    val ListArtist = TextStyle(fontFamily = Figtree, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Normal)
    val Small = TextStyle(fontFamily = Figtree, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal)
    val MenuLabel = TextStyle(fontFamily = Figtree, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    val MenuLabelActive = MenuLabel.copy(fontWeight = FontWeight.SemiBold)
    val Body = TextStyle(fontFamily = Figtree, fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.Normal)
    val Button = TextStyle(fontFamily = Figtree, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
}

internal val MyoonMaterialTypography = Typography().let { t ->
    Typography(
        displayLarge = t.displayLarge.copy(fontFamily = Figtree),
        displayMedium = t.displayMedium.copy(fontFamily = Figtree),
        displaySmall = t.displaySmall.copy(fontFamily = Figtree),
        headlineLarge = MyoonType.ScreenTitle,
        headlineMedium = t.headlineMedium.copy(fontFamily = Figtree),
        headlineSmall = t.headlineSmall.copy(fontFamily = Figtree),
        titleLarge = MyoonType.SectionTitle,
        titleMedium = MyoonType.ListTitle,
        titleSmall = t.titleSmall.copy(fontFamily = Figtree),
        bodyLarge = MyoonType.Body,
        bodyMedium = MyoonType.ListArtist,
        bodySmall = MyoonType.Small,
        labelLarge = MyoonType.Button,
        labelMedium = MyoonType.MenuLabel,
        labelSmall = t.labelSmall.copy(fontFamily = Figtree),
    )
}

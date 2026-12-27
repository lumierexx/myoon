// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Colour tokens. Three surface steps only (page, card, active element) and white controls;
 * every other colour comes from the cover of the song that is playing.
 */
object MyoonColors {
    val Surface = Color(0xFF080809)
    val SurfaceSecondary = Color(0xFF141416)
    val SurfaceElevated = Color(0xFF242427)

    /**
     * The same two steps for things lying on a page: on [Surface] they come out as
     * [SurfaceSecondary] and [SurfaceElevated], and where the cover's light falls they let it
     * through, so a card is never darker than what is around it. Sheets and dialogs stay solid.
     */
    val Card = Color.White.copy(alpha = 0.05f)
    val Active = Color.White.copy(alpha = 0.115f)
    val Primary = Color(0xFFEDEEF1)

    /** Stand-in light for grey covers and songs without one; also the cast in the glass. */
    val Silver = Color(0xFFBFC3C9)
    val OnPrimary = Color(0xFF080809)
    val TextPrimary = Color(0xFFF4F4F5)
    val TextSecondary = Color(0xFFA6A6AD)
    val TextTertiary = Color(0xFF68686E)
    val Outline = Color(0xFF1F1F23)
    val OutlineGlass = Color(0xFF2E2E33)
    val Error = Color(0xFFFFB4AB)
    val OnError = Color(0xFF690005)
}

/** Spacing scale (4/8 rhythm). */
object Space {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val page = 20.dp
    val xl = 24.dp
    val x2l = 32.dp
    val x3l = 48.dp
}

/** Icons: beside text or inside a row, and buttons that stand by themselves. Pemutar's own controls are larger. */
object IconSize {
    val inline = 20.dp
    val button = 24.dp
}

/** Corner radii: one for covers, one for cards. Buttons and chips are pills. */
object Radius {
    /** Press highlight of rows and text lines, never a visible surface. */
    val sm = 8.dp
    val cover = 12.dp
    val card = 24.dp
    /** A capsule of 56 dp that keeps its shape when large text makes it higher. */
    val capsule = 28.dp
}

private val MyoonScheme = darkColorScheme(
    primary = MyoonColors.Primary,
    onPrimary = MyoonColors.OnPrimary,
    primaryContainer = MyoonColors.SurfaceElevated,
    onPrimaryContainer = MyoonColors.TextPrimary,
    secondary = MyoonColors.Primary,
    onSecondary = MyoonColors.OnPrimary,
    background = MyoonColors.Surface,
    onBackground = MyoonColors.TextPrimary,
    surface = MyoonColors.Surface,
    onSurface = MyoonColors.TextPrimary,
    surfaceVariant = MyoonColors.SurfaceSecondary,
    onSurfaceVariant = MyoonColors.TextSecondary,
    surfaceContainerLowest = MyoonColors.Surface,
    surfaceContainerLow = MyoonColors.SurfaceSecondary,
    surfaceContainer = MyoonColors.SurfaceSecondary,
    surfaceContainerHigh = MyoonColors.SurfaceSecondary,
    surfaceContainerHighest = MyoonColors.SurfaceElevated,
    outline = MyoonColors.Outline,
    outlineVariant = MyoonColors.Outline,
    error = MyoonColors.Error,
    onError = MyoonColors.OnError,
    errorContainer = MyoonColors.SurfaceElevated,
    onErrorContainer = MyoonColors.TextPrimary,
)

/** Always dark; Material You dynamic color is intentionally not used. */
@Composable
fun MyoonTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = MyoonScheme, typography = MyoonMaterialTypography, content = content)
}

// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * "Obsidian & Silver Glass" tokens from the final Myōon design. Chrome stays
 * monochrome; colour only comes from artwork.
 */
object MyoonColors {
    val Surface = Color(0xFF080809)
    val SurfaceSecondary = Color(0xFF121214)
    val SurfaceElevated = Color(0xFF242427)
    val Primary = Color(0xFFBFC3C9)
    val OnPrimary = Color(0xFF080809)
    val TextPrimary = Color(0xFFF4F4F5)
    val TextSecondary = Color(0xFF99999F)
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

/** Corner radii. */
object Radius {
    val xs = 4.dp
    val sm = 8.dp
    val default = 12.dp
    val md = 14.dp
    val lg = 16.dp
    val xl = 20.dp
    val x2l = 24.dp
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

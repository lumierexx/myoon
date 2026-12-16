// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Color tokens from docs/myoon-desain/DESIGN.md. Colour only comes from artwork. */
object MyoonColors {
    val Background = Color(0xFF0B0B0C)
    val BackgroundLyrics = Color(0xFF161617)
    val Surface = Color(0xFF1A1A1C)
    val SurfaceHigh = Color(0xFF1F1F21)
    val SurfaceHighest = Color(0xFF242427)
    val OnBackground = Color(0xFFF4F4F3)
    val OnBackgroundMuted = Color(0xFFA8A8AB)
    val Accent = Color(0xFFDCDDE0)
    val OnAccent = Color(0xFF0B0B0C)
    val Outline = Color.White.copy(alpha = 0.13f)
    val Track = Color.White.copy(alpha = 0.24f)
    val Glass = Color(0xFF262629)
    val GlassTranslucent = Glass.copy(alpha = 0.74f)
}

private val MyoonScheme = darkColorScheme(
    primary = MyoonColors.Accent,
    onPrimary = MyoonColors.OnAccent,
    primaryContainer = MyoonColors.SurfaceHighest,
    onPrimaryContainer = MyoonColors.OnBackground,
    secondary = MyoonColors.Accent,
    onSecondary = MyoonColors.OnAccent,
    background = MyoonColors.Background,
    onBackground = MyoonColors.OnBackground,
    surface = MyoonColors.Background,
    onSurface = MyoonColors.OnBackground,
    surfaceVariant = MyoonColors.SurfaceHigh,
    onSurfaceVariant = MyoonColors.OnBackgroundMuted,
    surfaceContainerLowest = MyoonColors.Background,
    surfaceContainerLow = MyoonColors.Surface,
    surfaceContainer = MyoonColors.Surface,
    surfaceContainerHigh = MyoonColors.SurfaceHigh,
    surfaceContainerHighest = MyoonColors.SurfaceHighest,
    outline = MyoonColors.Outline,
    outlineVariant = MyoonColors.Outline,
    error = MyoonColors.OnBackground,
    onError = MyoonColors.OnAccent,
    errorContainer = MyoonColors.SurfaceHighest,
    onErrorContainer = MyoonColors.OnBackground,
)

/** Always dark; Material You dynamic color is intentionally not used. */
@Composable
fun MyoonTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = MyoonScheme, typography = MyoonMaterialTypography, content = content)
}

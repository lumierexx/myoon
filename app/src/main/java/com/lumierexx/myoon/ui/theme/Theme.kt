// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val MyoonDark = darkColorScheme(
    primary = Color(0xFFF2A65A),
    onPrimary = Color(0xFF2A1700),
    primaryContainer = Color(0xFF4A3018),
    onPrimaryContainer = Color(0xFFFFDDBB),
    secondary = Color(0xFFB7A8E0),
    onSecondary = Color(0xFF221845),
    background = Color(0xFF0F0E14),
    onBackground = Color(0xFFEDE6F2),
    surface = Color(0xFF15131C),
    onSurface = Color(0xFFEDE6F2),
    surfaceVariant = Color(0xFF26222F),
    onSurfaceVariant = Color(0xFFC6BED1),
    surfaceContainer = Color(0xFF1B1823),
    surfaceContainerHigh = Color(0xFF221E2B),
    outline = Color(0xFF6F6779),
)

@Composable
fun MyoonTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = MyoonDark, content = content)
}

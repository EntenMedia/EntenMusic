/*
 * EntenMusic
 * Copyright (C) 2026 EntenMusic contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package de.entenmusic.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Dark background with blue, gold and orange accents, see docs/ARCHITECTURE.md. */
object EntenColors {
    val Background = Color(0xFF0B1020)
    val Surface = Color(0xFF141B30)
    val SurfaceVariant = Color(0xFF1E2744)
    val Blue = Color(0xFF4C8DFF)
    val Gold = Color(0xFFF5B82E)
    val Orange = Color(0xFFFF8A3D)
    val OnDark = Color(0xFFEAF0FF)
    val OnDarkMuted = Color(0xFFA7B3D1)
    val Error = Color(0xFFFF6B6B)
}

private val EntenDarkColors = darkColorScheme(
    primary = EntenColors.Blue,
    onPrimary = Color(0xFF00102E),
    secondary = EntenColors.Gold,
    onSecondary = Color(0xFF261A00),
    tertiary = EntenColors.Orange,
    onTertiary = Color(0xFF2B1000),
    background = EntenColors.Background,
    onBackground = EntenColors.OnDark,
    surface = EntenColors.Surface,
    onSurface = EntenColors.OnDark,
    surfaceVariant = EntenColors.SurfaceVariant,
    onSurfaceVariant = EntenColors.OnDarkMuted,
    error = EntenColors.Error,
)

private val EntenOledColors = EntenDarkColors.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF0A0A0A),
    surfaceVariant = Color(0xFF16161A),
)

private val EntenNeonColors = darkColorScheme(
    primary = Color(0xFFC6FF3D),
    onPrimary = Color(0xFF0B0D10),
    secondary = Color(0xFFC6FF3D),
    onSecondary = Color(0xFF0B0D10),
    tertiary = Color(0xFF7DF9FF),
    onTertiary = Color(0xFF00282B),
    background = Color(0xFF0B0D10),
    onBackground = Color(0xFFF2F5F7),
    surface = Color(0xFF161A20),
    onSurface = Color(0xFFF2F5F7),
    surfaceVariant = Color(0xFF1F252D),
    onSurfaceVariant = Color(0xFF8C98A4),
    outline = Color(0xFF2A313A),
    error = EntenColors.Error,
)

private val EntenLightColors = lightColorScheme(
    primary = Color(0xFF1F5FD0),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF8A5A00),
    onSecondary = Color(0xFFFFFFFF),
    tertiary = Color(0xFFB85300),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF7F9FF),
    onBackground = Color(0xFF111729),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111729),
    surfaceVariant = Color(0xFFE3E8F6),
    onSurfaceVariant = Color(0xFF454C63),
    error = Color(0xFFB3261E),
)

/** The look of the app, dark with the duck's colours unless another [choice] is made. */
@Composable
fun EntenTheme(
    choice: ThemeChoice = ThemeChoice.DEFAULT,
    font: AppFont = AppFont.SYSTEM,
    contrast: ContrastLevel = ContrastLevel.STANDARD,
    content: @Composable () -> Unit,
) {
    val colors = when (choice) {
        ThemeChoice.DARK -> EntenDarkColors
        ThemeChoice.OLED -> EntenOledColors
        ThemeChoice.NEON -> EntenNeonColors
        ThemeChoice.LIGHT -> EntenLightColors
    }.withContrast(contrast, choice.isLight)
    val typography = if (font == AppFont.SYSTEM) Typography() else Typography().withFont(font.family)
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}

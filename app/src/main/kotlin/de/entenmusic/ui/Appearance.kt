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

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import de.entenmusic.R
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The typefaces to choose from: the system's own and six that are part of the app (Inter, Space
 * Grotesk, Poppins, Nunito, JetBrains Mono, Caveat; all under the SIL Open Font License, see NOTICE.md).
 * Nothing is loaded from the internet. The family is built on first use, so the list can be read
 * in unit tests without Android resources.
 */
enum class AppFont(private val make: () -> FontFamily) {
    SYSTEM({ FontFamily.Default }),
    INTER({ variable(R.font.inter) }),
    SPACE_GROTESK({ variable(R.font.spacegrotesk) }),
    POPPINS({
        FontFamily(
            Font(R.font.poppins_regular, FontWeight.Normal),
            Font(R.font.poppins_medium, FontWeight.Medium),
            Font(R.font.poppins_semibold, FontWeight.SemiBold),
            Font(R.font.poppins_bold, FontWeight.Bold),
        )
    }),
    NUNITO({ variable(R.font.nunito) }),
    JETBRAINS_MONO({ variable(R.font.jetbrainsmono) }),
    CAVEAT({ variable(R.font.caveat) });

    val family: FontFamily by lazy(make)

    companion object {
        /** The font saved as [name], the system's for a name that isn't one (also the old ones of earlier versions). */
        fun fromName(name: String?): AppFont = entries.firstOrNull { it.name == name } ?: SYSTEM

        /** One variable font file used at the four weights the app's text styles ask for. */
        private fun variable(res: Int): FontFamily = FontFamily(
            listOf(400, 500, 600, 700).map {
                Font(res, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
            },
        )
    }
}

/** How strongly the text and the lines stand out from the background. */
enum class ContrastLevel(val amount: Float) {
    STANDARD(0f),
    MEDIUM(0.45f),
    HIGH(0.9f);

    companion object {
        fun fromName(name: String?): ContrastLevel = entries.firstOrNull { it.name == name } ?: STANDARD
    }
}

/** `true` when the section buttons show their icon without the name. */
val LocalIconOnly = staticCompositionLocalOf { false }

/**
 * [this] with more contrast: the grey texts and the lines move towards the main text colour, and
 * the main text and the accent towards white or black, so the higher levels read well in sunlight.
 */
fun ColorScheme.withContrast(level: ContrastLevel, light: Boolean): ColorScheme {
    if (level == ContrastLevel.STANDARD) return this
    val a = level.amount
    val extreme = if (light) Color.Black else Color.White
    return copy(
        onSurfaceVariant = lerp(onSurfaceVariant, onSurface, a),
        outline = lerp(outline, onSurface, a * 0.8f),
        outlineVariant = lerp(outlineVariant, onSurface, a * 0.6f),
        onSurface = lerp(onSurface, extreme, a * 0.5f),
        onBackground = lerp(onBackground, extreme, a * 0.5f),
        secondary = lerp(secondary, extreme, a * 0.3f),
        primary = lerp(primary, extreme, a * 0.2f),
    )
}

/** The text styles of Material with [family] as the typeface. */
fun Typography.withFont(family: FontFamily): Typography = Typography(
    displayLarge = displayLarge.copy(fontFamily = family),
    displayMedium = displayMedium.copy(fontFamily = family),
    displaySmall = displaySmall.copy(fontFamily = family),
    headlineLarge = headlineLarge.copy(fontFamily = family),
    headlineMedium = headlineMedium.copy(fontFamily = family),
    headlineSmall = headlineSmall.copy(fontFamily = family),
    titleLarge = titleLarge.copy(fontFamily = family),
    titleMedium = titleMedium.copy(fontFamily = family),
    titleSmall = titleSmall.copy(fontFamily = family),
    bodyLarge = bodyLarge.copy(fontFamily = family),
    bodyMedium = bodyMedium.copy(fontFamily = family),
    bodySmall = bodySmall.copy(fontFamily = family),
    labelLarge = labelLarge.copy(fontFamily = family),
    labelMedium = labelMedium.copy(fontFamily = family),
    labelSmall = labelSmall.copy(fontFamily = family),
)

/** The look the person chose besides the theme, kept for the whole device. */
class AppearanceSettings(context: Context) {

    private val store = context.applicationContext.getSharedPreferences("appearance", Context.MODE_PRIVATE)

    private val _font = MutableStateFlow(AppFont.fromName(store.getString("font", null)))
    val font: StateFlow<AppFont> = _font.asStateFlow()

    private val _contrast = MutableStateFlow(ContrastLevel.fromName(store.getString("contrast", null)))
    val contrast: StateFlow<ContrastLevel> = _contrast.asStateFlow()

    private val _iconOnly = MutableStateFlow(store.getBoolean("icon_only", false))
    val iconOnly: StateFlow<Boolean> = _iconOnly.asStateFlow()

    fun setFont(value: AppFont) {
        _font.value = value
        store.edit { putString("font", value.name) }
    }

    fun setContrast(value: ContrastLevel) {
        _contrast.value = value
        store.edit { putString("contrast", value.name) }
    }

    fun setIconOnly(value: Boolean) {
        _iconOnly.value = value
        store.edit { putBoolean("icon_only", value) }
    }
}

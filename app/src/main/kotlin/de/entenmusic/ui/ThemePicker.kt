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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.entenmusic.R
import de.entenmusic.playback.PlayerStyleSettings
import de.entenmusic.playback.ProgressStyle
import org.koin.compose.koinInject

/** The choice of the theme, in the settings and on the profile screen. */
@Composable
fun ThemePicker() {
    val themes = koinInject<ThemeSettings>()
    val appearance = koinInject<AppearanceSettings>()
    val playerStyle = koinInject<PlayerStyleSettings>()
    val theme by themes.choice.collectAsStateWithLifecycle(ThemeChoice.DEFAULT)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ThemeChoice.entries.forEach { choice ->
            val label = stringResource(
                when (choice) {
                    ThemeChoice.DARK -> R.string.theme_dark
                    ThemeChoice.OLED -> R.string.theme_oled
                    ThemeChoice.LIGHT -> R.string.theme_light
                    ThemeChoice.NEON -> R.string.theme_neon
                }
            )
            if (choice == theme) Button(onClick = {}) { Text(label) }
            else OutlinedButton(onClick = {
                themes.set(choice)
                // Nacht-Neon is a whole look: its typeface and the player's bars come with it
                if (choice == ThemeChoice.NEON) {
                    appearance.setFont(AppFont.SPACE_GROTESK)
                    playerStyle.update { it.copy(progress = ProgressStyle.BARS, blurredBackground = false) }
                }
            }) { Text(label) }
        }
    }
}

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

/** The themes to choose from. [DARK] is the app's own look and the default. */
enum class ThemeChoice(val isLight: Boolean) {
    /** Dark blue with gold and orange accents. */
    DARK(false),

    /** Black background, which switches the pixels off on an OLED screen. */
    OLED(false),

    LIGHT(true),

    /** Almost black with one neon green accent; the player gets bars as progress and a plain background. */
    NEON(false);

    companion object {
        val DEFAULT = DARK

        /** The theme saved as [name], the default for a name that isn't one. */
        fun fromName(name: String?): ThemeChoice = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

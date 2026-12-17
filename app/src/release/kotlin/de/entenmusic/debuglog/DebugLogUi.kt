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
package de.entenmusic.debuglog

import androidx.compose.runtime.Composable
import androidx.media3.common.Player

/** Release build: no log screen, the button to download it and the player's log listener do nothing. */
@Suppress("UNUSED_PARAMETER", "unused")
@Composable
fun DebugLogScreen(onBack: () -> Unit) = Unit

@Composable
fun DebugLogDownloadButton() = Unit

internal class DebugPlayerListener : Player.Listener

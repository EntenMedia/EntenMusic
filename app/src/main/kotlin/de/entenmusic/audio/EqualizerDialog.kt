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

package de.entenmusic.audio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.entenmusic.R

/** The equalizer on its own: the switch and the presets, opened by the equalizer button of the player. */
@Composable
fun EqualizerDialog(settings: AudioSettings, onDismiss: () -> Unit) {
    val state by settings.state.collectAsStateWithLifecycle()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sound_equalizer)) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.sound_equalizer), modifier = Modifier.weight(1f))
                    Switch(
                        checked = state.equalizerEnabled && state.equalizerAvailable,
                        enabled = state.equalizerAvailable,
                        onCheckedChange = settings::setEqualizerEnabled,
                    )
                }
                if (!state.equalizerAvailable) {
                    Text(
                        stringResource(R.string.sound_equalizer_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.equalizerAvailable) {
                    val saved = state.profiles[state.output]
                    Text(
                        stringResource(R.string.eq_output, state.output.label, saved?.label ?: "-"),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row {
                        TextButton(onClick = settings::rememberForOutput) { Text(stringResource(R.string.eq_remember)) }
                        if (saved != null) TextButton(onClick = settings::forgetForOutput) { Text(stringResource(R.string.eq_forget)) }
                    }
                }
                if (state.equalizerEnabled && state.equalizerAvailable) {
                    EqPreset.entries.forEach { preset ->
                        TextButton(onClick = { settings.setPreset(preset) }) {
                            Text(
                                preset.label,
                                color = if (preset == state.preset) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) } },
    )
}

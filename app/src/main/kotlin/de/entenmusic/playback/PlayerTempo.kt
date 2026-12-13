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
package de.entenmusic.playback

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.entenmusic.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.koinInject

/** Speed, pitch and the skipping of silences of the sound, in a small dialog opened by one button. */
@Composable
internal fun TempoControl(state: PlayerState) {
    val player = koinInject<PlayerConnection>()
    val settings = koinInject<PlayerSettings>()
    val audio = koinInject<de.entenmusic.audio.AudioSettings>()
    val audioState by audio.state.collectAsStateWithLifecycle()
    var boost by remember(audioState.boostPercent) { mutableStateOf(audioState.boostPercent.toFloat()) }
    var open by remember { mutableStateOf(false) }
    var speed by remember(state.speed) { mutableStateOf(state.speed) }
    var pitch by remember(state.pitch) { mutableStateOf(state.pitch) }
    val changed = state.speed != 1f || state.pitch != 1f || state.skipSilence

    fun apply(newSpeed: Float, newPitch: Float, skip: Boolean) {
        settings.speed = newSpeed
        settings.pitch = newPitch
        settings.skipSilence = skip
        player.setTempo(newSpeed, newPitch, skip)
    }

    IconButton(onClick = { open = true }) {
        Icon(
            PlayerIcons.Tune,
            stringResource(R.string.tempo_title),
            tint = if (changed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(stringResource(R.string.tempo_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.tempo_speed, speed), style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = speed,
                    onValueChange = { speed = (Math.round(it * 20) / 20f) },
                    onValueChangeFinished = { apply(speed, pitch, state.skipSilence) },
                    valueRange = 0.5f..2f,
                )
                Text(stringResource(R.string.tempo_pitch, pitch), style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = pitch,
                    onValueChange = { pitch = (Math.round(it * 20) / 20f) },
                    onValueChangeFinished = { apply(speed, pitch, state.skipSilence) },
                    valueRange = 0.5f..1.5f,
                )
                Text(stringResource(R.string.boost_title, boost.toInt()), style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = boost,
                    onValueChange = { boost = it },
                    onValueChangeFinished = { audio.setBoostPercent(boost.toInt()) },
                    valueRange = 100f..de.entenmusic.audio.MAX_BOOST_PERCENT.toFloat(),
                )
                if (boost > 150f) Text(
                    stringResource(R.string.boost_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Switch(checked = state.skipSilence, onCheckedChange = { apply(speed, pitch, it) })
                    Text(stringResource(R.string.tempo_skip_silence))
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.recap_close)) } },
        dismissButton = {
            TextButton(onClick = {
                speed = 1f
                pitch = 1f
                apply(1f, 1f, false)
                audio.setBoostPercent(100)
            }) { Text(stringResource(R.string.tempo_reset)) }
        },
    )
}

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
package de.entenmusic.alarm

import de.entenmusic.ui.BackButton
import android.app.TimePickerDialog
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.entenmusic.R
import org.koin.androidx.compose.koinViewModel
import java.text.DateFormat
import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.Date

private val WEEK = listOf(
    Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY,
    Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY,
)

/** The alarm: time, days and what plays. */
@Composable
fun AlarmScreen(onBack: () -> Unit, viewModel: AlarmViewModel = koinViewModel()) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val config = state.config

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Text(
                    stringResource(R.string.alarm_title),
                    modifier = Modifier.padding(start = 12.dp),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            Text(stringResource(R.string.alarm_help), style = MaterialTheme.typography.bodySmall)

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.alarm_on), modifier = Modifier.weight(1f))
                Switch(checked = config.enabled, onCheckedChange = viewModel::setEnabled)
            }
            Button(onClick = {
                TimePickerDialog(
                    context, { _, h, m -> viewModel.setTime(h, m) }, config.hour, config.minute, true
                ).show()
            }) { Text("%02d:%02d".format(config.hour, config.minute)) }

            val names = DateFormatSymbols.getInstance().shortWeekdays
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                WEEK.forEach { day ->
                    FilterChip(
                        selected = day in config.days,
                        onClick = { viewModel.toggleDay(day) },
                        label = { Text(names[day]) },
                    )
                }
            }
            Text(
                stringResource(if (config.days.isEmpty()) R.string.alarm_once else R.string.alarm_weekly),
                style = MaterialTheme.typography.bodySmall,
            )

            Text(
                stringResource(R.string.alarm_plays),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Choice(config.playlistId == 0L, stringResource(R.string.alarm_sound)) { viewModel.setPlaylist(0) }
                state.playlists.forEach { playlist ->
                    Choice(config.playlistId == playlist.id, playlist.name) { viewModel.setPlaylist(playlist.id) }
                }
            }

            Text(
                stringResource(R.string.alarm_ramp),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                listOf(0, 30, 60, 120, 300).forEach { seconds ->
                    Choice(config.rampSeconds == seconds, if (seconds == 0) stringResource(R.string.sound_fade_off) else "$seconds s") {
                        viewModel.setRamp(seconds)
                    }
                }
            }

            if (state.nextAt != 0L) {
                Text(
                    stringResource(
                        R.string.alarm_next,
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(state.nextAt)),
                    ),
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            if (config.enabled && state.nextAt == 0L) {
                Text(stringResource(R.string.alarm_refused), color = MaterialTheme.colorScheme.error)
            }
            // Fall asleep with music and be woken by the alarm: the sleep timer starts from here
            val player = org.koin.compose.koinInject<de.entenmusic.playback.PlayerConnection>()
            val playerState by player.state.collectAsStateWithLifecycle()
            Text(stringResource(R.string.alarm_sleep), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.alarm_sleep_help), style = MaterialTheme.typography.bodySmall)
            androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 45, 60).forEach { minutes ->
                    OutlinedButton(enabled = playerState.hasMedia, onClick = { player.setSleepTimer(minutes) }) {
                        Text("$minutes min", maxLines = 1)
                    }
                }
            }
            if (!playerState.hasMedia) Text(stringResource(R.string.alarm_sleep_none), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.alarm_limits), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Choice(selected: Boolean, label: String, onClick: () -> Unit) {
    if (selected) Button(onClick = onClick) { Text(label, maxLines = 1) }
    else OutlinedButton(onClick = onClick) { Text(label, maxLines = 1) }
}

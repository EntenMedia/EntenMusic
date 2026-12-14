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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import me.knighthat.kreate3.database.model.UserPlaylist
import me.knighthat.kreate3.database.repository.PlaylistRepository

data class AlarmState(
    val config: AlarmConfig = AlarmConfig(),
    val playlists: List<UserPlaylist> = emptyList(),
    /** When it rings next, 0 when it is off. */
    val nextAt: Long = 0,
)

class AlarmViewModel(
    private val settings: AlarmSettings,
    private val scheduler: AlarmScheduler,
    private val playlists: PlaylistRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(AlarmState(config = settings.read()))
    val state: StateFlow<AlarmState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            _state.value = _state.value.copy(playlists = playlists.list())
        }
        // A single alarm that rang since the screen was last open is off by now
        apply(settings.read())
    }

    fun setEnabled(enabled: Boolean) = apply(_state.value.config.copy(enabled = enabled))

    fun setTime(hour: Int, minute: Int) = apply(_state.value.config.copy(hour = hour, minute = minute))

    fun toggleDay(day: Int) {
        val days = _state.value.config.days
        apply(_state.value.config.copy(days = if (day in days) days - day else days + day))
    }

    fun setPlaylist(id: Long) = apply(_state.value.config.copy(playlistId = id))

    fun setRamp(seconds: Int) = apply(_state.value.config.copy(rampSeconds = seconds))

    private fun apply(config: AlarmConfig) {
        settings.write(config)
        val at = scheduler.reschedule()
        _state.value = _state.value.copy(config = config, nextAt = at ?: 0)
    }
}

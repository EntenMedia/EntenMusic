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

import android.content.Context
import androidx.core.content.edit

/** The alarm, kept in a small file of its own so the receiver can read it without the rest of the app. */
class AlarmSettings(context: Context) {

    private val store = context.applicationContext.getSharedPreferences("alarm", Context.MODE_PRIVATE)

    fun read() = AlarmConfig(
        enabled = store.getBoolean("enabled", false),
        hour = store.getInt("hour", 7).coerceIn(0, 23),
        minute = store.getInt("minute", 0).coerceIn(0, 59),
        days = store.getString("days", "").orEmpty().split(',')
            .mapNotNull { it.toIntOrNull() }.filter { it in 1..7 }.toSet(),
        playlistId = store.getLong("playlist", 0),
        rampSeconds = store.getInt("ramp", 60).coerceIn(0, 600),
    )

    fun write(config: AlarmConfig) = store.edit {
        putBoolean("enabled", config.enabled)
        putInt("hour", config.hour)
        putInt("minute", config.minute)
        putString("days", config.days.sorted().joinToString(","))
        putLong("playlist", config.playlistId)
        putInt("ramp", config.rampSeconds)
    }
}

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

import java.util.Calendar
import java.util.TimeZone

/**
 * What the alarm is set to.
 *
 * @property days weekdays as [Calendar.MONDAY] to [Calendar.SUNDAY]; none means it rings once, at
 * the next time the clock shows [hour]:[minute], and is off afterwards
 * @property playlistId the playlist to play, 0 for the alarm sound of the phone
 */
data class AlarmConfig(
    val enabled: Boolean = false,
    val hour: Int = 7,
    val minute: Int = 0,
    val days: Set<Int> = emptySet(),
    val playlistId: Long = 0,
    /** Seconds the alarm takes to get from quiet to full volume, 0 is none. */
    val rampSeconds: Int = 60,
)

/** When the alarm rings next. Only calendar arithmetic, so it is tested on the JVM. */
object AlarmSchedule {

    /**
     * The first time after [nowMillis] that the clock in [zone] shows [hour]:[minute] on one of
     * [days] (any day when it is empty).
     */
    fun next(hour: Int, minute: Int, days: Set<Int>, nowMillis: Long, zone: TimeZone = TimeZone.getDefault()): Long {
        require(hour in 0..23 && minute in 0..59) { "No such time" }
        for (offset in 0..7) {
            val day = Calendar.getInstance(zone).apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, offset)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (day.timeInMillis > nowMillis && (days.isEmpty() || day.get(Calendar.DAY_OF_WEEK) in days)) {
                return day.timeInMillis
            }
        }
        // Not reachable for weekdays from 1 to 7, a set with other numbers has no day
        throw IllegalArgumentException("The days $days contain no weekday")
    }

    fun next(config: AlarmConfig, nowMillis: Long, zone: TimeZone = TimeZone.getDefault()) =
        next(config.hour, config.minute, config.days, nowMillis, zone)
}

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
package de.entenmusic.ai

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** How many days a span of the automatic playlists is, counted back from now. */
val AutoPeriod.spanDays: Int
    get() = when (this) {
        AutoPeriod.WEEK -> 7
        AutoPeriod.MONTH -> 30
        AutoPeriod.YEAR -> 365
    }

/** The day of the span with the most listening and how long it was, in whole minutes. */
data class BusiestDay(val date: LocalDate, val minutes: Int)

/** The song heard on the most different days of the span, [days] is how many. */
data class LoyalSong(val name: String, val days: Int)

/**
 * The artist most played in the span against the span before: [plays] now, [previousPlays] then, and
 * who was ahead then ([previousTop], `null` when nothing was played then).
 */
data class ArtistCompare(val artist: String, val plays: Int, val previousPlays: Int, val previousTop: String?)

/** The part of the day with the most listening. */
enum class PartOfDay(val hours: IntRange) {
    MORNING(5..10), AFTERNOON(11..16), EVENING(17..21), NIGHT(22..28);

    companion object {
        /** The part with the most minutes in [hourly] (24 values, midnight first), `null` when nothing was heard. */
        fun of(hourly: List<Int>): PartOfDay? {
            if (hourly.size != 24 || hourly.none { it > 0 }) return null
            return entries.maxByOrNull { part -> part.hours.sumOf { hourly[it % 24] } }
        }
    }
}

/**
 * The look back at a week, a month or a year, counted from the user's own listens only: the time
 * listened, what was played most, which artists were heard for the first time, on how many days
 * there was music. A skipped listen does not count, as in [ListeningStats].
 *
 * @property minutes the time listened in the span, whole minutes
 * @property previousMinutes the same for the span of the same length before it
 * @property songs how many different songs
 * @property artists how many different artists
 * @property topSong the most played song, `null` when nothing was played
 * @property newArtists the artists heard for the first time in the span, the most played first
 * @property newArtistCount how many there are, [newArtists] holds the first few
 * @property activeDays on how many days there was something played
 * @property busiestDay the day with the most minutes, `null` when nothing was played
 * @property dailyMinutes the minutes played on each day of the span, the oldest day first and today
 * last, empty when nothing was played
 * @property hourlyMinutes the minutes played in each hour of the day (24 values, midnight first), empty when nothing was played
 * @property longestStreak the most days in a row with something played in the span
 * @property loyalSong the song played on the most different days, `null` unless one was played on at least two days
 * @property newSongs how many songs were heard for the first time in the span
 * @property newSongsAgain how many of those were played more than once in the span
 * @property artistCompare the favorite artist of the span against the span before, `null` when there is no span before to compare with
 * @property topTrack the song behind [topSong], to play it behind the slideshow, `null` when nothing was played
 */
data class ListeningRecap(
    val period: AutoPeriod,
    val plays: Int,
    val minutes: Int,
    val previousMinutes: Int,
    val songs: Int,
    val artists: Int,
    val topSong: Ranked?,
    val topSongs: List<Ranked>,
    val topArtists: List<Ranked>,
    val newArtists: List<String>,
    val newArtistCount: Int,
    val activeDays: Int,
    val busiestDay: BusiestDay?,
    val dailyMinutes: List<Int> = emptyList(),
    val topTrack: Track? = null,
    val hourlyMinutes: List<Int> = emptyList(),
    val longestStreak: Int = 0,
    val loyalSong: LoyalSong? = null,
    val newSongs: Int = 0,
    val newSongsAgain: Int = 0,
    val artistCompare: ArtistCompare? = null,
) {

    val isEmpty: Boolean get() = plays == 0

    companion object {
        private const val DAY_MILLIS = 24L * 60 * 60 * 1000
        private const val NEW_ARTISTS_SHOWN = 5

        fun of(period: AutoPeriod, history: List<Listen>, nowMillis: Long, zone: ZoneId): ListeningRecap {
            val length = period.spanDays * DAY_MILLIS
            val start = nowMillis - length
            val counted = history.filter { TasteProfile.weightOf(it, it.atMillis, 1.0) > 0.0 }
            val span = counted.filter { it.atMillis in start..nowMillis }
            val before = counted.filter { it.atMillis < start }
            val previous = before.filter { it.atMillis >= start - length }

            val stats = ListeningStats.of(span, top = 5)
            if (span.isEmpty()) {
                return ListeningRecap(
                    period, 0, 0, minutesOf(previous), 0, 0, null, emptyList(), emptyList(), emptyList(), 0, 0, null,
                )
            }

            // The artists of the span, by how often they were played in it
            val plays = LinkedHashMap<String, Pair<String, Int>>()
            span.forEach { listen ->
                listen.track.artists.distinctBy { normalizeText(it) }.forEach { name ->
                    val key = normalizeText(name)
                    if (key.isNotEmpty()) plays.merge(key, name to 1) { old, _ -> old.first to old.second + 1 }
                }
            }
            val knownBefore = before.flatMap { it.track.artistKeys }.toHashSet()
            val fresh = plays.filterKeys { it !in knownBefore }.values
                .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })

            val perDay = span.groupBy { Instant.ofEpochMilli(it.atMillis).atZone(zone).toLocalDate() }
            val busiest = perDay.entries
                .map { (date, listens) -> BusiestDay(date, minutesOf(listens)) }
                .maxWithOrNull(compareBy<BusiestDay> { it.minutes }.thenByDescending { it.date })

            val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
            val daily = (period.spanDays - 1 downTo 0).map { back ->
                minutesOf(perDay[today.minusDays(back.toLong())].orEmpty())
            }

            val hourlySeconds = IntArray(24)
            span.forEach {
                val hour = Instant.ofEpochMilli(it.atMillis).atZone(zone).hour
                hourlySeconds[hour] += it.playedSeconds
            }
            val loyal = span.groupBy { it.track.key }.values
                .map { listens ->
                    val days = listens.map { Instant.ofEpochMilli(it.atMillis).atZone(zone).toLocalDate() }.distinct().size
                    Triple(listens.first().track, days, listens.size)
                }
                .filter { it.second >= 2 }
                .sortedWith(compareByDescending<Triple<Track, Int, Int>> { it.second }.thenByDescending { it.third }.thenBy { it.first.id })
                .firstOrNull()
                ?.let { (track, days, _) -> LoyalSong(track.title + " – " + track.artists.joinToString(", "), days) }

            val knownSongs = before.map { it.track.key }.toHashSet()
            val freshSongs = span.groupBy { it.track.key }.filterKeys { it !in knownSongs }.values

            val compare = stats.topArtists.firstOrNull()?.takeIf { previous.isNotEmpty() }?.let { top ->
                val before = HashMap<String, Pair<String, Int>>()
                previous.forEach { listen ->
                    listen.track.artists.distinctBy { normalizeText(it) }.forEach { name ->
                        val key = normalizeText(name)
                        if (key.isNotEmpty()) before.merge(key, name to 1) { old, _ -> old.first to old.second + 1 }
                    }
                }
                ArtistCompare(
                    artist = top.name,
                    plays = top.plays,
                    previousPlays = before[normalizeText(top.name)]?.second ?: 0,
                    previousTop = before.values.maxWithOrNull(compareBy<Pair<String, Int>> { it.second }.thenByDescending { it.first })?.first,
                )
            }

            return ListeningRecap(
                period = period,
                plays = stats.plays,
                minutes = stats.minutes,
                previousMinutes = minutesOf(previous),
                songs = span.map { it.track.key }.toSet().size,
                artists = plays.size,
                topSong = stats.topSongs.firstOrNull(),
                topSongs = stats.topSongs,
                topArtists = stats.topArtists,
                newArtists = fresh.take(NEW_ARTISTS_SHOWN).map { it.first },
                newArtistCount = fresh.size,
                activeDays = perDay.size,
                busiestDay = busiest,
                dailyMinutes = daily,
                hourlyMinutes = hourlySeconds.map { it / 60 },
                longestStreak = longestRun(perDay.keys),
                loyalSong = loyal,
                artistCompare = compare,
                newSongs = freshSongs.size,
                newSongsAgain = freshSongs.count { it.size >= 2 },
                topTrack = span.groupBy { it.track.key }.values
                    .map { listens -> listens.first().track to listens.size }
                    .sortedWith(compareByDescending<Pair<Track, Int>> { it.second }.thenBy { it.first.id })
                    .firstOrNull()?.first,
            )
        }

        /** The most days in a row among [days]. */
        internal fun longestRun(days: Collection<LocalDate>): Int {
            var best = 0
            var run = 0
            var previous: LocalDate? = null
            for (day in days.sorted()) {
                run = if (previous != null && previous.plusDays(1) == day) run + 1 else 1
                best = maxOf(best, run)
                previous = day
            }
            return best
        }

        private fun minutesOf(listens: List<Listen>) = listens.sumOf { it.playedSeconds } / 60
    }
}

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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ListeningRecapTest {

    // 1970-02-20 12:00 UTC, so a week back starts on the 13th
    private val now = 50 * DAY + DAY / 2

    private fun recap(period: AutoPeriod, vararg listens: Listen) =
        ListeningRecap.of(period, listens.toList(), now, ZoneOffset.UTC)

    @Test
    fun `nothing in the span gives an empty recap`() {
        val old = listen(track("a"), now - 20 * DAY)
        val result = recap(AutoPeriod.WEEK, old)
        assertTrue(result.isEmpty)
        assertNull(result.topSong)
        assertNull(result.busiestDay)
    }

    @Test
    fun `the minutes of each day are listed, today last`() {
        val a = track("a")
        val result = recap(AutoPeriod.WEEK, listen(a, now - DAY, 120), listen(a, now - 3 * DAY, 60))
        assertEquals(AutoPeriod.WEEK.spanDays, result.dailyMinutes.size)
        assertEquals(0, result.dailyMinutes.last())
        assertEquals(2, result.dailyMinutes[result.dailyMinutes.size - 2])
        assertEquals(1, result.dailyMinutes[result.dailyMinutes.size - 4])
    }

    @Test
    fun `minutes, songs, artists and the top song are counted in the span`() {
        val a = track("a", artist = "A")
        val b = track("b", artist = "B")
        val result = recap(
            AutoPeriod.WEEK,
            listen(a, now - DAY, 180), listen(a, now - DAY + 1, 180), listen(b, now - 2 * DAY, 120),
            listen(b, now - 30 * DAY, 600),
        )
        assertEquals(3, result.plays)
        assertEquals(8, result.minutes)
        assertEquals(2, result.songs)
        assertEquals(2, result.artists)
        assertEquals(2, result.topSong?.plays)
        assertEquals("a", result.topTrack?.id)
    }

    @Test
    fun `an artist never heard before the span is new`() {
        val old = track("old", artist = "Alt")
        val fresh = track("new", artist = "Neu")
        val result = recap(
            AutoPeriod.WEEK,
            listen(old, now - 40 * DAY), listen(old, now - DAY), listen(fresh, now - 2 * DAY), listen(fresh, now - DAY),
        )
        assertEquals(listOf("Neu"), result.newArtists)
        assertEquals(1, result.newArtistCount)
    }

    @Test
    fun `days with music and the busiest day`() {
        val a = track("a")
        val result = recap(
            AutoPeriod.WEEK,
            listen(a, now - DAY, 100), listen(a, now - DAY + 1000, 100), listen(a, now - 3 * DAY, 100),
        )
        assertEquals(2, result.activeDays)
        assertEquals(LocalDate.ofEpochDay(49), result.busiestDay?.date)
        assertEquals(3, result.busiestDay?.minutes)
    }

    @Test
    fun `the span before it gives the comparison`() {
        val a = track("a")
        val result = recap(
            AutoPeriod.WEEK,
            listen(a, now - DAY, 200), listen(a, now - 10 * DAY, 600),
        )
        assertEquals(3, result.minutes)
        assertEquals(10, result.previousMinutes)
    }

    @Test
    fun `the longest run of days in a row is found`() {
        val days = listOf(1, 2, 3, 5, 6, 10).map { LocalDate.of(2026, 12, it) }
        assertEquals(3, ListeningRecap.longestRun(days))
        assertEquals(0, ListeningRecap.longestRun(emptyList()))
    }

    @Test
    fun `the part of the day with the most minutes names the listener`() {
        val night = List(24) { if (it == 23 || it == 1) 20 else 1 }
        assertEquals(PartOfDay.NIGHT, PartOfDay.of(night))
        val morning = List(24) { if (it == 8) 50 else 0 }
        assertEquals(PartOfDay.MORNING, PartOfDay.of(morning))
        assertNull(PartOfDay.of(List(24) { 0 }))
    }

    @Test
    fun `songs never heard before the span are discoveries, some of them heard again`() {
        val old = track("old")
        val a = track("a")
        val b = track("b")
        val result = recap(
            AutoPeriod.WEEK,
            listen(old, now - 30 * DAY), listen(old, now - DAY),
            listen(a, now - 2 * DAY), listen(a, now - DAY), listen(b, now - 3 * DAY),
        )
        assertEquals(2, result.newSongs)
        assertEquals(1, result.newSongsAgain)
    }

    @Test
    fun `the favorite artist is compared with the span before`() {
        val a = track("a", artist = "A")
        val b = track("b", artist = "B")
        val result = recap(
            AutoPeriod.WEEK,
            listen(a, now - DAY), listen(a, now - 2 * DAY), listen(a, now - 3 * DAY),
            listen(a, now - 10 * DAY), listen(b, now - 11 * DAY), listen(b, now - 12 * DAY),
        )
        val compare = result.artistCompare!!
        assertEquals("A", compare.artist)
        assertEquals(3, compare.plays)
        assertEquals(1, compare.previousPlays)
        assertEquals("B", compare.previousTop)
    }

    @Test
    fun `without a span before there is nothing to compare`() {
        val a = track("a", artist = "A")
        assertNull(recap(AutoPeriod.WEEK, listen(a, now - DAY)).artistCompare)
    }

    @Test
    fun `the loyal song is the one heard on most different days`() {
        val a = track("a", artist = "A")
        val b = track("b", artist = "B")
        val result = recap(
            AutoPeriod.WEEK,
            // a: three plays on one day, b: one play each on two days
            listen(a, now - DAY, 180), listen(a, now - DAY + 1, 180), listen(a, now - DAY + 2, 180),
            listen(b, now - 2 * DAY, 180), listen(b, now - 4 * DAY, 180),
        )
        assertEquals(2, result.loyalSong?.days)
        assertTrue(result.loyalSong!!.name.contains("B"))
        assertTrue(result.hourlyMinutes.size == 24 && result.hourlyMinutes.sum() > 0)
    }

    @Test
    fun `a skipped listen counts nowhere`() {
        val a = track("a")
        val result = recap(AutoPeriod.WEEK, listen(a, now - DAY, 5))
        assertTrue(result.isEmpty)
    }
}

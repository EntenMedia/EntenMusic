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
import org.junit.Test

class TrackMatcherTest {

    private fun track(id: String, title: String, vararg artists: String, seconds: Int? = null) =
        Track(id, title, artists.toList(), seconds)

    private fun want(title: String, vararg artists: String, seconds: Int? = null) =
        WantedTrack(title, artists.toList(), seconds)

    @Test
    fun `the same title by the same artist matches`() {
        val found = TrackMatcher.best(
            want("Blinding Lights", "The Weeknd"),
            listOf(track("a", "Blinding Lights", "The Weeknd"))
        )
        assertEquals("a", found?.id)
    }

    @Test
    fun `case, punctuation and accents do not matter`() {
        val found = TrackMatcher.best(
            want("Halo!", "Beyoncé"),
            listOf(track("a", "halo", "BEYONCE"))
        )
        assertEquals("a", found?.id)
    }

    @Test
    fun `noise in the title is dropped`() {
        val candidates = listOf(track("a", "Yesterday", "The Beatles"))
        assertEquals("a", TrackMatcher.best(want("Yesterday - Remastered 2009", "The Beatles"), candidates)?.id)
        assertEquals("a", TrackMatcher.best(want("Yesterday (feat. X)", "The Beatles"), candidates)?.id)
        assertEquals("a", TrackMatcher.best(want("Yesterday - 2015 Remaster", "The Beatles"), candidates)?.id)
    }

    @Test
    fun `another version is another song`() {
        assertNull(
            TrackMatcher.best(
                want("Song", "Band"),
                listOf(track("a", "Song (Live)", "Band"), track("b", "Song (Remix)", "Band"))
            )
        )
    }

    @Test
    fun `a song by another artist is not taken`() {
        assertNull(
            TrackMatcher.best(want("Hello", "Adele"), listOf(track("a", "Hello", "Lionel Richie")))
        )
    }

    @Test
    fun `one of several artists is enough`() {
        val found = TrackMatcher.best(
            want("Collab", "A", "B"),
            listOf(track("a", "Collab", "B", "C"))
        )
        assertEquals("a", found?.id)
    }

    @Test
    fun `a far length only ranks lower and a close one wins`() {
        val candidates = listOf(
            track("long", "Song", "Band", seconds = 400),
            track("near", "Song", "Band", seconds = 205),
            track("exact", "Song", "Band", seconds = 200),
        )
        assertEquals("exact", TrackMatcher.best(want("Song", "Band", seconds = 200), candidates)?.id)
        assertEquals("long", TrackMatcher.best(want("Song", "Band", seconds = 100), candidates.take(1))?.id)
    }

    @Test
    fun `the first of equal matches stays`() {
        val candidates = listOf(track("first", "Song", "Band"), track("second", "Song", "Band"))
        assertEquals("first", TrackMatcher.best(want("Song", "Band"), candidates)?.id)
    }

    @Test
    fun `without a title or an artist nothing is taken`() {
        val candidates = listOf(track("a", "Song", "Band"))
        assertNull(TrackMatcher.best(want("", "Band"), candidates))
        assertNull(TrackMatcher.best(want("Song"), candidates))
        assertNull(TrackMatcher.best(want("Song", "Band"), emptyList()))
    }

    @Test
    fun `the loose try takes a title with extra words`() {
        val found = TrackMatcher.bestLoose(
            want("Song", "Band", seconds = 200),
            listOf(track("a", "Band - Song (Radio Mix)", "Band", seconds = 205))
        )
        assertEquals("a", found?.id)
    }

    @Test
    fun `the loose try still rules out other versions and artists`() {
        val candidates = listOf(
            track("a", "Song (Live)", "Band"),
            track("b", "Song", "Somebody Else"),
            track("c", "Song (Karaoke)", "Band", seconds = 400),
        )
        assertNull(TrackMatcher.bestLoose(want("Song", "Band", seconds = 200), candidates))
    }
}

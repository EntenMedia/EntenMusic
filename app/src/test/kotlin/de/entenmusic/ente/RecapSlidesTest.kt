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
package de.entenmusic.ente

import de.entenmusic.ai.AutoPeriod
import de.entenmusic.ai.ArtistCompare
import de.entenmusic.ai.BusiestDay
import de.entenmusic.ai.LoyalSong
import de.entenmusic.ai.ListeningRecap
import de.entenmusic.ai.Ranked
import de.entenmusic.scrobble.ArtistHits
import de.entenmusic.scrobble.DecadeShare
import de.entenmusic.scrobble.EraStats
import de.entenmusic.scrobble.GenreShare
import de.entenmusic.scrobble.ListenEntry
import de.entenmusic.scrobble.RecapExtras
import de.entenmusic.scrobble.SimilarListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RecapSlidesTest {

    private fun recap(
        plays: Int = 10,
        topSongs: List<Ranked> = listOf(Ranked("A", 3), Ranked("B", 2)),
        newArtistCount: Int = 2,
    ) = ListeningRecap(
        period = AutoPeriod.MONTH,
        plays = plays,
        minutes = 40,
        previousMinutes = 30,
        songs = 8,
        artists = 5,
        topSong = topSongs.firstOrNull(),
        topSongs = topSongs,
        topArtists = listOf(Ranked("X", 4)),
        newArtists = listOf("N"),
        newArtistCount = newArtistCount,
        activeDays = 6,
        busiestDay = BusiestDay(LocalDate.of(2026, 12, 1), 20),
        hourlyMinutes = List(24) { if (it == 21) 30 else 0 },
        longestStreak = 4,
        loyalSong = LoyalSong("S – X", 5),
        newSongs = 4,
        artistCompare = ArtistCompare("X", 4, 2, "Y"),
    )

    @Test
    fun aFullRecapShowsEveryPage() {
        // The pages of ListenBrainz only come with what it delivered
        assertEquals(RecapSlide.entries - RecapSlide.SIMILAR - RecapSlide.HITS - RecapSlide.ERAS - RecapSlide.GENRES, slidesOf(recap()))
    }

    @Test
    fun listenBrainzPagesComeBeforeTheEndWhenThereIsSomethingToShow() {
        val extras = RecapExtras(
            similar = listOf(SimilarListener("anna", 80)),
            hits = listOf(ArtistHits("X", listOf(ListenEntry("Song", "X", 10)))),
            eras = EraStats(listOf(DecadeShare(1990, 1999, 5)), 1994, 3),
            genres = listOf(GenreShare("rock", 7)),
        )
        val slides = slidesOf(recap(), extras)
        assertEquals(RecapSlide.entries, slides)
        assertEquals(RecapSlide.OUTRO, slides.last())
    }

    @Test
    fun anEmptyListenBrainzAnswerAddsNoPage() {
        val slides = slidesOf(recap(), RecapExtras(emptyList(), emptyList()))
        assertFalse(RecapSlide.SIMILAR in slides)
        assertFalse(RecapSlide.HITS in slides)
        assertFalse(RecapSlide.ERAS in slides)
        assertFalse(RecapSlide.GENRES in slides)
    }

    @Test
    fun fewDaysStayBarsOfOneDay() {
        assertEquals(List(7) { it }, binned(List(7) { it }))
    }

    @Test
    fun aYearIsBinnedToTwelveBarsWithoutLosingMinutes() {
        val days = List(365) { 1 }
        val bars = binned(days)
        assertEquals(12, bars.size)
        assertEquals(365, bars.sum())
    }

    @Test
    fun aRecapWithoutListensHasNoPages() {
        assertTrue(slidesOf(recap(plays = 0)).isEmpty())
    }

    @Test
    fun withoutNewArtistsThatPageIsLeftOut() {
        assertFalse(RecapSlide.NEW_ARTISTS in slidesOf(recap(newArtistCount = 0)))
    }

    @Test
    fun theListOfSongsNeedsMoreThanOne() {
        val slides = slidesOf(recap(topSongs = listOf(Ranked("A", 3))))
        assertFalse(RecapSlide.TOP_SONGS in slides)
        assertTrue(RecapSlide.TOP_SONG in slides)
    }
}

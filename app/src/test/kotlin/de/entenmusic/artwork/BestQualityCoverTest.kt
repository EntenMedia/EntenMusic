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
package de.entenmusic.artwork

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BestQualityCoverTest {

    @Test
    fun googleCoversUpgradeToOriginalResolutionWithFallback() {
        val small = "https://lh3.googleusercontent.com/abc-123=w120-h120-l90-rj"
        assertEquals(
            listOf("https://lh3.googleusercontent.com/abc-123=s0", small),
            BestQualityCover.candidates(small),
        )
        assertEquals("https://lh3.googleusercontent.com/abc-123=s0", BestQualityCover.bestDirectUrl(small))

        val artist = "https://yt3.ggpht.com/xyz=s96-c-k-c0x00000000-no-cc-rj-rp"
        assertEquals(
            listOf("https://yt3.ggpht.com/xyz=s0", artist),
            BestQualityCover.candidates(artist),
        )

        val banner = "https://yt3.googleusercontent.com/ban=w1080-h450-p-l90-rj"
        assertEquals(
            listOf("https://yt3.googleusercontent.com/ban=s0", banner),
            BestQualityCover.candidates(banner),
        )

        val plain = "https://lh3.googleusercontent.com/no-size"
        assertEquals(
            listOf("https://lh3.googleusercontent.com/no-size=s0", plain),
            BestQualityCover.candidates(plain),
        )

        val alreadyOriginal = "https://lh3.googleusercontent.com/abc-123=s0"
        assertEquals(listOf(alreadyOriginal), BestQualityCover.candidates(alreadyOriginal))
    }

    @Test
    fun youtubeVideoFramesTryDescendingQualityOrder() {
        val original = "https://i.ytimg.com/vi/a5uQMwRMHcs/hqdefault.jpg?sqp=-oaymwEW&rs=AMz"
        assertEquals(
            listOf(
                "https://i.ytimg.com/vi/a5uQMwRMHcs/maxresdefault.jpg",
                "https://i.ytimg.com/vi/a5uQMwRMHcs/hq720.jpg",
                "https://i.ytimg.com/vi/a5uQMwRMHcs/sddefault.jpg",
                "https://i.ytimg.com/vi/a5uQMwRMHcs/hqdefault.jpg",
                original,
            ),
            BestQualityCover.candidates(original),
        )

        assertEquals(
            "https://i.ytimg.com/vi/a5uQMwRMHcs/hqdefault.jpg",
            BestQualityCover.bestDirectUrl("https://i.ytimg.com/vi/a5uQMwRMHcs/mqdefault.jpg"),
        )
        assertEquals(original, BestQualityCover.bestDirectUrl(original))
    }

    @Test
    fun nonYouTubeAndCustomUrlsAreUntouched() {
        val local = "file:///storage/emulated/0/cover.jpg"
        assertEquals(listOf(local), BestQualityCover.candidates(local))
        assertEquals(local, BestQualityCover.bestDirectUrl(local))

        val other = "https://example.com/art.jpg?size=small"
        assertEquals(listOf(other), BestQualityCover.candidates(other))
        assertEquals(other, BestQualityCover.bestDirectUrl(other))

        val customFrame = "https://i.ytimg.com/vi/a5uQMwRMHcs/1.jpg"
        assertEquals(listOf(customFrame), BestQualityCover.candidates(customFrame))
    }

    @Test
    fun highResFrameDetectionMatchesUpgradeCandidatesOnly() {
        assertTrue(BestQualityCover.isHighResYouTubeFrame("https://i.ytimg.com/vi/abc/maxresdefault.jpg"))
        assertTrue(BestQualityCover.isHighResYouTubeFrame("https://i.ytimg.com/vi/abc/hq720.jpg"))
        assertTrue(BestQualityCover.isHighResYouTubeFrame("https://i.ytimg.com/vi/abc/sddefault.jpg"))
        assertFalse(BestQualityCover.isHighResYouTubeFrame("https://i.ytimg.com/vi/abc/hqdefault.jpg"))
    }
}

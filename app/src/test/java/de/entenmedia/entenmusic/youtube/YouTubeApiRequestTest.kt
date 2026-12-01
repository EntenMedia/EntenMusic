package de.entenmedia.entenmusic.youtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class YouTubeApiRequestTest {
    @Test fun encodesSearchParametersAndApiKey() {
        val url = YouTubeApiRequest.buildUrl("search", mapOf("q" to "rock & pop", "maxResults" to "25"), "test-key")
        assertEquals("https://www.googleapis.com/youtube/v3/search?q=rock+%26+pop&maxResults=25&key=test-key", url)
    }

    @Test fun preservesPaginationTokens() {
        val url = YouTubeApiRequest.buildUrl("playlistItems", mapOf("playlistId" to "PL123", "pageToken" to "next/page+token"), null)
        assertEquals("https://www.googleapis.com/youtube/v3/playlistItems?playlistId=PL123&pageToken=next%2Fpage%2Btoken", url)
    }

    @Test fun rejectsUnknownResources() {
        assertThrows(IllegalArgumentException::class.java) {
            YouTubeApiRequest.buildUrl("videos", emptyMap(), null)
        }
    }
}

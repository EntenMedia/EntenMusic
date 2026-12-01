package de.entenmedia.entenmusic

import de.entenmedia.entenmusic.data.ListeningTrackingPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaLibrarySearchTest {
    @Test
    fun createsCaseInsensitiveSubstringPattern() {
        assertEquals("%Beatles%", MediaLibrarySearch.likePattern("  Beatles  "))
    }

    @Test
    fun escapesSqlLikeWildcardsAsLiteralCharacters() {
        assertEquals("%100\\%\\_\\\\%", MediaLibrarySearch.likePattern("100%_\\"))
    }

    @Test
    fun rejectsBlankQueries() {
        assertNull(MediaLibrarySearch.likePattern(""))
        assertNull(MediaLibrarySearch.likePattern("   "))
    }
}


class ListeningTrackingPolicyTest {
    @Test
    fun liveStatisticsRefreshNoMoreOftenThanEveryThirtySeconds() {
        assertEquals(30_000L, ListeningTrackingPolicy.STATS_REFRESH_INTERVAL_MS)
    }
}

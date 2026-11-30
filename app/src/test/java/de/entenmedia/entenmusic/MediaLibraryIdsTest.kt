package de.entenmedia.entenmusic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaLibraryIdsTest {
    @Test
    fun parsesPlaylistParentId() {
        assertEquals(42L, MediaLibraryIds.playlistIdFromParent("playlist:42"))
    }

    @Test
    fun buildsPlaylistParentId() {
        assertEquals("playlist:42", MediaLibraryIds.playlistParentId(42L))
    }

    @Test
    fun rejectsIdsWithoutPlaylistPrefix() {
        assertNull(MediaLibraryIds.playlistIdFromParent("42"))
    }

    @Test
    fun rejectsEmptyOrNonNumericIds() {
        assertNull(MediaLibraryIds.playlistIdFromParent("playlist:"))
        assertNull(MediaLibraryIds.playlistIdFromParent("playlist:abc"))
    }

    @Test
    fun rejectsNonPositiveIds() {
        assertNull(MediaLibraryIds.playlistIdFromParent("playlist:0"))
        assertNull(MediaLibraryIds.playlistIdFromParent("playlist:-3"))
    }
}

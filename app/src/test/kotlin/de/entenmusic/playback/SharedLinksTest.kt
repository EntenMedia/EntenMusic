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
package de.entenmusic.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedLinksTest {

    private val id = "dQw4w9WgXcQ"

    @Test
    fun `a shared text with a music link is read`() {
        val text = "Hoer mal rein: https://music.youtube.com/watch?v=$id&si=abc"
        assertEquals(MusicLink.Song(id), MusicLinks.parseShared(text))
    }

    @Test
    fun `youtu be and youtube com links become songs`() {
        assertEquals(MusicLink.Song(id), MusicLinks.parseShared("https://youtu.be/$id"))
        assertEquals(MusicLink.Song(id), MusicLinks.parseShared("https://www.youtube.com/watch?v=$id"))
    }

    @Test
    fun `a trailing dot or bracket is ignored`() {
        assertEquals(MusicLink.Song(id), MusicLinks.parseShared("(https://youtu.be/$id)."))
    }

    @Test
    fun `playlists are read`() {
        val list = "PLabcdefghij123"
        assertEquals(MusicLink.Playlist(list), MusicLinks.parseShared("https://music.youtube.com/playlist?list=$list"))
    }

    @Test
    fun `other hosts and missing links give nothing`() {
        assertNull(MusicLinks.parseShared("https://evil.example/watch?v=$id"))
        assertNull(MusicLinks.parseShared("https://youtube.com.evil.example/watch?v=$id"))
        assertNull(MusicLinks.parseShared("kein Link hier"))
        assertNull(MusicLinks.parseShared(null))
        assertNull(MusicLinks.parseShared("https://youtu.be/zu-kurz"))
    }
}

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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryPlaylistTest {

    private val allowed = setOf("a", "b", "c")

    @Test
    fun onlyIdsFromTheListSurvive() {
        val answer = """{"title":"Abend","description":"ruhig","songs":[
            {"id":"a","reason":"sanft"},{"id":"zzz","reason":"erfunden"},{"id":"b","reason":"warm"}]}"""
        val playlist = LibraryPlaylist.parse(answer, allowed)!!
        assertEquals(listOf("a", "b"), playlist.entries.map { it.songId })
        assertEquals(1, playlist.dropped)
        assertEquals("Abend", playlist.title)
    }

    @Test
    fun repeatedIdsCountOnce() {
        val playlist = LibraryPlaylist.parse("""{"songs":[{"id":"a"},{"id":"a"},{"id":"c"}]}""", allowed)!!
        assertEquals(listOf("a", "c"), playlist.entries.map { it.songId })
        assertEquals(1, playlist.dropped)
    }

    @Test
    fun aFencedAnswerIsRead() {
        val fenced = "```json\n{\"title\":\"T\",\"songs\":[{\"id\":\"b\",\"reason\":\"r\"}]}\n```"
        assertEquals("b", LibraryPlaylist.parse(fenced, allowed)!!.entries.single().songId)
    }

    @Test
    fun anAnswerWithNoRealSongOrNoJsonIsNull() {
        assertNull(LibraryPlaylist.parse("""{"songs":[{"id":"nope"}]}""", allowed))
        assertNull(LibraryPlaylist.parse("hier sind Songs: a, b", allowed))
        assertNull(LibraryPlaylist.parse(null, allowed))
        assertNull(LibraryPlaylist.parse("""{"songs":"a"}""", allowed))
    }

    @Test
    fun thePromptListsTheSongsAndForbidsInventing() {
        val prompt = LibraryPlaylist.prompt("ruhig\nabends", listOf(LibrarySong("x1", "Titel", "Band")))
        assertTrue(prompt.contains("x1 | Titel | Band"))
        assertTrue(prompt.contains("NUR Songs aus dieser Liste"))
        assertTrue(prompt.contains("Wunsch: ruhig abends"))
    }
}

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

import me.knighthat.kreate3.database.repository.RemoteSong
import me.knighthat.kreate3.provider.youtube.YouTubeItem
import me.knighthat.kreate3.provider.youtube.YouTubeProvider
import me.knighthat.kreate3.provider.youtube.YouTubeSearchFilter

/**
 * Songs for the AI from YouTube Music, through the signed in session of the user when there is
 * one. Everything it returns is a real song of YouTube Music.
 */
class YouTubeCandidateSource(private val provider: YouTubeProvider) : CandidateSource {

    /** The songs returned lately by id, so a picked suggestion is stored with its artists. */
    private val seen = object : LinkedHashMap<String, RemoteSong>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, RemoteSong>) =
            size > MAX_SEEN
    }

    /** The song of an earlier answer, `null` when it is not one of the latest. */
    fun remoteSong(id: String): RemoteSong? = synchronized(seen) { seen[id] }

    private fun List<RemoteSong>.remembered(): List<RemoteSong> {
        synchronized(seen) { forEach { seen[it.song.id] = it } }
        return this
    }

    internal companion object {
        private const val MAX_SONG_MINUTES = 12
        private val COLLECTION_WORDS = Regex("""\b(playlist|megamix|non[- ]?stop|compilation|full album|best of|greatest hits|top \d+)\b""", RegexOption.IGNORE_CASE)

        /**
         * A recommendation run asks about ten seeds with about fifty songs each. With 300 places the
         * first ones were gone by the time one was picked, then it could not be queued or kept.
         */
        private const val MAX_SEEN = 3000

        /** Whether a title and length (in minutes, if known) belong to a mix or album rather than a song. */
        fun isCollection(title: String?, minutes: Long?): Boolean =
            (minutes ?: 0) >= MAX_SONG_MINUTES || COLLECTION_WORDS.containsMatchIn(title.orEmpty())
    }

    /** The radio of the seed, which is YouTube Music's own "songs like this". */
    override suspend fun similarTo(seed: Track, limit: Int): List<Track> =
        provider.radio(seed.id).items
            .map { it.song }
            .remembered()
            .mapNotNull { it.toTrack() }
            .filter { it.id != seed.id }
            .take(limit)

    /**
     * The songs YouTube Music finds for [query], the best first, for a wish in the user's words. Asked as a visitor
     * first (a signed-in session gets rows with unlinked artists and fewer hits), then with the session, and only
     * when the song search has nothing the music videos of YouTube Music.
     */
    suspend fun searchSongs(query: String, limit: Int): List<Track> {
        suspend fun songs(filter: YouTubeSearchFilter, anonymous: Boolean): List<RemoteSong> = try {
            provider.search(query, filter, anonymous = anonymous).items
                .filterIsInstance<YouTubeItem.SongItem>().map { it.song }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        val found = songs(YouTubeSearchFilter.SONGS, true)
            .ifEmpty { songs(YouTubeSearchFilter.SONGS, false) }
            .ifEmpty { songs(YouTubeSearchFilter.VIDEOS, true) }
        return found.filterNot { looksLikeCollection(it) }.remembered().mapNotNull { it.toTrack() }.take(limit)
    }

    /** Mixes, compilations and whole albums are not songs: the title says so or the length is far above a song's. */
    private fun looksLikeCollection(remote: RemoteSong): Boolean {
        return isCollection(remote.song.name, remote.song.duration?.inWholeMinutes)
    }

    /** The song results for the artist's name, kept to songs that credit the artist. */
    override suspend fun byArtist(artistName: String, limit: Int): List<Track> {
        val wanted = normalizeText(artistName)
        return provider.search(artistName, YouTubeSearchFilter.SONGS).items
            .filterIsInstance<YouTubeItem.SongItem>()
            .map { it.song }
            .remembered()
            .mapNotNull { it.toTrack() }
            .filter { wanted in it.artistKeys }
            .take(limit)
    }
}

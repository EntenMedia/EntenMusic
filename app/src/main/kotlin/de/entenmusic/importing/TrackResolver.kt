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
package de.entenmusic.importing

import de.entenmusic.ai.TrackMatcher
import de.entenmusic.ai.WantedTrack
import de.entenmusic.ai.toTrack
import de.entenmusic.debuglog.DebugLog
import de.entenmusic.library.SongStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import me.knighthat.kreate3.database.repository.RemoteSong
import me.knighthat.kreate3.preferences.Preferences
import me.knighthat.kreate3.provider.youtube.YouTubeItem
import me.knighthat.kreate3.provider.youtube.YouTubeProvider
import me.knighthat.kreate3.provider.youtube.YouTubeSearchFilter

/** What looking up a list of songs came to. [missing] are the ones not found, nothing is guessed. */
data class ResolveResult(
    val songs: List<RemoteSong>,
    val missing: List<WantedTrack>,
    /** How many of [missing] could not be asked for (network or server error), not "no match". */
    val failed: Int = 0,
    /** The last error of those, to show what went wrong. */
    val lastError: String? = null,
)

/**
 * Finds songs by title and artist on YouTube Music, for the charts and the playlist import. A song
 * is only taken when [TrackMatcher] says it is the same one.
 */
class TrackResolver(
    private val provider: YouTubeProvider,
    private val store: SongStore,
) {

    /**
     * The song for [wanted], stored, `null` when YouTube Music has none that matches. When the
     * first search finds no match, the title is searched again without brackets, "feat." and
     * the like, so "Song (Remastered 2011)" or "Song - feat. X" are found too. A search that
     * fails (network, server busy) is repeated, an error that stays is thrown.
     */
    suspend fun resolve(wanted: WantedTrack): RemoteSong? {
        val seen = LinkedHashMap<String, RemoteSong>()
        for (query in wantedQueries(wanted)) {
            val found = searchSongs(query)
            DebugLog.d("Resolve", "\"$query\": ${found.size} hits ${found.take(3).map { it.song.name }}") // DEBUGLOG-TEMP
            found.forEach { seen.putIfAbsent(it.song.id, it) }
            val byId = found.associateBy { it.song.id }
            val best = TrackMatcher.best(wanted, found.mapNotNull { it.toTrack() }) ?: continue
            val song = byId[best.id] ?: continue
            store.store(song)
            return song
        }
        // Nothing matched exactly: the looser try over everything the searches brought
        val loose = TrackMatcher.bestLoose(wanted, seen.values.mapNotNull { it.toTrack() })
        val song = loose?.let { seen[it.id] }
        DebugLog.i("Resolve", "${wanted.title} / ${wanted.artists}: ${if (song != null) "loose match ${song.song.name}" else "not found, ${seen.size} candidates"}") // DEBUGLOG-TEMP
        if (song == null) DebugLog.i("Resolve", "  candidates: " + seen.values.take(6).joinToString { c -> "${c.song.name} / ${c.artists.map { it.name }} / ${c.song.duration?.inWholeSeconds}s" } + " wanted ${wanted.durationSeconds}s") // DEBUGLOG-TEMP
        if (song != null) store.store(song)
        return song
    }

    /** Songs for [query], asked again a few times (with a pause) when the request fails. */
    private suspend fun searchSongs(query: String): List<RemoteSong> {
        var failure: Exception? = null
        repeat(ATTEMPTS) { attempt ->
            try {
                // The pace the user chose in the settings: searches per second
                delay(1_000L / Preferences.YOUTUBE_SEARCHES_PER_SECOND.value.coerceIn(1, 20))
                return anonymousSongs(query)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e
                if (attempt < ATTEMPTS - 1) delay(RETRY_PAUSE_MS * (attempt + 1))
            }
        }
        throw failure ?: IllegalStateException("search failed")
    }

    /** The songs YouTube Music finds for the free text [query], for a search by hand. */
    suspend fun search(query: String): List<RemoteSong> = anonymousSongs(query)

    /**
     * Songs of a search asked as a visitor: a signed-in session gets rows whose artists are not
     * linked (seen in the debug log), and then nothing matches by artist. The session is the
     * fallback for when the visitor's answer is empty.
     */
    private suspend fun anonymousSongs(query: String): List<RemoteSong> {
        fun songs(page: me.knighthat.kreate3.provider.youtube.YouTubePage<YouTubeItem>) =
            page.items.filterIsInstance<YouTubeItem.SongItem>().map { it.song }
        val visitor = try {
            songs(provider.search(query, YouTubeSearchFilter.SONGS, anonymous = true))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
        return visitor.ifEmpty { songs(provider.search(query, YouTubeSearchFilter.SONGS)) }
    }

    /**
     * The search by hand: the text is searched in several spellings (as typed, without brackets and
     * "feat.", "Artist - Title" turned round, one word per ...) and the hits are put in order by how
     * many of the typed words they carry in title, artist or album. Songs that carry hardly any
     * of the words go to the end, the best match comes first.
     */
    suspend fun searchRanked(query: String): List<RemoteSong> {
        val found = LinkedHashMap<String, RemoteSong>()
        kotlinx.coroutines.coroutineScope {
            queryVariants(query).map { variant ->
                async {
                    try {
                        search(variant)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            }.map { it.await() }
        }.flatten().forEach { found.putIfAbsent(it.song.id, it) }

        val words = words(query)
        val scored = found.values.map { it to score(words, it) }
        val good = scored.filter { it.second >= GOOD_SCORE }
        return (if (good.isNotEmpty()) good else scored)
            .sortedByDescending { it.second }
            .map { it.first }
            .take(MAX_MANUAL_RESULTS)
    }

    /** Stores a song the user picked by hand, so a playlist can hold it. */
    suspend fun adopt(song: RemoteSong) = store.store(song)

    /**
     * Looks the songs up one after the other. A failed lookup (no network, a refused request)
     * counts as not found for that song, the rest goes on, but a cancelled one stops it.
     *
     * @param onProgress called with how many are done and how many there are
     */
    suspend fun resolveAll(
        wanted: List<WantedTrack>,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): ResolveResult {
        val songs = mutableListOf<RemoteSong>()
        val notFound = mutableListOf<WantedTrack>()
        val errored = mutableListOf<WantedTrack>()
        var lastError: String? = null
        wanted.forEachIndexed { index, track ->
            try {
                val song = resolve(track)
                if (song != null) songs += song else notFound += track
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errored += track
                lastError = e.message ?: e.javaClass.simpleName
            }
            onProgress(index + 1, wanted.size)
            // Many requests in a row are answered with errors by YouTube, so they are spread out
            delay(PACE_MS)
        }
        // The songs whose request failed get one more round after a pause
        var failed = 0
        if (errored.isNotEmpty()) {
            delay(SECOND_ROUND_PAUSE_MS)
            errored.forEach { track ->
                try {
                    val song = resolve(track)
                    if (song != null) songs += song else notFound += track
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    notFound += track
                    failed++
                    lastError = e.message ?: e.javaClass.simpleName
                }
                delay(PACE_MS)
            }
        }
        // The missing ones keep the order of the list
        val missing = wanted.filter { it in notFound }
        return ResolveResult(songs, missing, failed, if (failed > 0) lastError else null)
    }

    private companion object {
        const val ATTEMPTS = 3
        const val RETRY_PAUSE_MS = 1_200L
        const val PACE_MS = 50L
        const val SECOND_ROUND_PAUSE_MS = 4_000L
        const val GOOD_SCORE = 0.5
        const val MAX_MANUAL_RESULTS = 15
        val STOP_WORDS = setOf("feat", "ft", "featuring", "with", "mit", "and", "und", "the", "official", "video", "audio")

        fun fold(text: String): String =
            java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "").lowercase()

        fun words(text: String): List<String> =
            fold(text).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() && it !in STOP_WORDS }.distinct()

        /** The share of the typed words that are found in title, artists or album of [song]. */
        fun score(words: List<String>, song: RemoteSong): Double {
            if (words.isEmpty()) return 0.0
            val haystack = fold(
                listOfNotNull(song.song.name).plus(song.artists.mapNotNull { it.name })
                    .plus(listOfNotNull(song.album?.name)).joinToString(" ")
            )
            return words.count { it in haystack }.toDouble() / words.size
        }

        /** The texts a wanted song is searched by: as given, then cleaned of brackets and "feat." parts. */
        fun wantedQueries(wanted: WantedTrack): List<String> {
            val artist = wanted.artists.firstOrNull().orEmpty()
            val title = wanted.title
            val cleanTitle = clean(title)
            val artists = wanted.artists.joinToString(" ")
            return listOf("$title $artist", "$cleanTitle $artist", "$cleanTitle $artists", cleanTitle, "$artist $cleanTitle")
                .map { it.trim().replace(Regex("\\s+"), " ") }
                .filter { it.isNotBlank() }
                .distinct()
        }

        /** [text] without bracketed parts, "feat." endings, a trailing " - Remastered ..." and loose punctuation. */
        fun clean(text: String): String = text
            .replace(Regex("[\\(\\[][^\\)\\]]*[\\)\\]]"), " ")
            .replace(Regex("(?i)\\b(feat|ft|featuring)\\.?\\b.*$"), " ")
            .replace(Regex("\\s[-–—]\\s.*$"), " ")
            .replace(Regex("\\s+"), " ").trim()

        /** The spellings searched for: as typed, cleaned and, for "A - B", also "B A". */
        fun queryVariants(query: String): List<String> {
            val raw = query.trim().replace(Regex("\\s+"), " ")
            val cleaned = raw
                .replace(Regex("[\\(\\[][^\\)\\]]*[\\)\\]]"), " ")
                .replace(Regex("(?i)\\b(feat|ft|featuring)\\.?\\b.*$"), " ")
                .replace(Regex("[-–—&,;:/|\"“”„]+"), " ")
                .replace(Regex("\\s+"), " ").trim()
            val parts = raw.split(Regex("\\s[-–—]\\s"), limit = 2)
            val turned = if (parts.size == 2) listOf("${parts[1].trim()} ${parts[0].trim()}") else emptyList()
            return (listOf(raw, cleaned) + turned).filter { it.isNotBlank() }.distinct()
        }
    }
}

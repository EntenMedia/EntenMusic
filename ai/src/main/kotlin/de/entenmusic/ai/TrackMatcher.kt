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

import java.text.Normalizer
import kotlin.math.abs

/** A song looked for by title and artists, from a chart or another service's playlist. */
data class WantedTrack(
    val title: String,
    val artists: List<String>,
    val durationSeconds: Int? = null,
)

/**
 * Finds the song of a service among search results by title and artists, the way the Spotify
 * import and the charts need it. It does not guess: a song is only taken when its title is the
 * same (after dropping noise like "(feat. X)" or "- Remastered 2011") and it shares an artist. Other
 * versions, "(Live)" or "(Remix)", are other songs and do not match a plain title. Durations that
 * are far apart rule a song out, close ones win over others.
 */
object TrackMatcher {

    /** A longer difference is another version of the song. */
    const val MAX_DURATION_DIFF_SECONDS = 30

    /** The looser try of [bestLoose] still rules out lengths further apart than this. */
    const val LOOSE_DURATION_DIFF_SECONDS = 45

    private const val LOOSE_WANTED_SHARE = 0.8
    private const val LOOSE_FOUND_SHARE = 0.6
    private val VERSION_WORDS = setOf(
        "live", "remix", "karaoke", "instrumental", "cover", "acoustic", "sped", "slowed",
        "reverb", "nightcore", "8d", "tribute", "mashup",
    )

    // " - Remastered 2011", " - 2011 Remaster", " - Single Version", " - Radio Edit", " - Mono"
    private val TITLE_SUFFIX = Regex(
        """\s[-–—]\s*(?:\d{4}\s+)?(?:remaster(?:ed)?(?:\s+\d{4})?|single version|album version|radio edit|stereo|mono)\b.*$""",
        RegexOption.IGNORE_CASE,
    )
    private val DIACRITICS = Regex("""\p{Mn}+""")

    /** The best of [candidates] for [wanted], `null` when none is the song. */
    fun best(wanted: WantedTrack, candidates: List<Track>): Track? {
        val wantedTitle = titleKey(wanted.title)
        val wantedArtists = wanted.artists.map(::fold).filter { it.isNotEmpty() }
        if (wantedTitle.isEmpty() || wantedArtists.isEmpty()) return null

        var best: Track? = null
        var bestScore = Int.MIN_VALUE
        for (candidate in candidates) {
            if (titleKey(candidate.title) != wantedTitle) continue
            if (!sharesArtist(wantedArtists, candidate)) continue

            // A length far off only ranks lower: title and artist are the same, and Spotify and
            // YouTube Music often differ by more than half a minute for the same song
            val score = durationScore(wanted.durationSeconds, candidate.durationSeconds)
                ?: (-abs(wanted.durationSeconds!! - candidate.durationSeconds!!))
            // Strictly better only, so the first of equals (the search's own order) stays
            if (score > bestScore) {
                best = candidate
                bestScore = score
            }
        }
        return best
    }

    /**
     * The second, looser try for when [best] found nothing: the title only has to carry the wanted
     * words (so "Song (Radio Mix)" or "Artist - Song" still match "Song"), an artist only has to
     * share a word, and the lengths may differ by up to [LOOSE_DURATION_DIFF_SECONDS]. Versions the
     * wanted title does not name ("live", "remix", "karaoke", ...) are still ruled out.
     */
    fun bestLoose(wanted: WantedTrack, candidates: List<Track>): Track? {
        val wantedWords = looseWords(wanted.title)
        val wantedArtists = wanted.artists.map(::fold).filter { it.isNotEmpty() }
        if (wantedWords.isEmpty() || wantedArtists.isEmpty()) return null
        val wantedVersions = versionWords(wanted.title)

        var best: Track? = null
        var bestScore = Int.MIN_VALUE
        for (candidate in candidates) {
            if (!(versionWords(candidate.title) - wantedVersions).isEmpty()) continue
            // Once with " - suffix" cut off, once whole without the artist's own words ("Band - Song")
            val artistWords = candidate.artists.flatMap { fold(it).split(' ') }.toSet()
            val options = listOf(
                looseWords(candidate.title),
                looseWords(candidate.title, cutSuffix = false).filter { it !in artistWords },
            ).filter { it.isNotEmpty() }
            val words = options.firstOrNull { option ->
                val common = wantedWords.count { it in option }
                common.toDouble() / wantedWords.size >= LOOSE_WANTED_SHARE &&
                    common.toDouble() / option.size >= LOOSE_FOUND_SHARE
            } ?: continue
            val shared = wantedWords.count { it in words }
            if (!looseArtist(wantedArtists, candidate)) continue
            val seconds = if (wanted.durationSeconds == null || candidate.durationSeconds == null) 0
            else abs(wanted.durationSeconds - candidate.durationSeconds)
            val score = (shared * 100 / words.size) * 10 - seconds
            if (score > bestScore) {
                best = candidate
                bestScore = score
            }
        }
        return best
    }

    /** An artist matches as [sharesArtist] does, or shares a word of three letters or more. */
    private fun looseArtist(wantedArtists: List<String>, candidate: Track): Boolean {
        if (sharesArtist(wantedArtists, candidate)) return true
        val have = candidate.artists.flatMap { fold(it).split(' ') }.filter { it.length >= 3 }.toSet()
        return wantedArtists.flatMap { it.split(' ') }.any { it.length >= 3 && it in have }
    }

    private fun versionWords(title: String): Set<String> =
        fold(title).split(' ').filter { it in VERSION_WORDS }.toSet()

    /** The words of the title without brackets, "feat." parts and " - suffix", and without version words. */
    private fun looseWords(title: String, cutSuffix: Boolean = true): List<String> {
        val bare = title
            .replace(Regex("[\\(\\[][^\\)\\]]*[\\)\\]]"), " ")
            .replace(Regex("(?i)\\b(feat|ft|featuring)\\.?\\b.*$"), " ")
            .let { if (cutSuffix) it.replace(Regex("\\s[-–—]\\s.*$"), " ") else it }
        return fold(bare).split(' ').filter { it.isNotEmpty() && it !in VERSION_WORDS }.distinct()
    }

    private fun titleKey(title: String) = fold(TITLE_SUFFIX.replace(title, ""))

    private fun sharesArtist(wantedArtists: List<String>, candidate: Track): Boolean {
        val have = candidate.artists.map(::fold).filter { it.isNotEmpty() }
        return wantedArtists.any { wanted ->
            have.any { it == wanted || it.contains(wanted) || wanted.contains(it) }
        }
    }

    /** `null` when the lengths are too far apart, otherwise a higher score for closer ones. A song
     * of unknown length scores 0, below any whose length is known to be close. */
    private fun durationScore(wanted: Int?, candidate: Int?): Int? {
        if (wanted == null || candidate == null) return 0
        val diff = abs(wanted - candidate)
        return if (diff > MAX_DURATION_DIFF_SECONDS) null else MAX_DURATION_DIFF_SECONDS * 4 - diff
    }

    /** [normalizeText] and without accents, so "Beyoncé" is "beyonce". */
    private fun fold(text: String): String =
        normalizeText(DIACRITICS.replace(Normalizer.normalize(text, Normalizer.Form.NFD), ""))
}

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

package de.entenmusic.scrobble

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import me.knighthat.kreate3.preferences.Secrets
import okhttp3.OkHttpClient
import okhttp3.Request

/** One line of a ListenBrainz list: a title (artist, song or album) with who made it and how often it was heard. */
data class ListenEntry(val title: String, val artist: String?, val count: Int?, val listenedAt: Long? = null)

/** A ListenBrainz user with a taste like the user's; [percent] is how alike, 0 to 100. */
data class SimilarListener(val name: String, val percent: Int)

/** The songs most heard of [artist] by everyone on ListenBrainz. */
data class ArtistHits(val artist: String, val songs: List<ListenEntry>)

/** How often songs of the years [from] to [to] (a decade, or less at the edges) were heard. */
data class DecadeShare(val from: Int, val to: Int, val listens: Int)

/** The years the heard songs came out in: the decades, most heard first, and the single year heard most. */
data class EraStats(val decades: List<DecadeShare>, val topYear: Int?, val topYearListens: Int)

/** How often music of a genre was heard. */
data class GenreShare(val genre: String, val listens: Int)

/**
 * What ListenBrainz adds to a recap: listeners alike, the hits of the favorite artists of the period,
 * the decades the heard songs came from and the genres heard most.
 */
data class RecapExtras(
    val similar: List<SimilarListener>,
    val hits: List<ArtistHits>,
    val eras: EraStats? = null,
    val genres: List<GenreShare> = emptyList(),
) {
    val isEmpty: Boolean get() = similar.isEmpty() && hits.isEmpty() && eras == null && genres.isEmpty()
}

/** What the lists show. */
enum class ListenKind(val path: String, val array: String, val nameKey: String) {
    ARTISTS("artists", "artists", "artist_name"),
    SONGS("recordings", "recordings", "track_name"),
    ALBUMS("releases", "releases", "release_name"),
}

/** The span of the statistics, the names are the ones of ListenBrainz's `range`. */
enum class ListenRange(val value: String) { WEEK("this_week"), MONTH("this_month"), YEAR("this_year"), ALL("all_time") }

/** Why a list is empty. */
class ListenBrainzException(message: String) : Exception(message)

/**
 * Reads the user's own statistics and listens back from ListenBrainz. The user name is found with
 * the token that is entered for scrobbling, so nothing else has to be typed in.
 */
class ListenBrainzStats(private val client: OkHttpClient, private val json: Json) {

    private var userName: String? = null
    private var userToken: String? = null

    private suspend fun get(path: String, token: String?): JsonObject? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("$BASE/$path")
            .apply { if (token != null) header("Authorization", "Token $token") }
            .build()
        client.newCall(request).execute().use { response ->
            when {
                response.code == 204 -> null
                response.code == 404 -> throw ListenBrainzException("Benutzer bei ListenBrainz nicht gefunden")
                !response.isSuccessful -> throw ListenBrainzException("ListenBrainz antwortet mit ${response.code}")
                else -> json.parseToJsonElement(response.body.string().orEmpty()).jsonObject
            }
        }
    }

    /** Like [get], for answers that may be a list; `null` for no content. */
    private suspend fun getElement(path: String, token: String?): kotlinx.serialization.json.JsonElement? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("$BASE/$path")
            .apply { if (token != null) header("Authorization", "Token $token") }
            .build()
        client.newCall(request).execute().use { response ->
            when {
                response.code == 204 -> null
                response.code == 404 -> null
                !response.isSuccessful -> throw ListenBrainzException("ListenBrainz antwortet mit ${response.code}")
                else -> json.parseToJsonElement(response.body.string().orEmpty())
            }
        }
    }

    private suspend fun user(): String {
        val token = Secrets.LISTENBRAINZ_TOKEN.current().trim()
        if (token.isBlank()) throw ListenBrainzException("Kein ListenBrainz-Token eingetragen (Einstellungen)")
        userName?.takeIf { userToken == token }?.let { return it }
        val answer = get("validate-token", token)
        val name = answer?.get("user_name")?.jsonPrimitive?.contentOrNull
        if (answer?.get("valid")?.jsonPrimitive?.contentOrNull != "true" || name == null)
            throw ListenBrainzException("Das ListenBrainz-Token ist ungültig")
        userName = name
        userToken = token
        return name
    }

    /** The most heard artists, songs or albums of [range]; empty while ListenBrainz has not calculated them yet. */
    suspend fun top(kind: ListenKind, range: ListenRange, count: Int = COUNT): List<ListenEntry> {
        val name = user()
        val payload = get("stats/user/$name/${kind.path}?range=${range.value}&count=$count", null)
            ?.get("payload")?.jsonObject
        val items: JsonArray = payload?.get(kind.array)?.jsonArray ?: return emptyList()
        return items.mapNotNull { item ->
            val o = item.jsonObject
            val title = o[kind.nameKey]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            ListenEntry(
                title,
                if (kind == ListenKind.ARTISTS) null else o["artist_name"]?.jsonPrimitive?.contentOrNull,
                o["listen_count"]?.jsonPrimitive?.intOrNull,
            )
        }
    }

    /** The songs heard last, newest first, also those of other apps and devices. */
    suspend fun recent(count: Int = COUNT): List<ListenEntry> {
        val name = user()
        val listens = get("user/$name/listens?count=$count", null)
            ?.get("payload")?.jsonObject?.get("listens")?.jsonArray ?: return emptyList()
        return listens.mapNotNull { item ->
            val o = item.jsonObject
            val meta = o["track_metadata"]?.jsonObject ?: return@mapNotNull null
            val title = meta["track_name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            ListenEntry(title, meta["artist_name"]?.jsonPrimitive?.contentOrNull, null, o["listened_at"]?.jsonPrimitive?.longOrNull)
        }
    }

    /** Users with the most alike taste, the most alike first. Not tied to a period, ListenBrainz has one list. */
    suspend fun similarListeners(count: Int = SIMILAR): List<SimilarListener> {
        val name = user()
        val answer = getElement("user/$name/similar-users", null) ?: return emptyList()
        val items = (answer as? JsonArray) ?: (answer as? JsonObject)?.get("payload") as? JsonArray ?: return emptyList()
        return items.mapNotNull { item ->
            val o = item.jsonObject
            val other = o["user_name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val similarity = o["similarity"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull() ?: return@mapNotNull null
            SimilarListener(other, (similarity * 100).toInt().coerceIn(0, 100))
        }.sortedByDescending { it.percent }.take(count)
    }

    /**
     * The best known songs of the [artists] most heard in [range]. Artists ListenBrainz has no id
     * for, or no songs of, are left out. Nothing here needs the user to be known beyond the name.
     */
    suspend fun hitsOfTopArtists(range: ListenRange, artists: Int = HIT_ARTISTS, songs: Int = HIT_SONGS): List<ArtistHits> {
        val name = user()
        val payload = get("stats/user/$name/artists?range=${range.value}&count=$artists", null)
            ?.get("payload")?.jsonObject
        val top = payload?.get("artists")?.jsonArray ?: return emptyList()
        return top.mapNotNull { item ->
            val o = item.jsonObject
            val artist = o["artist_name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val mbid = o["artist_mbid"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val recordings = (getElement("popularity/top-recordings-for-artist/$mbid", null) as? JsonArray)
                ?: return@mapNotNull null
            val hits = recordings.mapNotNull { r ->
                val ro = r.jsonObject
                val title = ro["recording_name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                ListenEntry(title, artist, ro["total_listen_count"]?.jsonPrimitive?.intOrNull)
            }.distinctBy { it.title.lowercase() }.take(songs)
            if (hits.isEmpty()) null else ArtistHits(artist, hits)
        }
    }

    /** The release years of the songs heard in [range], grouped to decades; `null` while ListenBrainz has none. */
    suspend fun eras(range: ListenRange): EraStats? {
        val name = user()
        val items = get("stats/user/$name/era-activity?range=${range.value}", null)
            ?.get("payload")?.jsonObject?.get("era_activity")?.jsonArray ?: return null
        val years = items.mapNotNull { item ->
            val o = item.jsonObject
            val year = o["year"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val count = o["listen_count"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            year to count
        }
        return decadesOf(years)
    }

    /**
     * The genres heard most. ListenBrainz gives them per hour of the day and for all time, not for one
     * period, so every recap shows the same list.
     */
    suspend fun genres(count: Int = GENRES): List<GenreShare> {
        val name = user()
        val answer = getElement("stats/user/$name/genre-activity", null) ?: return emptyList()
        val items = (answer as? JsonArray) ?: (answer as? JsonObject)?.get("result") as? JsonArray ?: return emptyList()
        val rows = items.mapNotNull { item ->
            val o = item.jsonObject
            val genre = o["genre"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val listens = o["listen_count"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            genre to listens
        }
        return genresOf(rows, count)
    }

    /**
     * What a recap of [range] gets from ListenBrainz. Never fails: without a token, without a
     * connection or with nothing to say it is empty, and the recap shows nothing of it.
     */
    suspend fun recapExtras(range: ListenRange): RecapExtras {
        val similar = try { similarListeners() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
        val hits = try { hitsOfTopArtists(range) } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
        val eras = try { eras(range) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        val genres = try { genres() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
        return RecapExtras(similar, hits, eras, genres)
    }

    /** The message to show for a failure of the calls above. */
    fun explain(e: Exception): String =
        if (e is CancellationException) throw e else (e as? ListenBrainzException)?.message ?: "Keine Verbindung zu ListenBrainz"

    internal companion object {
        private const val BASE = "https://api.listenbrainz.org/1"
        private const val COUNT = 25
        private const val SIMILAR = 5
        private const val HIT_ARTISTS = 3
        private const val HIT_SONGS = 5
        private const val GENRES = 5
        private const val DECADES = 5

        /** Groups (year, listens) to decades, the most heard first. `null` when nothing was heard. */
        internal fun decadesOf(years: List<Pair<Int, Int>>): EraStats? {
            val valid = years.filter { it.first in 1900..2100 && it.second > 0 }
            if (valid.isEmpty()) return null
            val decades = valid.groupBy { it.first / 10 * 10 }
                .map { (start, rows) -> DecadeShare(start, start + 9, rows.sumOf { it.second }) }
                .sortedWith(compareByDescending<DecadeShare> { it.listens }.thenBy { it.from })
                .take(DECADES)
            val top = valid.maxWithOrNull(compareBy<Pair<Int, Int>> { it.second }.thenByDescending { it.first })
            return EraStats(decades, top?.first, top?.second ?: 0)
        }

        /** Adds the hours of each genre together, the most heard first. */
        internal fun genresOf(rows: List<Pair<String, Int>>, count: Int): List<GenreShare> =
            rows.filter { it.first.isNotBlank() && it.second > 0 }
                .groupBy { it.first.trim().lowercase() }
                .map { (_, same) -> GenreShare(same.first().first.trim(), same.sumOf { it.second }) }
                .sortedWith(compareByDescending<GenreShare> { it.listens }.thenBy { it.genre })
                .take(count)
    }
}

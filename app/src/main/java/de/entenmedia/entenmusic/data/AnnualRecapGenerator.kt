package de.entenmedia.entenmusic.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/**
 * Creates an idempotent recap for the last fully completed local calendar year.
 * All reads/writes are performed by the caller on Dispatchers.IO.
 */
object AnnualRecapGenerator {
    fun generatePreviousYearIfMissing(
        music: TrackDatabase,
        radio: RadioDatabase,
        nowMillis: Long = System.currentTimeMillis()
    ): AnnualRecap? {
        val current = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val year = current.get(Calendar.YEAR) - 1
        if (year < 2000 || music.getAnnualRecap(year) != null) return null

        val start = Calendar.getInstance().apply {
            clear()
            set(year, Calendar.JANUARY, 1, 0, 0, 0)
        }.timeInMillis
        val end = Calendar.getInstance().apply {
            clear()
            set(year + 1, Calendar.JANUARY, 1, 0, 0, 0)
        }.timeInMillis

        val topTracks = music.getTopTracksBetween(start, end, 10)
        val genres = music.getGenreListeningSummariesBetween(start, end, 100)
        val genreTracks = JSONObject()
        genres.forEach { genre ->
            val songs = JSONArray()
            music.getTopTracksForGenreBetween(genre.genre, start, end, 10).forEach { track ->
                songs.put(JSONObject()
                    .put("title", track.title)
                    .put("playCount", track.playCount)
                    .put("lastPlayedAt", track.lastPlayedAt))
            }
            genreTracks.put(genre.genre, songs)
        }

        val monthlyListening = JSONArray()
        for (month in 1..12) {
            val monthStart = Calendar.getInstance().apply {
                clear()
                set(year, month - 1, 1, 0, 0, 0)
            }.timeInMillis
            val monthEnd = Calendar.getInstance().apply {
                clear()
                set(year, month, 1, 0, 0, 0)
            }.timeInMillis
            monthlyListening.put(JSONObject()
                .put("month", month)
                .put("listeningTimeMs", music.getTotalListeningDurationBetween(monthStart, monthEnd)))
        }

        val trackJson = JSONArray()
        topTracks.forEach { track ->
            trackJson.put(JSONObject()
                .put("title", track.title)
                .put("playCount", track.playCount)
                .put("lastPlayedAt", track.lastPlayedAt))
        }

        val radioJson = JSONObject()
        val stations = JSONArray()
        radio.getStationRankingsBetween(start, end, 100).forEach { station ->
            stations.put(JSONObject()
                .put("name", station.name)
                .put("listeningTimeMs", station.listeningTimeMs)
                .put("sessionCount", station.sessionCount))
        }
        val radioSongs = JSONArray()
        radio.getTopRadioSongsBetween(start, end, 100).forEach { song ->
            radioSongs.put(JSONObject()
                .put("title", song.title)
                .put("artist", song.artist ?: JSONObject.NULL)
                .put("airplayCount", song.airplayCount)
                .put("lastHeardAt", song.lastHeardAt))
        }
        radioJson.put("stations", stations)
        radioJson.put("songs", radioSongs)

        val recap = AnnualRecap(
            year = year,
            createdAt = nowMillis,
            totalMusicListeningMs = music.getTotalListeningDurationBetween(start, end),
            mostActiveMonth = music.getMostActiveMonthSince(start, end),
            topTrackTitle = topTracks.firstOrNull()?.title,
            topArtist = music.getTopArtistsBetween(start, end, 1).firstOrNull()?.name,
            topAlbum = music.getTopAlbumsBetween(start, end, 1).firstOrNull()?.name,
            topGenre = genres.firstOrNull()?.genre,
            topTracksJson = trackJson.toString(),
            genreTopTracksJson = genreTracks.toString(),
            radioSummaryJson = radioJson.toString(),
            monthlyListeningJson = monthlyListening.toString()
        )
        music.saveAnnualRecap(recap)
        return recap
    }
}

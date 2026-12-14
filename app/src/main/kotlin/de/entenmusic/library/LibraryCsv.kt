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
package de.entenmusic.library

import me.knighthat.kreate3.model.Origin
import me.knighthat.kreate3.database.model.UserSongView

/**
 * The songs of the library as a CSV text for spreadsheets or other apps: title, artists, album,
 * length, the video id and link of a YouTube song, and what the user thinks of it. Quoted as RFC 4180
 * says, lines end with CRLF, a field that would run as a formula is kept as text.
 */
internal fun libraryCsv(songs: List<UserSongView>): String {
    val lines = ArrayList<String>(songs.size + 1)
    lines += listOf("Titel", "Interpreten", "Album", "Dauer", "Quelle", "Video-ID", "Link", "Bewertung").joinToString(",")
    songs.forEach { song ->
        val seconds = song.duration?.inWholeSeconds
        val youtube = song.origin == Origin.YOUTUBE
        val liked = song.likedAt
        val rating = when {
            liked == null -> ""
            liked.toEpochMilliseconds() >= 0 -> "Favorit"
            else -> "Abgelehnt"
        }
        lines += listOf(
            song.name.orEmpty(),
            song.artists.joinToString(", "),
            song.albumName.orEmpty(),
            if (seconds == null) "" else "%d:%02d".format(seconds / 60, seconds % 60),
            song.origin.name,
            if (youtube) song.songId else "",
            if (youtube) "https://music.youtube.com/watch?v=${song.songId}" else "",
            rating,
        ).joinToString(",") { csvField(it) }
    }
    return lines.joinToString("\r\n", postfix = "\r\n")
}

/** The listening history as a CSV text: when, title, artists, album, the video id and link of a YouTube song. */
internal fun historyCsv(plays: List<me.knighthat.kreate3.database.model.PeriodPlay>): String {
    val zone = java.time.ZoneId.systemDefault()
    val format = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    val lines = ArrayList<String>(plays.size + 1)
    lines += listOf("Zeitpunkt", "Titel", "Interpreten", "Album", "Quelle", "Video-ID", "Link").joinToString(",")
    plays.forEach { play ->
        val song = play.song
        val youtube = song.origin == Origin.YOUTUBE
        lines += listOf(
            java.time.Instant.ofEpochMilli(play.playedAt.toEpochMilliseconds()).atZone(zone).format(format),
            song.name.orEmpty(),
            song.artists.joinToString(", "),
            song.albumName.orEmpty(),
            song.origin.name,
            if (youtube) song.songId else "",
            if (youtube) "https://music.youtube.com/watch?v=${song.songId}" else "",
        ).joinToString(",") { csvField(it) }
    }
    return lines.joinToString("\r\n", postfix = "\r\n")
}

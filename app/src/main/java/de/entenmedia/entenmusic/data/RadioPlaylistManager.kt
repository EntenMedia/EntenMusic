package de.entenmedia.entenmusic.data

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets

data class ParsedM3uPlaylist(
    val name: String,
    val stations: List<ImportedRadioStation>
)

/** Parses extended M3U radio directories and resolves relative stream URLs safely. */
object RadioM3uParser {
    fun parse(
        content: String,
        playlistUrl: String,
        fallbackName: String = "Radio-Playlist",
        allowRelativeUrls: Boolean = true
    ): ParsedM3uPlaylist {
        require(content.toByteArray(StandardCharsets.UTF_8).size <= MAX_PLAYLIST_BYTES) {
            "Die M3U-Datei ist größer als 5 MB."
        }
        val lines = content.removePrefix("\uFEFF").lineSequence().map(String::trim).toList()
        require(lines.any { it.equals("#EXTM3U", ignoreCase = true) }) {
            "Die Datei enthält keinen gültigen M3U-Playlist-Kopf."
        }
        require(lines.none { it.startsWith("#EXT-X-", ignoreCase = true) }) {
            "HLS-Videostream-Playlists werden nicht als Radiolisten importiert."
        }
        var pendingName: String? = null
        var pendingGenre: String? = null
        var playlistName = fallbackName.trim().ifBlank { "Radio-Playlist" }
        val stations = linkedMapOf<String, ImportedRadioStation>()
        lines.forEach { line ->
            when {
                line.startsWith("#PLAYLIST:", ignoreCase = true) ->
                    playlistName = line.substringAfter(':').trim().take(100).ifBlank { playlistName }
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val info = line.substringAfter(':')
                    pendingName = info.substringAfter(',', "").trim()
                        .ifBlank { extractAttribute(info, "tvg-name") ?: "Unbenannter Sender" }.take(100)
                    pendingGenre = extractAttribute(info, "group-title")
                }
                line.isNotEmpty() && !line.startsWith("#") -> {
                    val resolved = runCatching {
                        val candidate = URI(line)
                        when {
                            candidate.isAbsolute -> candidate.toString()
                            allowRelativeUrls -> URI(playlistUrl).resolve(candidate).toString()
                            else -> null
                        }
                    }.getOrNull()
                    if (resolved != null && RadioStreamUrl.isSupported(resolved)) {
                        val name = pendingName?.takeIf(String::isNotBlank)
                            ?: resolved.substringAfterLast('/').substringBefore('?').take(100).ifBlank { "Radiosender" }
                        stations[resolved] = ImportedRadioStation(name, resolved, pendingGenre)
                    }
                    pendingName = null
                    pendingGenre = null
                }
            }
        }
        require(stations.isNotEmpty()) { "In der M3U-Datei wurden keine gültigen HTTP-/HTTPS-Radiosender gefunden." }
        return ParsedM3uPlaylist(playlistName, stations.values.toList())
    }

    private fun extractAttribute(info: String, attribute: String): String? {
        val regex = Regex("""(?:^|\s)${Regex.escape(attribute)}="([^"]*)"""", RegexOption.IGNORE_CASE)
        return regex.find(info)?.groupValues?.getOrNull(1)?.trim()?.takeIf(String::isNotEmpty)
    }

    const val MAX_PLAYLIST_BYTES = 5 * 1024 * 1024
}

/** Converts network/parser exceptions into short user-facing messages without exposing playlist URLs. */
object RadioM3uErrorMessage {
    fun format(error: Throwable): String {
        val raw = error.message?.replace(Regex("""https?://\S+""", RegexOption.IGNORE_CASE), "Playlist-Adresse")
            ?.replace(Regex("""[\r\n\t]+"""), " ")
            ?.trim()
            .orEmpty()
        return raw.takeIf(String::isNotBlank)?.take(140) ?: "Unbekannter Fehler"
    }
}

/** Small bounded HTTP client; caller must enforce the current network/data policy before calling. */
object RadioM3uDownloader {
    fun download(url: String): String {
        require(RadioStreamUrl.isSupported(url)) { "Ungültige M3U-Playlist-Adresse." }
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = true
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("Accept", "audio/x-mpegurl, application/vnd.apple.mpegurl, text/plain, */*")
            connection.setRequestProperty("User-Agent", "EntenMusic/0.2")
            connection.connect()
            val status = connection.responseCode
            require(status in 200..299) { "Playlist-Server antwortet mit HTTP $status." }
            val length = connection.contentLengthLong
            require(length <= RadioM3uParser.MAX_PLAYLIST_BYTES || length < 0L) {
                "Die M3U-Datei ist größer als 5 MB."
            }
            val output = StringBuilder()
            connection.inputStream.bufferedReader(StandardCharsets.UTF_8).use { reader ->
                val buffer = CharArray(8192)
                var total = 0
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= RadioM3uParser.MAX_PLAYLIST_BYTES) { "Die M3U-Datei ist größer als 5 MB." }
                    output.append(buffer, 0, count)
                }
            }
            return output.toString()
        } finally {
            connection.disconnect()
        }
    }
}


/** Creates portable extended-M3U backups from the currently visible radio catalogue. */
object RadioM3uExporter {
    fun export(stations: List<RadioStation>, favoritesOnly: Boolean = false): String {
        val selected = stations
            .filter { !favoritesOnly || it.isFavorite }
            .distinctBy { it.streamUrl }
            .sortedWith(compareBy<RadioStation> { it.genre.orEmpty().lowercase() }.thenBy { it.name.lowercase() })
        require(selected.isNotEmpty()) {
            if (favoritesOnly) "Es sind keine Radio-Favoriten zum Exportieren vorhanden."
            else "Es sind keine Radiosender zum Exportieren vorhanden."
        }
        return buildString {
            append("#EXTM3U\n")
            append("#PLAYLIST:")
            append(if (favoritesOnly) "EntenMusic Radio-Favoriten" else "EntenMusic Radio-Sender")
            append('\n')
            selected.forEach { station ->
                val safeName = station.name.replace(Regex("""[\r\n]+"""), " ").replace(",", " ").trim()
                val safeGenre = station.genre?.replace(Regex("""[\r\n"]+"""), " ")?.trim()
                append("#EXTINF:-1")
                if (!safeGenre.isNullOrBlank()) append(" group-title=\"").append(safeGenre).append('"')
                append(',').append(safeName).append('\n')
                append(station.streamUrl.trim()).append('\n')
            }
        }
    }
}


/** Reads user-selected M3U backup files with a strict size limit. */
object RadioM3uFileReader {
    fun read(input: InputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= RadioM3uParser.MAX_PLAYLIST_BYTES) {
                "Die M3U-Datei ist größer als 5 MB."
            }
            output.write(buffer, 0, count)
        }
        return output.toString(StandardCharsets.UTF_8.name())
    }
}

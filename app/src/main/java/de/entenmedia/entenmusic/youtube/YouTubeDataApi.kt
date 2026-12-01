package de.entenmedia.entenmusic.youtube

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class YouTubeVideo(val videoId: String, val title: String, val channelTitle: String, val description: String, val thumbnailUrl: String?)
data class YouTubePlaylist(val playlistId: String, val title: String, val channelTitle: String, val itemCount: Int, val thumbnailUrl: String?)
data class YouTubePlaylistEntry(val videoId: String, val title: String, val channelTitle: String, val position: Int, val thumbnailUrl: String?)
data class YouTubePage<T>(val items: List<T>, val nextPageToken: String?)

class YouTubeApiException(val httpCode: Int, message: String, val reason: String? = null) : Exception(message)

/** Read-only YouTube Data API v3 client. It does not expose a YouTube Music streaming API. */
class YouTubeDataApi(
    private val apiKey: String?,
    private val accessTokenProvider: suspend () -> String? = { null }
) {
    suspend fun searchVideos(query: String, pageToken: String? = null, maxResults: Int = 25): YouTubePage<YouTubeVideo> {
        require(query.isNotBlank()) { "Search query must not be blank." }
        val params = YouTubeSearchParameters.build(query, pageToken, maxResults)
        val json = request("search", params)
        val items = json.optJSONArray("items") ?: return YouTubePage(emptyList(), null)
        val videos = buildList {
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                val id = item.optJSONObject("id")?.optString("videoId").orEmpty()
                val snippet = item.optJSONObject("snippet") ?: continue
                if (id.isBlank()) continue
                add(YouTubeVideo(id, snippet.optString("title"), snippet.optString("channelTitle"),
                    snippet.optString("description"), thumbnail(snippet)))
            }
        }
        return YouTubePage(videos, json.optString("nextPageToken").takeIf(String::isNotBlank))
    }

    suspend fun listMyPlaylists(pageToken: String? = null): YouTubePage<YouTubePlaylist> {
        val params = linkedMapOf("part" to "snippet,contentDetails", "mine" to "true", "maxResults" to "50")
        pageToken?.takeIf(String::isNotBlank)?.let { params["pageToken"] = it }
        val json = request("playlists", params, requireAuthorization = true)
        val items = json.optJSONArray("items") ?: return YouTubePage(emptyList(), null)
        val playlists = buildList {
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                val id = item.optString("id")
                val snippet = item.optJSONObject("snippet") ?: continue
                if (id.isBlank()) continue
                add(YouTubePlaylist(id, snippet.optString("title"), snippet.optString("channelTitle"),
                    item.optJSONObject("contentDetails")?.optInt("itemCount") ?: 0, thumbnail(snippet)))
            }
        }
        return YouTubePage(playlists, json.optString("nextPageToken").takeIf(String::isNotBlank))
    }

    suspend fun listPlaylistItems(playlistId: String, pageToken: String? = null): YouTubePage<YouTubePlaylistEntry> {
        require(playlistId.isNotBlank()) { "Playlist ID must not be blank." }
        val params = linkedMapOf("part" to "snippet,contentDetails", "playlistId" to playlistId, "maxResults" to "50")
        pageToken?.takeIf(String::isNotBlank)?.let { params["pageToken"] = it }
        val json = request("playlistItems", params, requireAuthorization = true)
        val items = json.optJSONArray("items") ?: return YouTubePage(emptyList(), null)
        val entries = buildList {
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                val snippet = item.optJSONObject("snippet") ?: continue
                val content = item.optJSONObject("contentDetails")
                val videoId = content?.optString("videoId").orEmpty()
                    .ifBlank { snippet.optJSONObject("resourceId")?.optString("videoId").orEmpty() }
                if (videoId.isBlank()) continue
                add(YouTubePlaylistEntry(videoId, snippet.optString("title"),
                    snippet.optString("videoOwnerChannelTitle").ifBlank { snippet.optString("channelTitle") },
                    snippet.optInt("position", index), thumbnail(snippet)))
            }
        }
        return YouTubePage(entries, json.optString("nextPageToken").takeIf(String::isNotBlank))
    }

    private suspend fun request(resource: String, params: Map<String, String>, requireAuthorization: Boolean = false): JSONObject =
        withContext(Dispatchers.IO) {
            val token = accessTokenProvider()
            if (requireAuthorization && token.isNullOrBlank()) {
                throw YouTubeApiException(401, "A connected YouTube account is required.")
            }
            if (apiKey.isNullOrBlank() && token.isNullOrBlank()) {
                throw YouTubeApiException(400, "A YouTube Data API key or account authorization is required.")
            }
            val url = YouTubeApiRequest.buildUrl(resource, params, apiKey)
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                token?.takeIf(String::isNotBlank)?.let { setRequestProperty("Authorization", "Bearer $it") }
            }
            try {
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                    val result = StringBuilder()
                    val buffer = CharArray(4096)
                    var total = 0
                    while (true) {
                        val count = reader.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_RESPONSE_CHARS) throw YouTubeApiException(code, "YouTube API response exceeded the size limit.")
                        result.append(buffer, 0, count)
                    }
                    result.toString()
                }.orEmpty()
                if (code !in 200..299) {
                    val error = runCatching { JSONObject(body).optJSONObject("error") }.getOrNull()
                    val message = error?.optString("message").orEmpty().ifBlank { "YouTube API request failed." }
                    val reason = error?.optJSONArray("errors")?.optJSONObject(0)?.optString("reason")
                        ?.takeIf(String::isNotBlank)
                    throw YouTubeApiException(code, message, reason)
                }
                JSONObject(body)
            } finally {
                connection.disconnect()
            }
        }

    private fun thumbnail(snippet: JSONObject): String? {
        val thumbnails = snippet.optJSONObject("thumbnails") ?: return null
        return listOf("high", "medium", "default").firstNotNullOfOrNull { key ->
            thumbnails.optJSONObject(key)?.optString("url")?.takeIf(String::isNotBlank)
        }
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 15_000
        const val MAX_RESPONSE_CHARS = 1_000_000
    }
}

internal object YouTubeApiRequest {
    private const val BASE_URL = "https://www.googleapis.com/youtube/v3/"
    private val allowedResources = setOf("search", "playlists", "playlistItems")

    fun buildUrl(resource: String, params: Map<String, String>, apiKey: String?): String {
        require(resource in allowedResources) { "Unsupported YouTube API resource." }
        val allParams = LinkedHashMap(params)
        apiKey?.takeIf(String::isNotBlank)?.let { allParams["key"] = it }
        val query = allParams.entries.joinToString("&") { (key, value) ->
            "${encode(key)}=${encode(value)}"
        }
        return BASE_URL + resource + if (query.isEmpty()) "" else "?$query"
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())
}


internal object YouTubeSearchParameters {
    fun build(query: String, pageToken: String?, maxResults: Int): LinkedHashMap<String, String> {
        val params = linkedMapOf(
            "part" to "snippet",
            "type" to "video",
            "q" to query.trim(),
            "regionCode" to "DE",
            "relevanceLanguage" to "de",
            "videoCategoryId" to "10",
            "safeSearch" to "strict",
            "maxResults" to maxResults.coerceIn(1, 50).toString()
        )
        pageToken?.takeIf(String::isNotBlank)?.let { params["pageToken"] = it }
        return params
    }
}

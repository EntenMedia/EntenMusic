/*
 * YouTube session validation for EntenMusic.
 * The request shape and session handling are based on Kreate:
 * https://github.com/knighthat/Kreate (GPL-3.0).
 * Distributed under GPL-3.0-or-later.
 */
package de.entenmedia.entenmusic.youtube

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Checks whether YouTube accepts the stored signed-in session using the same account-menu
 * endpoint and WEB_REMIX request identity used by Kreate. This only validates the user's
 * existing session; it does not create, refresh, or bypass account credentials.
 */
object YouTubeSessionValidator {
    suspend fun check(session: YouTubeSession): Boolean = withContext(Dispatchers.IO) {
        val locale = Locale.getDefault()
        val language = locale.language.ifBlank { "en" } +
            locale.country.takeIf(String::isNotBlank)?.let { "-$it" }.orEmpty()
        val region = locale.country.ifBlank { "US" }
        val payload = JSONObject()
            .put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", CLIENT_NAME)
                        .put("clientVersion", CLIENT_VERSION)
                        .put("hl", language)
                        .put("gl", region)
                ).apply {
                    if (session.pageId.isNotBlank()) {
                        put("user", JSONObject().put("onBehalfOfUser", session.pageId))
                    }
                }
            )
            .toString()

        val connection = (URL("$BASE_URL/account/account_menu?prettyPrint=false")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 15_000
            doOutput = true
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Origin", ORIGIN)
            setRequestProperty("Referer", "$ORIGIN/")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("X-YouTube-Client-Name", CLIENT_ID)
            setRequestProperty("X-YouTube-Client-Version", CLIENT_VERSION)
            setRequestProperty("Cookie", session.cookieHeader)
            setRequestProperty("Authorization", session.authorizationHeader(ORIGIN) ?: "")
            setRequestProperty("X-Goog-AuthUser", "0")
            setRequestProperty("X-Origin", ORIGIN)
        }

        try {
            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val responseStream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = responseStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                throw IllegalStateException("YouTube antwortete mit HTTP $status.")
            }

            val response = JSONObject(responseText)
            val tracking = response.optJSONObject("responseContext")
                ?.optJSONArray("serviceTrackingParams")
            if (tracking != null) {
                for (i in 0 until tracking.length()) {
                    val params = tracking.optJSONObject(i)?.optJSONArray("params") ?: continue
                    for (j in 0 until params.length()) {
                        val item = params.optJSONObject(j) ?: continue
                        val key = item.optString("key")
                        if ((key == "logged_in" || key == "yt_li") &&
                            item.optString("value") == "0"
                        ) return@withContext false
                    }
                }
            }
            true
        } finally {
            connection.disconnect()
        }
    }

    private const val BASE_URL = "https://music.youtube.com/youtubei/v1"
    private const val ORIGIN = "https://music.youtube.com"
    private const val CLIENT_NAME = "WEB_REMIX"
    private const val CLIENT_ID = "67"
    private const val CLIENT_VERSION = "1.20261011.16.00"
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/140.0.0.0 Safari/537.36"
}

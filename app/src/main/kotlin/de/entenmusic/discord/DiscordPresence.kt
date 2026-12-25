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

package de.entenmusic.discord

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import me.knighthat.kreate3.preferences.Preferences
import me.knighthat.kreate3.preferences.Secrets
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject

/**
 * Shows the song that plays as "Listening to EntenMusic" on the person's Discord profile.
 *
 * Discord has no way for an app on the phone to do this with an official login, so this signs in
 * to Discord's gateway the way a Discord client does, with the person's own user token. Discord's
 * terms forbid automating a user account, the account can be banned for it. That is why this is
 * off by default and the settings say so. The token stays on the device (encrypted secret) and goes
 * only to Discord.
 */
object DiscordPresence {
    /** Off until the feature works, it comes with a later update. */
    const val AVAILABLE = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient()
    private var socket: WebSocket? = null
    private var beat: Job? = null
    private var retry: Job? = null
    private var sequence: Int? = null
    private var ready = false
    private var activity: JSONObject? = null

    /** What the connection did last, for the settings. */
    private val _status = kotlinx.coroutines.flow.MutableStateFlow("")
    val status: kotlinx.coroutines.flow.StateFlow<String> = _status

    /** Shows [title] by [artist]; [startedAt] and [endsAt] are epoch milliseconds, [endsAt] 0 when unknown. */
    @Synchronized
    fun show(title: String, artist: String, startedAt: Long, endsAt: Long) {
        if (!enabled()) return
        val timestamps = JSONObject().put("start", startedAt)
        if (endsAt > startedAt) timestamps.put("end", endsAt)
        activity = JSONObject()
            .put("name", "EntenMusic")
            .put("type", 2)
            .put("details", title)
            .put("state", artist.ifBlank { "-" })
            .put("timestamps", timestamps)
        connectOrPush()
    }

    /** Removes the song from the profile, the connection stays for the next one. */
    @Synchronized
    fun clear() {
        activity = null
        if (socket != null && ready) push()
    }

    /** Closes the connection, for a switched off setting and for the end of the service. */
    @Synchronized
    fun stop() {
        retry?.cancel()
        beat?.cancel()
        socket?.close(1000, null)
        socket = null
        ready = false
        activity = null
    }

    /** Signs in once with the saved token to see whether Discord accepts it; the result lands in [status]. */
    @Synchronized
    fun test() {
        stop()
        if (Secrets.DISCORD_TOKEN.value.isBlank()) {
            _status.value = "Kein Token gespeichert"
            return
        }
        testing = true
        connect()
    }

    private var testing = false

    private fun enabled() = AVAILABLE && Preferences.DISCORD_PRESENCE.value && Secrets.DISCORD_TOKEN.value.isNotBlank()

    private fun connectOrPush() {
        if (socket == null) connect() else if (ready) push()
    }

    private fun connect() {
        _status.value = "Verbinde ..."
        val request = Request.Builder().url("wss://gateway.discord.gg/?v=10&encoding=json").build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                de.entenmusic.debuglog.DebugLog.i("Discord", "gateway open") // DEBUGLOG-TEMP
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    handle(webSocket, JSONObject(text))
                } catch (e: Exception) {
                    de.entenmusic.debuglog.DebugLog.w("Discord", "message failed: $e") // DEBUGLOG-TEMP
                    _status.value = "Fehler: ${e.message}"
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                de.entenmusic.debuglog.DebugLog.i("Discord", "closing $code $reason") // DEBUGLOG-TEMP
                webSocket.close(code, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) =
                lost(webSocket, "Getrennt ($code" + (if (reason.isBlank()) ")" else ", $reason)"))

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) =
                lost(webSocket, "Fehler: ${t.message}")
        })
    }

    @Synchronized
    private fun handle(webSocket: WebSocket, message: JSONObject) {
        if (webSocket !== socket) return
        de.entenmusic.debuglog.DebugLog.i("Discord", "op=${message.optInt("op")} t=${message.optString("t")}") // DEBUGLOG-TEMP
        if (!message.isNull("s")) sequence = message.getInt("s")
        when (message.getInt("op")) {
            // Hello: the interval to send a heartbeat in, then the sign-in
            10 -> {
                val interval = message.getJSONObject("d").getLong("heartbeat_interval")
                beat?.cancel()
                beat = scope.launch {
                    while (isActive) {
                        delay(interval)
                        webSocket.send(JSONObject().put("op", 1).put("d", sequence ?: JSONObject.NULL).toString())
                    }
                }
                webSocket.send(identify().toString())
            }
            // Heartbeat asked for
            1 -> webSocket.send(JSONObject().put("op", 1).put("d", sequence ?: JSONObject.NULL).toString())
            // Dispatch: READY after a good sign-in
            0 -> if (message.optString("t") == "READY") {
                ready = true
                if (testing) {
                    testing = false
                    _status.value = "Test bestanden: Discord hat den Token angenommen"
                    // Without the switch on, the test connection does not stay open
                    if (!Preferences.DISCORD_PRESENCE.value) {
                        socket?.close(1000, null)
                        socket = null
                        ready = false
                        beat?.cancel()
                        return
                    }
                } else {
                    _status.value = "Verbunden"
                }
                push()
            }
            // Invalid session: the token was refused
            9 -> {
                testing = false
                _status.value = "Discord hat die Anmeldung abgelehnt (Token falsch?)"
                socket?.close(1000, null)
                socket = null
                ready = false
                beat?.cancel()
            }
        }
    }

    private fun identify(): JSONObject = JSONObject()
        .put("op", 2)
        .put(
            "d",
            JSONObject()
                .put("token", Secrets.DISCORD_TOKEN.value.trim().trim('"'))
                .put("capabilities", 0)
                .put(
                    "properties",
                    JSONObject().put("os", "Android").put("browser", "Discord Android").put("device", "android"),
                )
                .put("presence", presence()),
        )

    private fun presence(): JSONObject = JSONObject()
        .put("status", "online")
        .put("since", JSONObject.NULL)
        .put("afk", false)
        .put("activities", JSONArray().apply { activity?.let { put(it) } })

    private fun push() {
        socket?.send(JSONObject().put("op", 3).put("d", presence()).toString())
        // So the settings show what Discord was told, and whether anything was sent at all
        _status.value = activity?.let { "Verbunden, gesendet: ${it.optString("details")} (${it.optString("state")})" }
            ?: "Verbunden, nichts gesendet (es spielt nichts)"
    }

    @Synchronized
    private fun lost(webSocket: WebSocket, why: String) {
        if (webSocket !== socket) return
        socket = null
        ready = false
        beat?.cancel()
        testing = false
        _status.value = if (why.contains("4004")) "Discord hat den Token abgelehnt (4004). Bitte den Token neu kopieren." else why
        // A song still shown is sent again after the connection is back
        if (enabled() && activity != null) {
            retry = scope.launch {
                delay(RETRY_MILLIS)
                synchronized(this@DiscordPresence) { if (socket == null && enabled()) connect() }
            }
        }
    }

    private const val RETRY_MILLIS = 15_000L
}

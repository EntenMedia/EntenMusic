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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient()
    private var socket: WebSocket? = null
    private var beat: Job? = null
    private var retry: Job? = null
    private var sequence: Int? = null
    private var ready = false
    private var activity: JSONObject? = null

    /** What the connection did last, for the settings. */
    @Volatile
    var status: String = ""
        private set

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

    private fun enabled() = Preferences.DISCORD_PRESENCE.value && Secrets.DISCORD_TOKEN.value.isNotBlank()

    private fun connectOrPush() {
        if (socket == null) connect() else if (ready) push()
    }

    private fun connect() {
        status = "Verbinde ..."
        val request = Request.Builder().url("wss://gateway.discord.gg/?v=10&encoding=json").build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) = handle(webSocket, JSONObject(text))

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = lost(webSocket, "Getrennt ($code)")

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) =
                lost(webSocket, "Fehler: ${t.message}")
        })
    }

    @Synchronized
    private fun handle(webSocket: WebSocket, message: JSONObject) {
        if (webSocket !== socket) return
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
                status = "Verbunden"
                push()
            }
            // Invalid session: the token was refused
            9 -> {
                status = "Discord hat die Anmeldung abgelehnt (Token falsch?)"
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
                .put("token", Secrets.DISCORD_TOKEN.value.trim())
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
    }

    @Synchronized
    private fun lost(webSocket: WebSocket, why: String) {
        if (webSocket !== socket) return
        socket = null
        ready = false
        beat?.cancel()
        status = why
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

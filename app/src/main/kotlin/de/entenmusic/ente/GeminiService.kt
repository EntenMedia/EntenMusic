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
package de.entenmusic.ente

/*
 * AI architecture, the one door to Gemini (see docs/AI_ARCHITECTURE.md).
 *
 * Every AI call of the app goes through [GeminiService.generate] with an [AiTask]. The model comes
 * from [getModelForTask] and the user's "KI-Modus" ([CloudAiSettings.mode]); no other file names a
 * model or talks to Google. The key is the user's own (entered in the settings, never in the source).
 * What leaves the phone: the prompt, i.e. the wish and titles of songs, never the listening history.
 */

import android.net.ConnectivityManager
import de.entenmusic.ai.AiMode
import de.entenmusic.ai.AiTask
import de.entenmusic.ai.GeminiModels
import de.entenmusic.ai.getModelForTask
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/** Why a call to Gemini failed, in terms the user can act on. */
enum class AiErrorKind { NO_KEY, KEY_INVALID, RATE_LIMIT, MODEL_UNAVAILABLE, BLOCKED, OFFLINE, SERVER, OTHER }

class GeminiException(val kind: AiErrorKind, val detail: String? = null) :
    IOException("${kind.name}: ${detail ?: "-"}")

class GeminiService(
    private val http: OkHttpClient,
    private val settings: CloudAiSettings,
    private val connectivity: ConnectivityManager,
) : EnteLanguageModel {

    override suspend fun status(): ModelStatus =
        if (settings.enabled && settings.apiKey.isNotBlank() && networkAllowed()) ModelStatus.AVAILABLE
        else ModelStatus.UNAVAILABLE

    override suspend fun generate(
        prompt: String,
        task: AiTask,
        json: Boolean,
        systemInstruction: String?,
        temperature: Double?,
    ): String? = withContext(Dispatchers.IO) {
        val primary = getModelForTask(task, settings.mode)
        val body = try {
            send(prompt, primary, json, systemInstruction, temperature)
        } catch (e: GeminiException) {
            if (e.kind == AiErrorKind.RATE_LIMIT &&
                settings.mode == AiMode.AUTO &&
                primary == GeminiModels.FLASH
            ) {
                send(prompt, GeminiModels.FLASH_LITE, json, systemInstruction, temperature)
            } else {
                throw e
            }
        }
        parseAnswer(body)
    }

    /** null when the key and the model answered, otherwise what went wrong, for the settings' test button. */
    suspend fun test(): GeminiException? = withContext(Dispatchers.IO) {
        try {
            generate("Antworte mit dem Wort OK.", AiTask.SHORT_SUMMARY)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: GeminiException) {
            e
        } catch (e: Exception) {
            GeminiException(AiErrorKind.OTHER, e.message)
        }
    }

    private fun networkAllowed(): Boolean {
        if (connectivity.activeNetwork == null) return false
        return !settings.wifiOnly || !connectivity.isActiveNetworkMetered
    }

    private fun send(
        prompt: String,
        model: String,
        json: Boolean,
        systemInstruction: String?,
        temperature: Double?,
    ): String {
        if (settings.apiKey.isBlank()) throw GeminiException(AiErrorKind.NO_KEY)
        val request = Request.Builder()
            .url("$ENDPOINT/$model:generateContent")
            .header("x-goog-api-key", settings.apiKey)
            .post(requestBody(prompt, json, systemInstruction, temperature).toRequestBody(JSON))
            .build()
        try {
            return http.newCall(request).execute().use { response ->
                val body = response.body.string()
                if (!response.isSuccessful) throw classify(response.code, parseError(body))
                body
            }
        } catch (e: GeminiException) {
            throw e
        } catch (e: IOException) {
            throw GeminiException(AiErrorKind.OFFLINE, e.message)
        }
    }

    internal companion object {
        private const val ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models"
        private val JSON = "application/json".toMediaType()
        private val json = Json { ignoreUnknownKeys = true }

        /** [jsonOutput] asks Gemini for a JSON answer only, for the tasks whose answer is parsed. */
        fun requestBody(
            prompt: String,
            jsonOutput: Boolean = false,
            systemInstruction: String? = null,
            temperature: Double? = null,
        ): String = buildJsonObject {
            if (!systemInstruction.isNullOrBlank()) {
                put("systemInstruction", buildJsonObject {
                    put("parts", buildJsonArray { add(buildJsonObject { put("text", systemInstruction) }) })
                })
            }
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("parts", buildJsonArray { add(buildJsonObject { put("text", prompt) }) })
                })
            })
            if (jsonOutput || temperature != null) {
                put("generationConfig", buildJsonObject {
                    if (jsonOutput) put("responseMimeType", "application/json")
                    if (temperature != null) put("temperature", temperature)
                })
            }
        }.toString()

        /** The error for an HTTP [code]: 429 is the free tier's limit, 400/401/403 a key Google doesn't accept. */
        fun classify(code: Int, message: String?): GeminiException = GeminiException(
            when {
                code == 429 -> AiErrorKind.RATE_LIMIT
                code == 404 -> AiErrorKind.MODEL_UNAVAILABLE
                code == 401 || code == 403 -> AiErrorKind.KEY_INVALID
                code == 400 && message?.contains("API key", ignoreCase = true) == true -> AiErrorKind.KEY_INVALID
                code >= 500 -> AiErrorKind.SERVER
                else -> AiErrorKind.OTHER
            },
            "HTTP $code" + (message?.let { ": $it" } ?: ""),
        )

        /** The text of the first answer, null when there is none (a blocked prompt has no candidates). */
        fun parseAnswer(body: String): String? = try {
            json.parseToJsonElement(body).jsonObject["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("content")?.jsonObject?.get("parts")?.jsonArray
                ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                ?.joinToString("")
                ?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }

        /** The message of an error answer, null when the body has none. */
        fun parseError(body: String): String? = try {
            (json.parseToJsonElement(body) as? JsonObject)?.get("error")?.jsonObject
                ?.get("message")?.jsonPrimitive?.contentOrNull
        } catch (_: Exception) {
            null
        }
    }
}

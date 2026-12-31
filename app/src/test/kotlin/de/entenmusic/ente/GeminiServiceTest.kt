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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiServiceTest {

    @Test
    fun theRequestHoldsThePromptAndEscapesIt() {
        assertEquals(
            """{"contents":[{"parts":[{"text":"Sag \"Hi\"\nbitte"}]}]}""",
            GeminiService.requestBody("Sag \"Hi\"\nbitte"),
        )
    }

    @Test
    fun aStructuredTaskAsksForJson() {
        assertTrue(GeminiService.requestBody("x", jsonOutput = true).contains(""""responseMimeType":"application/json""""))
    }

    @Test
    fun systemInstructionAndTemperatureAreIncludedWhenGiven() {
        val body = GeminiService.requestBody(
            prompt = "Hallo",
            jsonOutput = true,
            systemInstruction = "Du bist die Ente.",
            temperature = 0.3,
        )
        assertTrue(body.contains(""""systemInstruction":{"parts":[{"text":"Du bist die Ente."}]}"""))
        assertTrue(body.contains(""""temperature":0.3"""))
        assertTrue(body.contains(""""responseMimeType":"application/json""""))
    }

    @Test
    fun theAnswerIsTheTextOfTheFirstCandidate() {
        val body = """{"candidates":[{"content":{"parts":[{"text":"Hallo "},{"text":"Welt"}],"role":"model"}}]}"""
        assertEquals("Hallo Welt", GeminiService.parseAnswer(body))
    }

    @Test
    fun aBlockedOrEmptyAnswerIsNull() {
        assertNull(GeminiService.parseAnswer("""{"promptFeedback":{"blockReason":"SAFETY"}}"""))
        assertNull(GeminiService.parseAnswer("""{"candidates":[{"content":{"parts":[{"text":"  "}]}}]}"""))
        assertNull(GeminiService.parseAnswer("kein json"))
    }

    @Test
    fun theErrorMessageIsRead() {
        assertEquals(
            "API key not valid",
            GeminiService.parseError("""{"error":{"code":400,"message":"API key not valid","status":"INVALID_ARGUMENT"}}"""),
        )
        assertNull(GeminiService.parseError("<html>"))
    }

    @Test
    fun errorsAreSortedByWhatTheUserCanDo() {
        assertEquals(AiErrorKind.RATE_LIMIT, GeminiService.classify(429, "quota").kind)
        assertEquals(AiErrorKind.KEY_INVALID, GeminiService.classify(403, null).kind)
        assertEquals(AiErrorKind.KEY_INVALID, GeminiService.classify(400, "API key not valid. Please pass a valid API key.").kind)
        assertEquals(AiErrorKind.OTHER, GeminiService.classify(400, "bad request").kind)
        assertEquals(AiErrorKind.MODEL_UNAVAILABLE, GeminiService.classify(404, null).kind)
        assertEquals(AiErrorKind.SERVER, GeminiService.classify(503, null).kind)
    }
}

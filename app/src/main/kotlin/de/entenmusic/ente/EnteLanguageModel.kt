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

import de.entenmusic.ai.AiTask

/** Whether the Ente has a language model right now. */
enum class ModelStatus { UNAVAILABLE, AVAILABLE }

/**
 * The language model of the Ente: Google's Gemini API ([GeminiService]) and nothing else. There is no
 * on-device model and no second provider to fall back to; without a model the Ente keeps to her rules.
 */
interface EnteLanguageModel {
    suspend fun status(): ModelStatus

    /** The model's answer, null when there is none. [task] picks the model. @throws GeminiException when Gemini refuses */
    suspend fun generate(
        prompt: String,
        task: AiTask,
        json: Boolean = false,
        systemInstruction: String? = null,
        temperature: Double? = null,
    ): String?
}

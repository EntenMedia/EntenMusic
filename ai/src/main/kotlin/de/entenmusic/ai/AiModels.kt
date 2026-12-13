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
package de.entenmusic.ai

/*
 * AI architecture, model choice (see docs/AI_ARCHITECTURE.md).
 *
 * The only language model of the app is Google's Gemini API, in two sizes. This file is the single
 * place that knows their names and which task gets which one. Everything else asks
 * [getModelForTask] and never writes a model name itself.
 */

/** The two models of the app. Names are exactly Google's model codes (checked against ai.google.dev). */
object GeminiModels {
    /** Quality and analysis. */
    const val FLASH = "gemini-3.8-flash"

    /** Fast and cheap. */
    const val FLASH_LITE = "gemini-3.5-flash-lite"
}

/** The "KI-Modus" of the settings. */
enum class AiMode {
    /** Smart mix: each task gets the model that suits it. The default. */
    AUTO,

    /** Always the big model. */
    QUALITY,

    /** Always the small model, for the free tier's tight limits. */
    SAVER;

    companion object {
        val DEFAULT = AUTO

        /** The stored name back to a mode, an unknown or empty one gives the default. */
        fun fromName(name: String?): AiMode = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/** What the model is asked to do. [needsQuality] decides the model in [AiMode.AUTO]. */
enum class AiTask(val needsQuality: Boolean) {
    PLAYLIST_GENERATION(true),
    NATURAL_LANGUAGE_SEARCH(true),
    LISTENING_ANALYSIS(true),
    RECOMMENDATION(true),
    TITLE_OR_DESCRIPTION(false),
    TAGS_OR_MOODS(false),
    SEARCH_TERM_NORMALIZATION(false),
    SHORT_SUMMARY(false),
}

/** The model for a [task] in a [mode]. */
fun getModelForTask(task: AiTask, mode: AiMode = AiMode.DEFAULT): String = when (mode) {
    AiMode.QUALITY -> GeminiModels.FLASH
    AiMode.SAVER -> GeminiModels.FLASH_LITE
    AiMode.AUTO -> if (task.needsQuality) GeminiModels.FLASH else GeminiModels.FLASH_LITE
}

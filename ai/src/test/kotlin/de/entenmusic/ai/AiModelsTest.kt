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

import org.junit.Assert.assertEquals
import org.junit.Test

class AiModelsTest {

    @Test
    fun theModelNamesAreGooglesCodes() {
        assertEquals("gemini-3.8-flash", GeminiModels.FLASH)
        assertEquals("gemini-3.5-flash-lite", GeminiModels.FLASH_LITE)
    }

    @Test
    fun theSmartMixGivesQualityTasksTheBigModel() {
        listOf(
            AiTask.PLAYLIST_GENERATION, AiTask.NATURAL_LANGUAGE_SEARCH,
            AiTask.LISTENING_ANALYSIS, AiTask.RECOMMENDATION,
        ).forEach { assertEquals(it.name, GeminiModels.FLASH, getModelForTask(it, AiMode.AUTO)) }
    }

    @Test
    fun theSmartMixGivesSimpleTasksTheSmallModel() {
        listOf(
            AiTask.TITLE_OR_DESCRIPTION, AiTask.TAGS_OR_MOODS,
            AiTask.SEARCH_TERM_NORMALIZATION, AiTask.SHORT_SUMMARY,
        ).forEach { assertEquals(it.name, GeminiModels.FLASH_LITE, getModelForTask(it, AiMode.AUTO)) }
    }

    @Test
    fun maximumQualityIsAlwaysTheBigModelAndTheSaverAlwaysTheSmallOne() {
        AiTask.entries.forEach {
            assertEquals(GeminiModels.FLASH, getModelForTask(it, AiMode.QUALITY))
            assertEquals(GeminiModels.FLASH_LITE, getModelForTask(it, AiMode.SAVER))
        }
    }

    @Test
    fun theDefaultIsTheSmartMixAndUnknownNamesFallBackToIt() {
        assertEquals(AiMode.AUTO, AiMode.DEFAULT)
        assertEquals(AiMode.AUTO, AiMode.fromName(null))
        assertEquals(AiMode.AUTO, AiMode.fromName("gibtsnicht"))
        assertEquals(AiMode.SAVER, AiMode.fromName("SAVER"))
    }
}

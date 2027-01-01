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

/** The kinds of music an everyday command can ask for, each with the searches that find it. */
enum class CommandMood(val queries: List<String>) {
    CALM(listOf("ruhige Musik", "Chill Songs entspannt", "ruhige Akustik Songs")),
    ENERGY(listOf("Party Hits", "Gute Laune Songs", "Power Songs")),
    FOCUS(listOf("Musik zum Konzentrieren", "Lo-Fi zum Lernen", "Instrumental Fokus")),
    SLEEP(listOf("Musik zum Einschlafen", "sanfte Schlafmusik", "ruhiges Klavier")),
}

/**
 * An everyday command the Ente understands by fixed rules, without a language model.
 *
 * @property excludeDays songs heard in the last this many days are left out, `null` to keep all
 * @property favorites play the user's own favorites
 */
data class EnteCommand(val mood: CommandMood?, val excludeDays: Int?, val favorites: Boolean = false) {

    companion object {

        private val MOODS = mapOf(
            CommandMood.CALM to listOf("ruhig", "ruhige", "ruhiges", "ruhigeres", "entspanntes", "entspannt", "entspannendes", "chillig", "chilliges", "chill", "leises"),
            CommandMood.ENERGY to listOf("party", "partymusik", "power", "schnelles", "fröhliches", "fröhlich", "sport", "workout", "gute", "laune"),
            CommandMood.FOCUS to listOf("konzentrieren", "lernen", "arbeiten", "fokus"),
            CommandMood.SLEEP to listOf("schlafen", "einschlafen"),
        )

        private val FAVORITES = listOf("favoriten", "lieblingssongs", "lieblingslieder", "lieblingsmusik")

        /** Words that carry no wish of their own. */
        private val FILLERS = setOf(
            "spiel", "spiele", "mir", "uns", "mal", "bitte", "etwas", "was", "irgendwas", "musik", "songs",
            "lieder", "an", "ab", "ein", "paar", "zum", "zur", "für", "beim", "mit", "meine", "meinen",
            "nichts", "nicht", "noch", "nie", "neues", "neue", "ich", "das", "die", "der", "den", "diese",
            "dieser", "diesen", "dieses", "in", "letzten", "schon", "gehört", "habe", "hab", "heute",
            "woche", "monat", "jahr",
        )

        /**
         * The command [text] is, `null` when it asks for anything more, like an artist or a genre:
         * such a wish is searched as it is.
         */
        fun parse(text: String): EnteCommand? {
            val words = normalizeText(text).split(" ").filter { it.isNotEmpty() }
            val known = MOODS.values.flatten().toSet() + FAVORITES + FILLERS
            if (words.isEmpty() || words.any { it !in known }) return null

            val mood = MOODS.entries.firstOrNull { (_, names) -> words.any { it in names } }?.key
            val favorites = words.any { it in FAVORITES }
            val unheard = "gehört" in words && words.any { it == "nicht" || it == "nichts" || it == "nie" }
            val days = when {
                !unheard -> null
                "nie" in words -> 3650
                "heute" in words -> 1
                "monat" in words -> 30
                "jahr" in words -> 365
                else -> 7
            }
            if (mood == null && days == null && !favorites) return null
            // A mood can't be told from the favorites themselves, that wish is searched
            if (favorites && mood != null) return null
            return EnteCommand(mood, days, favorites)
        }
    }
}

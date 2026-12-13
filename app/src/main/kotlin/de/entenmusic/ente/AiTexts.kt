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

import androidx.annotation.StringRes
import de.entenmusic.R
import de.entenmusic.ai.AiMode

/** The message for a Gemini failure, with what the user can do about it (the rate limit points to the saver mode). */
@StringRes
fun aiErrorText(kind: AiErrorKind): Int = when (kind) {
    AiErrorKind.NO_KEY -> R.string.ai_error_no_key
    AiErrorKind.KEY_INVALID -> R.string.ai_error_key
    AiErrorKind.RATE_LIMIT -> R.string.ai_error_rate_limit
    AiErrorKind.MODEL_UNAVAILABLE -> R.string.ai_error_model
    AiErrorKind.BLOCKED -> R.string.ai_error_blocked
    AiErrorKind.OFFLINE -> R.string.ai_error_offline
    AiErrorKind.SERVER -> R.string.ai_error_server
    AiErrorKind.OTHER -> R.string.ai_error_other
}

@StringRes
fun aiModeTitle(mode: AiMode): Int = when (mode) {
    AiMode.AUTO -> R.string.aimode_auto
    AiMode.QUALITY -> R.string.aimode_quality
    AiMode.SAVER -> R.string.aimode_saver
}

@StringRes
fun aiModeNote(mode: AiMode): Int = when (mode) {
    AiMode.AUTO -> R.string.aimode_auto_note
    AiMode.QUALITY -> R.string.aimode_quality_note
    AiMode.SAVER -> R.string.aimode_saver_note
}

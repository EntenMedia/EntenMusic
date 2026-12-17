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

import android.content.Context
import me.knighthat.kreate3.preferences.Secrets
import androidx.core.content.edit
import de.entenmusic.ai.AiMode

/**
 * What the user decided about the AI (Google's Gemini API), in a small file of its own. It is kept
 * out of the backup, the key never leaves the device and is never part of the source or the APK.
 * The AI is off until the user turns it on and enters a key.
 */
class CloudAiSettings(context: Context) {

    private val store = context.applicationContext.getSharedPreferences("cloud_ai", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = store.getBoolean("enabled", false)
        set(value) = store.edit { putBoolean("enabled", value) }

    /**
     * The key is a secret: it is kept encrypted with the others. A key saved by an earlier version
     * in this file is moved on the first read and removed here once the secret has it.
     */
    var apiKey: String
        get() {
            val secret = Secrets.GEMINI_API_KEY.value
            val legacy = store.getString("key", "").orEmpty()
            if (secret.isNotEmpty()) {
                if (legacy.isNotEmpty()) store.edit { remove("key") }
                return secret
            }
            if (legacy.isNotEmpty()) {
                Secrets.GEMINI_API_KEY.update(legacy)
                return legacy
            }
            return ""
        }
        set(value) {
            Secrets.GEMINI_API_KEY.update(value.trim())
            store.edit { remove("key") }
        }

    /** The "KI-Modus": which of the two Gemini models a task gets, see [de.entenmusic.ai.getModelForTask]. */
    var mode: AiMode
        get() = AiMode.fromName(store.getString("mode", null))
        set(value) = store.edit { putString("mode", value.name) }

    /** Only use the AI on a network that is not metered (Wi-Fi), to spare the mobile data. */
    var wifiOnly: Boolean
        get() = store.getBoolean("wifi_only", true)
        set(value) = store.edit { putBoolean("wifi_only", value) }
}

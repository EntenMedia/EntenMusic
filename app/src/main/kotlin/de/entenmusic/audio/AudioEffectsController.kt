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
package de.entenmusic.audio

import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import co.touchlab.kermit.Logger

/**
 * Puts the equalizer and the loudness boost on the player's audio session. A device may refuse an
 * effect, then that effect stays off and the music plays without it, it is logged. Use it on one
 * thread (the main one).
 */
class AudioEffectsController {

    private var equalizer: Equalizer? = null
    private var enhancer: LoudnessEnhancer? = null
    private var attachedSessionId: Int = 0

    /** `false` when the device refused the equalizer (or there is no audio session yet). */
    val equalizerAvailable: Boolean
        get() = equalizer != null

    /** Moves the effects to [sessionId], `0` and below mean there is none. */
    fun attach(sessionId: Int) {
        if (sessionId > 0 && sessionId == attachedSessionId) return
        release()
        if (sessionId <= 0) return

        equalizer = create("Equalizer") { Equalizer(0, sessionId) }
        enhancer = create("LoudnessEnhancer") { LoudnessEnhancer(sessionId) }
        attachedSessionId = sessionId
    }

    fun applyEqualizer(enabled: Boolean, preset: EqPreset) {
        val eq = equalizer ?: return
        try {
            val range = eq.bandLevelRange
            val centers = (0 until eq.numberOfBands).map { eq.getCenterFreq(it.toShort()) / 1000 }
            val levels = preset.levels(centers, range[0].toInt(), range[1].toInt())
            levels.forEachIndexed { band, level -> eq.setBandLevel(band.toShort(), level.toShort()) }
            eq.enabled = enabled && preset != EqPreset.FLAT
        } catch (e: RuntimeException) {
            Logger.w(e, TAG) { "The equalizer could not be set" }
        }
    }

    /** @param boostMb the boost in millibels, `0` turns the effect off */
    fun applyBoost(boostMb: Int) {
        val effect = enhancer ?: return
        try {
            effect.setTargetGain(boostMb)
            effect.enabled = boostMb > 0
        } catch (e: RuntimeException) {
            Logger.w(e, TAG) { "The loudness boost could not be set" }
        }
    }

    fun release() {
        equalizer?.release()
        enhancer?.release()
        equalizer = null
        enhancer = null
        attachedSessionId = 0
    }

    private fun <T> create(name: String, factory: () -> T): T? =
        try {
            factory()
        } catch (e: RuntimeException) {
            Logger.w(e, TAG) { "$name is not available on this device" }
            null
        }

    private companion object {
        const val TAG = "AudioEffects"
    }
}

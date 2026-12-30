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

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the user chose for the sound. */
data class AudioState(
    val equalizerEnabled: Boolean = false,
    val preset: EqPreset = EqPreset.FLAT,
    val loudnessLeveling: Boolean = true,
    /** Songs like the last one are added when the queue ends, see AutoFollow. */
    val endlessMix: Boolean = true,
    /** Seconds of fading out and in between songs, 0 is off. */
    val fadeSeconds: Int = 0,
    val dataSaver: DataSaver = DataSaver.OFF,
    /** `false` when the device refused the equalizer for the player (set by the player's service). */
    val equalizerAvailable: Boolean = true,
    /** Volume above the device's maximum in percent: 100 is none, up to [MAX_BOOST_PERCENT]. */
    val boostPercent: Int = 100,
    /** The output in use, set by the player's service. */
    val output: OutputKind = OutputKind.SPEAKER,
    /** The equalizer remembered for a kind of output, it is chosen when that output is in use. */
    val profiles: Map<OutputKind, EqPreset> = emptyMap(),
)

const val MAX_BOOST_PERCENT = 300

/**
 * The sound settings, kept on the device. The player's service and the screens share this one
 * object, a change reaches the playing song at once.
 */
class AudioSettings(context: Context) {

    private val store = context.getSharedPreferences("audio", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(
        AudioState(
            equalizerEnabled = store.getBoolean(KEY_EQ_ENABLED, false),
            preset = EqPreset.named(store.getString(KEY_PRESET, null)),
            loudnessLeveling = store.getBoolean(KEY_LOUDNESS, true),
            endlessMix = store.getBoolean(KEY_ENDLESS, true),
            dataSaver = DataSaver.named(store.getString(KEY_DATA_SAVER, null)),
            fadeSeconds = store.getInt(KEY_FADE, 0).takeIf { it in SongFade.CHOICES } ?: 0,
            boostPercent = store.getInt(KEY_BOOST, 100).coerceIn(100, MAX_BOOST_PERCENT),
            profiles = OutputKind.entries.mapNotNull { kind ->
                store.getString(KEY_PROFILE + kind.name, null)?.let { kind to EqPreset.named(it) }
            }.toMap(),
        )
    )
    val state: StateFlow<AudioState> = _state.asStateFlow()

    fun setEqualizerEnabled(enabled: Boolean) {
        store.edit { putBoolean(KEY_EQ_ENABLED, enabled) }
        _state.value = _state.value.copy(equalizerEnabled = enabled)
    }

    /** Not kept, the device decides. Does nothing when it is the value already. */
    fun setEqualizerAvailable(available: Boolean) {
        if (_state.value.equalizerAvailable != available) {
            _state.value = _state.value.copy(equalizerAvailable = available)
        }
    }

    fun setPreset(preset: EqPreset) {
        store.edit { putString(KEY_PRESET, preset.name) }
        _state.value = _state.value.copy(preset = preset)
    }

    /** Remembers the preset in use for the kind of output in use. */
    fun rememberForOutput() {
        val kind = _state.value.output
        val preset = _state.value.preset
        store.edit { putString(KEY_PROFILE + kind.name, preset.name) }
        _state.value = _state.value.copy(profiles = _state.value.profiles + (kind to preset))
    }

    fun forgetForOutput() {
        val kind = _state.value.output
        store.edit { remove(KEY_PROFILE + kind.name) }
        _state.value = _state.value.copy(profiles = _state.value.profiles - kind)
    }

    private var outputKnown = false

    /** The output changed: the preset remembered for it, if there is one, is switched on. */
    fun outputChanged(kind: OutputKind) {
        if (outputKnown && _state.value.output == kind) return
        outputKnown = true
        val remembered = _state.value.profiles[kind]
        _state.value = _state.value.copy(output = kind)
        if (remembered != null) {
            if (_state.value.preset != remembered) setPreset(remembered)
            val wantEq = remembered != EqPreset.FLAT
            if (_state.value.equalizerEnabled != wantEq) setEqualizerEnabled(wantEq)
        }
    }

    fun setLoudnessLeveling(enabled: Boolean) {
        store.edit { putBoolean(KEY_LOUDNESS, enabled) }
        _state.value = _state.value.copy(loudnessLeveling = enabled)
    }

    fun setEndlessMix(enabled: Boolean) {
        store.edit { putBoolean(KEY_ENDLESS, enabled) }
        _state.value = _state.value.copy(endlessMix = enabled)
    }

    fun setFadeSeconds(seconds: Int) {
        require(seconds in SongFade.CHOICES) { "No such fade" }
        store.edit { putInt(KEY_FADE, seconds) }
        _state.value = _state.value.copy(fadeSeconds = seconds)
    }

    fun setBoostPercent(percent: Int) {
        val value = percent.coerceIn(100, MAX_BOOST_PERCENT)
        store.edit { putInt(KEY_BOOST, value) }
        _state.value = _state.value.copy(boostPercent = value)
    }

    fun setDataSaver(mode: DataSaver) {
        store.edit { putString(KEY_DATA_SAVER, mode.name) }
        _state.value = _state.value.copy(dataSaver = mode)
    }

    private companion object {
        const val KEY_DATA_SAVER = "data_saver"
        const val KEY_FADE = "fade_seconds"
        const val KEY_EQ_ENABLED = "equalizer_enabled"
        const val KEY_PRESET = "equalizer_preset"
        const val KEY_LOUDNESS = "loudness_leveling"
        const val KEY_ENDLESS = "endless_mix"
        const val KEY_BOOST = "boost_percent"
        const val KEY_PROFILE = "eq_profile_"
    }
}

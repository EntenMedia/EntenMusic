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

import android.media.AudioDeviceInfo
import android.media.AudioManager

/** The kind of output the sound goes to, for the equalizer that is kept per kind. */
enum class OutputKind(val label: String) {
    SPEAKER("Lautsprecher"),
    WIRED("Kopfhörer mit Kabel"),
    BLUETOOTH("Bluetooth"),
    USB("USB-Audio");

    companion object {
        /** The output in use: Bluetooth before cable before USB before the speaker. */
        fun current(audio: AudioManager): OutputKind {
            val types = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.isSink }.map { it.type }
            return when {
                types.any { it == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it == AudioDeviceInfo.TYPE_BLE_HEADSET || it == AudioDeviceInfo.TYPE_BLE_SPEAKER || it == AudioDeviceInfo.TYPE_HEARING_AID } -> BLUETOOTH
                types.any { it == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it == AudioDeviceInfo.TYPE_WIRED_HEADSET } -> WIRED
                types.any { it == AudioDeviceInfo.TYPE_USB_HEADSET || it == AudioDeviceInfo.TYPE_USB_DEVICE } -> USB
                else -> SPEAKER
            }
        }
    }
}

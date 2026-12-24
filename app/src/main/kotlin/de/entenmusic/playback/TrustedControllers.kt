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

package de.entenmusic.playback

/**
 * Which apps may connect to the playback service. The service has to be reachable from outside
 * (notification, lock screen, Bluetooth, Android Auto, the Assistant), but not every app on the
 * device should be able to control the player and read the library.
 */
internal object TrustedControllers {

    /** Apps that connect to media apps on purpose and are not "trusted" by the system on every device. */
    private val KNOWN = setOf(
        "com.android.systemui",
        "android",
        "com.google.android.projection.gearhead", // Android Auto
        "com.google.android.googlequicksearchbox", // Assistant
        "com.android.bluetooth", // headsets and car kits
        "com.google.android.wearable.app", // Wear OS
        "com.xiaomi.wearable", // Mi Fitness, the app of Xiaomi and Redmi watches
        "com.mi.health", // Mi Fitness in other stores
        "com.google.android.apps.automotive.templatehost", // cars with Google built in
    )

    /** What every other controller may do, the same as the buttons of a headset. */
    val TRANSPORT = intArrayOf(
        androidx.media3.common.Player.COMMAND_PLAY_PAUSE,
        androidx.media3.common.Player.COMMAND_STOP,
        androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT,
        androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
        androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS,
        androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
        androidx.media3.common.Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
        androidx.media3.common.Player.COMMAND_GET_METADATA,
    )

    /** `true` for the app itself, controllers the system trusts and the apps in [KNOWN]. */
    fun allows(packageName: String, trusted: Boolean, ownPackage: String): Boolean =
        trusted || packageName == ownPackage || packageName in KNOWN
}

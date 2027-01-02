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

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import de.entenmusic.R
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import me.knighthat.kreate3.preferences.Preferences

/** What the finger can do on the cover of the player. */
enum class PlayerGesture(@StringRes val label: Int, val default: GestureAction) {
    RIGHT(R.string.gesture_right, GestureAction.NEXT),
    LEFT(R.string.gesture_left, GestureAction.PREVIOUS),
    UP(R.string.gesture_up, GestureAction.NEXT),
    DOWN(R.string.gesture_down, GestureAction.PREVIOUS),
    DOUBLE_TAP(R.string.gesture_double_tap, GestureAction.NONE),
    LONG_PRESS(R.string.gesture_long_press, GestureAction.NONE),
}

/** What a gesture can be given to do. [inDriveMode] says whether drive mode carries it out too. */
enum class GestureAction(@StringRes val label: Int, val inDriveMode: Boolean = true) {
    NONE(R.string.gesture_action_none),
    NEXT(R.string.player_next),
    PREVIOUS(R.string.player_previous),
    TOGGLE(R.string.gesture_action_toggle),
    FORWARD(R.string.player_forward),
    REWIND(R.string.player_rewind),
    FAVORITE(R.string.gesture_action_favorite),
    SHUFFLE(R.string.player_shuffle),
    REPEAT(R.string.gesture_action_repeat),
    VOLUME_UP(R.string.gesture_action_volume_up),
    VOLUME_DOWN(R.string.gesture_action_volume_down),
    LYRICS(R.string.player_lyrics, inDriveMode = false),
    QUEUE(R.string.queue_open, inDriveMode = false),
    WHY(R.string.why_title, inDriveMode = false),
    DRIVE(R.string.drive_title, inDriveMode = false),
}

/**
 * Which action each gesture has and which gestures are switched off. A gesture that is off keeps
 * its action, so switching it on again brings it back.
 */
data class GestureConfig(
    val actions: Map<PlayerGesture, GestureAction> = emptyMap(),
    val disabled: Set<PlayerGesture> = emptySet(),
) {

    fun assigned(gesture: PlayerGesture): GestureAction = actions[gesture] ?: gesture.default

    fun isEnabled(gesture: PlayerGesture): Boolean = gesture !in disabled

    /** What happens on [gesture], [GestureAction.NONE] when it is switched off. */
    fun actionFor(gesture: PlayerGesture): GestureAction =
        if (isEnabled(gesture)) assigned(gesture) else GestureAction.NONE

    fun assign(gesture: PlayerGesture, action: GestureAction) = copy(actions = actions + (gesture to action))

    fun enable(gesture: PlayerGesture, on: Boolean) =
        copy(disabled = if (on) disabled - gesture else disabled + gesture)

    /** One part per gesture: name, action and `1` or `0` for on or off. */
    fun encode(): String = PlayerGesture.entries.joinToString(";") {
        "${it.name},${assigned(it).name},${if (isEnabled(it)) 1 else 0}"
    }

    companion object {

        /** Unknown or damaged parts are left out, their gestures keep the default. */
        fun decode(text: String?): GestureConfig {
            var config = GestureConfig()
            text?.split(";")?.forEach { part ->
                val fields = part.split(",")
                val gesture = PlayerGesture.entries.firstOrNull { it.name == fields.getOrNull(0) } ?: return@forEach
                GestureAction.entries.firstOrNull { it.name == fields.getOrNull(1) }?.let {
                    config = config.assign(gesture, it)
                }
                config = config.enable(gesture, fields.getOrNull(2) != "0")
            }
            return config
        }
    }
}

/** The swipe that a drag of [dx] and [dy] is, by its longer side; `null` when shorter than [threshold]. */
fun swipeOf(dx: Float, dy: Float, threshold: Float): PlayerGesture? = when {
    maxOf(abs(dx), abs(dy)) < threshold -> null
    abs(dx) > abs(dy) -> if (dx > 0) PlayerGesture.RIGHT else PlayerGesture.LEFT
    else -> if (dy > 0) PlayerGesture.DOWN else PlayerGesture.UP
}

/**
 * The gestures the user chose, kept with the settings of the profile (and so part of the backup)
 * and offered as a flow.
 */
class GestureSettings(context: Context) {
    val config: StateFlow<GestureConfig> = Preferences.GESTURES.state
        .map { GestureConfig.decode(it) }
        .stateIn(
            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            SharingStarted.Eagerly,
            GestureConfig.decode(Preferences.GESTURES.value),
        )

    init {
        // Earlier builds kept them in a file of their own
        val old = context.applicationContext.getSharedPreferences("gestures", Context.MODE_PRIVATE)
        old.getString("config", null)?.let { stored ->
            if (Preferences.GESTURES.value.isEmpty()) Preferences.GESTURES.update(stored)
            old.edit { remove("config") }
        }
    }

    fun update(change: (GestureConfig) -> GestureConfig) =
        Preferences.GESTURES.update { change(GestureConfig.decode(it)).encode() }

    fun reset() = Preferences.GESTURES.reset()
}

/**
 * Reports the swipes, double taps and long presses on the element. [onDrag] is told how far the
 * finger is from where it started, for the element to follow it, and zero when it lets go.
 */
fun Modifier.playerGestures(onDrag: (Offset) -> Unit = {}, onGesture: (PlayerGesture) -> Unit): Modifier = composed {
    val gesture by rememberUpdatedState(onGesture)
    val drag by rememberUpdatedState(onDrag)
    Modifier
        .pointerInput(Unit) {
            val threshold = SWIPE_THRESHOLD.toPx()
            var moved = Offset.Zero
            detectDragGestures(
                onDragStart = { moved = Offset.Zero },
                onDragEnd = {
                    swipeOf(moved.x, moved.y, threshold)?.let { gesture(it) }
                    drag(Offset.Zero)
                },
                onDragCancel = { drag(Offset.Zero) },
            ) { change, amount ->
                change.consume()
                moved += amount
                drag(moved)
            }
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onDoubleTap = { gesture(PlayerGesture.DOUBLE_TAP) },
                onLongPress = { gesture(PlayerGesture.LONG_PRESS) },
            )
        }
}

private val SWIPE_THRESHOLD = 72.dp

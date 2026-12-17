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

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import de.entenmusic.R
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** The icon of the button of [this] control. */
fun PlayerControl.icon(): ImageVector = when (this) {
    PlayerControl.SHUFFLE -> PlayerIcons.Shuffle
    PlayerControl.REPEAT -> PlayerIcons.Repeat
    PlayerControl.FAVORITE -> PlayerIcons.Heart
    PlayerControl.PLAYLIST_ADD -> PlayerIcons.PlaylistAdd
    PlayerControl.DOWNLOAD -> PlayerIcons.Download
    PlayerControl.LYRICS -> PlayerIcons.Lyrics
    PlayerControl.SLEEP -> PlayerIcons.Alarm
    PlayerControl.SIMILAR -> PlayerIcons.Similar
    PlayerControl.MORE -> PlayerIcons.More
    PlayerControl.ENDLESS -> PlayerIcons.Endless
    PlayerControl.NORMALIZE -> PlayerIcons.Leveling
    PlayerControl.EQUALIZER -> PlayerIcons.Tune
    PlayerControl.SHARE -> PlayerIcons.Share
    PlayerControl.EDIT_TITLE -> PlayerIcons.Edit
    PlayerControl.EDIT_ARTISTS -> PlayerIcons.Person
    PlayerControl.CHANGE_COVER -> PlayerIcons.Image
    PlayerControl.SONG_RADIO -> PlayerIcons.Sensors
    PlayerControl.PLAY_NEXT -> PlayerIcons.Next
    PlayerControl.ADD_TO_QUEUE -> PlayerIcons.List
    PlayerControl.SHOW_ALBUM -> PlayerIcons.Album
    PlayerControl.GO_TO_ARTIST -> PlayerIcons.Person
    PlayerControl.DETAILS -> PlayerIcons.Info
    PlayerControl.EXPORT -> PlayerIcons.Export
    PlayerControl.RESET -> PlayerIcons.Reset
    PlayerControl.DELETE -> PlayerIcons.Delete
    PlayerControl.DISLIKE -> PlayerIcons.ThumbDown
    PlayerControl.ALARM -> PlayerIcons.Alarm
}

/** The text (string resource) that names the button of [this] control. */
fun PlayerControl.label(): Int = when (this) {
    PlayerControl.SHUFFLE -> R.string.player_shuffle
    PlayerControl.REPEAT -> R.string.player_control_repeat
    PlayerControl.FAVORITE -> R.string.player_control_favorite
    PlayerControl.PLAYLIST_ADD -> R.string.playlist_add
    PlayerControl.DOWNLOAD -> R.string.download_song
    PlayerControl.LYRICS -> R.string.player_lyrics
    PlayerControl.SLEEP -> R.string.player_control_sleep
    PlayerControl.SIMILAR -> R.string.player_similar
    PlayerControl.MORE -> R.string.menu_more
    PlayerControl.ENDLESS -> R.string.player_control_endless
    PlayerControl.NORMALIZE -> R.string.sound_loudness
    PlayerControl.EQUALIZER -> R.string.sound_equalizer
    PlayerControl.SHARE -> R.string.menu_share
    PlayerControl.EDIT_TITLE -> R.string.menu_update_title
    PlayerControl.EDIT_ARTISTS -> R.string.menu_update_artists
    PlayerControl.CHANGE_COVER -> R.string.menu_change_cover
    PlayerControl.SONG_RADIO -> R.string.menu_radio
    PlayerControl.PLAY_NEXT -> R.string.menu_play_next
    PlayerControl.ADD_TO_QUEUE -> R.string.menu_add_to_queue
    PlayerControl.SHOW_ALBUM -> R.string.menu_show_album
    PlayerControl.GO_TO_ARTIST -> R.string.player_control_artist
    PlayerControl.DETAILS -> R.string.menu_details
    PlayerControl.EXPORT -> R.string.menu_export
    PlayerControl.RESET -> R.string.menu_reset
    PlayerControl.DELETE -> R.string.menu_delete
    PlayerControl.DISLIKE -> R.string.menu_dislike
    PlayerControl.ALARM -> R.string.alarm_title
}

/** The shape of the cover in [this] layout. */
fun PlayerLayout.coverShape(): Shape = when (this) {
    PlayerLayout.CLASSIC -> RoundedCornerShape(16.dp)
    PlayerLayout.VINYL -> CircleShape
    PlayerLayout.POSTER -> RoundedCornerShape(0.dp)
    PlayerLayout.COMPACT -> RoundedCornerShape(12.dp)
}

private const val SPIN_STEP_MS = 50L

/** A turning angle in degrees that advances while [active] and stays where it is when it is not. */
@Composable
fun rememberSpin(active: Boolean): State<Float> {
    val angle = remember { mutableFloatStateOf(0f) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        // Slow turning needs no frame per refresh: 20 steps a second look the same and cost a sixth
        // of the work on a 120 Hz screen. Out of sight (app in the background) it stands still.
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            var last = android.os.SystemClock.elapsedRealtime()
            while (true) {
                kotlinx.coroutines.delay(SPIN_STEP_MS)
                val now = android.os.SystemClock.elapsedRealtime()
                angle.floatValue = (angle.floatValue + (now - last) / 1_000f * 24f) % 360f
                last = now
            }
        }
    }
    return angle
}

/** Grooves and the hole in the middle: a cover that looks like a record. */
fun Modifier.vinylGrooves(): Modifier = drawWithContent {
    drawContent()
    val center = Offset(size.width / 2, size.height / 2)
    val radius = size.minDimension / 2
    for (step in 1..9) {
        drawCircle(Color.Black.copy(alpha = 0.18f), radius * (0.28f + step * 0.075f), center, style = Stroke(1.2f))
    }
    drawCircle(Color(0xFF0E0E10), radius * 0.14f, center)
    drawCircle(Color.White.copy(alpha = 0.35f), radius * 0.14f, center, style = Stroke(2f))
}

/**
 * The play and pause button, in a shape that fits the layout: a bare icon, a round disc, a
 * rounded square or a wide pill.
 */
@Composable
fun PlayButton(
    layout: PlayerLayout,
    playing: Boolean,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.secondary
    val icon = if (playing) PlayerIcons.Pause else PlayerIcons.Play
    when (layout) {
        PlayerLayout.CLASSIC -> IconButton(onClick = onClick, modifier = modifier.size(80.dp)) {
            Icon(icon, description, Modifier.size(64.dp), tint = accent)
        }
        else -> {
            val shape: Shape = when (layout) {
                PlayerLayout.VINYL -> CircleShape
                PlayerLayout.POSTER -> RoundedCornerShape(22.dp)
                else -> RoundedCornerShape(50)
            }
            val size = if (layout == PlayerLayout.COMPACT) Modifier.width(120.dp).height(56.dp) else Modifier.size(76.dp)
            IconButton(onClick = onClick, modifier = modifier.then(size).clip(shape).background(accent)) {
                Icon(icon, description, Modifier.size(40.dp), tint = Color(0xFF0E0E10))
            }
        }
    }
}

/**
 * From 0.08 to 1: how high a bar of [level] is, in proportion to the loudest place heard so far.
 * The levels are effective values, so a quiet passage is clearly lower than a loud one; a place not
 * heard is a stub.
 */
internal fun heightOf(level: Float, peak: Float): Float =
    if (level < 0f) 0.06f
    // Squared: half the level is a quarter of the height, so small differences in loudness are plain to see
    else (level / kotlin.math.max(peak, 0.02f)).coerceIn(0f, 1f).let { it * it }.coerceIn(0.08f, 1f)

/**
 * The progress of the song in one of four looks: a line with a knob, bars like the display of a
 * synthesizer, a wave and lit segments. [value] and [max] are in milliseconds; touching or
 * dragging reports the place through [onScrub] and lets go through [onSeek]. Bars and wave show the
 * loudness of the song from the [waveform], which is filled while the song plays: a part that was
 * not heard yet is a flat stub. Without a [waveform] (the preview in the settings) a pattern of
 * the [seed] is drawn instead, which is not an analysis of any sound.
 */
@Composable
fun PlayerProgress(
    style: ProgressStyle,
    value: Float,
    max: Float,
    seed: String,
    playing: Boolean,
    onScrub: (Float) -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    waveform: Waveform? = null,
) {
    val fraction = if (max > 0f) (value / max).coerceIn(0f, 1f) else 0f
    val accent = MaterialTheme.colorScheme.secondary
    val rest = Color.White.copy(alpha = 0.28f)
    val transition = rememberInfiniteTransition(label = "progress")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    val currentMax by rememberUpdatedState(max)
    val height = when (style) {
        ProgressStyle.LINE -> 36.dp
        ProgressStyle.BARS -> 56.dp
        ProgressStyle.WAVE -> 44.dp
        ProgressStyle.SEGMENTS -> 28.dp
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .pointerInput(Unit) {
                detectTapGestures { offset -> onSeek((offset.x / size.width).coerceIn(0f, 1f) * currentMax) }
            }
            .pointerInput(Unit) {
                var last = 0f
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        last = (offset.x / size.width).coerceIn(0f, 1f) * currentMax
                        onScrub(last)
                    },
                    onDragEnd = { onSeek(last) },
                    onDragCancel = { onSeek(last) },
                ) { change, _ ->
                    last = (change.position.x / size.width).coerceIn(0f, 1f) * currentMax
                    onScrub(last)
                }
            },
    ) {
        val w = size.width
        val h = size.height
        when (style) {
            ProgressStyle.LINE -> {
                val thick = 5.dp.toPx()
                val y = h / 2
                drawRoundRect(rest, Offset(0f, y - thick / 2), Size(w, thick), CornerRadius(thick / 2))
                drawRoundRect(accent, Offset(0f, y - thick / 2), Size(w * fraction, thick), CornerRadius(thick / 2))
                drawCircle(accent, 8.dp.toPx(), Offset(w * fraction, y))
            }

            ProgressStyle.BARS -> {
                // A thin bar about every 2.5 dp, each for its own piece of the song
                val count = (w / 2.5.dp.toPx()).toInt().coerceAtLeast(20)
                val slot = w / count
                val barWidth = slot * 0.62f
                val playhead = (fraction * count).toInt()
                val preview = if (waveform == null) PlayerStyle.barHeights(seed, count) else null
                repeat(count) { index ->
                    val shown = if (preview != null) preview[index] else heightOf(
                        waveform?.levelBetween((index * max / count).toLong(), ((index + 1) * max / count).toLong()) ?: -1f,
                        waveform?.peak ?: 0f,
                    )
                    val near = playing && kotlin.math.abs(index - playhead) <= 1
                    val barHeight = h * if (near) (shown * (0.85f + 0.15f * pulse)) else shown
                    drawRoundRect(
                        color = if (index < playhead) accent else rest,
                        topLeft = Offset(index * slot + (slot - barWidth) / 2, (h - barHeight) / 2),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2),
                    )
                }
            }

            ProgressStyle.WAVE -> {
                // A fine line that swings as far as the sound was loud at that place in the song
                val y = h / 2
                val step = 1.5.dp.toPx()
                val points = (w / step).toInt().coerceAtLeast(20)
                val split = w * fraction
                val stroke = 1.6.dp.toPx()
                val played = Path()
                val unplayed = Path()
                val preview = if (waveform == null) PlayerStyle.barHeights(seed, points) else null
                for (index in 0..points) {
                    val x = w * index / points
                    val level = if (preview != null) preview[index.coerceAtMost(points - 1)] else heightOf(
                        waveform?.levelBetween((index * max / points).toLong(), ((index + 1) * max / points).toLong()) ?: -1f,
                        waveform?.peak ?: 0f,
                    )
                    // Up and down in turn, like the trace of a sound
                    val swing = if (index % 2 == 0) 1f else -1f
                    val py = y + swing * level * h * 0.45f
                    val path = if (x <= split) played else unplayed
                    if (path.isEmpty) path.moveTo(x, py) else path.lineTo(x, py)
                }
                val cap = androidx.compose.ui.graphics.StrokeCap.Round
                drawPath(unplayed, rest, style = Stroke(stroke, cap = cap))
                drawPath(played, accent, style = Stroke(stroke, cap = cap))
                drawLine(accent, Offset(split, h * 0.1f), Offset(split, h * 0.9f), 2.dp.toPx(), cap)
            }

            ProgressStyle.SEGMENTS -> {
                val count = 56
                val gap = 3.dp.toPx()
                val segment = (w - gap * (count - 1)) / count
                val lit = (fraction * count).toInt()
                repeat(count) { index ->
                    drawRoundRect(
                        color = when {
                            index < lit -> accent
                            index == lit && playing -> accent.copy(alpha = 0.4f + 0.6f * pulse)
                            else -> rest
                        },
                        topLeft = Offset(index * (segment + gap), h * 0.15f),
                        size = Size(segment, h * 0.7f),
                        cornerRadius = CornerRadius(3.dp.toPx()),
                    )
                }
            }
        }
    }
}

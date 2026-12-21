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
package de.entenmusic.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import android.widget.RemoteViews
import androidx.core.content.edit
import de.entenmusic.MainActivity
import de.entenmusic.R

/**
 * The home screen widget: the song that is playing, and previous, play or pause and next.
 *
 * The buttons are media buttons sent to the playback service, so they work the same as those of a
 * headset. The text only changes when the song or the playing state does, nothing polls.
 */
class PlayerWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { manager.updateAppWidget(it, views(context)) }
    }

    companion object {
        private const val STORE = "widget"
        private const val COVER_FILE = "widget_cover.png"

        /** Remembers what is playing and redraws every placed widget. */
        fun publish(
            context: Context,
            title: String?,
            artist: String?,
            playing: Boolean,
            next: String? = null,
            cover: android.graphics.Bitmap? = null,
            keepCover: Boolean = false,
        ) {
            if (!keepCover) {
                val file = java.io.File(context.cacheDir, COVER_FILE)
                if (cover == null) file.delete()
                else file.outputStream().use { cover.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            }
            context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit {
                putString("title", title)
                putString("artist", artist)
                putBoolean("playing", playing)
                putString("next", next)
            }
            val manager = AppWidgetManager.getInstance(context)
            // The wide widget and the small one show the same
            redraw(context, manager, PlayerWidget::class.java, R.layout.widget_player)
            redraw(context, manager, PlayerSquareWidget::class.java, R.layout.widget_player_square)
        }

        private fun redraw(context: Context, manager: AppWidgetManager, provider: Class<*>, layout: Int) {
            val ids = manager.getAppWidgetIds(ComponentName(context, provider))
            // Nothing placed, nothing to draw
            if (ids.isEmpty()) return
            val views = views(context, layout)
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        internal fun views(context: Context, layout: Int = R.layout.widget_player): RemoteViews {
            val store = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
            val title = store.getString("title", null)
            val playing = store.getBoolean("playing", false)

            return RemoteViews(context.packageName, layout).apply {
                setTextViewText(R.id.widget_title, title ?: context.getString(R.string.widget_idle))
                setTextViewText(R.id.widget_artist, store.getString("artist", null).orEmpty())
                val next = store.getString("next", null)
                setTextViewText(R.id.widget_next_title, if (next.isNullOrBlank()) "" else context.getString(R.string.widget_next_up, next))
                val coverFile = java.io.File(context.cacheDir, COVER_FILE)
                val cover = if (coverFile.exists()) android.graphics.BitmapFactory.decodeFile(coverFile.absolutePath) else null
                if (cover != null) {
                    setImageViewBitmap(R.id.widget_cover, cover)
                    setViewVisibility(R.id.widget_cover, android.view.View.VISIBLE)
                } else {
                    setViewVisibility(R.id.widget_cover, android.view.View.GONE)
                }
                setTextViewText(
                    R.id.widget_play,
                    context.getString(if (playing) R.string.widget_pause else R.string.widget_play),
                )
                setOnClickPendingIntent(R.id.widget_previous, key(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS))
                setOnClickPendingIntent(R.id.widget_play, key(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
                setOnClickPendingIntent(R.id.widget_next, key(context, KeyEvent.KEYCODE_MEDIA_NEXT))
                setOnClickPendingIntent(
                    R.id.widget_info,
                    PendingIntent.getActivity(
                        context, 0, Intent(context, MainActivity::class.java),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
            }
        }

        internal fun key(context: Context, code: Int): PendingIntent {
            val intent = Intent(Intent.ACTION_MEDIA_BUTTON)
                // By name: the class is marked unstable and only its name is needed here
                .setComponent(ComponentName(context.packageName, "androidx.media3.session.MediaButtonReceiver"))
                .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, code))
            return PendingIntent.getBroadcast(
                context, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }
    }
}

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
import android.widget.RemoteViews
import androidx.core.content.edit
import de.entenmusic.R
import de.entenmusic.radio.RadioStore
import java.io.File

/**
 * The radio widget: the logo and name of the station, the station before and after it, and play or
 * pause. Without a station playing it shows the one heard last. The stations it switches between
 * are the favorites, all saved ones when there is no favorite.
 */
class RadioWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { manager.updateAppWidget(it, views(context)) }
    }

    companion object {
        private const val STORE = "widget_radio"
        private const val LOGO_FILE = "widget_radio_logo.png"

        /** The station heard last, `null` when there is none. */
        fun lastStation(context: Context): String? =
            context.getSharedPreferences(STORE, Context.MODE_PRIVATE).getString("station", null)

        /** Whether the station [id] is the one the widget shows already, so its logo is not loaded again. */
        fun shows(context: Context, id: String): Boolean = lastStation(context) == id && File(context.cacheDir, LOGO_FILE).exists()

        /** Remembers the station and the state, and redraws every placed widget. */
        fun publish(context: Context, stationId: String, playing: Boolean, logo: android.graphics.Bitmap? = null, keepLogo: Boolean = true) {
            if (!keepLogo) {
                val file = File(context.cacheDir, LOGO_FILE)
                if (logo == null) file.delete() else file.outputStream().use { logo.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            }
            context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit {
                putString("station", stationId)
                putBoolean("playing", playing)
            }
            redraw(context)
        }

        /** Something else than radio plays: the play button shows the way to the radio again. */
        fun stopped(context: Context) {
            val store = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
            if (!store.getBoolean("playing", false)) return
            store.edit { putBoolean("playing", false) }
            redraw(context)
        }

        private fun redraw(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, RadioWidget::class.java))
            if (ids.isEmpty()) return
            val views = views(context)
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        private fun views(context: Context): RemoteViews {
            val store = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
            val playing = store.getBoolean("playing", false)
            val id = store.getString("station", null)
            val name = id?.let { wanted ->
                runCatching { org.koin.core.context.GlobalContext.get().get<RadioStore>().stations.value.firstOrNull { it.id == wanted }?.name }.getOrNull()
            }
            return RemoteViews(context.packageName, R.layout.widget_radio).apply {
                setTextViewText(R.id.radio_name, name ?: context.getString(R.string.widget_radio_idle))
                setTextViewText(R.id.radio_hint, context.getString(if (playing) R.string.widget_radio_live else R.string.widget_radio_hint))
                val file = File(context.cacheDir, LOGO_FILE)
                val logo = if (file.exists() && name != null) android.graphics.BitmapFactory.decodeFile(file.absolutePath) else null
                if (logo != null) {
                    setImageViewBitmap(R.id.radio_logo, logo)
                    setViewVisibility(R.id.radio_logo, android.view.View.VISIBLE)
                } else {
                    setViewVisibility(R.id.radio_logo, android.view.View.GONE)
                }
                setTextViewText(R.id.radio_play, context.getString(if (playing) R.string.widget_pause else R.string.widget_play))
                setOnClickPendingIntent(R.id.radio_previous, step(context, -1))
                setOnClickPendingIntent(R.id.radio_play, step(context, 0))
                setOnClickPendingIntent(R.id.radio_next, step(context, 1))
                setOnClickPendingIntent(
                    R.id.radio_info,
                    PendingIntent.getActivity(
                        context, 99, WidgetActionActivity.intent(context, WidgetActionActivity.ACTION_PICK_RADIO),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
            }
        }

        private fun step(context: Context, step: Int): PendingIntent {
            val intent = WidgetActionActivity.intent(context, WidgetActionActivity.ACTION_RADIO)
                .putExtra(WidgetActionActivity.EXTRA_STEP, step)
            return PendingIntent.getActivity(
                context, 100 + step, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
    }
}

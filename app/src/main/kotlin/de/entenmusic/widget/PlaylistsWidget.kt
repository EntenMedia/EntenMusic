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
import android.widget.RemoteViewsService
import de.entenmusic.R
import kotlinx.coroutines.runBlocking
import me.knighthat.kreate3.database.repository.PlaylistRepository

/** The large widget with the playlists of the user; a tap on one plays it. */
class PlaylistsWidget : AppWidgetProvider() {

    @Suppress("DEPRECATION") // The call that asks for new rows is marked deprecated, there is no other for an adapter from a service
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { manager.updateAppWidget(it, views(context)) }
        manager.notifyAppWidgetViewDataChanged(appWidgetIds, R.id.widget_list)
    }

    companion object {
        /** Loads the list again, for when playlists came, went or changed. */
        @Suppress("DEPRECATION") // See onUpdate
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, PlaylistsWidget::class.java))
            if (ids.isNotEmpty()) manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list)
        }

        @Suppress("DEPRECATION") // See onUpdate
        private fun views(context: Context): RemoteViews {
            val adapter = Intent(context, PlaylistsWidgetService::class.java)
            // Every tap on a row fills in its playlist
            val template = PendingIntent.getActivity(
                context, 200, WidgetActionActivity.intent(context, WidgetActionActivity.ACTION_PLAY_PLAYLIST),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            return RemoteViews(context.packageName, R.layout.widget_playlists).apply {
                setRemoteAdapter(R.id.widget_list, adapter)
                setEmptyView(R.id.widget_list, R.id.widget_list_empty)
                setPendingIntentTemplate(R.id.widget_list, template)
            }
        }
    }
}

/** Gives the list of the widget its rows. */
class PlaylistsWidgetService : RemoteViewsService() {

    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Factory(applicationContext)

    private class Factory(private val context: Context) : RemoteViewsFactory {

        private var items: List<Pair<Long, String>> = emptyList()

        override fun onDataSetChanged() {
            // Runs on a thread of its own, waiting for the database is what it is for
            items = runBlocking {
                runCatching {
                    org.koin.core.context.GlobalContext.get().get<PlaylistRepository>().list().map { it.id to it.name }
                }.getOrDefault(emptyList())
            }
        }

        override fun getViewAt(position: Int): RemoteViews {
            val (id, name) = items.getOrNull(position) ?: return RemoteViews(context.packageName, R.layout.widget_playlist_item)
            return RemoteViews(context.packageName, R.layout.widget_playlist_item).apply {
                setTextViewText(R.id.widget_item_name, name)
                setOnClickFillInIntent(R.id.widget_item, Intent().putExtra(WidgetActionActivity.EXTRA_PLAYLIST, id))
            }
        }

        override fun getCount() = items.size
        override fun getItemId(position: Int) = items.getOrNull(position)?.first ?: position.toLong()
        override fun getViewTypeCount() = 1
        override fun hasStableIds() = true
        override fun getLoadingView(): RemoteViews? = null
        override fun onCreate() = Unit
        override fun onDestroy() = Unit
    }
}

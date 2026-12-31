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
package de.entenmusic

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import org.koin.android.ext.android.get
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import okio.Path.Companion.toOkioPath
import co.touchlab.kermit.Logger
import de.entenmusic.backup.PendingRestore
import co.touchlab.kermit.Severity
import me.knighthat.kreate3.database.databaseModule
import me.knighthat.kreate3.preferences.preferencesModule
import me.knighthat.kreate3.lyrics.lyricsModule
import me.knighthat.kreate3.shazam.shazamModule
import me.knighthat.kreate3.provider.providerModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class EntenApplication : Application(), SingletonImageLoader.Factory {

    override fun onCreate() {
        super.onCreate()

        // Release builds keep the log short, saves work and keeps less on the device
        Logger.setMinSeverity(if (BuildConfig.DEBUG) Severity.Debug else Severity.Info)

        // A backup waiting from the last run goes in first, before anything opens the data
        PendingRestore.applyIfAny(this)


        startKoin {
            androidContext(this@EntenApplication)
            modules(
                coreModule,
                databaseModule,
                preferencesModule,
                networkModule,
                providerModule,
                lyricsModule,
                shazamModule,
                uiModule,
            )
        }
    }

    /**
     * The one image loader. Its caches are bounded on purpose: Coil's own limits grow with the
     * size of the device (up to 250 MB on disk and a quarter of the app's memory), more than
     * covers need. Pictures are cut to the size they are shown at, so a smaller cache just
     * loads a cover again now and then.
     */
    override fun newImageLoader(context: Context): ImageLoader {
        val subsonic = get<me.knighthat.kreate3.provider.opensubsonic.OpenSubsonicProvider>()
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder().maxSizePercent(context, IMAGE_MEMORY_SHARE).build()
            }
            .components {
                add(de.entenmusic.artwork.BestQualityCoverInterceptor())
                add(de.entenmusic.account.ServerCoverFetcher.Factory(subsonic))
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("image_cache").toOkioPath())
                    .maxSizeBytes(get<de.entenmusic.playback.CacheSettings>().imageBytes)
                    .build()
            }
            .build()
    }

    private companion object {
        const val IMAGE_MEMORY_SHARE = 0.15
    }
}

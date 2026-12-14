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
package de.entenmusic.download

import de.entenmusic.debuglog.DebugLog // DEBUGLOG-TEMP
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheWriter
import co.touchlab.kermit.Logger
import de.entenmusic.playback.StreamPicker
import de.entenmusic.playback.downloadDataSources
import de.entenmusic.playback.streamDataSources
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.knighthat.kreate3.constant.StreamQuality
import me.knighthat.kreate3.provider.youtube.YouTubeProvider
import java.io.IOException

/**
 * What the screens show of the downloads.
 *
 * @property downloaded the songs that are on the device whole
 * @property active the song being loaded, [percent] is how far it is
 * @property queued how many more wait, [done] and [failed] count the current round
 * @property usedBytes what the downloads take on the device
 * @property message something for the user to read once, see [SongDownloads.messageShown]
 */
data class DownloadsState(
    val downloaded: Set<String> = emptySet(),
    val active: String? = null,
    val percent: Int = 0,
    val queued: Int = 0,
    val done: Int = 0,
    val failed: Int = 0,
    val usedBytes: Long = 0,
    val message: String? = null,
) {
    val busy: Boolean get() = active != null || queued > 0
}

/**
 * Keeps songs on the device so they play without a network. A song is read through the same stream
 * the player uses (see [streamDataSources]) and written into [cache], one song after the other.
 * A download that stops (network lost, cancelled) is carried on from where it stopped the next
 * time. Songs are only loaded on an unmetered network unless the user allows mobile data.
 *
 * The downloads run while the app is open and, with the notification of [DownloadService], after
 * it is closed. YouTube's terms do not allow saving its streams; whether and what to download is
 * the user's decision, the app only does it on request, never by itself.
 */
@OptIn(UnstableApi::class)
class SongDownloads(
    private val context: Context,
    private val cache: Cache,
    youTube: YouTubeProvider,
    private val settings: DownloadSettings,
    private val lyrics: de.entenmusic.lyrics.LyricsRepository,
    private val lyricsSettings: de.entenmusic.lyrics.LyricsSettings,
    private val songs: me.knighthat.kreate3.database.repository.SongRepository,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val batch = DownloadBatch()
    private var worker: Job? = null

    @Volatile
    private var writer: CacheWriter? = null

    @Volatile
    private var cancelled = false

    // The best quality: a download is kept, a data saver would only make it worse
    private val picker = StreamPicker(ask = { id, refused -> youTube.stream(id, refused, StreamQuality.HIGH) })
    private val dataSources = downloadDataSources(cache, streamDataSources(youTube, picker))

    private val _state = MutableStateFlow(DownloadsState())
    val state: StateFlow<DownloadsState> = _state.asStateFlow()

    init {
        scope.launch { refresh() }
    }

    fun messageShown() = _state.update { it.copy(message = null) }

    /** Queues the songs that are not on the device yet. */
    fun download(songIds: Collection<String>) {
        if (settings.wifiOnly && isMetered()) {
            _state.update {
                it.copy(message = "Kein WLAN: Downloads sind auf WLAN beschränkt, das lässt sich in den Einstellungen ändern.")
            }
            return
        }

        val fresh = songIds.filter { it !in _state.value.downloaded }
        var start = false
        val added = synchronized(batch) {
            cancelled = false
            val added = batch.add(fresh)
            if (added > 0 && worker == null) {
                start = true
                worker = scope.launch { work() }
            }
            publishBatch()
            added
        }
        if (added == 0) {
            _state.update { it.copy(message = "Diese Songs sind schon auf dem Gerät.") }
            return
        }
        if (start) startService()
    }

    /** Stops what is loading and drops what waits, what is already loaded stays. */
    fun cancelAll() {
        synchronized(batch) {
            cancelled = true
            batch.cancel()
            publishBatch()
        }
        writer?.cancel()
    }

    /** Deletes the downloads of [songIds] from the device. */
    fun remove(songIds: Collection<String>) {
        scope.launch {
            songIds.forEach { cache.removeResource(downloadKey(it)) }
            refresh()
        }
    }

    /** Deletes every download from the device. */
    fun removeAll() {
        cancelAll()
        scope.launch {
            cache.keys.toList().forEach { cache.removeResource(it) }
            refresh()
        }
    }

    private fun work() {
        while (true) {
            val id = synchronized(batch) {
                val full = DownloadLimit.reached(cache.cacheSpace, settings.maxBytes)
                if (full) {
                    // The rest of the round is dropped, the limit is the user's to raise
                    batch.cancel()
                    _state.update {
                        it.copy(message = "Speichergrenze für Downloads erreicht. In den Einstellungen lässt sie sich erhöhen oder Downloads löschen.")
                    }
                }
                val next = if (full) null else batch.take()
                // The worker ends under the same lock that adds songs, so none is left waiting
                if (next == null) worker = null
                publishBatch()
                next
            } ?: break

            _state.update { it.copy(percent = 0) }
            val started = System.nanoTime() // DEBUGLOG-TEMP
            // A failed song is tried again twice after a short wait, a lost connection often comes back
            var ok = false
            for (attempt in 1..DOWNLOAD_ATTEMPTS) {
                ok = try {
                    fetch(id)
                    true
                } catch (e: IOException) {
                    if (!cancelled) Logger.w(e, TAG) { "Download of a song failed (attempt $attempt)" }
                    false
                } catch (e: RuntimeException) {
                    // A stream that cannot be read throws its own kinds of exceptions
                    Logger.w(e, TAG) { "Download of a song failed (attempt $attempt)" }
                    false
                }
                if (ok || cancelled || attempt == DOWNLOAD_ATTEMPTS) break
                try {
                    Thread.sleep(RETRY_WAIT_MS * attempt)
                } catch (_: InterruptedException) {
                    break
                }
            }
            if (ok && lyricsSettings.saveWithDownload) keepLyrics(id)
            DebugLog.i("Download", "$id ok=$ok took=${(System.nanoTime() - started) / 1_000_000} ms cache=${cache.cacheSpace} bytes") // DEBUGLOG-TEMP
            synchronized(batch) {
                // After a cancel the batch has dropped the song already
                if (!cancelled) batch.finish(ok)
                publishBatch()
            }
            refresh()
        }
        refresh()
    }

    /**
     * The lyrics of a song that was just downloaded are kept with it, when the person asked for
     * that. A song without lyrics, one not stored in the library, or a source that fails leaves the
     * download as it is.
     */
    private fun keepLyrics(songId: String) {
        try {
            kotlinx.coroutines.runBlocking {
                val song = songs.find(songId).first() ?: return@runBlocking
                val title = song.name ?: return@runBlocking
                val artists = songs.artistsOf(songId).first().mapNotNull { it.name }
                lyrics.keep(songId, song.origin, title, artists, song.duration?.inWholeMilliseconds ?: 0L)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w(e, TAG) { "The lyrics of a download could not be kept" }
        }
    }

    private fun fetch(songId: String) {
        val spec = DataSpec.Builder().setUri(downloadKey(songId)).build()
        val job = CacheWriter(dataSources.createDataSource(), spec, null) { length, cached, _ ->
            if (length > 0) _state.update { it.copy(percent = (cached * 100 / length).toInt().coerceIn(0, 100)) }
        }
        writer = job
        try {
            job.cache()
        } finally {
            writer = null
        }
    }

    private fun publishBatch() = _state.update {
        it.copy(active = batch.active, queued = batch.queued, done = batch.done, failed = batch.failed)
    }

    /** Reads what the download folder holds again, for a screen that needs it now. */
    fun reload() = refresh()

    private fun refresh() {
        val ids = cache.keys.filter { cache.holdsWhole(it) }.mapNotNull(::songIdOfKey).toSet()
        _state.update { it.copy(downloaded = ids, usedBytes = cache.cacheSpace) }
    }

    private fun isMetered(): Boolean =
        context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false

    private fun startService() {
        try {
            ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
        } catch (e: RuntimeException) {
            // Not allowed from the background: the downloads still run while the app is alive
            Logger.w(e, TAG) { "The download service could not start" }
        }
    }

    private companion object {
        const val TAG = "SongDownloads"
        const val DOWNLOAD_ATTEMPTS = 3
        const val RETRY_WAIT_MS = 3_000L
    }
}

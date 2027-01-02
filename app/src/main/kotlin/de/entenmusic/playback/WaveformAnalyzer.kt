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

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import de.entenmusic.download.downloadKey
import de.entenmusic.download.holdsWhole
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.math.sqrt

/**
 * Collects the energy of decoded sound into buckets of [bucketMs] and hands each finished bucket
 * to [onBucket] as its effective level (0 to 1), the same measure the live recording uses.
 */
internal class LevelBuckets(private val bucketMs: Long, private val onBucket: (startMs: Long, level: Float) -> Unit) {
    private var current = -1L
    private var sumSquares = 0.0
    private var count = 0L

    /** Adds [count] values with [sumSquares] as their squares' sum, heard at [timeMs] of the song. */
    fun add(timeMs: Long, sumSquares: Double, count: Long) {
        val bucket = timeMs / bucketMs
        if (bucket != current) {
            finish()
            current = bucket
        }
        this.sumSquares += sumSquares
        this.count += count
    }

    /** Hands in the bucket that is not finished yet. */
    fun finish() {
        if (current >= 0 && count > 0) onBucket(current * bucketMs, sqrt(sumSquares / count).toFloat())
        sumSquares = 0.0
        count = 0
    }
}

/**
 * Reads the whole waveform of a downloaded song before it is heard: the song is read from the
 * download cache into a temporary file, decoded to sound and measured in the same buckets as the
 * live recording. Songs that are only streamed have no whole file and keep the live waveform. The
 * result lives in [Waveforms] like the live one, so it is gone when the app is closed and when 30
 * other songs came after it; it is made again, which takes a few seconds in the background.
 */
@OptIn(UnstableApi::class)
class WaveformAnalyzer(private val cache: Cache, private val tempDir: File) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = HashSet<String>()
    private val done = HashSet<String>()

    /** Analyzes [songId] in the background when it is downloaded as a whole and not done yet. */
    fun analyze(songId: String?) {
        if (songId == null) return
        val key = downloadKey(songId)
        synchronized(this) {
            if (songId in done || songId in running || !cache.holdsWhole(key)) return
            running += songId
        }
        scope.launch {
            try {
                decode(songId, key)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                // Not decodable: the live waveform stays
            }
            synchronized(this@WaveformAnalyzer) {
                running -= songId
                // A song that cannot be decoded is not tried again and again
                done += songId
            }
        }
    }

    private suspend fun decode(songId: String, key: String): Boolean {
        val file = File.createTempFile("wave", ".bin", tempDir)
        try {
            if (!copyFromCache(key, file)) return false
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(file.absolutePath)
                val track = (0 until extractor.trackCount).firstOrNull {
                    extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                } ?: return false
                val format = extractor.getTrackFormat(track)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: return false
                if (!format.containsKey(MediaFormat.KEY_DURATION)) return false
                val durationMs = format.getLong(MediaFormat.KEY_DURATION) / 1000
                if (durationMs <= 0) return false
                extractor.selectTrack(track)

                val codec = MediaCodec.createDecoderByType(mime)
                try {
                    codec.configure(format, null, null, 0)
                    codec.start()
                    val buckets = LevelBuckets(Waveform.BUCKET_MS) { startMs, level ->
                        Waveforms.record(songId, startMs, durationMs, level)
                    }
                    pump(extractor, codec, buckets)
                    buckets.finish()
                } finally {
                    codec.release()
                }
                return true
            } finally {
                extractor.release()
            }
        } finally {
            file.delete()
        }
    }

    /** Feeds the codec with the packets of the file and measures what comes out. */
    private suspend fun pump(extractor: MediaExtractor, codec: MediaCodec, buckets: LevelBuckets) {
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        var guard = 0
        while (!outputDone) {
            coroutineContext.ensureActive()
            if (!inputDone) {
                val index = codec.dequeueInputBuffer(TIMEOUT_US)
                if (index >= 0) {
                    val buffer = codec.getInputBuffer(index) ?: return
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val out = codec.dequeueOutputBuffer(info, TIMEOUT_US)
            if (out >= 0) {
                guard = 0
                val buffer = codec.getOutputBuffer(out)
                if (buffer != null && info.size > 0) {
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    var sum = 0.0
                    var seen = 0L
                    var at = buffer.position()
                    val end = buffer.limit() - 1
                    // About every third value is enough to measure a block
                    while (at < end) {
                        val value = buffer.order(java.nio.ByteOrder.nativeOrder()).getShort(at) / 32768.0
                        sum += value * value
                        seen++
                        at += 6
                    }
                    buckets.add(info.presentationTimeUs / 1000, sum, seen)
                }
                codec.releaseOutputBuffer(out, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
            } else if (++guard > MAX_IDLE_ROUNDS) {
                // The codec gives nothing any more: stop instead of waiting for ever
                return
            }
        }
    }

    private fun copyFromCache(key: String, target: File): Boolean {
        val source = CacheDataSource.Factory().setCache(cache).createDataSource()
        try {
            source.open(DataSpec.Builder().setUri(key.toUri()).setKey(key).build())
            target.outputStream().use { out ->
                val chunk = ByteArray(CHUNK)
                while (true) {
                    val read = source.read(chunk, 0, chunk.size)
                    if (read == C.RESULT_END_OF_INPUT) break
                    out.write(chunk, 0, read)
                }
            }
            return target.length() > 0
        } catch (_: java.io.IOException) {
            return false
        } finally {
            source.close()
        }
    }

    private companion object {
        const val TIMEOUT_US = 10_000L
        const val MAX_IDLE_ROUNDS = 500
        const val CHUNK = 64 * 1024
    }
}

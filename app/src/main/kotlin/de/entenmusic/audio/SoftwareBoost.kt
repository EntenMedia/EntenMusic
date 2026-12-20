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

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.tanh

/**
 * The user's volume boost above the device maximum, done in the sound itself so it does not depend
 * on the system's loudness effect, which some devices drop or ignore. Loud peaks are rounded off
 * softly instead of clipping hard. At 100 percent the sound passes unchanged. The setting may come
 * from any thread.
 */
@UnstableApi
class SoftwareBoost : BaseAudioProcessor() {

    @Volatile private var gain = 1.0

    /** @param percent 100 is no boost */
    fun set(percent: Int) {
        gain = percent.coerceAtLeast(100) / 100.0
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size).order(ByteOrder.nativeOrder())
        val g = gain
        if (g <= 1.0) {
            out.put(inputBuffer)
            out.flip()
            return
        }
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        while (input.remaining() >= 2) {
            out.putShort(soften(input.short * g).toInt().toShort())
        }
        out.flip()
    }

    internal companion object {
        private const val PEAK = 32767.0
        private const val KNEE = PEAK * 0.7

        /** Leaves the sound as it is up to the knee and rounds what is louder towards the peak. */
        internal fun soften(value: Double): Double {
            val a = abs(value)
            if (a <= KNEE) return value
            val rounded = KNEE + (PEAK - KNEE) * tanh((a - KNEE) / (PEAK - KNEE))
            return if (value < 0) -rounded else rounded
        }
    }
}

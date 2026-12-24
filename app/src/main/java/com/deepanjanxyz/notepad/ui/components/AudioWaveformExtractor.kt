package com.deepanjanxyz.notepad.ui.components

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.nio.ByteOrder
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Decodes real PCM peak amplitudes from a saved audio file so playback waveforms accurately
 * represent the actual recording instead of decorative animation.
 */
object AudioWaveformExtractor {
    private const val DEFAULT_BARS = 40
    private const val MAX_DECODE_BUFFERS = 2_400

    suspend fun extractBars(
        file: File,
        barCount: Int = DEFAULT_BARS
    ): List<Float> = withContext(Dispatchers.IO) {
        if (!file.isFile || file.length() <= 0L || barCount <= 0) return@withContext emptyList()
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            var audioTrack = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val trackFormat = extractor.getTrackFormat(i)
                val mime = trackFormat.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    format = trackFormat
                    break
                }
            }
            if (audioTrack < 0 || format == null) return@withContext emptyList()
            extractor.selectTrack(audioTrack)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext emptyList()
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val rawPeaks = mutableListOf<Float>()
            var sawInputEos = false
            var sawOutputEos = false
            var iterations = 0

            while (!sawOutputEos && iterations < MAX_DECODE_BUFFERS) {
                iterations++
                if (!sawInputEos) {
                    val inputIndex = codec.dequeueInputBuffer(5_000L)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex) ?: continue
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                0,
                                0L,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            sawInputEos = true
                        } else {
                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                sampleSize,
                                extractor.sampleTime,
                                0
                            )
                            extractor.advance()
                        }
                    }
                }

                val outputIndex = codec.dequeueOutputBuffer(bufferInfo, 5_000L)
                if (outputIndex >= 0) {
                    val outputBuffer = codec.getOutputBuffer(outputIndex)
                    if (outputBuffer != null && bufferInfo.size >= 2) {
                        outputBuffer.position(bufferInfo.offset)
                        outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                        val shorts = outputBuffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        var peak = 0
                        while (shorts.hasRemaining()) {
                            val value = abs(shorts.get().toInt())
                            if (value > peak) peak = value
                        }
                        rawPeaks.add((peak / 32_767f).coerceIn(0f, 1f))
                    }
                    codec.releaseOutputBuffer(outputIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        sawOutputEos = true
                    }
                }
            }
            resample(rawPeaks, barCount)
        } catch (_: Exception) {
            emptyList()
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    fun resample(samples: List<Float>, targetCount: Int): List<Float> {
        if (samples.isEmpty() || targetCount <= 0) return emptyList()
        val maxPeak = samples.maxOrNull()?.takeIf { it > 0.01f } ?: 1f
        return List(targetCount) { index ->
            val start = (index * samples.size) / targetCount
            val end = (((index + 1) * samples.size) / targetCount).coerceAtLeast(start + 1)
                .coerceAtMost(samples.size)
            val sliceMax = samples.subList(start, end).maxOrNull() ?: 0f
            (sliceMax / maxPeak).coerceIn(0.08f, 1f)
        }
    }
}

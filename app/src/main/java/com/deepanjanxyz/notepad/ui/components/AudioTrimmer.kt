package com.deepanjanxyz.notepad.ui.components

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Trims an M4A/AAC voice note losslessly using Android's built-in MediaExtractor and MediaMuxer.
 * Zero extra permissions and zero re-encoding.
 */
object AudioTrimmer {
    private const val TAG = "AudioTrimmer"
    private const val US_PER_MS = 1_000L
    private const val BUFFER_FALLBACK_BYTES = 256 * 1024
    private const val WAV_HEADER_BYTES = 44
    private const val WAV_RIFF_HEADER_TAIL = 36
    private const val WAV_FIRST_CHUNK_OFFSET = 12
    private const val WAV_CHUNK_HEADER_BYTES = 8
    private const val WAV_MIN_FMT_SIZE = 16
    private const val WAV_TAG_SIZE = 4
    private const val WAV_WAVE_OFFSET = 8
    private const val WAV_CHANNELS_OFFSET = 10
    private const val WAV_SAMPLE_RATE_OFFSET = 12
    private const val WAV_BLOCK_ALIGN_OFFSET = 20
    private const val WAV_BITS_OFFSET = 22
    private const val UNSIGNED_SHORT_MASK = 0xFFFF

    suspend fun trimInPlace(
        source: File,
        startMs: Long,
        endMs: Long,
        totalDurationMs: Long
    ): Boolean = withContext(Dispatchers.IO) {
        if (!source.isFile || endMs <= startMs + 200L) return@withContext false
        val temp = File(source.parentFile, "${source.nameWithoutExtension}.trim.m4a")
        if (source.extension.equals("wav", ignoreCase = true)) {
            val trimmed = trimWavInPlace(source, temp, startMs, endMs)
            val replaced = if (trimmed) replaceAtomically(temp, source) else {
                temp.delete()
                false
            }
            if (replaced) {
                trimPeaksSidecar(source, startMs, endMs, totalDurationMs)
            }
            return@withContext replaced
        }
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        val trimFailedMsg = "Failed trimming audio file ${source.name}."
        try {
            extractor.setDataSource(source.absolutePath)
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
            if (audioTrack < 0 || format == null) return@withContext false
            extractor.selectTrack(audioTrack)

            val maxInput = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(BUFFER_FALLBACK_BYTES)
            } else {
                BUFFER_FALLBACK_BYTES
            }
            val buffer = ByteBuffer.allocate(maxInput)
            val info = MediaCodec.BufferInfo()

            val startUs = startMs * US_PER_MS
            val endUs = endMs * US_PER_MS
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            muxer = MediaMuxer(temp.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outTrack = muxer.addTrack(format)
            muxer.start()

            var firstSampleUs = -1L
            var writtenSamples = 0
            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs > endUs) break
                if (sampleTimeUs >= startUs) {
                    if (firstSampleUs < 0L) firstSampleUs = sampleTimeUs
                    info.offset = 0
                    info.size = sampleSize
                    info.presentationTimeUs = (sampleTimeUs - firstSampleUs).coerceAtLeast(0L)
                    info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else {
                        0
                    }
                    muxer.writeSampleData(outTrack, buffer, info)
                    writtenSamples++
                }
                extractor.advance()
            }

            muxer.stop()
            muxer.release()
            muxer = null

            if (writtenSamples == 0 || !temp.isFile || temp.length() == 0L) {
                temp.delete()
                return@withContext false
            }

            val replaced = replaceAtomically(temp, source)
            if (replaced) {
                trimPeaksSidecar(source, startMs, endMs, totalDurationMs)
            }
            replaced
        } catch (exception: IOException) {
            Log.w(TAG, trimFailedMsg, exception)
            temp.delete()
            false
        } catch (exception: IllegalStateException) {
            Log.w(TAG, trimFailedMsg, exception)
            temp.delete()
            false
        } catch (exception: IllegalArgumentException) {
            Log.w(TAG, trimFailedMsg, exception)
            temp.delete()
            false
        } catch (exception: SecurityException) {
            Log.w(TAG, trimFailedMsg, exception)
            temp.delete()
            false
        } finally {
            try { extractor.release() } catch (_: IllegalStateException) {}
            try { muxer?.release() } catch (_: IllegalStateException) {}
        }
    }


    private fun replaceAtomically(temp: File, source: File): Boolean {
        val validTemp = temp.isFile && temp.length() > 0L
        return if (!validTemp) {
            temp.delete()
            false
        } else if (temp.renameTo(source)) {
            true
        } else {
            val backup = File(source.parentFile, "${source.name}.bak").also { it.delete() }
            if (!source.renameTo(backup)) {
                temp.delete()
                false
            } else if (temp.renameTo(source)) {
                backup.delete()
                true
            } else {
                backup.renameTo(source)
                temp.delete()
                false
            }
        }
    }

    private data class WavFormat(
        val audioFormat: Int,
        val channels: Int,
        val sampleRate: Int,
        val blockAlign: Int,
        val bitsPerSample: Int,
        val dataOffset: Int,
        val dataSize: Int
    ) {
        val isValidPcm: Boolean
            get() = audioFormat == 1 && channels > 0 && sampleRate > 0 && blockAlign > 0 && dataOffset >= 0
    }

    private fun parseWavFormat(bytes: ByteArray, buf: ByteBuffer): WavFormat? {
        val hasValidHeader = bytes.size >= WAV_HEADER_BYTES &&
            String(bytes, 0, WAV_TAG_SIZE) == "RIFF" &&
            String(bytes, WAV_WAVE_OFFSET, WAV_TAG_SIZE) == "WAVE"
        if (!hasValidHeader) return null

        var pos = WAV_FIRST_CHUNK_OFFSET
        var audioFormat = 0
        var channels = 0
        var sampleRate = 0
        var bitsPerSample = 0
        var blockAlign = 0
        var dataOffset = -1
        var dataSize = 0
        while (pos + WAV_CHUNK_HEADER_BYTES <= bytes.size) {
            val id = String(bytes, pos, WAV_TAG_SIZE)
            val size = buf.getInt(pos + WAV_TAG_SIZE)
            if (size < 0 || pos + WAV_CHUNK_HEADER_BYTES + size > bytes.size) break
            if (id == "fmt " && size >= WAV_MIN_FMT_SIZE) {
                audioFormat = buf.getShort(pos + WAV_CHUNK_HEADER_BYTES).toInt() and UNSIGNED_SHORT_MASK
                channels = buf.getShort(pos + WAV_CHANNELS_OFFSET).toInt() and UNSIGNED_SHORT_MASK
                sampleRate = buf.getInt(pos + WAV_SAMPLE_RATE_OFFSET)
                blockAlign = buf.getShort(pos + WAV_BLOCK_ALIGN_OFFSET).toInt() and UNSIGNED_SHORT_MASK
                bitsPerSample = buf.getShort(pos + WAV_BITS_OFFSET).toInt() and UNSIGNED_SHORT_MASK
            } else if (id == "data") {
                dataOffset = pos + WAV_CHUNK_HEADER_BYTES
                dataSize = size
            }
            pos += WAV_CHUNK_HEADER_BYTES + size + (size and 1)
        }
        return WavFormat(audioFormat, channels, sampleRate, blockAlign, bitsPerSample, dataOffset, dataSize)
            .takeIf { it.isValidPcm }
    }

    private fun buildTrimmedWav(bytes: ByteArray, fmt: WavFormat, startMs: Long, endMs: Long): ByteArray? {
        val bytesPerSec = fmt.sampleRate.toLong() * fmt.blockAlign.toLong()
        val rawStart = ((startMs.coerceAtLeast(0L) * bytesPerSec) / US_PER_MS).toInt()
        val rawEnd = ((endMs.coerceAtLeast(0L) * bytesPerSec) / US_PER_MS).toInt()
        val startByte = (rawStart / fmt.blockAlign) * fmt.blockAlign
        val endByte = ((rawEnd.coerceAtMost(fmt.dataSize)) / fmt.blockAlign) * fmt.blockAlign
        val sliceLen = endByte - startByte
        if (sliceLen <= 0 || startByte < 0 || fmt.dataOffset + endByte > bytes.size) return null

        val out = ByteBuffer.allocate(WAV_HEADER_BYTES + sliceLen).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray())
        out.putInt(WAV_RIFF_HEADER_TAIL + sliceLen)
        out.put("WAVE".toByteArray())
        out.put("fmt ".toByteArray())
        out.putInt(WAV_MIN_FMT_SIZE)
        out.putShort(1)
        out.putShort(fmt.channels.toShort())
        out.putInt(fmt.sampleRate)
        out.putInt(fmt.sampleRate * fmt.blockAlign)
        out.putShort(fmt.blockAlign.toShort())
        out.putShort(fmt.bitsPerSample.toShort())
        out.put("data".toByteArray())
        out.putInt(sliceLen)
        out.put(bytes, fmt.dataOffset + startByte, sliceLen)
        return out.array()
    }

    private fun trimWavInPlace(source: File, temp: File, startMs: Long, endMs: Long): Boolean {
        val wavFailedMsg = "Failed trimming WAV file ${source.name}."
        return try {
            val bytes = source.readBytes()
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val trimmed = parseWavFormat(bytes, buf)?.let { buildTrimmedWav(bytes, it, startMs, endMs) }
            if (trimmed != null) {
                temp.writeBytes(trimmed)
                true
            } else {
                false
            }
        } catch (exception: IOException) {
            Log.w(TAG, wavFailedMsg, exception)
            false
        } catch (exception: IllegalArgumentException) {
            Log.w(TAG, wavFailedMsg, exception)
            false
        }
    }

    private fun trimPeaksSidecar(source: File, startMs: Long, endMs: Long, totalDurationMs: Long) {
        if (totalDurationMs <= 0L) return
        val sidecar = File(source.parentFile, "${source.nameWithoutExtension}.peaks")
        if (!sidecar.isFile) return
        try {
            val values = sidecar.readText()
                .split(',')
                .mapNotNull { it.trim().toIntOrNull() }
            if (values.size < 2) return
            val startIdx = ((startMs.toFloat() / totalDurationMs) * values.size)
                .toInt().coerceIn(0, values.lastIndex)
            val endIdx = ((endMs.toFloat() / totalDurationMs) * values.size)
                .toInt().coerceIn(startIdx + 1, values.size)
            sidecar.writeText(values.subList(startIdx, endIdx).joinToString(","))
        } catch (_: Exception) {
        }
    }
}

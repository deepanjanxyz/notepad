package com.deepanjanxyz.notepad.ui.components

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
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

    suspend fun trimInPlace(
        source: File,
        startMs: Long,
        endMs: Long,
        totalDurationMs: Long
    ): Boolean = withContext(Dispatchers.IO) {
        if (!source.isFile || endMs <= startMs + 200L) return@withContext false
        val temp = File(source.parentFile, "${source.nameWithoutExtension}.trim.m4a")
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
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

            val replaced = if (source.delete()) temp.renameTo(source) else {
                temp.copyTo(source, overwrite = true)
                temp.delete()
                true
            }
            if (replaced) {
                trimPeaksSidecar(source, startMs, endMs, totalDurationMs)
            }
            replaced
        } catch (exception: IOException) {
            Log.w(TAG, "Failed trimming audio file ${source.name}.", exception)
            temp.delete()
            false
        } catch (exception: IllegalStateException) {
            Log.w(TAG, "Failed trimming audio file ${source.name}.", exception)
            temp.delete()
            false
        } catch (exception: IllegalArgumentException) {
            Log.w(TAG, "Failed trimming audio file ${source.name}.", exception)
            temp.delete()
            false
        } catch (exception: SecurityException) {
            Log.w(TAG, "Failed trimming audio file ${source.name}.", exception)
            temp.delete()
            false
        } finally {
            try { extractor.release() } catch (_: IllegalStateException) {}
            try { muxer?.release() } catch (_: IllegalStateException) {}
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

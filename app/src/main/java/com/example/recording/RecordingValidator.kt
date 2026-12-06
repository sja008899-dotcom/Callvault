package com.example.recording

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import com.example.utils.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

class RecordingValidator {

    companion object {
        const val MIN_VALID_FILE_BYTES = 1024L
        const val SILENCE_RMS_THRESHOLD = 18.0
    }

    suspend fun validate(file: File): ValidationResult = withContext(Dispatchers.IO) {
        if (!file.exists()) {
            return@withContext ValidationResult(
                isValid = false,
                fileSizeBytes = 0L,
                durationSeconds = 0L,
                rmsAmplitude = 0.0,
                isPureSilence = true,
                failureReason = "File does not exist."
            )
        }

        val size = file.length()
        if (size < MIN_VALID_FILE_BYTES) {
            return@withContext ValidationResult(
                isValid = false,
                fileSizeBytes = size,
                durationSeconds = 0L,
                rmsAmplitude = 0.0,
                isPureSilence = true,
                failureReason = "File smaller than threshold ($size bytes)."
            )
        }

        if (file.extension.equals("wav", ignoreCase = true)) {
            return@withContext validateWav(file, size)
        }

        val durationSeconds = readDurationSeconds(file)
        if (durationSeconds <= 0L) {
            return@withContext ValidationResult(
                isValid = false,
                fileSizeBytes = size,
                durationSeconds = 0L,
                rmsAmplitude = 0.0,
                isPureSilence = true,
                failureReason = "Audio duration is 0s or container unreadable."
            )
        }

        val rms = computeRmsSample(file)
        if (rms < 0.0) {
            return@withContext ValidationResult(
                isValid = false,
                fileSizeBytes = size,
                durationSeconds = durationSeconds,
                rmsAmplitude = 0.0,
                isPureSilence = true,
                failureReason = "Audio stream failed to decode."
            )
        }

        val pureSilence = rms < SILENCE_RMS_THRESHOLD
        ValidationResult(
            isValid = !pureSilence,
            fileSizeBytes = size,
            durationSeconds = durationSeconds,
            rmsAmplitude = rms,
            isPureSilence = pureSilence,
            failureReason = if (pureSilence) {
                "Decoded audio is silent (RMS=${"%.1f".format(rms)}): Android 12 or device audio HAL muted microphone input during cellular call."
            } else {
                null
            }
        )
    }

    private fun validateWav(file: File, size: Long): ValidationResult {
        return try {
            RandomAccessFile(file, "r").use { raf ->
                if (size < 44L) {
                    return ValidationResult(false, size, 0L, 0.0, true, "Incomplete WAV header.")
                }
                val riff = ByteArray(12)
                raf.readFully(riff)
                val riffTag = String(riff, 0, 4, Charsets.US_ASCII)
                val waveTag = String(riff, 8, 4, Charsets.US_ASCII)
                if (riffTag != "RIFF" || waveTag != "WAVE") {
                    return ValidationResult(false, size, 0L, 0.0, true, "Invalid WAV container.")
                }

                var byteRate = 0
                var bitsPerSample = 16
                var dataOffset = -1L
                var dataSize = 0L

                val chunkHeader = ByteArray(8)
                while (raf.filePointer + 8 <= size) {
                    raf.readFully(chunkHeader)
                    val id = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                    val chunkLen = ByteBuffer.wrap(chunkHeader, 4, 4)
                        .order(ByteOrder.LITTLE_ENDIAN)
                        .int.toLong() and 0xFFFFFFFFL
                    val chunkStart = raf.filePointer

                    if (id == "fmt " && chunkLen >= 16L) {
                        val fmt = ByteArray(16)
                        raf.readFully(fmt)
                        val bb = ByteBuffer.wrap(fmt).order(ByteOrder.LITTLE_ENDIAN)
                        bb.short // audioFormat
                        bb.short // channels
                        bb.int   // sampleRate
                        byteRate = bb.int
                        bb.short // blockAlign
                        bitsPerSample = bb.short.toInt() and 0xFFFF
                    } else if (id == "data") {
                        dataOffset = chunkStart
                        dataSize = minOf(chunkLen, size - chunkStart)
                        break
                    }
                    val nextPos = chunkStart + chunkLen + (chunkLen % 2L)
                    if (nextPos > size || nextPos <= chunkStart) break
                    raf.seek(nextPos)
                }

                if (dataOffset < 0L || dataSize <= 0L || bitsPerSample != 16) {
                    return ValidationResult(false, size, 0L, 0.0, true, "WAV audio data chunk is empty or unsupported.")
                }

                val durationSeconds = if (byteRate > 0) {
                    val ms = (dataSize * 1000L) / byteRate.toLong()
                    (ms / 1000L).coerceAtLeast(if (ms > 0L) 1L else 0L)
                } else {
                    readDurationSeconds(file)
                }

                if (durationSeconds <= 0L) {
                    return ValidationResult(false, size, 0L, 0.0, true, "WAV duration is 0s.")
                }

                raf.seek(dataOffset)
                val maxBytes = minOf(dataSize, 320_000L).toInt()
                val buf = ByteArray(maxBytes)
                raf.readFully(buf)
                val shortBuf = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                var sumSquares = 0.0
                var count = 0L
                while (shortBuf.hasRemaining()) {
                    val s = shortBuf.get().toDouble()
                    sumSquares += s * s
                    count++
                }
                val rms = if (count == 0L) 0.0 else sqrt(sumSquares / count.toDouble())
                val pureSilence = rms < SILENCE_RMS_THRESHOLD
                ValidationResult(
                    isValid = !pureSilence,
                    fileSizeBytes = size,
                    durationSeconds = durationSeconds,
                    rmsAmplitude = rms,
                    isPureSilence = pureSilence,
                    failureReason = if (pureSilence) {
                        "Captured WAV is silent (RMS=${"%.1f".format(rms)})."
                    } else {
                        null
                    }
                )
            }
        } catch (t: Throwable) {
            Logger.w("RecordingValidator", "WAV validation failed", t)
            ValidationResult(false, size, 0L, 0.0, true, "Failed validating WAV: ${t.message}")
        }
    }

    private fun readDurationSeconds(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
            if (hasAudio == null) return 0L
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            (ms / 1000L).coerceAtLeast(if (ms > 0L) 1L else 0L)
        } catch (t: Throwable) {
            Logger.w("RecordingValidator", "MediaMetadataRetriever failed", t)
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Decodes up to ~8 seconds of audio via MediaExtractor + MediaCodec and computes PCM16 RMS.
     * Returns -1.0 if decoding fails completely.
     */
    private fun computeRmsSample(file: File): Double {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(file.absolutePath)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return -1.0

            extractor.selectTrack(audioTrackIndex)
            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return -1.0
            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(audioFormat, null, null, 0)
                start()
            }

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var sumSquares = 0.0
            var sampleCount = 0L
            val maxSamplesToCheck = 160_000L

            while (!outputDone && sampleCount < maxSamplesToCheck) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(
                                    inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        val shortBuf = outBuf.slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        while (shortBuf.hasRemaining() && sampleCount < maxSamplesToCheck) {
                            val sample = shortBuf.get().toDouble()
                            sumSquares += sample * sample
                            sampleCount++
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                    outputDone = true
                }
            }

            if (sampleCount == 0L) -1.0 else sqrt(sumSquares / sampleCount.toDouble())
        } catch (t: Throwable) {
            Logger.w("RecordingValidator", "PCM RMS validation failed", t)
            -1.0
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }
}

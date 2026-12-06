package com.example.shizuku

import android.content.ServiceConnection
import android.os.IBinder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import com.example.telephony.CallSession
import com.example.utils.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Captures call audio via Shizuku's UID 2000 UserService (AudioSource.VOICE_CALL)
 * and writes standard 16-bit PCM WAV directly into CallVault's private recordings directory.
 */
class ShizukuCallCaptureProvider(
    private val shizukuManager: ShizukuManager
) {
    private val mutex = Mutex()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var activeBinder: IBinder? = null
    private var activeConnection: ServiceConnection? = null
    private var activeFile: File? = null
    private var readerJob: Job? = null
    private var activeSampleRate: Int = 16000
    private var activeAudioSource: Int = -1
    private var totalPcmBytes: Long = 0L

    suspend fun startCapture(
        session: CallSession,
        targetWavFile: File,
        preferredSampleRate: Int = 16000
    ): Result<Int> = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (activeBinder != null) {
                return@withLock Result.failure(IllegalStateException("Shizuku capture already active"))
            }

            val bound = shizukuManager.bindRecorderService()
                ?: return@withLock Result.failure(IllegalStateException("Shizuku user service unavailable"))
            val (binder, connection) = bound

            var readFd: ParcelFileDescriptor? = null
            var writeFd: ParcelFileDescriptor? = null
            try {
                val pipe = ParcelFileDescriptor.createPipe()
                readFd = pipe[0]
                writeFd = pipe[1]

                targetWavFile.parentFile?.let { if (!it.exists()) it.mkdirs() }

                val (chosenSource, chosenRate) = callRemoteStart(binder, writeFd, preferredSampleRate)
                // Close local writeFd handle so remote pipe close delivers EOF cleanly.
                runCatching { writeFd.close() }
                writeFd = null

                if (chosenSource < 0 || chosenRate <= 0) {
                    runCatching { readFd.close() }
                    shizukuManager.unbindRecorderService(connection)
                    return@withLock Result.failure(IllegalStateException("Shizuku AudioRecord failed to initialize"))
                }

                activeBinder = binder
                activeConnection = connection
                activeFile = targetWavFile
                activeSampleRate = chosenRate
                activeAudioSource = chosenSource
                totalPcmBytes = 0L

                val localReadFd = readFd
                readFd = null
                readerJob = ioScope.launch {
                    var written = 0L
                    try {
                        FileOutputStream(targetWavFile).use { fos ->
                            fos.write(buildWavHeader(chosenRate, 0L))
                            ParcelFileDescriptor.AutoCloseInputStream(localReadFd).use { input ->
                                val buf = ByteArray(16384)
                                while (true) {
                                    val n = input.read(buf)
                                    if (n <= 0) break
                                    fos.write(buf, 0, n)
                                    written += n
                                }
                            }
                            fos.flush()
                        }
                    } catch (t: Throwable) {
                        Logger.w("ShizukuCallCapture", "Error draining PCM pipe", t)
                    } finally {
                        totalPcmBytes = written
                        patchWavHeader(targetWavFile, chosenRate, written)
                    }
                }

                Logger.i(
                    "ShizukuCallCapture",
                    "Started Shizuku capture for ${session.id} (source=$chosenSource rate=$chosenRate)"
                )
                Result.success(chosenSource)
            } catch (t: Throwable) {
                Logger.e("ShizukuCallCapture", "startCapture failed", t)
                runCatching { readFd?.close() }
                runCatching { writeFd?.close() }
                shizukuManager.unbindRecorderService(connection)
                activeBinder = null
                activeConnection = null
                activeFile = null
                Result.failure(t)
            }
        }
    }

    suspend fun stopCapture(): Result<File> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val binder = activeBinder
                ?: return@withLock Result.failure(IllegalStateException("No active Shizuku capture"))
            val connection = activeConnection
            val file = activeFile
                ?: return@withLock Result.failure(IllegalStateException("Missing Shizuku output file"))

            return@withLock try {
                callRemoteStop(binder)
                withTimeoutOrNull(3000L) {
                    readerJob?.join()
                }
                if (file.exists() && totalPcmBytes > 0L) {
                    patchWavHeader(file, activeSampleRate, totalPcmBytes)
                }
                Logger.i(
                    "ShizukuCallCapture",
                    "Stopped Shizuku capture (${file.length()} bytes, pcm=$totalPcmBytes, source=$activeAudioSource)"
                )
                Result.success(file)
            } catch (t: Throwable) {
                Logger.w("ShizukuCallCapture", "stopCapture failed", t)
                Result.failure(t)
            } finally {
                readerJob = null
                activeBinder = null
                activeFile = null
                activeConnection = null
                connection?.let { shizukuManager.unbindRecorderService(it) }
            }
        }
    }

    suspend fun cancelAndCleanup() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val binder = activeBinder
            val connection = activeConnection
            val file = activeFile
            try {
                if (binder != null) {
                    callRemoteStop(binder)
                }
                withTimeoutOrNull(1500L) {
                    readerJob?.join()
                }
            } finally {
                readerJob = null
                activeBinder = null
                activeFile = null
                activeConnection = null
                connection?.let { shizukuManager.unbindRecorderService(it) }
                if (file != null && file.exists() && file.length() <= 44L) {
                    runCatching { file.delete() }
                }
            }
        }
        Unit
    }

    private fun callRemoteStart(
        binder: IBinder,
        writeFd: ParcelFileDescriptor,
        preferredRate: Int
    ): Pair<Int, Int> {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(ShizukuRecorderContract.DESCRIPTOR)
            writeFd.writeToParcel(data, 0)
            data.writeInt(preferredRate)
            binder.transact(ShizukuRecorderContract.TRANSACTION_START_CAPTURE, data, reply, 0)
            reply.readException()
            val source = reply.readInt()
            val rate = reply.readInt()
            source to rate
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    private fun callRemoteStop(binder: IBinder) {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(ShizukuRecorderContract.DESCRIPTOR)
            binder.transact(ShizukuRecorderContract.TRANSACTION_STOP_CAPTURE, data, reply, 0)
            reply.readException()
        } catch (t: Throwable) {
            Logger.w("ShizukuCallCapture", "callRemoteStop transact failed", t)
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    private fun buildWavHeader(sampleRate: Int, pcmDataBytes: Long): ByteArray {
        val channels = 1
        val bitsPerSample = 16
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val totalDataLen = (pcmDataBytes + 36L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val audioDataLen = pcmDataBytes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

        return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // Subchunk1Size for PCM
            putShort(1.toShort()) // AudioFormat = PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(audioDataLen)
        }.array()
    }

    private fun patchWavHeader(file: File, sampleRate: Int, pcmDataBytes: Long) {
        if (!file.exists() || file.length() < 44L) return
        runCatching {
            RandomAccessFile(file, "rw").use { raf ->
                raf.seek(0L)
                raf.write(buildWavHeader(sampleRate, pcmDataBytes))
            }
        }
    }
}

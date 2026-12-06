package com.example.shizuku

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Binder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.annotation.Keep
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

/**
 * Runs inside Shizuku's privileged process (UID 2000 com.android.shell, holding CAPTURE_AUDIO_OUTPUT)
 * compiled directly inside CallVault's signed APK (no dynamic code loading).
 * Captures dual-side VOICE_CALL audio via AudioRecord and streams PCM16 frames back over a pipe.
 */
@Keep
class ShizukuRecorderUserService : Binder {

    @Keep
    constructor() : super()

    @Keep
    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context?) : this()

    private val lock = Any()
    private val isCapturing = AtomicBoolean(false)
    private var activeRecorder: AudioRecord? = null
    private var activePfd: ParcelFileDescriptor? = null
    private var captureThread: Thread? = null

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        return when (code) {
            ShizukuRecorderContract.TRANSACTION_START_CAPTURE -> {
                data.enforceInterface(ShizukuRecorderContract.DESCRIPTOR)
                val pfd = ParcelFileDescriptor.CREATOR.createFromParcel(data)
                val preferredRate = data.readInt().takeIf { it > 0 } ?: 16000
                val (source, rate) = startInternal(pfd, preferredRate)
                reply?.writeNoException()
                reply?.writeInt(source)
                reply?.writeInt(rate)
                true
            }

            ShizukuRecorderContract.TRANSACTION_STOP_CAPTURE -> {
                data.enforceInterface(ShizukuRecorderContract.DESCRIPTOR)
                stopInternal()
                reply?.writeNoException()
                true
            }

            ShizukuRecorderContract.TRANSACTION_DESTROY -> {
                stopInternal()
                reply?.writeNoException()
                exitProcess(0)
            }

            else -> super.onTransact(code, data, reply, flags)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startInternal(pfd: ParcelFileDescriptor, preferredRate: Int): Pair<Int, Int> {
        synchronized(lock) {
            stopInternalLocked()

            val candidateSources = intArrayOf(
                MediaRecorder.AudioSource.VOICE_CALL,
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                MediaRecorder.AudioSource.MIC
            )
            val candidateRates = intArrayOf(preferredRate, 16000, 44100, 8000).distinct()

            var chosenRecorder: AudioRecord? = null
            var chosenSource = -1
            var chosenRate = 0
            var chosenBufSize = 0

            outer@ for (source in candidateSources) {
                for (rate in candidateRates) {
                    val minBuf = AudioRecord.getMinBufferSize(
                        rate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT
                    )
                    if (minBuf <= 0) continue
                    val bufSize = (minBuf * 4).coerceAtLeast(8192)
                    val recorder = try {
                        AudioRecord(
                            source,
                            rate,
                            AudioFormat.CHANNEL_IN_MONO,
                            AudioFormat.ENCODING_PCM_16BIT,
                            bufSize
                        )
                    } catch (t: Throwable) {
                        Log.w(TAG, "AudioRecord ctor failed for source=$source rate=$rate", t)
                        null
                    }
                    if (recorder != null && recorder.state == AudioRecord.STATE_INITIALIZED) {
                        try {
                            recorder.startRecording()
                            if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                                chosenRecorder = recorder
                                chosenSource = source
                                chosenRate = rate
                                chosenBufSize = bufSize
                                break@outer
                            } else {
                                recorder.release()
                            }
                        } catch (t: Throwable) {
                            Log.w(TAG, "startRecording failed for source=$source rate=$rate", t)
                            runCatching { recorder.release() }
                        }
                    } else {
                        runCatching { recorder?.release() }
                    }
                }
            }

            if (chosenRecorder == null) {
                runCatching { pfd.close() }
                Log.e(TAG, "No AudioRecord source succeeded inside Shizuku UID 2000")
                return -1 to 0
            }

            activeRecorder = chosenRecorder
            activePfd = pfd
            isCapturing.set(true)

            val thread = Thread({
                val buffer = ByteArray(chosenBufSize)
                try {
                    ParcelFileDescriptor.AutoCloseOutputStream(pfd).use { out ->
                        while (isCapturing.get()) {
                            val read = chosenRecorder.read(buffer, 0, buffer.size)
                            if (read > 0) {
                                out.write(buffer, 0, read)
                            } else if (read < 0) {
                                Log.w(TAG, "AudioRecord.read returned error=$read")
                                break
                            }
                        }
                        runCatching { out.flush() }
                    }
                } catch (t: Throwable) {
                    if (isCapturing.get()) {
                        Log.w(TAG, "Pipe write interrupted", t)
                    }
                } finally {
                    Log.i(TAG, "Shizuku AudioRecord pump exited (source=$chosenSource rate=$chosenRate)")
                }
            }, "ShizukuAudioPump")
            captureThread = thread
            thread.start()

            Log.i(TAG, "Shizuku capture started (source=$chosenSource rate=$chosenRate uid=${android.os.Process.myUid()})")
            return chosenSource to chosenRate
        }
    }

    private fun stopInternal() {
        synchronized(lock) {
            stopInternalLocked()
        }
    }

    private fun stopInternalLocked() {
        isCapturing.set(false)
        activeRecorder?.let { rec ->
            runCatching {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
            }
            runCatching { rec.release() }
        }
        activeRecorder = null
        captureThread?.let { t ->
            runCatching { t.join(1500L) }
        }
        captureThread = null
        runCatching { activePfd?.close() }
        activePfd = null
    }

    companion object {
        private const val TAG = "ShizukuRecorderSvc"
    }
}

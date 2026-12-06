package com.example.recording

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.example.data.database.AudioSourceLabel
import com.example.telephony.CallSession
import com.example.utils.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Optional microphone fallback provider.
 * Uses MediaRecorder with AudioSource.MIC only (no speakerphone forcing, no routing hacks).
 * Every resulting file MUST be labeled MICROPHONE_ONLY.
 */
class MicrophoneFallbackProvider(
    private val context: Context
) : AudioCaptureProvider {

    override val providerId: String = "microphone_fallback"
    override val sourceLabel: AudioSourceLabel = AudioSourceLabel.MICROPHONE_ONLY

    override val isSupportedOnThisDevice: Boolean
        get() = context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)

    override val unavailableReason: String?
        get() = if (!isSupportedOnThisDevice) {
            "Device has no microphone hardware feature."
        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            "RECORD_AUDIO permission not granted."
        } else {
            null
        }

    private val mutex = Mutex()
    private var mediaRecorder: MediaRecorder? = null
    private var activeFile: File? = null

    override suspend fun startCapture(
        session: CallSession,
        targetFile: File,
        quality: AudioQuality
    ): Result<Unit> = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (mediaRecorder != null) {
                return@withLock Result.failure(IllegalStateException("Microphone recorder already active"))
            }
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED
            ) {
                return@withLock Result.failure(SecurityException("RECORD_AUDIO permission denied"))
            }

            val audioMgr = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val audioMode = audioMgr?.mode ?: -1
            val isMicMuted = audioMgr?.isMicrophoneMute ?: false

            val recorder = MediaRecorder(context)
            try {
                targetFile.parentFile?.let { if (!it.exists()) it.mkdirs() }
                recorder.apply {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setAudioSamplingRate(quality.sampleRateHz)
                    setAudioEncodingBitRate(quality.bitRateBps)
                    setAudioChannels(1)
                    setOutputFile(targetFile.absolutePath)
                    prepare()
                    start()
                }
                mediaRecorder = recorder
                activeFile = targetFile
                Logger.i(
                    "MicrophoneFallbackProvider",
                    "Started MIC recording for ${session.id} (audioMode=$audioMode, muted=$isMicMuted)"
                )
                Result.success(Unit)
            } catch (t: Throwable) {
                Logger.e("MicrophoneFallbackProvider", "Failed to start MediaRecorder", t)
                safeRelease(recorder)
                if (targetFile.exists()) {
                    runCatching { targetFile.delete() }
                }
                mediaRecorder = null
                activeFile = null
                Result.failure(t)
            }
        }
    }

    override suspend fun stopCapture(): Result<File> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val recorder = mediaRecorder
                ?: return@withLock Result.failure(IllegalStateException("No active MediaRecorder"))
            val file = activeFile
                ?: return@withLock Result.failure(IllegalStateException("Missing output file"))

            return@withLock try {
                recorder.stop()
                Logger.i("MicrophoneFallbackProvider", "Stopped MIC recording (${file.length()} bytes)")
                Result.success(file)
            } catch (t: Throwable) {
                Logger.w("MicrophoneFallbackProvider", "MediaRecorder.stop() failed", t)
                Result.failure(t)
            } finally {
                safeRelease(recorder)
                mediaRecorder = null
                activeFile = null
            }
        }
    }

    override suspend fun cancelAndCleanup() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val recorder = mediaRecorder
            val file = activeFile
            try {
                recorder?.let {
                    runCatching { it.stop() }
                    safeRelease(it)
                }
            } finally {
                mediaRecorder = null
                activeFile = null
                if (file != null && file.exists() && file.length() == 0L) {
                    runCatching { file.delete() }
                }
            }
        }
        Unit
    }

    private fun safeRelease(recorder: MediaRecorder) {
        runCatching { recorder.reset() }
        runCatching { recorder.release() }
    }
}

package com.example.recording

import com.example.data.database.AudioSourceLabel
import com.example.telephony.CallSession
import java.io.File

/**
 * Disabled stub representing privileged/OEM two-way call audio capture.
 * Intentionally unimplemented without root, system partition, or hidden APIs.
 */
class PrivilegedCallRecordingProvider : AudioCaptureProvider {
    override val providerId: String = "privileged_call_recording_stub"
    override val sourceLabel: AudioSourceLabel = AudioSourceLabel.NONE
    override val isSupportedOnThisDevice: Boolean = false
    override val unavailableReason: String =
        "Unavailable on this device (requires privileged system/OEM audio capture permissions not available to third-party apps)."

    override suspend fun startCapture(
        session: CallSession,
        targetFile: File,
        quality: AudioQuality
    ): Result<Unit> = Result.failure(UnsupportedOperationException(unavailableReason))

    override suspend fun stopCapture(): Result<File> =
        Result.failure(UnsupportedOperationException(unavailableReason))

    override suspend fun cancelAndCleanup() {
        // No-op stub
    }
}

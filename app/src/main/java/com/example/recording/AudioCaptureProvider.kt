package com.example.recording

import com.example.data.database.AudioSourceLabel
import com.example.telephony.CallSession
import java.io.File

interface AudioCaptureProvider {
    val providerId: String
    val sourceLabel: AudioSourceLabel
    val isSupportedOnThisDevice: Boolean
    val unavailableReason: String?

    suspend fun startCapture(
        session: CallSession,
        targetFile: File,
        quality: AudioQuality
    ): Result<Unit>

    suspend fun stopCapture(): Result<File>

    suspend fun cancelAndCleanup()
}

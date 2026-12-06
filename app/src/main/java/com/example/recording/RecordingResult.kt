package com.example.recording

import com.example.data.database.AudioSourceLabel
import com.example.data.database.RecordingStatus
import java.io.File

enum class RecordingControllerState {
    STOPPED,
    STARTING,
    RECORDING,
    FINALIZING,
    FAILED
}

sealed class RecordingOutcome {
    data class Success(
        val file: File,
        val durationSeconds: Long,
        val fileSize: Long,
        val audioSource: AudioSourceLabel,
        val status: RecordingStatus
    ) : RecordingOutcome()

    data class Failure(
        val status: RecordingStatus,
        val reason: String,
        val partialFile: File? = null
    ) : RecordingOutcome()
}

data class ValidationResult(
    val isValid: Boolean,
    val fileSizeBytes: Long,
    val durationSeconds: Long,
    val rmsAmplitude: Double,
    val isPureSilence: Boolean,
    val failureReason: String? = null
)

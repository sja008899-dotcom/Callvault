package com.example.data.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class CallDirection {
    INCOMING,
    OUTGOING,
    UNKNOWN
}

enum class AudioSourceLabel {
    SHIZUKU_VOICE_CALL,
    SYSTEM_IMPORTED,
    MICROPHONE_ONLY,
    NONE
}

enum class RecordingStatus {
    COMPLETED_SHIZUKU,
    IMPORTED,
    COMPLETED_MIC_ONLY,
    FAILED,
    PARTIAL,
    UNSUPPORTED,
    MISSED_OR_REJECTED,
    RECORDING_ACTIVE
}

@Entity(
    tableName = "calls",
    indices = [
        Index(value = ["sessionId"], unique = true),
        Index(value = ["startTime"]),
        Index(value = ["direction"])
    ]
)
data class CallEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: String,
    val phoneNumber: String? = null,
    val contactName: String? = null,
    val direction: CallDirection = CallDirection.UNKNOWN,
    val startTime: Long,
    val endTime: Long? = null,
    val durationSeconds: Long = 0L,
    val filePath: String? = null,
    val fileName: String? = null,
    val audioFormat: String = "m4a",
    val audioSource: AudioSourceLabel = AudioSourceLabel.NONE,
    val recordingStatus: RecordingStatus = RecordingStatus.UNSUPPORTED,
    val isTwoWayVerified: Boolean = false,
    val userConfirmedTwoWay: Boolean = false,
    val fileSize: Long = 0L,
    val errorDetails: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "imported_files",
    indices = [
        Index(value = ["sourceName", "sourceSize", "sourceLastModified"], unique = true)
    ]
)
data class ImportedFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sourceName: String,
    val sourceSize: Long,
    val sourceLastModified: Long,
    val importedAt: Long = System.currentTimeMillis(),
    val matchedCallId: Long? = null
)

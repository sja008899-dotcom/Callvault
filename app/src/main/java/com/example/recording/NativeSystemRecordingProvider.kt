package com.example.recording

import com.example.data.database.AudioSourceLabel
import com.example.data.preferences.SettingsRepository
import com.example.permissions.PermissionManager
import com.example.storage.ImportSummary
import com.example.storage.RecordingImporter
import com.example.telephony.CallSession
import java.io.File

/**
 * Primary strategy: coordinates post-call scanning & import of recordings created by
 * Samsung/Google built-in call recorder via user-authorized SAF folder access.
 */
class NativeSystemRecordingProvider(
    private val settingsRepository: SettingsRepository,
    private val permissionManager: PermissionManager,
    private val recordingImporter: RecordingImporter
) : AudioCaptureProvider {

    override val providerId: String = "native_system_recording_importer"
    override val sourceLabel: AudioSourceLabel = AudioSourceLabel.SYSTEM_IMPORTED

    override val isSupportedOnThisDevice: Boolean
        get() = true

    override val unavailableReason: String?
        get() = null

    suspend fun isLinkedAndReady(): Boolean {
        val settings = settingsRepository.getSnapshot()
        return permissionManager.hasPersistedFolderUri(settings.linkedFolderUri)
    }

    suspend fun importPostCall(): ImportSummary {
        return recordingImporter.scanLinkedFolder()
    }

    override suspend fun startCapture(
        session: CallSession,
        targetFile: File,
        quality: AudioQuality
    ): Result<Unit> {
        // System recorder runs outside CallVault; CallVault imports the resulting file after call ends.
        return Result.success(Unit)
    }

    override suspend fun stopCapture(): Result<File> {
        return Result.failure(IllegalStateException("System recordings are imported post-call via SAF."))
    }

    override suspend fun cancelAndCleanup() {
        // Nothing active to release
    }
}

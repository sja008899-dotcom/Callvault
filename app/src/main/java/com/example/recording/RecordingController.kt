package com.example.recording

import android.media.MediaRecorder
import com.example.data.database.AudioSourceLabel
import com.example.data.database.CallEntity
import com.example.data.database.RecordingStatus
import com.example.data.preferences.UserSettings
import com.example.data.repository.CallRepository
import com.example.shizuku.ShizukuCallCaptureProvider
import com.example.storage.RecordingStorage
import com.example.telephony.CallSession
import com.example.utils.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * Idempotent recording controller enforcing:
 * STOPPED -> STARTING -> RECORDING -> FINALIZING -> STOPPED / FAILED
 * One file per session, guaranteed cleanup in finally, honest source labeling.
 */
class RecordingController(
    private val micProvider: AudioCaptureProvider,
    private val shizukuProvider: ShizukuCallCaptureProvider,
    private val recordingStorage: RecordingStorage,
    private val recordingValidator: RecordingValidator,
    private val callRepository: CallRepository
) {
    private val mutex = Mutex()

    private val _state = MutableStateFlow(RecordingControllerState.STOPPED)
    val state: StateFlow<RecordingControllerState> = _state.asStateFlow()

    private var activeSession: CallSession? = null
    private var activeFile: File? = null
    private var activeCallRowId: Long? = null
    private var activeUseShizuku: Boolean = false
    private var activeAudioFormat: String = "m4a"
    private var activeSourceLabel: AudioSourceLabel = AudioSourceLabel.MICROPHONE_ONLY

    suspend fun startShizukuForSession(
        session: CallSession,
        settings: UserSettings
    ): Result<Int> = mutex.withLock {
        if (_state.value == RecordingControllerState.RECORDING ||
            _state.value == RecordingControllerState.STARTING
        ) {
            if (activeSession?.id == session.id) {
                return@withLock Result.success(MediaRecorder.AudioSource.VOICE_CALL)
            }
            return@withLock Result.failure(IllegalStateException("Another recording session is active"))
        }

        _state.value = RecordingControllerState.STARTING
        val targetFile = recordingStorage.allocateRecordingFile(
            direction = session.direction,
            timestampMillis = session.startTime,
            extension = "wav"
        )

        val rowId = callRepository.upsertCall(
            CallEntity(
                sessionId = session.id,
                direction = session.direction,
                startTime = session.startTime,
                audioFormat = "wav",
                audioSource = AudioSourceLabel.SHIZUKU_VOICE_CALL,
                recordingStatus = RecordingStatus.RECORDING_ACTIVE,
                isTwoWayVerified = false,
                userConfirmedTwoWay = false
            )
        )

        val startResult = shizukuProvider.startCapture(
            session = session,
            targetWavFile = targetFile,
            preferredSampleRate = settings.audioQuality.sampleRateHz
        )
        return@withLock if (startResult.isSuccess) {
            val chosenSource = startResult.getOrDefault(MediaRecorder.AudioSource.VOICE_CALL)
            val resolvedLabel = if (
                chosenSource == MediaRecorder.AudioSource.VOICE_CALL ||
                chosenSource == MediaRecorder.AudioSource.VOICE_COMMUNICATION
            ) {
                AudioSourceLabel.SHIZUKU_VOICE_CALL
            } else {
                AudioSourceLabel.MICROPHONE_ONLY
            }
            activeSession = session
            activeFile = targetFile
            activeCallRowId = rowId
            activeUseShizuku = true
            activeAudioFormat = "wav"
            activeSourceLabel = resolvedLabel
            _state.value = RecordingControllerState.RECORDING
            Logger.i("RecordingController", "State -> RECORDING [SHIZUKU source=$chosenSource] (${session.id})")
            Result.success(chosenSource)
        } else {
            val err = startResult.exceptionOrNull()?.message ?: "Failed to start Shizuku capture"
            _state.value = RecordingControllerState.FAILED
            callRepository.updateCall(
                CallEntity(
                    id = rowId,
                    sessionId = session.id,
                    direction = session.direction,
                    startTime = session.startTime,
                    endTime = System.currentTimeMillis(),
                    audioFormat = "wav",
                    audioSource = AudioSourceLabel.SHIZUKU_VOICE_CALL,
                    recordingStatus = RecordingStatus.FAILED,
                    isTwoWayVerified = false,
                    userConfirmedTwoWay = false,
                    errorDetails = err
                )
            )
            resetActiveState()
            _state.value = RecordingControllerState.STOPPED
            Result.failure(startResult.exceptionOrNull() ?: IllegalStateException(err))
        }
    }

    suspend fun startForSession(
        session: CallSession,
        settings: UserSettings
    ): Result<Unit> = mutex.withLock {
        if (_state.value == RecordingControllerState.RECORDING ||
            _state.value == RecordingControllerState.STARTING
        ) {
            if (activeSession?.id == session.id) {
                return@withLock Result.success(Unit)
            }
            return@withLock Result.failure(IllegalStateException("Another recording session is active"))
        }

        _state.value = RecordingControllerState.STARTING
        val targetFile = recordingStorage.allocateRecordingFile(
            direction = session.direction,
            timestampMillis = session.startTime,
            extension = "m4a"
        )

        val rowId = callRepository.upsertCall(
            CallEntity(
                sessionId = session.id,
                direction = session.direction,
                startTime = session.startTime,
                audioFormat = "m4a",
                audioSource = AudioSourceLabel.MICROPHONE_ONLY,
                recordingStatus = RecordingStatus.RECORDING_ACTIVE,
                isTwoWayVerified = false,
                userConfirmedTwoWay = false
            )
        )

        val startResult = micProvider.startCapture(session, targetFile, settings.audioQuality)
        return@withLock if (startResult.isSuccess) {
            activeSession = session
            activeFile = targetFile
            activeCallRowId = rowId
            activeUseShizuku = false
            activeAudioFormat = "m4a"
            activeSourceLabel = AudioSourceLabel.MICROPHONE_ONLY
            _state.value = RecordingControllerState.RECORDING
            Logger.i("RecordingController", "State -> RECORDING [MIC] (${session.id})")
            Result.success(Unit)
        } else {
            val err = startResult.exceptionOrNull()?.message ?: "Failed to start microphone recorder"
            _state.value = RecordingControllerState.FAILED
            callRepository.updateCall(
                CallEntity(
                    id = rowId,
                    sessionId = session.id,
                    direction = session.direction,
                    startTime = session.startTime,
                    endTime = System.currentTimeMillis(),
                    audioFormat = "m4a",
                    audioSource = AudioSourceLabel.MICROPHONE_ONLY,
                    recordingStatus = RecordingStatus.FAILED,
                    isTwoWayVerified = false,
                    userConfirmedTwoWay = false,
                    errorDetails = err
                )
            )
            resetActiveState()
            _state.value = RecordingControllerState.STOPPED
            Result.failure(startResult.exceptionOrNull() ?: IllegalStateException(err))
        }
    }

    suspend fun stopForSession(
        endedSession: CallSession,
        exportToMediaStore: Boolean
    ): RecordingOutcome = mutex.withLock {
        val current = activeSession
        if (_state.value != RecordingControllerState.RECORDING || current == null) {
            return@withLock RecordingOutcome.Failure(
                status = RecordingStatus.FAILED,
                reason = "No active recording to stop."
            )
        }

        _state.value = RecordingControllerState.FINALIZING
        val rowId = activeCallRowId
        val targetFile = activeFile
        val usedShizuku = activeUseShizuku
        val format = activeAudioFormat
        val sourceLabel = activeSourceLabel

        return@withLock try {
            val stopResult = if (usedShizuku) {
                shizukuProvider.stopCapture()
            } else {
                micProvider.stopCapture()
            }
            val capturedFile = stopResult.getOrNull() ?: targetFile

            if (stopResult.isFailure || capturedFile == null) {
                val err = stopResult.exceptionOrNull()?.message ?: "Failed to stop recorder"
                persistFailure(rowId, endedSession, capturedFile, format, sourceLabel, err)
                RecordingOutcome.Failure(RecordingStatus.FAILED, err, capturedFile)
            } else {
                val validation = recordingValidator.validate(capturedFile)
                val finalDuration = if (validation.durationSeconds > 0L) {
                    validation.durationSeconds
                } else {
                    endedSession.durationSeconds
                }

                if (validation.isValid) {
                    val completedStatus = if (sourceLabel == AudioSourceLabel.SHIZUKU_VOICE_CALL) {
                        RecordingStatus.COMPLETED_SHIZUKU
                    } else {
                        RecordingStatus.COMPLETED_MIC_ONLY
                    }
                    val existing = rowId?.let { callRepository.getCallById(it) }
                    val updated = (existing ?: CallEntity(
                        sessionId = endedSession.id,
                        direction = endedSession.direction,
                        startTime = endedSession.startTime
                    )).copy(
                        endTime = endedSession.endTime ?: System.currentTimeMillis(),
                        durationSeconds = finalDuration,
                        filePath = capturedFile.absolutePath,
                        fileName = capturedFile.name,
                        audioFormat = format,
                        audioSource = sourceLabel,
                        recordingStatus = completedStatus,
                        isTwoWayVerified = false,
                        userConfirmedTwoWay = false,
                        fileSize = validation.fileSizeBytes,
                        errorDetails = null
                    )
                    if (existing != null) callRepository.updateCall(updated) else callRepository.upsertCall(updated)

                    if (exportToMediaStore) {
                        val mime = if (format == "wav") "audio/wav" else "audio/mp4"
                        recordingStorage.exportToMediaStore(capturedFile, mime)
                    }

                    RecordingOutcome.Success(
                        file = capturedFile,
                        durationSeconds = finalDuration,
                        fileSize = validation.fileSizeBytes,
                        audioSource = sourceLabel,
                        status = completedStatus
                    )
                } else {
                    val status = if (validation.fileSizeBytes > RecordingValidator.MIN_VALID_FILE_BYTES) {
                        RecordingStatus.PARTIAL
                    } else {
                        RecordingStatus.FAILED
                    }
                    val reason = validation.failureReason ?: "Audio validation failed"
                    val existing = rowId?.let { callRepository.getCallById(it) }
                    val updated = (existing ?: CallEntity(
                        sessionId = endedSession.id,
                        direction = endedSession.direction,
                        startTime = endedSession.startTime
                    )).copy(
                        endTime = endedSession.endTime ?: System.currentTimeMillis(),
                        durationSeconds = finalDuration,
                        filePath = if (status == RecordingStatus.PARTIAL) capturedFile.absolutePath else null,
                        fileName = if (status == RecordingStatus.PARTIAL) capturedFile.name else null,
                        audioFormat = format,
                        audioSource = sourceLabel,
                        recordingStatus = status,
                        isTwoWayVerified = false,
                        userConfirmedTwoWay = false,
                        fileSize = validation.fileSizeBytes,
                        errorDetails = reason
                    )
                    if (existing != null) callRepository.updateCall(updated) else callRepository.upsertCall(updated)

                    if (status == RecordingStatus.FAILED && capturedFile.exists()) {
                        runCatching { capturedFile.delete() }
                    }

                    RecordingOutcome.Failure(status, reason, capturedFile)
                }
            }
        } catch (t: Throwable) {
            Logger.e("RecordingController", "Unexpected error finalizing recording", t)
            persistFailure(rowId, endedSession, targetFile, format, sourceLabel, t.message ?: "Finalization error")
            RecordingOutcome.Failure(RecordingStatus.FAILED, t.message ?: "Finalization error", targetFile)
        } finally {
            if (usedShizuku) {
                runCatching { shizukuProvider.cancelAndCleanup() }
            } else {
                runCatching { micProvider.cancelAndCleanup() }
            }
            resetActiveState()
            _state.value = RecordingControllerState.STOPPED
        }
    }

    suspend fun forceCleanup() = mutex.withLock {
        try {
            if (activeUseShizuku) {
                shizukuProvider.cancelAndCleanup()
            } else {
                micProvider.cancelAndCleanup()
            }
        } finally {
            resetActiveState()
            _state.value = RecordingControllerState.STOPPED
        }
    }

    private fun resetActiveState() {
        activeSession = null
        activeFile = null
        activeCallRowId = null
        activeUseShizuku = false
        activeAudioFormat = "m4a"
        activeSourceLabel = AudioSourceLabel.MICROPHONE_ONLY
    }

    private suspend fun persistFailure(
        rowId: Long?,
        session: CallSession,
        file: File?,
        format: String,
        sourceLabel: AudioSourceLabel,
        reason: String
    ) {
        val existing = rowId?.let { callRepository.getCallById(it) }
        val updated = (existing ?: CallEntity(
            sessionId = session.id,
            direction = session.direction,
            startTime = session.startTime
        )).copy(
            endTime = session.endTime ?: System.currentTimeMillis(),
            durationSeconds = session.durationSeconds,
            filePath = null,
            fileName = null,
            audioFormat = format,
            audioSource = sourceLabel,
            recordingStatus = RecordingStatus.FAILED,
            isTwoWayVerified = false,
            userConfirmedTwoWay = false,
            fileSize = file?.length() ?: 0L,
            errorDetails = reason
        )
        if (existing != null) callRepository.updateCall(updated) else callRepository.upsertCall(updated)
        if (file != null && file.exists()) {
            runCatching { file.delete() }
        }
    }
}

package com.example.service

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.CallVaultApplication
import com.example.MainActivity
import com.example.R
import com.example.data.database.AudioSourceLabel
import com.example.data.database.CallDirection
import com.example.data.database.CallEntity
import com.example.data.database.RecordingStatus
import com.example.recording.PolicyDecision
import com.example.recording.RecordingOutcome
import com.example.telephony.CallSession
import com.example.telephony.CallStateListener
import com.example.telephony.CallTransitionEvent
import com.example.telephony.RawTelephonyState
import com.example.utils.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class CallMonitorService : Service() {

    private enum class MonitorCaptureMode {
        NONE,
        SHIZUKU_IN_MONITOR,
        MIC_IN_MONITOR,
        MIC_IN_RECORDING_SERVICE
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var callStateListener: CallStateListener? = null
    private var activeCaptureSessionId: String? = null
    private var activeCaptureMode: MonitorCaptureMode = MonitorCaptureMode.NONE
    private var callWakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START
        val app = application as CallVaultApplication
        val container = app.container

        when (action) {
            ACTION_STOP -> {
                Logger.i("CallMonitorService", "Stopping CallMonitorService by user request")
                unregisterListener()
                releaseCallWakeLock()
                _isMonitoring.value = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_SCAN_NOW -> {
                serviceScope.launch {
                    val summary = container.nativeSystemProvider.importPostCall()
                    if (summary.importedCount > 0) {
                        RecordingService.postAlert(
                            this@CallMonitorService,
                            getString(R.string.notif_import_success_title),
                            getString(R.string.notif_import_success_body, summary.importedCount)
                        )
                    }
                }
                return START_STICKY
            }

            else -> {
                if (!promoteToForeground()) {
                    _isMonitoring.value = false
                    stopSelf()
                    return START_NOT_STICKY
                }
                ensureTelephonyListenerRegistered()
                _isMonitoring.value = true
                return START_STICKY
            }
        }
    }

    private fun ensureTelephonyListenerRegistered() {
        if (callStateListener != null) return
        val app = application as CallVaultApplication
        val container = app.container

        val listener = CallStateListener(this) { rawState ->
            handleTelephonyState(rawState)
        }
        val registered = listener.register(ContextCompat.getMainExecutor(this))
        if (registered) {
            callStateListener = listener
            serviceScope.launch {
                val settings = container.settingsRepository.getSnapshot()
                if (settings.autoImportEnabled && container.nativeSystemProvider.isLinkedAndReady()) {
                    container.nativeSystemProvider.importPostCall()
                }
            }
        } else {
            RecordingService.postAlert(
                this,
                getString(R.string.notif_monitor_failed_title),
                getString(R.string.notif_monitor_failed_body)
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun handleTelephonyState(rawState: RawTelephonyState) {
        val container = (application as CallVaultApplication).container
        val event = container.callStateManager.onTelephonyStateChanged(rawState) ?: return

        serviceScope.launch {
            when (event) {
                is CallTransitionEvent.CallStarted -> onCallStarted(event.session)
                is CallTransitionEvent.CallEnded -> onCallEnded(event.session)
                is CallTransitionEvent.MissedOrRejected -> onMissedOrRejected(event.sessionId, event.timestamp)
            }
        }
    }

    private suspend fun onCallStarted(session: CallSession) {
        val container = (application as CallVaultApplication).container
        val settings = container.settingsRepository.getSnapshot()
        val report = container.capabilityChecker.inspect(settings)

        if (!settings.autoMonitorEnabled) return

        acquireCallWakeLock()

        // Priority 1: Shizuku UID 2000 two-way VOICE_CALL capture (no root, no AccessibilityService)
        if (container.shizukuManager.isReady()) {
            updateMonitorNotification(getString(R.string.notif_recording_shizuku_active))
            val shizukuRes = container.recordingController.startShizukuForSession(session, settings)
            if (shizukuRes.isSuccess) {
                activeCaptureSessionId = session.id
                activeCaptureMode = MonitorCaptureMode.SHIZUKU_IN_MONITOR
                return
            } else {
                Logger.w(
                    "CallMonitorService",
                    "Shizuku capture failed to start, falling back",
                    shizukuRes.exceptionOrNull()
                )
                updateMonitorNotification(getString(R.string.notif_monitor_body))
                if (!settings.micFallbackEnabled) {
                    RecordingService.postAlert(
                        this,
                        getString(R.string.notif_recording_failed_title),
                        shizukuRes.exceptionOrNull()?.message ?: "Shizuku capture unavailable"
                    )
                    return
                }
            }
        }

        // Priority 2: Standard Microphone fallback
        if (settings.micFallbackEnabled) {
            when (val decision = container.recordingPolicy.evaluateMicFallback(settings, report)) {
                is PolicyDecision.Allowed -> {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        // On Android 12/13 (API 31-33), record inside CallMonitorService which was started
                        // while MainActivity was visible so Android preserves while-in-use microphone access.
                        updateMonitorNotification(getString(R.string.notif_recording_mic_active))
                        val directRes = container.recordingController.startForSession(session, settings)
                        if (directRes.isSuccess) {
                            activeCaptureSessionId = session.id
                            activeCaptureMode = MonitorCaptureMode.MIC_IN_MONITOR
                        } else {
                            updateMonitorNotification(getString(R.string.notif_monitor_body))
                            val err = directRes.exceptionOrNull()?.message ?: "Unable to start microphone"
                            RecordingService.postAlert(
                                this,
                                getString(R.string.notif_recording_failed_title),
                                err
                            )
                        }
                    } else {
                        val startRes = RecordingService.startMicRecording(
                            context = this,
                            sessionId = session.id,
                            startTime = session.startTime,
                            direction = session.direction
                        )
                        if (startRes.isSuccess) {
                            activeCaptureSessionId = session.id
                            activeCaptureMode = MonitorCaptureMode.MIC_IN_RECORDING_SERVICE
                        } else {
                            val err = startRes.exceptionOrNull()?.message
                                ?: "Background microphone FGS start blocked by Android 14+"
                            container.callRepository.upsertCall(
                                CallEntity(
                                    sessionId = session.id,
                                    direction = session.direction,
                                    startTime = session.startTime,
                                    audioFormat = "m4a",
                                    audioSource = AudioSourceLabel.MICROPHONE_ONLY,
                                    recordingStatus = RecordingStatus.FAILED,
                                    isTwoWayVerified = false,
                                    userConfirmedTwoWay = false,
                                    errorDetails = err
                                )
                            )
                            RecordingService.postAlert(
                                this,
                                getString(R.string.notif_blocked_title),
                                err
                            )
                        }
                    }
                }

                is PolicyDecision.Blocked -> {
                    container.callRepository.upsertCall(
                        CallEntity(
                            sessionId = session.id,
                            direction = session.direction,
                            startTime = session.startTime,
                            audioFormat = "none",
                            audioSource = AudioSourceLabel.NONE,
                            recordingStatus = RecordingStatus.UNSUPPORTED,
                            isTwoWayVerified = false,
                            userConfirmedTwoWay = false,
                            errorDetails = decision.messageEn
                        )
                    )
                    RecordingService.postAlert(
                        this,
                        getString(R.string.notif_blocked_title),
                        decision.messageEn
                    )
                }
            }
        } else {
            // System-recorder import workflow: record the call session timestamp so post-call SAF import can match it.
            container.callRepository.upsertCall(
                CallEntity(
                    sessionId = session.id,
                    direction = session.direction,
                    startTime = session.startTime,
                    audioFormat = "none",
                    audioSource = AudioSourceLabel.NONE,
                    recordingStatus = RecordingStatus.RECORDING_ACTIVE,
                    isTwoWayVerified = false,
                    userConfirmedTwoWay = false
                )
            )
        }
    }

    private suspend fun onCallEnded(session: CallSession) {
        val container = (application as CallVaultApplication).container
        val settings = container.settingsRepository.getSnapshot()
        releaseCallWakeLock()

        if (activeCaptureSessionId == session.id) {
            val mode = activeCaptureMode
            activeCaptureSessionId = null
            activeCaptureMode = MonitorCaptureMode.NONE

            when (mode) {
                MonitorCaptureMode.SHIZUKU_IN_MONITOR -> {
                    when (val outcome = container.recordingController.stopForSession(session, settings.exportToMediaStore)) {
                        is RecordingOutcome.Success -> {
                            RecordingService.postAlert(
                                this,
                                getString(R.string.notif_shizuku_saved_title),
                                getString(R.string.notif_shizuku_saved_body)
                            )
                        }
                        is RecordingOutcome.Failure -> {
                            RecordingService.postAlert(
                                this,
                                getString(R.string.notif_recording_failed_title),
                                outcome.reason
                            )
                        }
                    }
                    updateMonitorNotification(getString(R.string.notif_monitor_body))
                }

                MonitorCaptureMode.MIC_IN_MONITOR -> {
                    when (val outcome = container.recordingController.stopForSession(session, settings.exportToMediaStore)) {
                        is RecordingOutcome.Success -> {
                            RecordingService.postAlert(
                                this,
                                getString(R.string.notif_mic_saved_title),
                                getString(R.string.notif_mic_saved_body)
                            )
                        }
                        is RecordingOutcome.Failure -> {
                            RecordingService.postAlert(
                                this,
                                getString(R.string.notif_recording_failed_title),
                                outcome.reason
                            )
                        }
                    }
                    updateMonitorNotification(getString(R.string.notif_monitor_body))
                }

                MonitorCaptureMode.MIC_IN_RECORDING_SERVICE -> {
                    RecordingService.stopMicRecording(
                        context = this,
                        sessionId = session.id,
                        startTime = session.startTime,
                        endTime = session.endTime ?: System.currentTimeMillis(),
                        direction = session.direction
                    )
                }

                MonitorCaptureMode.NONE -> Unit
            }
        } else {
            val existing = container.callRepository.getCallBySessionId(session.id)
            if (existing != null && existing.recordingStatus == RecordingStatus.RECORDING_ACTIVE) {
                container.callRepository.updateCall(
                    existing.copy(
                        endTime = session.endTime ?: System.currentTimeMillis(),
                        durationSeconds = session.durationSeconds,
                        recordingStatus = RecordingStatus.UNSUPPORTED,
                        errorDetails = if (settings.linkedFolderUri == null) {
                            "No system recordings folder linked and mic fallback disabled."
                        } else {
                            "Awaiting system recording import from linked folder."
                        }
                    )
                )
            }
        }

        if (settings.autoImportEnabled && container.nativeSystemProvider.isLinkedAndReady()) {
            // Allow Samsung dialer time to flush and close the file before scanning.
            delay(1500L)
            var summary = container.nativeSystemProvider.importPostCall()
            if (summary.importedCount == 0) {
                delay(2500L)
                summary = container.nativeSystemProvider.importPostCall()
            }
            if (summary.importedCount > 0) {
                RecordingService.postAlert(
                    this,
                    getString(R.string.notif_import_success_title),
                    getString(R.string.notif_import_success_body, summary.importedCount)
                )
            }
        }

        if (settings.autoCleanupDays > 0) {
            container.storageManager.runAutoCleanup(settings.autoCleanupDays, container.callRepository)
        }
    }

    private suspend fun onMissedOrRejected(sessionId: String, timestamp: Long) {
        val container = (application as CallVaultApplication).container
        container.callRepository.upsertCall(
            CallEntity(
                sessionId = sessionId,
                direction = CallDirection.INCOMING,
                startTime = timestamp,
                endTime = timestamp,
                durationSeconds = 0L,
                audioFormat = "none",
                audioSource = AudioSourceLabel.NONE,
                recordingStatus = RecordingStatus.MISSED_OR_REJECTED,
                isTwoWayVerified = false,
                userConfirmedTwoWay = false
            )
        )
    }

    private fun acquireCallWakeLock() {
        runCatching {
            if (callWakeLock?.isHeld == true) return
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CallVault:CallAudioWakeLock")
            wl.setReferenceCounted(false)
            wl.acquire(4L * 60L * 60L * 1000L)
            callWakeLock = wl
        }.onFailure {
            Logger.w("CallMonitorService", "Failed acquiring PARTIAL_WAKE_LOCK", it)
        }
    }

    private fun releaseCallWakeLock() {
        runCatching {
            if (callWakeLock?.isHeld == true) {
                callWakeLock?.release()
            }
            callWakeLock = null
        }
    }

    private fun unregisterListener() {
        callStateListener?.unregister()
        callStateListener = null
    }

    override fun onDestroy() {
        unregisterListener()
        releaseCallWakeLock()
        if (activeCaptureMode == MonitorCaptureMode.SHIZUKU_IN_MONITOR ||
            activeCaptureMode == MonitorCaptureMode.MIC_IN_MONITOR
        ) {
            activeCaptureMode = MonitorCaptureMode.NONE
            activeCaptureSessionId = null
            val container = (application as? CallVaultApplication)?.container
            if (container != null) {
                CoroutineScope(Dispatchers.IO).launch {
                    container.recordingController.forceCleanup()
                }
            }
        }
        _isMonitoring.value = false
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun buildMonitorNotification(bodyText: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, NotificationChannels.CHANNEL_MONITORING)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.notif_monitor_title))
            .setContentText(bodyText)
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .build()
    }

    private fun updateMonitorNotification(bodyText: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching {
            nm.notify(NotificationChannels.NOTIF_ID_MONITOR, buildMonitorNotification(bodyText))
        }
    }

    private fun promoteToForeground(): Boolean {
        val notification = buildMonitorNotification(getString(R.string.notif_monitor_body))
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NotificationChannels.NOTIF_ID_MONITOR,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NotificationChannels.NOTIF_ID_MONITOR, notification)
            }
            true
        } catch (t: Throwable) {
            Logger.e("CallMonitorService", "Failed promoting CallMonitorService to foreground", t)
            false
        }
    }

    companion object {
        const val ACTION_START = "com.example.action.MONITOR_START"
        const val ACTION_STOP = "com.example.action.MONITOR_STOP"
        const val ACTION_SCAN_NOW = "com.example.action.MONITOR_SCAN_NOW"

        private val _isMonitoring = MutableStateFlow(false)
        val isMonitoring: StateFlow<Boolean> = _isMonitoring.asStateFlow()

        fun start(context: Context): Result<Unit> {
            val intent = Intent(context, CallMonitorService::class.java).apply {
                action = ACTION_START
            }
            return try {
                ContextCompat.startForegroundService(context, intent)
                Result.success(Unit)
            } catch (e: ForegroundServiceStartNotAllowedException) {
                Logger.w("CallMonitorService", "OS blocked foreground monitor start", e)
                Result.failure(e)
            } catch (t: Throwable) {
                Logger.e("CallMonitorService", "Error starting CallMonitorService", t)
                Result.failure(t)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, CallMonitorService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

        fun triggerScanNow(context: Context) {
            val intent = Intent(context, CallMonitorService::class.java).apply {
                action = ACTION_SCAN_NOW
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }
    }
}

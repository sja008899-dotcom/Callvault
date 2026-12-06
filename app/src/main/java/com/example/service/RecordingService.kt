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
import com.example.utils.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class RecordingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as CallVaultApplication
        val container = app.container

        when (intent?.action) {
            ACTION_START_MIC -> {
                val sessionId = intent.getStringExtra(EXTRA_SESSION_ID) ?: run {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val startTime = intent.getLongExtra(EXTRA_START_TIME, System.currentTimeMillis())
                val dirName = intent.getStringExtra(EXTRA_DIRECTION) ?: CallDirection.UNKNOWN.name
                val direction = runCatching { CallDirection.valueOf(dirName) }.getOrDefault(CallDirection.UNKNOWN)

                val promoted = promoteToForeground(
                    buildNotification(getString(R.string.notif_recording_mic_active))
                )
                if (!promoted) {
                    stopSelf()
                    return START_NOT_STICKY
                }

                _isRecordingActive.value = true
                serviceScope.launch {
                    val settings = container.settingsRepository.getSnapshot()
                    val report = container.capabilityChecker.inspect(settings)
                    val decision = container.recordingPolicy.evaluateMicFallback(settings, report)

                    if (decision is PolicyDecision.Blocked) {
                        postAlert(
                            this@RecordingService,
                            getString(R.string.notif_blocked_title),
                            decision.messageEn
                        )
                        _isRecordingActive.value = false
                        stopSelf()
                        return@launch
                    }

                    val session = container.callStateManager.activeSession.value ?: com.example.telephony.CallSession(
                        id = sessionId,
                        startTime = startTime,
                        direction = direction
                    )
                    val result = container.recordingController.startForSession(session, settings)
                    if (result.isFailure) {
                        val reason = result.exceptionOrNull()?.message ?: "Unable to start microphone"
                        postAlert(
                            this@RecordingService,
                            getString(R.string.notif_recording_failed_title),
                            reason
                        )
                        _isRecordingActive.value = false
                        stopSelf()
                    }
                }
            }

            ACTION_STOP_MIC -> {
                val sessionId = intent.getStringExtra(EXTRA_SESSION_ID)
                val startTime = intent.getLongExtra(EXTRA_START_TIME, System.currentTimeMillis())
                val endTime = intent.getLongExtra(EXTRA_END_TIME, System.currentTimeMillis())
                val dirName = intent.getStringExtra(EXTRA_DIRECTION) ?: CallDirection.UNKNOWN.name
                val direction = runCatching { CallDirection.valueOf(dirName) }.getOrDefault(CallDirection.UNKNOWN)

                serviceScope.launch {
                    val settings = container.settingsRepository.getSnapshot()
                    val session = com.example.telephony.CallSession(
                        id = sessionId ?: "unknown",
                        startTime = startTime,
                        endTime = endTime,
                        direction = direction
                    )
                    when (val outcome = container.recordingController.stopForSession(session, settings.exportToMediaStore)) {
                        is RecordingOutcome.Success -> {
                            postAlert(
                                this@RecordingService,
                                getString(R.string.notif_mic_saved_title),
                                getString(R.string.notif_mic_saved_body)
                            )
                        }
                        is RecordingOutcome.Failure -> {
                            postAlert(
                                this@RecordingService,
                                getString(R.string.notif_recording_failed_title),
                                outcome.reason
                            )
                        }
                    }
                    _isRecordingActive.value = false
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }

            else -> {
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        val container = (application as? CallVaultApplication)?.container
        _isRecordingActive.value = false
        if (container != null) {
            CoroutineScope(Dispatchers.IO).launch {
                container.recordingController.forceCleanup()
            }
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun promoteToForeground(notification: Notification): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NotificationChannels.NOTIF_ID_RECORDING,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NotificationChannels.NOTIF_ID_RECORDING, notification)
            }
            true
        } catch (t: Throwable) {
            Logger.e("RecordingService", "Failed to promote microphone FGS", t)
            false
        }
    }

    private fun buildNotification(text: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, NotificationChannels.CHANNEL_RECORDING)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        const val ACTION_START_MIC = "com.example.action.START_MIC"
        const val ACTION_STOP_MIC = "com.example.action.STOP_MIC"
        const val EXTRA_SESSION_ID = "extra_session_id"
        const val EXTRA_START_TIME = "extra_start_time"
        const val EXTRA_END_TIME = "extra_end_time"
        const val EXTRA_DIRECTION = "extra_direction"

        private val _isRecordingActive = MutableStateFlow(false)
        val isRecordingActive: StateFlow<Boolean> = _isRecordingActive.asStateFlow()

        fun startMicRecording(
            context: Context,
            sessionId: String,
            startTime: Long,
            direction: CallDirection
        ): Result<Unit> {
            val intent = Intent(context, RecordingService::class.java).apply {
                action = ACTION_START_MIC
                putExtra(EXTRA_SESSION_ID, sessionId)
                putExtra(EXTRA_START_TIME, startTime)
                putExtra(EXTRA_DIRECTION, direction.name)
            }
            return try {
                ContextCompat.startForegroundService(context, intent)
                Result.success(Unit)
            } catch (e: ForegroundServiceStartNotAllowedException) {
                Logger.e("RecordingService", "Android 12+ blocked background mic FGS start", e)
                Result.failure(e)
            } catch (t: Throwable) {
                Logger.e("RecordingService", "Failed starting RecordingService", t)
                Result.failure(t)
            }
        }

        fun stopMicRecording(
            context: Context,
            sessionId: String,
            startTime: Long,
            endTime: Long,
            direction: CallDirection
        ) {
            val intent = Intent(context, RecordingService::class.java).apply {
                action = ACTION_STOP_MIC
                putExtra(EXTRA_SESSION_ID, sessionId)
                putExtra(EXTRA_START_TIME, startTime)
                putExtra(EXTRA_END_TIME, endTime)
                putExtra(EXTRA_DIRECTION, direction.name)
            }
            runCatching {
                context.startService(intent)
            }.onFailure {
                Logger.w("RecordingService", "Failed delivering stop intent", it)
            }
        }

        fun postAlert(context: Context, title: String, message: String) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val openAppIntent = PendingIntent.getActivity(
                context,
                1,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val notif = NotificationCompat.Builder(context, NotificationChannels.CHANNEL_ALERTS)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setAutoCancel(true)
                .setContentIntent(openAppIntent)
                .build()
            nm.notify(NotificationChannels.NOTIF_ID_ALERT_BASE + ((System.currentTimeMillis() % 500).toInt()), notif)
        }
    }
}

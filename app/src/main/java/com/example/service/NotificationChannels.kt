package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.example.R

object NotificationChannels {
    const val CHANNEL_MONITORING = "callvault_monitoring"
    const val CHANNEL_RECORDING = "callvault_recording"
    const val CHANNEL_ALERTS = "callvault_alerts"

    const val NOTIF_ID_MONITOR = 1001
    const val NOTIF_ID_RECORDING = 1002
    const val NOTIF_ID_ALERT_BASE = 2000

    fun createAll(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val monitorChannel = NotificationChannel(
            CHANNEL_MONITORING,
            context.getString(R.string.notif_channel_monitoring_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notif_channel_monitoring_desc)
            setShowBadge(false)
        }

        val recordingChannel = NotificationChannel(
            CHANNEL_RECORDING,
            context.getString(R.string.notif_channel_recording_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_recording_desc)
            setShowBadge(true)
        }

        val alertChannel = NotificationChannel(
            CHANNEL_ALERTS,
            context.getString(R.string.notif_channel_alerts_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notif_channel_alerts_desc)
        }

        nm.createNotificationChannels(listOf(monitorChannel, recordingChannel, alertChannel))
    }
}

package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.CallVaultApplication
import com.example.utils.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Restarts CallMonitorService after device reboot only if the user enabled auto-monitoring,
 * accepted consent, and granted READ_PHONE_STATE.
 * Note: Android 12+ OEM battery savers may still restrict background execution until the app is opened.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return

        val pendingResult = goAsync()
        val app = context.applicationContext as? CallVaultApplication
        if (app == null) {
            pendingResult.finish()
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = app.container
                val settings = container.settingsRepository.getSnapshot()
                if (settings.consentAccepted &&
                    settings.autoMonitorEnabled &&
                    container.permissionManager.isPhoneStateGranted()
                ) {
                    val result = CallMonitorService.start(context)
                    if (result.isFailure) {
                        Logger.w(
                            "BootReceiver",
                            "OS restricted starting CallMonitorService at boot",
                            result.exceptionOrNull()
                        )
                    } else {
                        Logger.i("BootReceiver", "Restarted CallMonitorService after boot")
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

package com.example.telephony

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.utils.Logger
import java.util.concurrent.Executor

class CallStateListener(
    private val context: Context,
    private val onStateChanged: (RawTelephonyState) -> Unit
) {
    private val telephonyManager: TelephonyManager? =
        context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager

    private var activeCallback: TelephonyCallback? = null
    private var isRegistered = false

    fun register(executor: Executor): Boolean {
        if (isRegistered) return true
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Logger.w("CallStateListener", "Cannot register TelephonyCallback: READ_PHONE_STATE missing")
            return false
        }
        val tm = telephonyManager ?: return false

        val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
            override fun onCallStateChanged(state: Int) {
                val mapped = when (state) {
                    TelephonyManager.CALL_STATE_RINGING -> RawTelephonyState.RINGING
                    TelephonyManager.CALL_STATE_OFFHOOK -> RawTelephonyState.OFFHOOK
                    else -> RawTelephonyState.IDLE
                }
                onStateChanged(mapped)
            }
        }

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                tm.registerTelephonyCallback(executor, callback)
                activeCallback = callback
                isRegistered = true
                Logger.i("CallStateListener", "TelephonyCallback registered")
                true
            } else {
                false
            }
        } catch (se: SecurityException) {
            Logger.e("CallStateListener", "SecurityException registering TelephonyCallback", se)
            false
        }
    }

    fun unregister() {
        val cb = activeCallback ?: return
        val tm = telephonyManager ?: return
        runCatching {
            tm.unregisterTelephonyCallback(cb)
        }.onFailure {
            Logger.w("CallStateListener", "Error unregistering TelephonyCallback", it)
        }
        activeCallback = null
        isRegistered = false
        Logger.i("CallStateListener", "TelephonyCallback unregistered")
    }
}

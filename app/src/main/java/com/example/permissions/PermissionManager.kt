package com.example.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

data class PermissionSnapshot(
    val readPhoneStateGranted: Boolean,
    val recordAudioGranted: Boolean,
    val postNotificationsGranted: Boolean,
    val readContactsGranted: Boolean,
    val ignoringBatteryOptimizations: Boolean,
    val hasLinkedFolderPermission: Boolean
) {
    val coreMonitoringReady: Boolean
        get() = readPhoneStateGranted && (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || postNotificationsGranted)
}

class PermissionManager(private val context: Context) {

    fun isPermissionGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun isPhoneStateGranted(): Boolean =
        isPermissionGranted(Manifest.permission.READ_PHONE_STATE)

    fun isRecordAudioGranted(): Boolean =
        isPermissionGranted(Manifest.permission.RECORD_AUDIO)

    fun isNotificationsGranted(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isPermissionGranted(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }

    fun isContactsGranted(): Boolean =
        isPermissionGranted(Manifest.permission.READ_CONTACTS)

    fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun hasPersistedFolderUri(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        val target = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
        return context.contentResolver.persistedUriPermissions.any {
            it.uri == target && it.isReadPermission
        }
    }

    fun snapshot(linkedFolderUri: String?): PermissionSnapshot = PermissionSnapshot(
        readPhoneStateGranted = isPhoneStateGranted(),
        recordAudioGranted = isRecordAudioGranted(),
        postNotificationsGranted = isNotificationsGranted(),
        readContactsGranted = isContactsGranted(),
        ignoringBatteryOptimizations = isIgnoringBatteryOptimizations(),
        hasLinkedFolderPermission = hasPersistedFolderUri(linkedFolderUri)
    )

    fun buildAppSettingsIntent(): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun buildBatteryOptimizationSettingsIntent(): Intent =
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}

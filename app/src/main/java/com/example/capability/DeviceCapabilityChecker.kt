package com.example.capability

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.example.data.preferences.UserSettings
import com.example.permissions.PermissionManager
import com.example.storage.StorageManager
import java.util.Locale

class DeviceCapabilityChecker(
    private val context: Context,
    private val permissionManager: PermissionManager,
    private val storageManager: StorageManager
) {
    fun inspect(settings: UserSettings): CompatibilityReport {
        val perms = permissionManager.snapshot(settings.linkedFolderUri)
        val hasMic = context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
        val storage = storageManager.getStorageStats()
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val model = Build.MODEL.orEmpty()
        val isSamsung = manufacturer.lowercase(Locale.US).contains("samsung")
        val fgsEligible = perms.coreMonitoringReady

        val support = if (perms.hasLinkedFolderPermission) {
            TwoWayCaptureSupport.EXTERNAL_SYSTEM_RECORDER_IMPORT
        } else {
            TwoWayCaptureSupport.UNSUPPORTED_ON_STANDARD_ANDROID
        }

        val level = when {
            perms.coreMonitoringReady && perms.hasLinkedFolderPermission && !storage.isLowStorage ->
                CapabilityLevel.READY
            perms.coreMonitoringReady ->
                CapabilityLevel.PARTIAL
            else ->
                CapabilityLevel.UNSUPPORTED
        }

        val noteEn = when {
            !perms.readPhoneStateGranted ->
                "READ_PHONE_STATE permission is required to detect call start and end."
            !perms.hasLinkedFolderPermission ->
                "Direct two-way capture is unavailable on unprivileged Android 12+. Link your Samsung/system call recordings folder for two-way import."
            storage.isLowStorage ->
                "Free storage is below 100 MB. Clean up old files before recording or importing."
            else ->
                "Call monitoring and system-recording SAF import are ready. Direct in-app two-way capture remains disabled by Android OS."
        }

        val noteFa = when {
            !perms.readPhoneStateGranted ->
                "برای تشخیص خودکار شروع و پایان تماس، دسترسی وضعیت تلفن (READ_PHONE_STATE) لازم است."
            !perms.hasLinkedFolderPermission ->
                "ضبط مستقیم دوطرفه در اندروید ۱۲ عادی مسدود است. پوشه ضبط تماس سامسونگ را متصل کنید تا فایل‌ها خودکار وارد شوند."
            storage.isLowStorage ->
                "حافظه آزاد کمتر از ۱۰۰ مگابایت است. پیش از ضبط یا وارد کردن فایل، فضا را آزاد کنید."
            else ->
                "پایش تماس و واردسازی خودکار پوشه سامسونگ آماده است. ضبط مستقیم دوطرفه توسط سیستم‌عامل غیرفعال است."
        }

        return CompatibilityReport(
            androidVersionLabel = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            sdkInt = Build.VERSION.SDK_INT,
            deviceManufacturer = manufacturer,
            deviceModel = model,
            isSamsungDevice = isSamsung,
            permissions = perms,
            microphoneHardwareAvailable = hasMic,
            foregroundServiceEligible = fgsEligible,
            linkedSystemRecorderFolder = perms.hasLinkedFolderPermission,
            canCaptureBothSidesDirectly = false,
            twoWayCaptureSupport = support,
            storageStats = storage,
            overallCapability = level,
            summaryNoteEn = noteEn,
            summaryNoteFa = noteFa
        )
    }
}

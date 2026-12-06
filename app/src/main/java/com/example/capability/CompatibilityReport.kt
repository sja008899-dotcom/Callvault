package com.example.capability

import com.example.permissions.PermissionSnapshot
import com.example.storage.StorageStats

data class CompatibilityReport(
    val androidVersionLabel: String,
    val sdkInt: Int,
    val deviceManufacturer: String,
    val deviceModel: String,
    val isSamsungDevice: Boolean,
    val permissions: PermissionSnapshot,
    val microphoneHardwareAvailable: Boolean,
    val foregroundServiceEligible: Boolean,
    val linkedSystemRecorderFolder: Boolean,
    val canCaptureBothSidesDirectly: Boolean = false, // Always false on unprivileged Android 12+
    val twoWayCaptureSupport: TwoWayCaptureSupport,
    val storageStats: StorageStats,
    val overallCapability: CapabilityLevel,
    val summaryNoteEn: String,
    val summaryNoteFa: String
)

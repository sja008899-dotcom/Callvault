package com.example

import com.example.capability.CapabilityLevel
import com.example.capability.CompatibilityReport
import com.example.capability.TwoWayCaptureSupport
import com.example.data.preferences.UserSettings
import com.example.permissions.PermissionSnapshot
import com.example.recording.PolicyBlockReason
import com.example.recording.PolicyDecision
import com.example.recording.RecordingPolicy
import com.example.storage.StorageStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingPolicyTest {

    private val policy = RecordingPolicy()

    private fun baseReport(
        phoneGranted: Boolean = true,
        micGranted: Boolean = true,
        lowStorage: Boolean = false
    ) = CompatibilityReport(
        androidVersionLabel = "Android 12 (API 31)",
        sdkInt = 31,
        deviceManufacturer = "samsung",
        deviceModel = "SM-A125F",
        isSamsungDevice = true,
        permissions = PermissionSnapshot(
            readPhoneStateGranted = phoneGranted,
            recordAudioGranted = micGranted,
            postNotificationsGranted = true,
            readContactsGranted = false,
            ignoringBatteryOptimizations = true,
            hasLinkedFolderPermission = false
        ),
        microphoneHardwareAvailable = true,
        foregroundServiceEligible = phoneGranted,
        linkedSystemRecorderFolder = false,
        canCaptureBothSidesDirectly = false,
        twoWayCaptureSupport = TwoWayCaptureSupport.UNSUPPORTED_ON_STANDARD_ANDROID,
        storageStats = StorageStats(
            freeBytes = if (lowStorage) 10L * 1024L * 1024L else 1024L * 1024L * 1024L,
            totalBytes = 32L * 1024L * 1024L * 1024L,
            libraryUsedBytes = 0L,
            isLowStorage = lowStorage
        ),
        overallCapability = CapabilityLevel.PARTIAL,
        summaryNoteEn = "",
        summaryNoteFa = ""
    )

    @Test
    fun `policy blocks when consent is not accepted`() {
        val decision = policy.evaluateMicFallback(
            settings = UserSettings(consentAccepted = false, autoMonitorEnabled = true, micFallbackEnabled = true),
            report = baseReport()
        )
        assertTrue(decision is PolicyDecision.Blocked)
        assertEquals(PolicyBlockReason.CONSENT_NOT_ACCEPTED, (decision as PolicyDecision.Blocked).reason)
    }

    @Test
    fun `policy blocks when storage is nearly full`() {
        val decision = policy.evaluateMicFallback(
            settings = UserSettings(consentAccepted = true, autoMonitorEnabled = true, micFallbackEnabled = true),
            report = baseReport(lowStorage = true)
        )
        assertTrue(decision is PolicyDecision.Blocked)
        assertEquals(PolicyBlockReason.LOW_STORAGE, (decision as PolicyDecision.Blocked).reason)
    }

    @Test
    fun `policy allows mic fallback only when consent, toggles, permissions, and storage pass`() {
        val decision = policy.evaluateMicFallback(
            settings = UserSettings(consentAccepted = true, autoMonitorEnabled = true, micFallbackEnabled = true),
            report = baseReport()
        )
        assertEquals(PolicyDecision.Allowed, decision)
    }
}

package com.example.recording

import com.example.capability.CompatibilityReport
import com.example.data.preferences.UserSettings

enum class PolicyBlockReason {
    CONSENT_NOT_ACCEPTED,
    AUTO_MONITOR_DISABLED,
    MIC_FALLBACK_DISABLED,
    MISSING_PHONE_PERMISSION,
    MISSING_MIC_PERMISSION,
    NO_MICROPHONE_HARDWARE,
    LOW_STORAGE
}

sealed class PolicyDecision {
    data object Allowed : PolicyDecision()
    data class Blocked(
        val reason: PolicyBlockReason,
        val messageEn: String,
        val messageFa: String
    ) : PolicyDecision()
}

class RecordingPolicy {

    fun evaluateMicFallback(
        settings: UserSettings,
        report: CompatibilityReport
    ): PolicyDecision {
        if (!settings.consentAccepted) {
            return PolicyDecision.Blocked(
                reason = PolicyBlockReason.CONSENT_NOT_ACCEPTED,
                messageEn = "Consent disclosure has not been accepted.",
                messageFa = "تأییدیه اطلاع‌رسانی و رضایت قانونی هنوز پذیرفته نشده است."
            )
        }
        if (!settings.autoMonitorEnabled) {
            return PolicyDecision.Blocked(
                reason = PolicyBlockReason.AUTO_MONITOR_DISABLED,
                messageEn = "Automatic call monitoring is disabled.",
                messageFa = "پایش خودکار تماس خاموش است."
            )
        }
        if (!settings.micFallbackEnabled) {
            return PolicyDecision.Blocked(
                reason = PolicyBlockReason.MIC_FALLBACK_DISABLED,
                messageEn = "Microphone fallback is turned off. Waiting for system recording import instead.",
                messageFa = "ضبط پشتیبان میکروفون خاموش است؛ فقط واردسازی ضبط سیستم انجام می‌شود."
            )
        }
        if (!report.permissions.readPhoneStateGranted) {
            return PolicyDecision.Blocked(
                reason = PolicyBlockReason.MISSING_PHONE_PERMISSION,
                messageEn = "READ_PHONE_STATE permission is missing.",
                messageFa = "دسترسی وضعیت تلفن (READ_PHONE_STATE) داده نشده است."
            )
        }
        if (!report.microphoneHardwareAvailable) {
            return PolicyDecision.Blocked(
                reason = PolicyBlockReason.NO_MICROPHONE_HARDWARE,
                messageEn = "No microphone hardware detected on this device.",
                messageFa = "سخت‌افزار میکروفون روی این دستگاه شناسایی نشد."
            )
        }
        if (!report.permissions.recordAudioGranted) {
            return PolicyDecision.Blocked(
                reason = PolicyBlockReason.MISSING_MIC_PERMISSION,
                messageEn = "RECORD_AUDIO permission denied. Mic fallback cannot start.",
                messageFa = "دسترسی میکروفون (RECORD_AUDIO) رد شده است."
            )
        }
        if (report.storageStats.isLowStorage) {
            return PolicyDecision.Blocked(
                reason = PolicyBlockReason.LOW_STORAGE,
                messageEn = "Storage nearly full (<100 MB free). Recording blocked to protect device stability.",
                messageFa = "فضای ذخیره‌سازی تقریباً پر است (کمتر از ۱۰۰ مگابایت). ضبط متوقف شد."
            )
        }
        return PolicyDecision.Allowed
    }
}

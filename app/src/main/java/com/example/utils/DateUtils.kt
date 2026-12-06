package com.example.utils

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DateUtils {
    private val fileTimestampFormat = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US)
    private val yearFormat = SimpleDateFormat("yyyy", Locale.US)
    private val monthFormat = SimpleDateFormat("MM", Locale.US)
    private val logDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val displayDateTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    private val displayDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val displayTimeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

    @Synchronized
    fun formatForFileName(timestampMillis: Long): String =
        fileTimestampFormat.format(Date(timestampMillis))

    @Synchronized
    fun yearPart(timestampMillis: Long): String =
        yearFormat.format(Date(timestampMillis))

    @Synchronized
    fun monthPart(timestampMillis: Long): String =
        monthFormat.format(Date(timestampMillis))

    @Synchronized
    fun logDate(timestampMillis: Long): String =
        logDateFormat.format(Date(timestampMillis))

    @Synchronized
    fun formatDisplayDateTime(timestampMillis: Long): String =
        displayDateTimeFormat.format(Date(timestampMillis))

    @Synchronized
    fun formatDisplayDate(timestampMillis: Long): String =
        displayDateFormat.format(Date(timestampMillis))

    @Synchronized
    fun formatDisplayTime(timestampMillis: Long): String =
        displayTimeFormat.format(Date(timestampMillis))

    fun formatDuration(seconds: Long): String {
        val safeSeconds = seconds.coerceAtLeast(0L)
        val hours = safeSeconds / 3600
        val minutes = (safeSeconds % 3600) / 60
        val secs = safeSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, secs)
        }
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
            safe < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        }
    }
}

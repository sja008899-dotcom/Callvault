package com.example.utils

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter

/**
 * Privacy-preserving local diagnostic logger.
 * Never logs conversation audio content, transcripts, or phone numbers.
 */
object Logger {
    private const val TAG = "CallVault"
    private const val MAX_LOG_FILE_BYTES = 512 * 1024L

    @Volatile
    private var logsDir: File? = null

    fun init(context: Context) {
        val dir = File(context.filesDir, "CallVault/Logs")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        logsDir = dir
    }

    fun i(component: String, message: String) {
        runCatching { Log.i("$TAG/$component", message) }
        appendToFile("INFO", component, message)
    }

    fun w(component: String, message: String, throwable: Throwable? = null) {
        runCatching {
            if (throwable != null) {
                Log.w("$TAG/$component", message, throwable)
            } else {
                Log.w("$TAG/$component", message)
            }
        }
        val suffix = throwable?.let { " | ${it.javaClass.simpleName}: ${it.message}" } ?: ""
        appendToFile("WARN", component, "$message$suffix")
    }

    fun e(component: String, message: String, throwable: Throwable? = null) {
        runCatching {
            if (throwable != null) {
                Log.e("$TAG/$component", message, throwable)
            } else {
                Log.e("$TAG/$component", message)
            }
        }
        val suffix = throwable?.let { " | ${it.javaClass.simpleName}: ${it.message}" } ?: ""
        appendToFile("ERROR", component, "$message$suffix")
    }

    fun readRecentLogs(maxLines: Int = 80): List<String> {
        val dir = logsDir ?: return emptyList()
        val logFile = File(dir, "callvault_${DateUtils.logDate(System.currentTimeMillis())}.log")
        if (!logFile.exists()) return emptyList()
        return runCatching {
            logFile.readLines().takeLast(maxLines)
        }.getOrDefault(emptyList())
    }

    fun clearAllLogs() {
        val dir = logsDir ?: return
        dir.listFiles()?.forEach { it.delete() }
    }

    @Synchronized
    private fun appendToFile(level: String, component: String, message: String) {
        val dir = logsDir ?: return
        val now = System.currentTimeMillis()
        val logFile = File(dir, "callvault_${DateUtils.logDate(now)}.log")
        runCatching {
            if (logFile.exists() && logFile.length() > MAX_LOG_FILE_BYTES) {
                val backup = File(dir, "callvault_${DateUtils.logDate(now)}.prev.log")
                if (backup.exists()) backup.delete()
                logFile.renameTo(backup)
            }
            PrintWriter(FileWriter(logFile, true)).use { writer ->
                writer.println("${DateUtils.formatForFileName(now)} [$level] [$component] $message")
            }
        }
    }
}

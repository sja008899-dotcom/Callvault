package com.example.storage

import android.content.Context
import android.os.StatFs
import com.example.data.repository.CallRepository
import com.example.utils.Logger
import java.io.File

data class StorageStats(
    val freeBytes: Long,
    val totalBytes: Long,
    val libraryUsedBytes: Long,
    val isLowStorage: Boolean
)

class StorageManager(
    private val context: Context,
    private val recordingStorage: RecordingStorage
) {
    companion object {
        const val LOW_STORAGE_THRESHOLD_BYTES = 100L * 1024L * 1024L // 100 MB
    }

    fun getStorageStats(): StorageStats {
        val root = recordingStorage.rootDir
        val statFs = StatFs(root.absolutePath)
        val freeBytes = statFs.availableBytes
        val totalBytes = statFs.totalBytes
        val usedBytes = calculateDirSize(root)
        return StorageStats(
            freeBytes = freeBytes,
            totalBytes = totalBytes,
            libraryUsedBytes = usedBytes,
            isLowStorage = freeBytes < LOW_STORAGE_THRESHOLD_BYTES
        )
    }

    suspend fun runAutoCleanup(days: Int, callRepository: CallRepository): Int {
        if (days <= 0) return 0
        val cutoffMillis = System.currentTimeMillis() - (days.toLong() * 24L * 60L * 60L * 1000L)
        val removed = callRepository.deleteCallsOlderThan(cutoffMillis)
        if (removed > 0) {
            Logger.i("StorageManager", "Auto-cleanup removed $removed records older than $days days")
        }
        return removed
    }

    private fun calculateDirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        var sum = 0L
        dir.walkTopDown().forEach { file ->
            if (file.isFile) sum += file.length()
        }
        return sum
    }
}

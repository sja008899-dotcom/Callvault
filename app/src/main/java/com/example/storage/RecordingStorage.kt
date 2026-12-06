package com.example.storage

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import com.example.data.database.CallDirection
import com.example.utils.DateUtils
import com.example.utils.Logger
import java.io.File
import java.io.FileInputStream

class RecordingStorage(private val context: Context) {

    val rootDir: File
        get() = File(context.filesDir, "CallVault").apply {
            if (!exists()) mkdirs()
        }

    fun directoryFor(direction: CallDirection, timestampMillis: Long): File {
        val branch = when (direction) {
            CallDirection.INCOMING -> "Incoming"
            CallDirection.OUTGOING -> "Outgoing"
            CallDirection.UNKNOWN -> "Unknown"
        }
        val year = DateUtils.yearPart(timestampMillis)
        val month = DateUtils.monthPart(timestampMillis)
        return File(rootDir, "$branch/$year/$month").apply {
            if (!exists()) mkdirs()
        }
    }

    fun allocateRecordingFile(
        direction: CallDirection,
        timestampMillis: Long,
        extension: String = "m4a"
    ): File {
        val dir = directoryFor(direction, timestampMillis)
        return FileNameGenerator.nextAvailableFile(dir, timestampMillis, direction, extension)
    }

    fun exportToMediaStore(sourceFile: File, mimeType: String = "audio/mp4"): Boolean {
        if (!sourceFile.exists() || sourceFile.length() == 0L) return false
        return runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, sourceFile.name)
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                put(
                    MediaStore.Audio.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_RECORDINGS}/CallVault"
                )
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            }
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        }.onFailure {
            Logger.w("RecordingStorage", "MediaStore export failed", it)
        }.getOrDefault(false)
    }

    fun deleteFile(filePath: String?): Boolean {
        if (filePath.isNullOrBlank()) return false
        return runCatching {
            val file = File(filePath)
            if (file.exists()) file.delete() else false
        }.getOrDefault(false)
    }
}

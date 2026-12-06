package com.example.storage

import com.example.data.database.CallDirection
import com.example.utils.DateUtils
import java.io.File
import java.util.Locale

object FileNameGenerator {

    /**
     * Generates a privacy-safe file name without phone numbers, e.g.:
     * 2026-12-06_13-05-00_INCOMING_001.m4a
     */
    fun generate(
        timestampMillis: Long,
        direction: CallDirection,
        sequence: Int,
        extension: String = "m4a"
    ): String {
        val cleanExt = extension.lowercase(Locale.US).trimStart('.').ifBlank { "m4a" }
        val datePart = DateUtils.formatForFileName(timestampMillis)
        val seqPart = String.format(Locale.US, "%03d", sequence.coerceIn(1, 999))
        return "${datePart}_${direction.name}_$seqPart.$cleanExt"
    }

    fun nextAvailableFile(
        directory: File,
        timestampMillis: Long,
        direction: CallDirection,
        extension: String = "m4a"
    ): File {
        if (!directory.exists()) {
            directory.mkdirs()
        }
        var sequence = 1
        while (sequence <= 999) {
            val candidate = File(directory, generate(timestampMillis, direction, sequence, extension))
            if (!candidate.exists()) {
                return candidate
            }
            sequence++
        }
        val fallbackName = "${DateUtils.formatForFileName(timestampMillis)}_${direction.name}_${System.nanoTime() % 10000}.$extension"
        return File(directory, fallbackName)
    }
}

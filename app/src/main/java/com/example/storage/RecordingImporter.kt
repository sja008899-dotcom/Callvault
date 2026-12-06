package com.example.storage

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.ContactsContract
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import com.example.data.database.AudioSourceLabel
import com.example.data.database.CallDirection
import com.example.data.database.CallEntity
import com.example.data.database.RecordingStatus
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.CallRepository
import com.example.utils.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

data class ImportSummary(
    val scannedCount: Int = 0,
    val importedCount: Int = 0,
    val skippedDuplicateCount: Int = 0,
    val failedCount: Int = 0,
    val errorMessage: String? = null
)

data class ParsedRecordingMetadata(
    val contactOrLabel: String?,
    val phoneNumber: String?
)

class RecordingImporter(
    private val context: Context,
    private val callRepository: CallRepository,
    private val settingsRepository: SettingsRepository,
    private val recordingStorage: RecordingStorage
) {
    private val importMutex = Mutex()

    private val supportedExtensions = setOf(
        "m4a", "mp3", "aac", "amr", "3gp", "3ga", "ogg", "wav", "opus", "awb"
    )

    suspend fun scanLinkedFolder(): ImportSummary = withContext(Dispatchers.IO) {
        importMutex.withLock {
            try {
                val settings = settingsRepository.getSnapshot()
                val treeUriStr = settings.linkedFolderUri
                if (treeUriStr.isNullOrBlank()) {
                    return@withLock ImportSummary(errorMessage = "No recordings folder linked.")
                }

                val treeUri = runCatching { Uri.parse(treeUriStr) }.getOrNull()
                    ?: return@withLock ImportSummary(errorMessage = "Invalid folder URI.")

                val hasPerm = context.contentResolver.persistedUriPermissions.any {
                    it.uri == treeUri && it.isReadPermission
                }
                if (!hasPerm) {
                    return@withLock ImportSummary(errorMessage = "Persisted folder permission missing.")
                }

                val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
                if (rootDoc == null || !rootDoc.exists() || !rootDoc.isDirectory) {
                    return@withLock ImportSummary(errorMessage = "Linked folder is unavailable.")
                }

                var scanned = 0
                var imported = 0
                var skipped = 0
                var failed = 0

                val audioDocs = collectAudioFiles(rootDoc)
                for (doc in audioDocs) {
                    scanned++
                    val name = runCatching { doc.name }.getOrNull() ?: continue
                    val size = runCatching { doc.length() }.getOrDefault(0L)
                    val lastModified = runCatching { doc.lastModified() }.getOrDefault(0L)

                    if (size <= 0L) {
                        failed++
                        continue
                    }
                    if (callRepository.isFileAlreadyImported(name, size, lastModified)) {
                        skipped++
                        continue
                    }

                    val ok = importDocument(
                        uri = doc.uri,
                        sourceName = name,
                        sourceSize = size,
                        sourceLastModified = lastModified,
                        exportToMediaStore = settings.exportToMediaStore
                    )
                    if (ok) imported++ else failed++
                }

                if (imported > 0) {
                    Logger.i("RecordingImporter", "Folder scan imported=$imported, skipped=$skipped, failed=$failed")
                }

                ImportSummary(
                    scannedCount = scanned,
                    importedCount = imported,
                    skippedDuplicateCount = skipped,
                    failedCount = failed
                )
            } catch (t: Throwable) {
                Logger.e("RecordingImporter", "Folder scan failed", t)
                ImportSummary(errorMessage = t.message ?: t.javaClass.simpleName)
            }
        }
    }

    suspend fun importManualUris(uris: List<Uri>): ImportSummary = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext ImportSummary()
        importMutex.withLock {
            val settings = settingsRepository.getSnapshot()
            var imported = 0
            var skipped = 0
            var failed = 0

            for (uri in uris) {
                val (name, size) = queryDisplayNameAndSize(uri)
                val safeName = name ?: "manual_import_${System.currentTimeMillis()}.m4a"
                val docFile = DocumentFile.fromSingleUri(context, uri)
                val lastModified = docFile?.lastModified()?.takeIf { it > 0L } ?: System.currentTimeMillis()
                val effectiveSize = size.takeIf { it > 0L } ?: (docFile?.length() ?: 0L)

                if (effectiveSize > 0L && callRepository.isFileAlreadyImported(safeName, effectiveSize, lastModified)) {
                    skipped++
                    continue
                }

                val ok = importDocument(
                    uri = uri,
                    sourceName = safeName,
                    sourceSize = effectiveSize,
                    sourceLastModified = lastModified,
                    exportToMediaStore = settings.exportToMediaStore
                )
                if (ok) imported++ else failed++
            }

            ImportSummary(
                scannedCount = uris.size,
                importedCount = imported,
                skippedDuplicateCount = skipped,
                failedCount = failed
            )
        }
    }

    private suspend fun importDocument(
        uri: Uri,
        sourceName: String,
        sourceSize: Long,
        sourceLastModified: Long,
        exportToMediaStore: Boolean
    ): Boolean {
        val ext = sourceName.substringAfterLast('.', "m4a").lowercase(Locale.US)
        val timestamp = sourceLastModified.takeIf { it > 0L } ?: System.currentTimeMillis()

        val matchedCall = callRepository.findNearestUnmatchedCall(timestamp)
        val direction = matchedCall?.direction ?: CallDirection.UNKNOWN
        val targetFile = recordingStorage.allocateRecordingFile(direction, timestamp, ext)

        val copied = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return false
            targetFile.exists() && targetFile.length() > 0L
        }.onFailure {
            Logger.w("RecordingImporter", "Failed copying SAF file", it)
            if (targetFile.exists()) targetFile.delete()
        }.getOrDefault(false)

        if (!copied) return false

        val durationSeconds = extractDurationSeconds(targetFile)
        val parsed = parseSamsungFileName(sourceName)
        val resolvedContact = parsed.contactOrLabel ?: parsed.phoneNumber?.let { lookupContactName(it) }

        val updatedId: Long = if (matchedCall != null) {
            val updated = matchedCall.copy(
                phoneNumber = matchedCall.phoneNumber ?: parsed.phoneNumber,
                contactName = matchedCall.contactName ?: resolvedContact,
                durationSeconds = if (durationSeconds > 0L) durationSeconds else matchedCall.durationSeconds,
                filePath = targetFile.absolutePath,
                fileName = targetFile.name,
                audioFormat = ext,
                audioSource = AudioSourceLabel.SYSTEM_IMPORTED,
                recordingStatus = RecordingStatus.IMPORTED,
                isTwoWayVerified = false,
                userConfirmedTwoWay = false,
                fileSize = targetFile.length(),
                errorDetails = null
            )
            callRepository.updateCall(updated)
            matchedCall.id
        } else {
            val newEntity = CallEntity(
                sessionId = "imp_${UUID.randomUUID()}",
                phoneNumber = parsed.phoneNumber,
                contactName = resolvedContact,
                direction = CallDirection.UNKNOWN,
                startTime = timestamp,
                endTime = timestamp + (durationSeconds * 1000L),
                durationSeconds = durationSeconds,
                filePath = targetFile.absolutePath,
                fileName = targetFile.name,
                audioFormat = ext,
                audioSource = AudioSourceLabel.SYSTEM_IMPORTED,
                recordingStatus = RecordingStatus.IMPORTED,
                isTwoWayVerified = false,
                userConfirmedTwoWay = false,
                fileSize = targetFile.length()
            )
            callRepository.upsertCall(newEntity)
        }

        callRepository.markFileImported(
            name = sourceName,
            size = if (sourceSize > 0L) sourceSize else targetFile.length(),
            lastModified = sourceLastModified,
            matchedCallId = updatedId
        )

        if (exportToMediaStore) {
            recordingStorage.exportToMediaStore(targetFile)
        }
        return true
    }

    private fun collectAudioFiles(dir: DocumentFile, depth: Int = 0): List<DocumentFile> {
        if (depth > 2) return emptyList()
        val result = mutableListOf<DocumentFile>()
        val children = runCatching { dir.listFiles() }.getOrDefault(emptyArray())
        for (child in children) {
            val name = child.name ?: continue
            if (name.startsWith(".")) continue
            if (child.isDirectory) {
                result += collectAudioFiles(child, depth + 1)
            } else if (child.isFile) {
                val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
                if (ext in supportedExtensions || child.type?.startsWith("audio/") == true) {
                    result += child
                }
            }
        }
        return result
    }

    private fun queryDisplayNameAndSize(uri: Uri): Pair<String?, Long> {
        var name: String? = null
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }

    private fun extractDurationSeconds(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            (ms / 1000L).coerceAtLeast(0L)
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun lookupContactName(phoneNumber: String): String? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        return runCatching {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phoneNumber)
            )
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    companion object {
        private val phoneRegex = Regex("""(\+?\d[\d\-\s]{5,}\d)""")
        private val dateSuffixRegex = Regex("""[_\-\s](\d{6,8}[_\-]\d{6})$""")

        /**
         * Best-effort parser for Samsung built-in recorder names like:
         * "Call recording John Doe_261206_130500.m4a"
         * "Call recording +989121234567_20261206_130500.m4a"
         * Never required; returns nulls gracefully when unmatched.
         */
        fun parseSamsungFileName(fileName: String): ParsedRecordingMetadata {
            val base = fileName.substringBeforeLast('.')
            val withoutDate = base.replace(dateSuffixRegex, "").trim()
            val cleaned = withoutDate
                .removePrefix("Call recording ")
                .removePrefix("Call_recording_")
                .removePrefix("ضبط تماس ")
                .trim()

            if (cleaned.isBlank()) {
                return ParsedRecordingMetadata(null, null)
            }

            val phoneMatch = phoneRegex.find(cleaned)
            val phone = phoneMatch?.value?.replace(Regex("""[\s\-]"""), "")
            val label = if (phoneMatch != null) {
                cleaned.replace(phoneMatch.value, "").trim(' ', '-', '_').ifBlank { null }
            } else {
                cleaned
            }
            return ParsedRecordingMetadata(contactOrLabel = label, phoneNumber = phone)
        }
    }
}

package com.example.data.repository

import com.example.data.database.CallDao
import com.example.data.database.CallDirection
import com.example.data.database.CallEntity
import com.example.data.database.ImportedFileEntity
import kotlinx.coroutines.flow.Flow
import java.io.File

class CallRepository(private val callDao: CallDao) {

    fun observeAllCalls(): Flow<List<CallEntity>> = callDao.observeAllCalls()

    fun observeFilteredCalls(
        direction: CallDirection?,
        query: String,
        fromTime: Long?,
        toTime: Long?
    ): Flow<List<CallEntity>> = callDao.observeFilteredCalls(direction, query, fromTime, toTime)

    fun observeCallById(id: Long): Flow<CallEntity?> = callDao.observeCallById(id)

    fun observeRecentCalls(limit: Int = 8): Flow<List<CallEntity>> = callDao.observeRecentCalls(limit)

    fun observeTotalCallCount(): Flow<Int> = callDao.observeTotalCallCount()

    fun observeRecordedFileCount(): Flow<Int> = callDao.observeRecordedFileCount()

    fun observeVerifiedTwoWayCount(): Flow<Int> = callDao.observeVerifiedTwoWayCount()

    fun observeTotalFileSizeBytes(): Flow<Long> = callDao.observeTotalFileSizeBytes()

    suspend fun getCallById(id: Long): CallEntity? = callDao.getCallById(id)

    suspend fun getCallBySessionId(sessionId: String): CallEntity? = callDao.getCallBySessionId(sessionId)

    suspend fun upsertCall(call: CallEntity): Long = callDao.insertCall(call)

    suspend fun updateCall(call: CallEntity) = callDao.updateCall(call)

    suspend fun setTwoWayVerified(id: Long, verified: Boolean) = callDao.setTwoWayVerified(id, verified)

    suspend fun deleteCallAndFile(call: CallEntity) {
        call.filePath?.let { path ->
            runCatching {
                val file = File(path)
                if (file.exists()) file.delete()
            }
        }
        callDao.deleteCallById(call.id)
    }

    suspend fun findNearestUnmatchedCall(
        targetTime: Long,
        windowMillis: Long = 10 * 60 * 1000L
    ): CallEntity? {
        return callDao.findNearestUnmatchedCall(
            targetTime = targetTime,
            minTime = targetTime - windowMillis,
            maxTime = targetTime + windowMillis
        )
    }

    suspend fun deleteCallsOlderThan(cutoffMillis: Long): Int {
        val oldCalls = callDao.getCallsOlderThan(cutoffMillis)
        oldCalls.forEach { call ->
            call.filePath?.let { path ->
                runCatching {
                    val file = File(path)
                    if (file.exists()) file.delete()
                }
            }
        }
        callDao.deleteCallsOlderThan(cutoffMillis)
        return oldCalls.size
    }

    suspend fun isFileAlreadyImported(name: String, size: Long, lastModified: Long): Boolean =
        callDao.isFileAlreadyImported(name, size, lastModified)

    suspend fun markFileImported(
        name: String,
        size: Long,
        lastModified: Long,
        matchedCallId: Long?
    ) {
        callDao.insertImportedFile(
            ImportedFileEntity(
                sourceName = name,
                sourceSize = size,
                sourceLastModified = lastModified,
                matchedCallId = matchedCallId
            )
        )
    }
}

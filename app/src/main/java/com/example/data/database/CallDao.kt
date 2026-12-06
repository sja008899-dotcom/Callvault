package com.example.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CallDao {

    @Query("SELECT * FROM calls ORDER BY startTime DESC")
    fun observeAllCalls(): Flow<List<CallEntity>>

    @Query("SELECT * FROM calls WHERE direction = :direction ORDER BY startTime DESC")
    fun observeCallsByDirection(direction: CallDirection): Flow<List<CallEntity>>

    @Query(
        """
        SELECT * FROM calls
        WHERE (:direction IS NULL OR direction = :direction)
          AND (:fromTime IS NULL OR startTime >= :fromTime)
          AND (:toTime IS NULL OR startTime <= :toTime)
          AND (
              :query = ''
              OR COALESCE(contactName, '') LIKE '%' || :query || '%'
              OR COALESCE(phoneNumber, '') LIKE '%' || :query || '%'
              OR COALESCE(fileName, '') LIKE '%' || :query || '%'
          )
        ORDER BY startTime DESC
        """
    )
    fun observeFilteredCalls(
        direction: CallDirection?,
        query: String,
        fromTime: Long?,
        toTime: Long?
    ): Flow<List<CallEntity>>

    @Query("SELECT * FROM calls WHERE id = :id LIMIT 1")
    fun observeCallById(id: Long): Flow<CallEntity?>

    @Query("SELECT * FROM calls WHERE id = :id LIMIT 1")
    suspend fun getCallById(id: Long): CallEntity?

    @Query("SELECT * FROM calls WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getCallBySessionId(sessionId: String): CallEntity?

    @Query("SELECT * FROM calls ORDER BY startTime DESC LIMIT :limit")
    fun observeRecentCalls(limit: Int): Flow<List<CallEntity>>

    @Query("SELECT COUNT(*) FROM calls")
    fun observeTotalCallCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM calls WHERE filePath IS NOT NULL")
    fun observeRecordedFileCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM calls WHERE isTwoWayVerified = 1")
    fun observeVerifiedTwoWayCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(fileSize), 0) FROM calls")
    fun observeTotalFileSizeBytes(): Flow<Long>

    @Query(
        """
        SELECT * FROM calls
        WHERE filePath IS NULL
          AND recordingStatus != 'MISSED_OR_REJECTED'
          AND startTime BETWEEN :minTime AND :maxTime
        ORDER BY ABS(startTime - :targetTime) ASC
        LIMIT 1
        """
    )
    suspend fun findNearestUnmatchedCall(
        targetTime: Long,
        minTime: Long,
        maxTime: Long
    ): CallEntity?

    @Query("SELECT * FROM calls WHERE startTime < :cutoffMillis")
    suspend fun getCallsOlderThan(cutoffMillis: Long): List<CallEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCall(call: CallEntity): Long

    @Update
    suspend fun updateCall(call: CallEntity)

    @Query(
        """
        UPDATE calls
        SET isTwoWayVerified = :verified, userConfirmedTwoWay = :verified
        WHERE id = :id
        """
    )
    suspend fun setTwoWayVerified(id: Long, verified: Boolean)

    @Query("DELETE FROM calls WHERE id = :id")
    suspend fun deleteCallById(id: Long)

    @Query("DELETE FROM calls WHERE startTime < :cutoffMillis")
    suspend fun deleteCallsOlderThan(cutoffMillis: Long)

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM imported_files
            WHERE sourceName = :name AND sourceSize = :size AND sourceLastModified = :lastModified
        )
        """
    )
    suspend fun isFileAlreadyImported(name: String, size: Long, lastModified: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertImportedFile(record: ImportedFileEntity): Long
}

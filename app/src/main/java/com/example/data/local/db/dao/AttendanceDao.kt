package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.db.entity.AttendanceRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AttendanceDao {
  @Query(
    """
    SELECT * FROM attendance_records
    WHERE workProfileId = :workProfileId
      AND workDate BETWEEN :startDate AND :endDate
    ORDER BY workDate DESC, sessionSequence ASC
    """
  )
  fun observeSessionsInRange(
    workProfileId: Long,
    startDate: String,
    endDate: String
  ): Flow<List<AttendanceRecordEntity>>

  @Query("SELECT * FROM attendance_records WHERE workProfileId = :workProfileId ORDER BY workDate DESC, sessionSequence DESC")
  fun observeAllForProfile(workProfileId: Long): Flow<List<AttendanceRecordEntity>>

  @Query("SELECT * FROM attendance_records WHERE workProfileId = :workProfileId ORDER BY workDate ASC, sessionSequence ASC")
  suspend fun getAllForProfile(workProfileId: Long): List<AttendanceRecordEntity>

  @Query(
    """
    SELECT * FROM attendance_records
    WHERE workProfileId = :workProfileId AND workDate = :workDate
    ORDER BY sessionSequence ASC
    """
  )
  suspend fun getSessionsForDate(workProfileId: Long, workDate: String): List<AttendanceRecordEntity>

  @Query(
    """
    SELECT * FROM attendance_records
    WHERE workProfileId = :workProfileId AND status = 'OPEN'
    ORDER BY clockInEpochMs DESC
    """
  )
  suspend fun getOpenSessionsForProfile(workProfileId: Long): List<AttendanceRecordEntity>

  @Query(
    """
    SELECT * FROM attendance_records
    WHERE workProfileId = :workProfileId AND status = 'OPEN'
    ORDER BY clockInEpochMs DESC
    LIMIT 1
    """
  )
  fun observeOpenSessionForProfile(workProfileId: Long): Flow<AttendanceRecordEntity?>

  @Query("SELECT * FROM attendance_records WHERE status = 'OPEN' ORDER BY clockInEpochMs DESC")
  fun observeAllOpenSessions(): Flow<List<AttendanceRecordEntity>>

  @Query("SELECT * FROM attendance_records WHERE status = 'OPEN' AND workProfileId != :excludeProfileId")
  suspend fun getOpenSessionsInOtherProfiles(excludeProfileId: Long): List<AttendanceRecordEntity>

  @Query(
    """
    SELECT * FROM attendance_records
    WHERE workProfileId = :workProfileId
      AND clockInEpochMs IS NOT NULL
      AND clockOutEpochMs IS NOT NULL
      AND id != :excludeSessionId
      AND clockInEpochMs < :endEpochMs
      AND clockOutEpochMs > :startEpochMs
    """
  )
  suspend fun getOverlappingCompletedSessions(
    workProfileId: Long,
    startEpochMs: Long,
    endEpochMs: Long,
    excludeSessionId: Long = -1L
  ): List<AttendanceRecordEntity>

  @Query(
    """
    SELECT COALESCE(MAX(sessionSequence), 0) FROM attendance_records
    WHERE workProfileId = :workProfileId AND workDate = :workDate
    """
  )
  suspend fun getMaxSessionSequence(workProfileId: Long, workDate: String): Int

  @Query("SELECT * FROM attendance_records WHERE id = :sessionId")
  suspend fun getById(sessionId: Long): AttendanceRecordEntity?

  @Query("SELECT COUNT(*) FROM attendance_records")
  fun observeTotalSessionCount(): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(record: AttendanceRecordEntity): Long

  @Update
  suspend fun update(record: AttendanceRecordEntity)

  /**
   * Re-links ONLY policyVersionId and updatedAtEpochMs on explicitly eligible unfinalized sessions.
   * Fixed punch timestamps, offsets, workDate, and profileTimeZoneId are strictly preserved.
   */
  @Query(
    """
    UPDATE attendance_records
    SET policyVersionId = :policyVersionId, updatedAtEpochMs = :updatedAtEpochMs
    WHERE id IN (:sessionIds)
    """
  )
  suspend fun updatePolicyVersionForIds(
    sessionIds: List<Long>,
    policyVersionId: Long,
    updatedAtEpochMs: Long
  )
}

package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.db.entity.LeaveRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LeaveDao {
  @Query(
    """
    SELECT * FROM leave_records
    WHERE workProfileId = :workProfileId
      AND date BETWEEN :startDate AND :endDate
    ORDER BY date DESC, id DESC
    """
  )
  fun observeLeavesInRange(
    workProfileId: Long,
    startDate: String,
    endDate: String
  ): Flow<List<LeaveRecordEntity>>

  @Query("SELECT * FROM leave_records WHERE workProfileId = :workProfileId ORDER BY date DESC, id DESC")
  fun observeAllLeavesForProfile(workProfileId: Long): Flow<List<LeaveRecordEntity>>

  @Query("SELECT * FROM leave_records WHERE workProfileId = :workProfileId ORDER BY date DESC, id DESC")
  suspend fun getAllForProfile(workProfileId: Long): List<LeaveRecordEntity>

  @Query("SELECT * FROM leave_records WHERE workProfileId = :workProfileId AND date = :date ORDER BY id ASC")
  suspend fun getLeavesForDate(workProfileId: Long, date: String): List<LeaveRecordEntity>

  @Query(
    """
    SELECT * FROM leave_records
    WHERE linkedAttendanceId = :linkedAttendanceId
      AND leaveType = 'COMP_OFF_EARNED'
    ORDER BY id ASC
    """
  )
  suspend fun getCompOffByLinkedAttendanceId(linkedAttendanceId: Long): List<LeaveRecordEntity>

  @Query("SELECT * FROM leave_records WHERE id = :leaveId")
  suspend fun getById(leaveId: Long): LeaveRecordEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(record: LeaveRecordEntity): Long

  @Update
  suspend fun update(record: LeaveRecordEntity)

  @Query("DELETE FROM leave_records WHERE id = :leaveId")
  suspend fun deleteById(leaveId: Long)
}

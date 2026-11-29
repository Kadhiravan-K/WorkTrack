package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.db.entity.SalaryRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SalaryDao {
  @Query("SELECT * FROM salary_records WHERE workProfileId = :workProfileId ORDER BY cycleStartDate DESC")
  fun observeSalaryRecordsForProfile(workProfileId: Long): Flow<List<SalaryRecordEntity>>

  @Query("SELECT * FROM salary_records WHERE workProfileId = :workProfileId ORDER BY cycleStartDate ASC")
  suspend fun getAllForProfile(workProfileId: Long): List<SalaryRecordEntity>

  @Query("SELECT * FROM salary_records WHERE id = :salaryId")
  suspend fun getById(salaryId: Long): SalaryRecordEntity?

  @Query(
    """
    SELECT * FROM salary_records
    WHERE workProfileId = :workProfileId
      AND cycleStartDate = :cycleStartDate
      AND cycleEndDate = :cycleEndDate
    LIMIT 1
    """
  )
  suspend fun getByCycleDates(
    workProfileId: Long,
    cycleStartDate: String,
    cycleEndDate: String
  ): SalaryRecordEntity?

  @Query(
    """
    SELECT * FROM salary_records
    WHERE workProfileId = :workProfileId
      AND id != :excludeId
      AND cycleStartDate <= :cycleEndDate
      AND cycleEndDate >= :cycleStartDate
    """
  )
  suspend fun getOverlappingCycles(
    workProfileId: Long,
    cycleStartDate: String,
    cycleEndDate: String,
    excludeId: Long = -1L
  ): List<SalaryRecordEntity>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(record: SalaryRecordEntity): Long

  @Update
  suspend fun update(record: SalaryRecordEntity)
}

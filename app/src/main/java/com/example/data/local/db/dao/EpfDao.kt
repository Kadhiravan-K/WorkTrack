package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.db.entity.EpfRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface EpfDao {
  @Query("SELECT * FROM epf_records WHERE workProfileId = :workProfileId ORDER BY periodStartDate DESC")
  fun observeEpfRecordsForProfile(workProfileId: Long): Flow<List<EpfRecordEntity>>

  @Query("SELECT * FROM epf_records WHERE id = :epfId")
  suspend fun getById(epfId: Long): EpfRecordEntity?

  @Query(
    """
    SELECT * FROM epf_records
    WHERE workProfileId = :workProfileId
      AND periodStartDate = :periodStartDate
      AND periodEndDate = :periodEndDate
    LIMIT 1
    """
  )
  suspend fun getByPeriod(
    workProfileId: Long,
    periodStartDate: String,
    periodEndDate: String
  ): EpfRecordEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(record: EpfRecordEntity): Long

  @Update
  suspend fun update(record: EpfRecordEntity)
}

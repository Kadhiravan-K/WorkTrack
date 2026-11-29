package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.db.entity.AuditLogEntryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AuditLogDao {
  @Query("SELECT * FROM audit_log_entries WHERE workProfileId = :workProfileId ORDER BY createdAtEpochMs DESC, id DESC")
  fun observeForProfile(workProfileId: Long): Flow<List<AuditLogEntryEntity>>

  @Query(
    """
    SELECT * FROM audit_log_entries
    WHERE workProfileId = :workProfileId
      AND entityType = :entityType
      AND entityId = :entityId
    ORDER BY createdAtEpochMs DESC, id DESC
    """
  )
  fun observeForEntity(
    workProfileId: Long,
    entityType: String,
    entityId: Long
  ): Flow<List<AuditLogEntryEntity>>

  @Query("SELECT COUNT(*) FROM audit_log_entries")
  fun observeTotalAuditCount(): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(entry: AuditLogEntryEntity): Long
}

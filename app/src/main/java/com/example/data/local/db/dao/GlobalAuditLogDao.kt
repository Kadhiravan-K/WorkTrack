package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.db.entity.GlobalAuditLogEntryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface GlobalAuditLogDao {
  @Query("SELECT * FROM global_audit_log_entries ORDER BY createdAtEpochMs DESC, id DESC")
  fun observeAll(): Flow<List<GlobalAuditLogEntryEntity>>

  @Query(
    """
    SELECT * FROM global_audit_log_entries
    WHERE entityType = :entityType
      AND entityId = :entityId
    ORDER BY createdAtEpochMs DESC, id DESC
    """
  )
  fun observeForEntity(
    entityType: String,
    entityId: Long
  ): Flow<List<GlobalAuditLogEntryEntity>>

  @Query(
    """
    SELECT * FROM global_audit_log_entries
    WHERE entityType = :entityType
      AND entityId = :entityId
    ORDER BY createdAtEpochMs DESC, id DESC
    """
  )
  suspend fun getForEntity(
    entityType: String,
    entityId: Long
  ): List<GlobalAuditLogEntryEntity>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(entry: GlobalAuditLogEntryEntity): Long
}

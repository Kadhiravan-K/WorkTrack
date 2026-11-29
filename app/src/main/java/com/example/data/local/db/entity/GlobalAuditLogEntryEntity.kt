package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Audit trail table for app-wide shared lookup records (Kit Locations, Commute Places,
 * Travel Modes) that are not owned by any single Work Profile.
 */
@Entity(
  tableName = "global_audit_log_entries",
  indices = [
    Index(value = ["entityType", "entityId"]),
    Index(value = ["createdAtEpochMs"])
  ]
)
data class GlobalAuditLogEntryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val entityType: String,
  val entityId: Long,
  val action: String,
  val fieldChangesJson: String,
  val reason: String,
  val createdAtEpochMs: Long
)

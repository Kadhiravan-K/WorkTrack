package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "audit_log_entries",
  foreignKeys = [
    ForeignKey(
      entity = WorkProfileEntity::class,
      parentColumns = ["id"],
      childColumns = ["workProfileId"],
      onDelete = ForeignKey.RESTRICT
    )
  ],
  indices = [
    Index(value = ["workProfileId", "entityType", "entityId"]),
    Index(value = ["createdAtEpochMs"])
  ]
)
data class AuditLogEntryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val workProfileId: Long,
  val entityType: String,
  val entityId: Long,
  val action: String,
  val fieldChangesJson: String,
  val reason: String,
  val createdAtEpochMs: Long
)

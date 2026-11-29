package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "shift_templates",
  foreignKeys = [
    ForeignKey(
      entity = WorkProfileEntity::class,
      parentColumns = ["id"],
      childColumns = ["workProfileId"],
      onDelete = ForeignKey.RESTRICT
    )
  ],
  indices = [Index(value = ["workProfileId", "isArchived"])]
)
data class ShiftTemplateEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val workProfileId: Long,
  val name: String,
  val startMinutesFromMidnight: Int,
  val durationMinutes: Int,
  val breakMinutes: Int,
  val graceLateMinutes: Int,
  val halfDayThresholdMinutes: Int,
  val overtimeEnabled: Boolean,
  val overtimeThresholdMinutes: Int,
  val overtimeMultiplierBps: Int,
  val isDefault: Boolean,
  val isArchived: Boolean,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long
)

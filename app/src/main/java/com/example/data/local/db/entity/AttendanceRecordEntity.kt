package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Session-based attendance record.
 * Multiple shifts on the same (workProfileId, workDate) are supported via sessionSequence
 * and optional shiftTemplateId; there is deliberately no unique index on (workProfileId, workDate).
 */
@Entity(
  tableName = "attendance_records",
  foreignKeys = [
    ForeignKey(
      entity = WorkProfileEntity::class,
      parentColumns = ["id"],
      childColumns = ["workProfileId"],
      onDelete = ForeignKey.RESTRICT
    ),
    ForeignKey(
      entity = PolicyVersionEntity::class,
      parentColumns = ["id"],
      childColumns = ["policyVersionId"],
      onDelete = ForeignKey.RESTRICT
    ),
    ForeignKey(
      entity = ShiftTemplateEntity::class,
      parentColumns = ["id"],
      childColumns = ["shiftTemplateId"],
      onDelete = ForeignKey.SET_NULL
    )
  ],
  indices = [
    Index(value = ["workProfileId", "workDate", "sessionSequence"], unique = true),
    Index(value = ["workProfileId", "status"]),
    Index(value = ["policyVersionId"]),
    Index(value = ["shiftTemplateId"])
  ]
)
data class AttendanceRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val workProfileId: Long,
  val shiftTemplateId: Long?,
  val policyVersionId: Long,
  val workDate: String,
  val sessionSequence: Int,
  val profileTimeZoneId: String,
  val status: String,
  val clockInEpochMs: Long?,
  val clockInOffsetSeconds: Int?,
  val clockOutEpochMs: Long?,
  val clockOutOffsetSeconds: Int?,
  val workedMinutes: Int?,
  val overtimeMinutes: Int,
  val overtimeOverridden: Boolean,
  val isLate: Boolean,
  val canteenUsedCount: Int,
  val isCorrected: Boolean,
  val notes: String?,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long
)

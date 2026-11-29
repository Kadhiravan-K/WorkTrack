package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "leave_records",
  foreignKeys = [
    ForeignKey(
      entity = WorkProfileEntity::class,
      parentColumns = ["id"],
      childColumns = ["workProfileId"],
      onDelete = ForeignKey.RESTRICT
    ),
    ForeignKey(
      entity = AttendanceRecordEntity::class,
      parentColumns = ["id"],
      childColumns = ["linkedAttendanceId"],
      onDelete = ForeignKey.SET_NULL
    )
  ],
  indices = [
    Index(value = ["workProfileId", "date"]),
    Index(value = ["linkedAttendanceId"])
  ]
)
data class LeaveRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val workProfileId: Long,
  val date: String,
  val leaveType: String,
  val customTypeName: String?,
  val dayFraction: String,
  val linkedAttendanceId: Long?,
  val expiresOn: String?,
  val reason: String?,
  val createdAtEpochMs: Long
)

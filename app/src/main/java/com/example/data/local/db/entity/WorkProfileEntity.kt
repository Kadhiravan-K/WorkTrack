package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "work_profiles",
  indices = [Index(value = ["isArchived", "isActive"])]
)
data class WorkProfileEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val employerName: String,
  val roleTitle: String?,
  val currencyCode: String,
  val timeZoneId: String,
  val joinDate: String,
  val exitDate: String?,
  val isActive: Boolean,
  val isArchived: Boolean,
  val notes: String?,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long
)

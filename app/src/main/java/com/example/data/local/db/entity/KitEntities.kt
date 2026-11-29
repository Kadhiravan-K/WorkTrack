package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "kit_locations",
  indices = [
    Index(value = ["seedKey"], unique = true),
    Index(value = ["isArchived", "sortOrder"])
  ]
)
data class KitLocationEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val seedKey: String? = null,
  val sortOrder: Int = 0,
  val isArchived: Boolean = false,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long
)

@Entity(
  tableName = "kit_items",
  foreignKeys = [
    ForeignKey(
      entity = WorkProfileEntity::class,
      parentColumns = ["id"],
      childColumns = ["workProfileId"],
      onDelete = ForeignKey.RESTRICT
    ),
    ForeignKey(
      entity = KitLocationEntity::class,
      parentColumns = ["id"],
      childColumns = ["currentLocationId"],
      onDelete = ForeignKey.RESTRICT
    )
  ],
  indices = [
    Index(value = ["workProfileId", "name"]),
    Index(value = ["currentLocationId"])
  ]
)
data class KitItemEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val workProfileId: Long,
  val name: String,
  val description: String? = null,
  val issuedBy: String? = null,
  val issueDate: String? = null,
  val currentLocationId: Long,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long
)

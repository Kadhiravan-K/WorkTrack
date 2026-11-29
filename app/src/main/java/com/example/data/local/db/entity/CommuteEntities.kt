package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "commute_places",
  indices = [
    Index(value = ["seedKey"], unique = true),
    Index(value = ["isArchived", "sortOrder"])
  ]
)
data class CommutePlaceEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val seedKey: String? = null,
  val sortOrder: Int = 0,
  val isArchived: Boolean = false,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long
)

@Entity(
  tableName = "commute_modes",
  indices = [
    Index(value = ["seedKey"], unique = true),
    Index(value = ["isArchived", "sortOrder"])
  ]
)
data class CommuteModeEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val seedKey: String? = null,
  val sortOrder: Int = 0,
  val isArchived: Boolean = false,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long
)

@Entity(
  tableName = "daily_commute_records",
  foreignKeys = [
    ForeignKey(
      entity = WorkProfileEntity::class,
      parentColumns = ["id"],
      childColumns = ["workProfileId"],
      onDelete = ForeignKey.RESTRICT
    ),
    ForeignKey(
      entity = CommutePlaceEntity::class,
      parentColumns = ["id"],
      childColumns = ["outboundPickupPlaceId"],
      onDelete = ForeignKey.RESTRICT
    ),
    ForeignKey(
      entity = CommutePlaceEntity::class,
      parentColumns = ["id"],
      childColumns = ["outboundDropPlaceId"],
      onDelete = ForeignKey.RESTRICT
    ),
    ForeignKey(
      entity = CommuteModeEntity::class,
      parentColumns = ["id"],
      childColumns = ["outboundModeId"],
      onDelete = ForeignKey.RESTRICT
    ),
    ForeignKey(
      entity = CommutePlaceEntity::class,
      parentColumns = ["id"],
      childColumns = ["returnPickupPlaceId"],
      onDelete = ForeignKey.RESTRICT
    ),
    ForeignKey(
      entity = CommutePlaceEntity::class,
      parentColumns = ["id"],
      childColumns = ["returnDropPlaceId"],
      onDelete = ForeignKey.RESTRICT
    ),
    ForeignKey(
      entity = CommuteModeEntity::class,
      parentColumns = ["id"],
      childColumns = ["returnModeId"],
      onDelete = ForeignKey.RESTRICT
    )
  ],
  indices = [
    Index(value = ["workProfileId", "travelDate"], unique = true),
    Index(value = ["outboundPickupPlaceId"]),
    Index(value = ["outboundDropPlaceId"]),
    Index(value = ["outboundModeId"]),
    Index(value = ["returnPickupPlaceId"]),
    Index(value = ["returnDropPlaceId"]),
    Index(value = ["returnModeId"])
  ]
)
data class DailyCommuteRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val workProfileId: Long,
  val travelDate: String,
  val outboundPickupPlaceId: Long? = null,
  val outboundPickupNameSnapshot: String? = null,
  val outboundDropPlaceId: Long? = null,
  val outboundDropNameSnapshot: String? = null,
  val outboundModeId: Long? = null,
  val outboundModeNameSnapshot: String? = null,
  val outboundProviderOrPerson: String? = null,
  val outboundNotes: String? = null,
  val returnPickupPlaceId: Long? = null,
  val returnPickupNameSnapshot: String? = null,
  val returnDropPlaceId: Long? = null,
  val returnDropNameSnapshot: String? = null,
  val returnModeId: Long? = null,
  val returnModeNameSnapshot: String? = null,
  val returnProviderOrPerson: String? = null,
  val returnNotes: String? = null,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long
)

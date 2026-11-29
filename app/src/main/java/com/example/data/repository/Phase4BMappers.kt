package com.example.data.repository

import com.example.core.time.DateTimeUtils
import com.example.data.local.db.entity.CommuteModeEntity
import com.example.data.local.db.entity.CommutePlaceEntity
import com.example.data.local.db.entity.DailyCommuteRecordEntity
import com.example.data.local.db.entity.GlobalAuditLogEntryEntity
import com.example.data.local.db.entity.KitItemEntity
import com.example.data.local.db.entity.KitLocationEntity
import com.example.domain.commute.CommuteJourney
import com.example.domain.commute.CommuteMode
import com.example.domain.commute.CommutePlace
import com.example.domain.commute.DailyCommuteRecord
import com.example.domain.kit.KitItem
import com.example.domain.kit.KitLocation
import com.example.domain.model.AuditAction
import com.example.domain.model.AuditEntityType
import com.example.domain.model.GlobalAuditLogEntry

fun GlobalAuditLogEntryEntity.toDomain(): GlobalAuditLogEntry = GlobalAuditLogEntry(
  id = id,
  entityType = AuditEntityType.valueOf(entityType),
  entityId = entityId,
  action = AuditAction.valueOf(action),
  fieldChangesJson = fieldChangesJson,
  reason = reason,
  createdAtEpochMs = createdAtEpochMs
)

fun GlobalAuditLogEntry.toEntity(): GlobalAuditLogEntryEntity = GlobalAuditLogEntryEntity(
  id = id,
  entityType = entityType.name,
  entityId = entityId,
  action = action.name,
  fieldChangesJson = fieldChangesJson,
  reason = reason,
  createdAtEpochMs = createdAtEpochMs
)

fun KitLocationEntity.toDomain(): KitLocation = KitLocation(
  id = id,
  name = name,
  seedKey = seedKey,
  sortOrder = sortOrder,
  isArchived = isArchived,
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs
)

fun KitLocation.toEntity(): KitLocationEntity = KitLocationEntity(
  id = id,
  name = name,
  seedKey = seedKey,
  sortOrder = sortOrder,
  isArchived = isArchived,
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs
)

fun KitItemEntity.toDomain(): KitItem = KitItem(
  id = id,
  workProfileId = workProfileId,
  name = name,
  description = description,
  issuedBy = issuedBy,
  issueDate = issueDate?.let(DateTimeUtils::parseIsoDate),
  currentLocationId = currentLocationId,
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs
)

fun KitItem.toEntity(): KitItemEntity = KitItemEntity(
  id = id,
  workProfileId = workProfileId,
  name = name,
  description = description,
  issuedBy = issuedBy,
  issueDate = issueDate?.let(DateTimeUtils::formatIsoDate),
  currentLocationId = currentLocationId,
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs
)

fun CommutePlaceEntity.toDomain(): CommutePlace = CommutePlace(
  id = id,
  name = name,
  seedKey = seedKey,
  sortOrder = sortOrder,
  isArchived = isArchived,
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs
)

fun CommutePlace.toEntity(): CommutePlaceEntity = CommutePlaceEntity(
  id = id,
  name = name,
  seedKey = seedKey,
  sortOrder = sortOrder,
  isArchived = isArchived,
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs
)

fun CommuteModeEntity.toDomain(): CommuteMode = CommuteMode(
  id = id,
  name = name,
  seedKey = seedKey,
  sortOrder = sortOrder,
  isArchived = isArchived,
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs
)

fun CommuteMode.toEntity(): CommuteModeEntity = CommuteModeEntity(
  id = id,
  name = name,
  seedKey = seedKey,
  sortOrder = sortOrder,
  isArchived = isArchived,
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs
)

fun DailyCommuteRecordEntity.toDomain(): DailyCommuteRecord {
  val outboundJourney = if (
    outboundPickupPlaceId != null &&
    outboundPickupNameSnapshot != null &&
    outboundDropPlaceId != null &&
    outboundDropNameSnapshot != null &&
    outboundModeId != null &&
    outboundModeNameSnapshot != null
  ) {
    CommuteJourney(
      pickupPlaceId = outboundPickupPlaceId,
      pickupNameSnapshot = outboundPickupNameSnapshot,
      dropPlaceId = outboundDropPlaceId,
      dropNameSnapshot = outboundDropNameSnapshot,
      modeId = outboundModeId,
      modeNameSnapshot = outboundModeNameSnapshot,
      providerOrPerson = outboundProviderOrPerson,
      notes = outboundNotes
    )
  } else {
    null
  }

  val returnLeg = if (
    returnPickupPlaceId != null &&
    returnPickupNameSnapshot != null &&
    returnDropPlaceId != null &&
    returnDropNameSnapshot != null &&
    returnModeId != null &&
    returnModeNameSnapshot != null
  ) {
    CommuteJourney(
      pickupPlaceId = returnPickupPlaceId,
      pickupNameSnapshot = returnPickupNameSnapshot,
      dropPlaceId = returnDropPlaceId,
      dropNameSnapshot = returnDropNameSnapshot,
      modeId = returnModeId,
      modeNameSnapshot = returnModeNameSnapshot,
      providerOrPerson = returnProviderOrPerson,
      notes = returnNotes
    )
  } else {
    null
  }

  return DailyCommuteRecord(
    id = id,
    workProfileId = workProfileId,
    travelDate = DateTimeUtils.parseIsoDate(travelDate),
    outbound = outboundJourney,
    returnJourney = returnLeg,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs
  )
}

fun DailyCommuteRecord.toEntity(): DailyCommuteRecordEntity = DailyCommuteRecordEntity(
  id = id,
  workProfileId = workProfileId,
  travelDate = DateTimeUtils.formatIsoDate(travelDate),
  outboundPickupPlaceId = outbound?.pickupPlaceId,
  outboundPickupNameSnapshot = outbound?.pickupNameSnapshot,
  outboundDropPlaceId = outbound?.dropPlaceId,
  outboundDropNameSnapshot = outbound?.dropNameSnapshot,
  outboundModeId = outbound?.modeId,
  outboundModeNameSnapshot = outbound?.modeNameSnapshot,
  outboundProviderOrPerson = outbound?.providerOrPerson,
  outboundNotes = outbound?.notes,
  returnPickupPlaceId = returnJourney?.pickupPlaceId,
  returnPickupNameSnapshot = returnJourney?.pickupNameSnapshot,
  returnDropPlaceId = returnJourney?.dropPlaceId,
  returnDropNameSnapshot = returnJourney?.dropNameSnapshot,
  returnModeId = returnJourney?.modeId,
  returnModeNameSnapshot = returnJourney?.modeNameSnapshot,
  returnProviderOrPerson = returnJourney?.providerOrPerson,
  returnNotes = returnJourney?.notes,
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs
)

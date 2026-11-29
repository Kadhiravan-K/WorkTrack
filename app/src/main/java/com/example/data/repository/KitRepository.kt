package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.db.WorkTrackDatabase
import com.example.data.local.db.entity.AuditLogEntryEntity
import com.example.data.local.db.entity.GlobalAuditLogEntryEntity
import com.example.domain.kit.KitItem
import com.example.domain.kit.KitItemWithLocation
import com.example.domain.kit.KitLocation
import com.example.domain.kit.KitValidationResult
import com.example.domain.kit.KitValidator
import com.example.domain.model.AuditAction
import com.example.domain.model.AuditEntityType
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

data class AddKitItemRequest(
  val workProfileId: Long,
  val name: String,
  val description: String? = null,
  val issuedBy: String? = null,
  val issueDate: LocalDate? = null,
  val currentLocationId: Long,
  val auditReason: String? = null,
  val nowEpochMs: Long
)

data class UpdateKitItemRequest(
  val itemId: Long,
  val name: String,
  val description: String? = null,
  val issuedBy: String? = null,
  val issueDate: LocalDate? = null,
  val currentLocationId: Long,
  val auditReason: String? = null,
  val nowEpochMs: Long
)

/**
 * Offline repository for Personal Kit & Tools.
 * - Shared Kit Locations are audited atomically in global_audit_log_entries (no employer attribution).
 * - Profile-scoped Kit Items are audited atomically in audit_log_entries with workProfileId.
 */
class KitRepository(
  private val database: WorkTrackDatabase
) {
  private val kitDao = database.kitDao()
  private val workProfileDao = database.workProfileDao()
  private val auditLogDao = database.auditLogDao()
  private val globalAuditLogDao = database.globalAuditLogDao()

  // --- Shared Kit Locations (app-wide) ---

  fun observeAllLocations(): Flow<List<KitLocation>> =
    kitDao.observeAllLocations().map { list -> list.map { it.toDomain() } }

  fun observeActiveLocations(): Flow<List<KitLocation>> =
    kitDao.observeActiveLocations().map { list -> list.map { it.toDomain() } }

  suspend fun getAllLocations(): List<KitLocation> =
    kitDao.getAllLocations().map { it.toDomain() }

  suspend fun getLocationById(locationId: Long): KitLocation? =
    kitDao.getLocationById(locationId)?.toDomain()

  suspend fun addLocation(
    name: String,
    nowEpochMs: Long,
    reason: String? = null
  ): Result<KitLocation> = runCatching {
    database.withTransaction {
      val existing = kitDao.getAllLocations().map { it.toDomain() }
      enforceValid(KitValidator.validateLocationName(name, existing))

      val cleanedName = name.trim()
      val nextSortOrder = kitDao.getMaxLocationSortOrder() + 1
      val candidate = KitLocation(
        name = cleanedName,
        seedKey = null,
        sortOrder = nextSortOrder,
        isArchived = false,
        createdAtEpochMs = nowEpochMs,
        updatedAtEpochMs = nowEpochMs
      )
      val savedId = kitDao.insertLocation(candidate.toEntity())
      val saved = candidate.copy(id = savedId)

      globalAuditLogDao.insert(
        GlobalAuditLogEntryEntity(
          entityType = AuditEntityType.KIT_LOCATION.name,
          entityId = savedId,
          action = AuditAction.CREATE.name,
          fieldChangesJson = KitAndCommuteAuditHelper.kitLocationCreateJson(saved),
          reason = reason?.trim()?.ifEmpty { null } ?: "Added kit location '${saved.name}'",
          createdAtEpochMs = nowEpochMs
        )
      )
      saved
    }
  }

  suspend fun renameLocation(
    locationId: Long,
    newName: String,
    nowEpochMs: Long,
    reason: String? = null
  ): Result<KitLocation> = runCatching {
    database.withTransaction {
      val existing = kitDao.getLocationById(locationId)?.toDomain()
        ?: throw IllegalArgumentException("Kit Location $locationId not found.")
      require(!existing.isArchived) {
        "Cannot rename archived Kit Location '${existing.name}'. Restore it first."
      }
      val allLocations = kitDao.getAllLocations().map { it.toDomain() }
      enforceValid(KitValidator.validateLocationName(newName, allLocations, excludeLocationId = locationId))

      val updated = existing.copy(
        name = newName.trim(),
        updatedAtEpochMs = nowEpochMs
      )
      kitDao.updateLocation(updated.toEntity())

      globalAuditLogDao.insert(
        GlobalAuditLogEntryEntity(
          entityType = AuditEntityType.KIT_LOCATION.name,
          entityId = existing.id,
          action = AuditAction.UPDATE.name,
          fieldChangesJson = KitAndCommuteAuditHelper.kitLocationChangeJson(existing, updated),
          reason = reason?.trim()?.ifEmpty { null }
            ?: "Renamed kit location '${existing.name}' to '${updated.name}'",
          createdAtEpochMs = nowEpochMs
        )
      )
      updated
    }
  }

  /**
   * Soft-archives a shared Kit Location instead of deleting it.
   * Blocks archiving the last active Kit Location and leaves any assigned Kit Items untouched.
   */
  suspend fun archiveLocation(
    locationId: Long,
    nowEpochMs: Long,
    reason: String? = null
  ): Result<KitLocation> = runCatching {
    database.withTransaction {
      val existing = kitDao.getLocationById(locationId)?.toDomain()
        ?: throw IllegalArgumentException("Kit Location $locationId not found.")
      val allLocations = kitDao.getAllLocations().map { it.toDomain() }
      enforceValid(KitValidator.validateArchiveLocation(existing, allLocations))

      val updated = existing.copy(
        isArchived = true,
        updatedAtEpochMs = nowEpochMs
      )
      kitDao.updateLocation(updated.toEntity())

      globalAuditLogDao.insert(
        GlobalAuditLogEntryEntity(
          entityType = AuditEntityType.KIT_LOCATION.name,
          entityId = existing.id,
          action = AuditAction.ARCHIVE.name,
          fieldChangesJson = KitAndCommuteAuditHelper.kitLocationChangeJson(existing, updated),
          reason = reason?.trim()?.ifEmpty { null } ?: "Removed kit location '${existing.name}'",
          createdAtEpochMs = nowEpochMs
        )
      )
      updated
    }
  }

  suspend fun restoreLocation(
    locationId: Long,
    nowEpochMs: Long,
    reason: String? = null
  ): Result<KitLocation> = runCatching {
    database.withTransaction {
      val existing = kitDao.getLocationById(locationId)?.toDomain()
        ?: throw IllegalArgumentException("Kit Location $locationId not found.")
      require(existing.isArchived) {
        "Kit Location '${existing.name}' is already active."
      }
      val allLocations = kitDao.getAllLocations().map { it.toDomain() }
      enforceValid(
        KitValidator.validateLocationName(existing.name, allLocations, excludeLocationId = locationId)
      )

      val updated = existing.copy(
        isArchived = false,
        updatedAtEpochMs = nowEpochMs
      )
      kitDao.updateLocation(updated.toEntity())

      globalAuditLogDao.insert(
        GlobalAuditLogEntryEntity(
          entityType = AuditEntityType.KIT_LOCATION.name,
          entityId = existing.id,
          action = AuditAction.RESTORE.name,
          fieldChangesJson = KitAndCommuteAuditHelper.kitLocationChangeJson(existing, updated),
          reason = reason?.trim()?.ifEmpty { null } ?: "Restored kit location '${existing.name}'",
          createdAtEpochMs = nowEpochMs
        )
      )
      updated
    }
  }

  // --- Profile-Scoped Kit Items ---

  fun observeItemsForProfile(workProfileId: Long): Flow<List<KitItem>> =
    kitDao.observeItemsForProfile(workProfileId).map { list -> list.map { it.toDomain() } }

  fun observeItemsWithLocations(workProfileId: Long): Flow<List<KitItemWithLocation>> =
    combine(
      observeItemsForProfile(workProfileId),
      observeAllLocations()
    ) { items, locations ->
      val byId = locations.associateBy { it.id }
      items.mapNotNull { item ->
        val loc = byId[item.currentLocationId] ?: return@mapNotNull null
        KitItemWithLocation(item = item, location = loc)
      }
    }

  suspend fun getItemsForProfile(workProfileId: Long): List<KitItem> =
    kitDao.getItemsForProfile(workProfileId).map { it.toDomain() }

  suspend fun getItemById(itemId: Long): KitItem? =
    kitDao.getItemById(itemId)?.toDomain()

  suspend fun addItem(request: AddKitItemRequest): Result<KitItem> = runCatching {
    database.withTransaction {
      val profile = workProfileDao.getProfileById(request.workProfileId)?.toDomain()
        ?: throw IllegalArgumentException("Work Profile ${request.workProfileId} not found.")
      require(!profile.isArchived) {
        "Cannot add kit items under archived Work Profile '${profile.employerName}'."
      }

      val location = kitDao.getLocationById(request.currentLocationId)?.toDomain()
      enforceValid(
        KitValidator.validateItemInput(
          name = request.name,
          currentLocation = location,
          allowArchivedLocationIfUnchanged = false
        )
      )

      val candidate = KitItem(
        workProfileId = request.workProfileId,
        name = request.name.trim(),
        description = KitValidator.normalizeOptionalText(request.description),
        issuedBy = KitValidator.normalizeOptionalText(request.issuedBy),
        issueDate = request.issueDate,
        currentLocationId = request.currentLocationId,
        createdAtEpochMs = request.nowEpochMs,
        updatedAtEpochMs = request.nowEpochMs
      )
      val savedId = kitDao.insertItem(candidate.toEntity())
      val saved = candidate.copy(id = savedId)

      auditLogDao.insert(
        AuditLogEntryEntity(
          workProfileId = request.workProfileId,
          entityType = AuditEntityType.KIT_ITEM.name,
          entityId = savedId,
          action = AuditAction.CREATE.name,
          fieldChangesJson = KitAndCommuteAuditHelper.kitItemCreateJson(saved),
          reason = request.auditReason?.trim()?.ifEmpty { null }
            ?: "Added kit item '${saved.name}' at '${location!!.name}'",
          createdAtEpochMs = request.nowEpochMs
        )
      )
      saved
    }
  }

  suspend fun updateItem(request: UpdateKitItemRequest): Result<KitItem> = runCatching {
    database.withTransaction {
      val existing = kitDao.getItemById(request.itemId)?.toDomain()
        ?: throw IllegalArgumentException("Kit Item ${request.itemId} not found.")
      val profile = workProfileDao.getProfileById(existing.workProfileId)?.toDomain()
        ?: throw IllegalArgumentException("Work Profile ${existing.workProfileId} not found.")
      require(!profile.isArchived) {
        "Cannot edit kit items under archived Work Profile '${profile.employerName}'."
      }

      val targetLocation = kitDao.getLocationById(request.currentLocationId)?.toDomain()
      enforceValid(
        KitValidator.validateItemInput(
          name = request.name,
          currentLocation = targetLocation,
          allowArchivedLocationIfUnchanged = true,
          existingLocationId = existing.currentLocationId
        )
      )

      val updated = existing.copy(
        name = request.name.trim(),
        description = KitValidator.normalizeOptionalText(request.description),
        issuedBy = KitValidator.normalizeOptionalText(request.issuedBy),
        issueDate = request.issueDate,
        currentLocationId = request.currentLocationId,
        updatedAtEpochMs = request.nowEpochMs
      )
      kitDao.updateItem(updated.toEntity())

      auditLogDao.insert(
        AuditLogEntryEntity(
          workProfileId = existing.workProfileId,
          entityType = AuditEntityType.KIT_ITEM.name,
          entityId = existing.id,
          action = AuditAction.UPDATE.name,
          fieldChangesJson = KitAndCommuteAuditHelper.kitItemChangeJson(existing, updated),
          reason = request.auditReason?.trim()?.ifEmpty { null }
            ?: "Updated kit item '${updated.name}'",
          createdAtEpochMs = request.nowEpochMs
        )
      )
      updated
    }
  }

  suspend fun moveItemLocation(
    itemId: Long,
    newLocationId: Long,
    nowEpochMs: Long,
    reason: String? = null
  ): Result<KitItem> = runCatching {
    database.withTransaction {
      val existing = kitDao.getItemById(itemId)?.toDomain()
        ?: throw IllegalArgumentException("Kit Item $itemId not found.")
      val profile = workProfileDao.getProfileById(existing.workProfileId)?.toDomain()
        ?: throw IllegalArgumentException("Work Profile ${existing.workProfileId} not found.")
      require(!profile.isArchived) {
        "Cannot move kit items under archived Work Profile '${profile.employerName}'."
      }

      val targetLocation = kitDao.getLocationById(newLocationId)?.toDomain()
        ?: throw IllegalArgumentException("Kit Location $newLocationId not found.")
      require(!targetLocation.isArchived) {
        "Location '${targetLocation.name}' is archived. Choose an active location."
      }

      if (existing.currentLocationId == newLocationId) {
        return@withTransaction existing
      }

      val updated = existing.copy(
        currentLocationId = newLocationId,
        updatedAtEpochMs = nowEpochMs
      )
      kitDao.updateItem(updated.toEntity())

      auditLogDao.insert(
        AuditLogEntryEntity(
          workProfileId = existing.workProfileId,
          entityType = AuditEntityType.KIT_ITEM.name,
          entityId = existing.id,
          action = AuditAction.UPDATE.name,
          fieldChangesJson = KitAndCommuteAuditHelper.kitItemChangeJson(existing, updated),
          reason = reason?.trim()?.ifEmpty { null }
            ?: "Moved '${existing.name}' to '${targetLocation.name}'",
          createdAtEpochMs = nowEpochMs
        )
      )
      updated
    }
  }

  suspend fun deleteItem(
    itemId: Long,
    auditReason: String,
    nowEpochMs: Long
  ): Result<KitItem> = runCatching {
    val trimmedReason = auditReason.trim()
    require(trimmedReason.isNotEmpty()) {
      "A non-blank audit reason is required when deleting a kit item."
    }

    database.withTransaction {
      val existing = kitDao.getItemById(itemId)?.toDomain()
        ?: throw IllegalArgumentException("Kit Item $itemId not found.")
      val profile = workProfileDao.getProfileById(existing.workProfileId)?.toDomain()
        ?: throw IllegalArgumentException("Work Profile ${existing.workProfileId} not found.")
      require(!profile.isArchived) {
        "Cannot delete kit items under archived Work Profile '${profile.employerName}'."
      }

      auditLogDao.insert(
        AuditLogEntryEntity(
          workProfileId = existing.workProfileId,
          entityType = AuditEntityType.KIT_ITEM.name,
          entityId = existing.id,
          action = AuditAction.CORRECT.name,
          fieldChangesJson = KitAndCommuteAuditHelper.kitItemRemoveJson(existing),
          reason = trimmedReason,
          createdAtEpochMs = nowEpochMs
        )
      )
      kitDao.deleteItemById(existing.id)
      existing
    }
  }

  private fun enforceValid(result: KitValidationResult) {
    if (result is KitValidationResult.Invalid) {
      throw IllegalArgumentException(result.message)
    }
  }
}

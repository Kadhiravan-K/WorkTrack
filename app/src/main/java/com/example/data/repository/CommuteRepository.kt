package com.example.data.repository

import androidx.room.withTransaction
import com.example.core.time.DateTimeUtils
import com.example.data.local.db.WorkTrackDatabase
import com.example.data.local.db.entity.AuditLogEntryEntity
import com.example.data.local.db.entity.GlobalAuditLogEntryEntity
import com.example.domain.commute.CommuteJourney
import com.example.domain.commute.CommuteJourneyInput
import com.example.domain.commute.CommuteMode
import com.example.domain.commute.CommutePlace
import com.example.domain.commute.CommuteValidationResult
import com.example.domain.commute.CommuteValidator
import com.example.domain.commute.DailyCommuteRecord
import com.example.domain.model.AuditAction
import com.example.domain.model.AuditEntityType
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class SaveDailyCommuteRequest(
  val recordId: Long? = null,
  val workProfileId: Long,
  val travelDate: LocalDate,
  val outbound: CommuteJourneyInput? = null,
  val returnJourney: CommuteJourneyInput? = null,
  val auditReason: String? = null,
  val nowEpochMs: Long
)

data class SaveDailyCommuteOutcome(
  val record: DailyCommuteRecord,
  val warnings: List<String>,
  val wasUpdate: Boolean
)

/**
 * Offline repository for Daily Pickup & Drop / Commute Tracker.
 * - Shared Commute Places and Travel Modes are audited atomically in global_audit_log_entries.
 * - Profile-scoped Daily Commute Records are audited atomically in audit_log_entries with workProfileId.
 * - Historical display-name snapshots (*NameSnapshot) are preserved immutably on save so renaming or
 *   archiving shared places/modes never rewrites historical commute logs.
 */
class CommuteRepository(
  private val database: WorkTrackDatabase
) {
  private val commuteDao = database.commuteDao()
  private val workProfileDao = database.workProfileDao()
  private val auditLogDao = database.auditLogDao()
  private val globalAuditLogDao = database.globalAuditLogDao()

  // --- Shared Commute Places (app-wide) ---

  fun observeAllPlaces(): Flow<List<CommutePlace>> =
    commuteDao.observeAllPlaces().map { list -> list.map { it.toDomain() } }

  fun observeActivePlaces(): Flow<List<CommutePlace>> =
    commuteDao.observeActivePlaces().map { list -> list.map { it.toDomain() } }

  suspend fun getAllPlaces(): List<CommutePlace> =
    commuteDao.getAllPlaces().map { it.toDomain() }

  suspend fun addPlace(
    name: String,
    nowEpochMs: Long,
    reason: String? = null
  ): Result<CommutePlace> = runCatching {
    database.withTransaction {
      val existing = commuteDao.getAllPlaces().map { it.toDomain() }
      enforceValid(CommuteValidator.validatePlaceName(name, existing))

      val nextSortOrder = commuteDao.getMaxPlaceSortOrder() + 1
      val candidate = CommutePlace(
        name = name.trim(),
        seedKey = null,
        sortOrder = nextSortOrder,
        isArchived = false,
        createdAtEpochMs = nowEpochMs,
        updatedAtEpochMs = nowEpochMs
      )
      val savedId = commuteDao.insertPlace(candidate.toEntity())
      val saved = candidate.copy(id = savedId)

      globalAuditLogDao.insert(
        GlobalAuditLogEntryEntity(
          entityType = AuditEntityType.COMMUTE_PLACE.name,
          entityId = savedId,
          action = AuditAction.CREATE.name,
          fieldChangesJson = KitAndCommuteAuditHelper.commutePlaceCreateJson(saved),
          reason = reason?.trim()?.ifEmpty { null } ?: "Added saved place '${saved.name}'",
          createdAtEpochMs = nowEpochMs
        )
      )
      saved
    }
  }

  suspend fun renamePlace(
    placeId: Long,
    newName: String,
    nowEpochMs: Long,
    reason: String? = null
  ): Result<CommutePlace> = runCatching {
    database.withTransaction {
      val existing = commuteDao.getPlaceById(placeId)?.toDomain()
        ?: throw IllegalArgumentException("Saved Place $placeId not found.")
      require(!existing.isArchived) {
        "Cannot rename archived Saved Place '${existing.name}'. Restore it first."
      }
      val allPlaces = commuteDao.getAllPlaces().map { it.toDomain() }
      enforceValid(CommuteValidator.validatePlaceName(newName, allPlaces, excludePlaceId = placeId))

      val updated = existing.copy(
        name = newName.trim(),
        updatedAtEpochMs = nowEpochMs
      )
      commuteDao.updatePlace(updated.toEntity())

      globalAuditLogDao.insert(
        GlobalAuditLogEntryEntity(
          entityType = AuditEntityType.COMMUTE_PLACE.name,
          entityId = existing.id,
          action = AuditAction.UPDATE.name,
          fieldChangesJson = KitAndCommuteAuditHelper.commutePlaceChangeJson(existing, updated),
          reason = reason?.trim()?.ifEmpty { null }
            ?: "Renamed saved place '${existing.name}' to '${updated.name}'",
          createdAtEpochMs = nowEpochMs
        )
      )
      updated
    }
  }

  suspend fun archivePlace(
    placeId: Long,
    nowEpochMs: Long,
    reason: String? = null
  ): Result<CommutePlace> = runCatching {
    database.withTransaction {
      val existing = commuteDao.getPlaceById(placeId)?.toDomain()
        ?: throw IllegalArgumentException("Saved Place $placeId not found.")
      val allPlaces = commuteDao.getAllPlaces().map { it.toDomain() }
      enforceValid(CommuteValidator.validateArchivePlace(existing, allPlaces))

      val updated = existing.copy(
        isArchived = true,
        updatedAtEpochMs = nowEpochMs
      )
      commuteDao.updatePlace(updated.toEntity())

      globalAuditLogDao.insert(
        GlobalAuditLogEntryEntity(
          entityType = AuditEntityType.COMMUTE_PLACE.name,
          entityId = existing.id,
          action = AuditAction.ARCHIVE.name,
          fieldChangesJson = KitAndCommuteAuditHelper.commutePlaceChangeJson(existing, updated),
          reason = reason?.trim()?.ifEmpty { null } ?: "Removed saved place '${existing.name}'",
          createdAtEpochMs = nowEpochMs
        )
      )
      updated
    }
  }

  suspend fun restorePlace(
    placeId: Long,
    nowEpochMs: Long,
    reason: String? = null
  ): Result<CommutePlace> = runCatching {
    database.withTransaction {
      val existing = commuteDao.getPlaceById(placeId)?.toDomain()
        ?: throw IllegalArgumentException("Saved Place $placeId not found.")
      require(existing.isArchived) {
        "Saved Place '${existing.name}' is already active."
      }
      val allPlaces = commuteDao.getAllPlaces().map { it.toDomain() }
      enforceValid(
        CommuteValidator.validatePlaceName(existing.name, allPlaces, excludePlaceId = placeId)
      )

      val updated = existing.copy(
        isArchived = false,
        updatedAtEpochMs = nowEpochMs
      )
      commuteDao.updatePlace(updated.toEntity())

      globalAuditLogDao.insert(
        GlobalAuditLogEntryEntity(
          entityType = AuditEntityType.COMMUTE_PLACE.name,
          entityId = existing.id,
          action = AuditAction.RESTORE.name,
          fieldChangesJson = KitAndCommuteAuditHelper.commutePlaceChangeJson(existing, updated),
          reason = reason?.trim()?.ifEmpty { null } ?: "Restored saved place '${existing.name}'",
          createdAtEpochMs = nowEpochMs
        )
      )
      updated
    }
  }

  // --- Shared Travel Modes (app-wide) ---

  fun observeAllModes(): Flow<List<CommuteMode>> =
    commuteDao.observeAllModes().map { list -> list.map { it.toDomain() } }

  fun observeActiveModes(): Flow<List<CommuteMode>> =
    commuteDao.observeActiveModes().map { list -> list.map { it.toDomain() } }

  suspend fun getAllModes(): List<CommuteMode> =
    commuteDao.getAllModes().map { it.toDomain() }

  suspend fun addMode(
    name: String,
    nowEpochMs: Long,
    reason: String? = null
  ): Result<CommuteMode> = runCatching {
    database.withTransaction {
      val existing = commuteDao.getAllModes().map { it.toDomain() }
      enforceValid(CommuteValidator.validateModeName(name, existing))

      val nextSortOrder = commuteDao.getMaxModeSortOrder() + 1
      val candidate = CommuteMode(
        name = name.trim(),
        seedKey = null,
        sortOrder = nextSortOrder,
        isArchived = false,
        createdAtEpochMs = nowEpochMs,
        updatedAtEpochMs = nowEpochMs
      )
      val savedId = commuteDao.insertMode(candidate.toEntity())
      val saved = candidate.copy(id = savedId)

      globalAuditLogDao.insert(
        GlobalAuditLogEntryEntity(
          entityType = AuditEntityType.COMMUTE_MODE.name,
          entityId = savedId,
          action = AuditAction.CREATE.name,
          fieldChangesJson = KitAndCommuteAuditHelper.commuteModeCreateJson(saved),
          reason = reason?.trim()?.ifEmpty { null } ?: "Added travel mode '${saved.name}'",
          createdAtEpochMs = nowEpochMs
        )
      )
      saved
    }
  }

  suspend fun renameMode(
    modeId: Long,
    newName: String,
    nowEpochMs: Long,
    reason: String? = null
  ): Result<CommuteMode> = runCatching {
    database.withTransaction {
      val existing = commuteDao.getModeById(modeId)?.toDomain()
        ?: throw IllegalArgumentException("Travel Mode $modeId not found.")
      require(!existing.isArchived) {
        "Cannot rename archived Travel Mode '${existing.name}'. Restore it first."
      }
      val allModes = commuteDao.getAllModes().map { it.toDomain() }
      enforceValid(CommuteValidator.validateModeName(newName, allModes, excludeModeId = modeId))

      val updated = existing.copy(
        name = newName.trim(),
        updatedAtEpochMs = nowEpochMs
      )
      commuteDao.updateMode(updated.toEntity())

      globalAuditLogDao.insert(
        GlobalAuditLogEntryEntity(
          entityType = AuditEntityType.COMMUTE_MODE.name,
          entityId = existing.id,
          action = AuditAction.UPDATE.name,
          fieldChangesJson = KitAndCommuteAuditHelper.commuteModeChangeJson(existing, updated),
          reason = reason?.trim()?.ifEmpty { null }
            ?: "Renamed travel mode '${existing.name}' to '${updated.name}'",
          createdAtEpochMs = nowEpochMs
        )
      )
      updated
    }
  }

  suspend fun archiveMode(
    modeId: Long,
    nowEpochMs: Long,
    reason: String? = null
  ): Result<CommuteMode> = runCatching {
    database.withTransaction {
      val existing = commuteDao.getModeById(modeId)?.toDomain()
        ?: throw IllegalArgumentException("Travel Mode $modeId not found.")
      val allModes = commuteDao.getAllModes().map { it.toDomain() }
      enforceValid(CommuteValidator.validateArchiveMode(existing, allModes))

      val updated = existing.copy(
        isArchived = true,
        updatedAtEpochMs = nowEpochMs
      )
      commuteDao.updateMode(updated.toEntity())

      globalAuditLogDao.insert(
        GlobalAuditLogEntryEntity(
          entityType = AuditEntityType.COMMUTE_MODE.name,
          entityId = existing.id,
          action = AuditAction.ARCHIVE.name,
          fieldChangesJson = KitAndCommuteAuditHelper.commuteModeChangeJson(existing, updated),
          reason = reason?.trim()?.ifEmpty { null } ?: "Removed travel mode '${existing.name}'",
          createdAtEpochMs = nowEpochMs
        )
      )
      updated
    }
  }

  suspend fun restoreMode(
    modeId: Long,
    nowEpochMs: Long,
    reason: String? = null
  ): Result<CommuteMode> = runCatching {
    database.withTransaction {
      val existing = commuteDao.getModeById(modeId)?.toDomain()
        ?: throw IllegalArgumentException("Travel Mode $modeId not found.")
      require(existing.isArchived) {
        "Travel Mode '${existing.name}' is already active."
      }
      val allModes = commuteDao.getAllModes().map { it.toDomain() }
      enforceValid(
        CommuteValidator.validateModeName(existing.name, allModes, excludeModeId = modeId)
      )

      val updated = existing.copy(
        isArchived = false,
        updatedAtEpochMs = nowEpochMs
      )
      commuteDao.updateMode(updated.toEntity())

      globalAuditLogDao.insert(
        GlobalAuditLogEntryEntity(
          entityType = AuditEntityType.COMMUTE_MODE.name,
          entityId = existing.id,
          action = AuditAction.RESTORE.name,
          fieldChangesJson = KitAndCommuteAuditHelper.commuteModeChangeJson(existing, updated),
          reason = reason?.trim()?.ifEmpty { null } ?: "Restored travel mode '${existing.name}'",
          createdAtEpochMs = nowEpochMs
        )
      )
      updated
    }
  }

  // --- Profile-Scoped Daily Commute Records ---

  fun observeRecordsForProfile(workProfileId: Long): Flow<List<DailyCommuteRecord>> =
    commuteDao.observeRecordsForProfile(workProfileId).map { list -> list.map { it.toDomain() } }

  suspend fun getRecordsForProfile(workProfileId: Long): List<DailyCommuteRecord> =
    commuteDao.getRecordsForProfile(workProfileId).map { it.toDomain() }

  suspend fun getRecordById(recordId: Long): DailyCommuteRecord? =
    commuteDao.getRecordById(recordId)?.toDomain()

  suspend fun getRecordForDate(workProfileId: Long, travelDate: LocalDate): DailyCommuteRecord? =
    commuteDao.getRecordForDate(workProfileId, DateTimeUtils.formatIsoDate(travelDate))?.toDomain()

  /**
   * Saves (creates or updates) the single daily commute record for (workProfileId, travelDate).
   * - Enforces non-archived Work Profile.
   * - Validates independently optional Outbound / Return journeys (requiring at least one).
   * - Allows identical pickup & drop with a non-blocking warning.
   * - Captures immutable display-name snapshots on new selections while preserving existing
   *   snapshots on unchanged legs so edits never silently alter historical wording.
   * - Writes the audit entry atomically to audit_log_entries under workProfileId.
   */
  suspend fun saveDailyCommute(
    request: SaveDailyCommuteRequest
  ): Result<SaveDailyCommuteOutcome> = runCatching {
    val validation = CommuteValidator.validateDailyCommute(request.outbound, request.returnJourney)
    val warnings = when (validation) {
      is CommuteValidationResult.Valid -> validation.warnings
      is CommuteValidationResult.Invalid -> throw IllegalArgumentException(validation.message)
    }

    database.withTransaction {
      val profile = workProfileDao.getProfileById(request.workProfileId)?.toDomain()
        ?: throw IllegalArgumentException("Work Profile ${request.workProfileId} not found.")
      require(!profile.isArchived) {
        "Cannot record commute under archived Work Profile '${profile.employerName}'."
      }

      val isoDate = DateTimeUtils.formatIsoDate(request.travelDate)
      val existingByDate = commuteDao.getRecordForDate(request.workProfileId, isoDate)?.toDomain()
      val existing: DailyCommuteRecord? = if (request.recordId != null) {
        val byId = commuteDao.getRecordById(request.recordId)?.toDomain()
          ?: throw IllegalArgumentException("Commute record ${request.recordId} not found.")
        require(byId.workProfileId == request.workProfileId) {
          "Commute record ${request.recordId} does not belong to '${profile.employerName}'."
        }
        if (existingByDate != null && existingByDate.id != byId.id) {
          throw IllegalStateException(
            "A commute record already exists for ${request.travelDate} under '${profile.employerName}'."
          )
        }
        byId
      } else {
        existingByDate
      }

      val resolvedOutbound = request.outbound?.let { input ->
        resolveJourney(input = input, existingLeg = existing?.outbound, label = "Outbound")
      }
      val resolvedReturn = request.returnJourney?.let { input ->
        resolveJourney(input = input, existingLeg = existing?.returnJourney, label = "Return")
      }

      if (existing == null) {
        val candidate = DailyCommuteRecord(
          workProfileId = request.workProfileId,
          travelDate = request.travelDate,
          outbound = resolvedOutbound,
          returnJourney = resolvedReturn,
          createdAtEpochMs = request.nowEpochMs,
          updatedAtEpochMs = request.nowEpochMs
        )
        val savedId = commuteDao.insertRecord(candidate.toEntity())
        val saved = candidate.copy(id = savedId)

        auditLogDao.insert(
          AuditLogEntryEntity(
            workProfileId = request.workProfileId,
            entityType = AuditEntityType.DAILY_COMMUTE.name,
            entityId = savedId,
            action = AuditAction.CREATE.name,
            fieldChangesJson = KitAndCommuteAuditHelper.dailyCommuteCreateJson(saved),
            reason = request.auditReason?.trim()?.ifEmpty { null }
              ?: "Logged daily commute for ${request.travelDate}",
            createdAtEpochMs = request.nowEpochMs
          )
        )
        SaveDailyCommuteOutcome(record = saved, warnings = warnings, wasUpdate = false)
      } else {
        val updated = existing.copy(
          travelDate = request.travelDate,
          outbound = resolvedOutbound,
          returnJourney = resolvedReturn,
          updatedAtEpochMs = request.nowEpochMs
        )
        commuteDao.updateRecord(updated.toEntity())

        auditLogDao.insert(
          AuditLogEntryEntity(
            workProfileId = existing.workProfileId,
            entityType = AuditEntityType.DAILY_COMMUTE.name,
            entityId = existing.id,
            action = AuditAction.UPDATE.name,
            fieldChangesJson = KitAndCommuteAuditHelper.dailyCommuteChangeJson(existing, updated),
            reason = request.auditReason?.trim()?.ifEmpty { null }
              ?: "Updated daily commute for ${request.travelDate}",
            createdAtEpochMs = request.nowEpochMs
          )
        )
        SaveDailyCommuteOutcome(record = updated, warnings = warnings, wasUpdate = true)
      }
    }
  }

  suspend fun deleteDailyCommute(
    recordId: Long,
    auditReason: String,
    nowEpochMs: Long
  ): Result<DailyCommuteRecord> = runCatching {
    val trimmedReason = auditReason.trim()
    require(trimmedReason.isNotEmpty()) {
      "A non-blank audit reason is required when deleting a commute record."
    }

    database.withTransaction {
      val existing = commuteDao.getRecordById(recordId)?.toDomain()
        ?: throw IllegalArgumentException("Commute record $recordId not found.")
      val profile = workProfileDao.getProfileById(existing.workProfileId)?.toDomain()
        ?: throw IllegalArgumentException("Work Profile ${existing.workProfileId} not found.")
      require(!profile.isArchived) {
        "Cannot delete commute record under archived Work Profile '${profile.employerName}'."
      }

      auditLogDao.insert(
        AuditLogEntryEntity(
          workProfileId = existing.workProfileId,
          entityType = AuditEntityType.DAILY_COMMUTE.name,
          entityId = existing.id,
          action = AuditAction.CORRECT.name,
          fieldChangesJson = KitAndCommuteAuditHelper.dailyCommuteRemoveJson(existing),
          reason = trimmedReason,
          createdAtEpochMs = nowEpochMs
        )
      )
      commuteDao.deleteRecordById(existing.id)
      existing
    }
  }

  private suspend fun resolveJourney(
    input: CommuteJourneyInput,
    existingLeg: CommuteJourney?,
    label: String
  ): CommuteJourney {
    val pickupId = requireNotNull(input.pickupPlaceId) { "$label journey requires a pickup point." }
    val dropId = requireNotNull(input.dropPlaceId) { "$label journey requires a drop point." }
    val modeId = requireNotNull(input.modeId) { "$label journey requires a travel mode." }

    val pickup = commuteDao.getPlaceById(pickupId)?.toDomain()
      ?: throw IllegalArgumentException("$label pickup place #$pickupId not found.")
    val drop = commuteDao.getPlaceById(dropId)?.toDomain()
      ?: throw IllegalArgumentException("$label drop place #$dropId not found.")
    val mode = commuteDao.getModeById(modeId)?.toDomain()
      ?: throw IllegalArgumentException("$label travel mode #$modeId not found.")

    val keepingPickup = existingLeg != null && existingLeg.pickupPlaceId == pickupId
    val keepingDrop = existingLeg != null && existingLeg.dropPlaceId == dropId
    val keepingMode = existingLeg != null && existingLeg.modeId == modeId

    if (pickup.isArchived && !keepingPickup) {
      throw IllegalArgumentException(
        "$label pickup place '${pickup.name}' is archived. Choose an active saved place."
      )
    }
    if (drop.isArchived && !keepingDrop) {
      throw IllegalArgumentException(
        "$label drop place '${drop.name}' is archived. Choose an active saved place."
      )
    }
    if (mode.isArchived && !keepingMode) {
      throw IllegalArgumentException(
        "$label travel mode '${mode.name}' is archived. Choose an active travel mode."
      )
    }

    return CommuteJourney(
      pickupPlaceId = pickup.id,
      pickupNameSnapshot = if (keepingPickup) existingLeg!!.pickupNameSnapshot else pickup.name,
      dropPlaceId = drop.id,
      dropNameSnapshot = if (keepingDrop) existingLeg!!.dropNameSnapshot else drop.name,
      modeId = mode.id,
      modeNameSnapshot = if (keepingMode) existingLeg!!.modeNameSnapshot else mode.name,
      providerOrPerson = CommuteValidator.normalizeOptionalText(input.providerOrPerson),
      notes = CommuteValidator.normalizeOptionalText(input.notes)
    )
  }

  private fun enforceValid(result: CommuteValidationResult) {
    if (result is CommuteValidationResult.Invalid) {
      throw IllegalArgumentException(result.message)
    }
  }
}

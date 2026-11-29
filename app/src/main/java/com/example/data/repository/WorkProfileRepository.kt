package com.example.data.repository

import androidx.room.withTransaction
import com.example.core.time.DateTimeUtils
import com.example.data.local.db.WorkTrackDatabase
import com.example.data.local.db.entity.AuditLogEntryEntity
import com.example.data.repository.WorkProfileValidation.jsonNullable
import com.example.data.repository.WorkProfileValidation.jsonQuote
import com.example.data.repository.WorkProfileValidation.validatePolicyNumbers
import com.example.data.repository.WorkProfileValidation.validateProfileFields
import com.example.data.repository.WorkProfileValidation.validateShiftTemplateFields
import com.example.domain.model.AuditAction
import com.example.domain.model.AuditEntityType
import com.example.domain.model.PolicyVersion
import com.example.domain.model.ShiftTemplate
import com.example.domain.model.WorkProfile
import com.example.domain.policy.AutoClosePreview
import com.example.domain.policy.BackdatedPolicyAction
import com.example.domain.policy.BackdatedPolicyImpact
import com.example.domain.policy.DateRangeGap
import com.example.domain.policy.PolicyValidationResult
import com.example.domain.policy.PolicyValidator
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class PolicySavePreview(
  val validationResult: PolicyValidationResult,
  val autoClosePreview: AutoClosePreview?,
  val coverageGapsAfterSave: List<DateRangeGap>,
  val isBackdated: Boolean,
  val profileToday: LocalDate,
  val impact: BackdatedPolicyImpact
)

data class PolicySaveOutcome(
  val policyId: Long,
  val versionNumber: Int,
  val autoClosedPriorPolicyId: Long?,
  val backdatedActionApplied: BackdatedPolicyAction,
  val relinkedAttendanceCount: Int,
  val lockedAttendanceCount: Int,
  val affectedDraftSalaryCount: Int,
  val lockedFinalizedSalaryCount: Int
)

class WorkProfileRepository(
  private val database: WorkTrackDatabase
) {
  private val workProfileDao = database.workProfileDao()
  private val shiftTemplateDao = database.shiftTemplateDao()
  private val policyVersionDao = database.policyVersionDao()
  private val attendanceDao = database.attendanceDao()
  private val salaryDao = database.salaryDao()
  private val auditLogDao = database.auditLogDao()

  fun observeAllProfiles(): Flow<List<WorkProfile>> =
    workProfileDao.observeAllProfiles().map { list -> list.map { it.toDomain() } }

  fun observeActiveProfiles(): Flow<List<WorkProfile>> =
    workProfileDao.observeActiveProfiles().map { list -> list.map { it.toDomain() } }

  fun observeProfileCount(): Flow<Int> = workProfileDao.observeProfileCount()

  fun observeTotalPolicyCount(): Flow<Int> = policyVersionDao.observeTotalPolicyCount()

  fun observeShiftTemplates(workProfileId: Long): Flow<List<ShiftTemplate>> =
    shiftTemplateDao.observeActiveTemplatesForProfile(workProfileId).map { list ->
      list.map { it.toDomain() }
    }

  fun observeAllShiftTemplates(workProfileId: Long): Flow<List<ShiftTemplate>> =
    shiftTemplateDao.observeAllTemplatesForProfile(workProfileId).map { list ->
      list.map { it.toDomain() }
    }

  fun observePolicyVersions(workProfileId: Long): Flow<List<PolicyVersion>> =
    policyVersionDao.observePoliciesForProfile(workProfileId).map { list ->
      list.map { it.toDomain() }
    }

  suspend fun getProfileById(profileId: Long): WorkProfile? =
    workProfileDao.getProfileById(profileId)?.toDomain()

  suspend fun getAllProfiles(): List<WorkProfile> =
    workProfileDao.getAllProfiles().map { it.toDomain() }

  suspend fun createProfile(profile: WorkProfile): Long {
    val sanitized = validateProfileFields(profile)
    return database.withTransaction {
      val duplicateCount = workProfileDao.countByEmployerName(sanitized.employerName)
      require(duplicateCount == 0) {
        "A Work Profile named '${sanitized.employerName}' already exists. Use a distinct employer label."
      }
      workProfileDao.insert(sanitized.toEntity())
    }
  }

  suspend fun createProfileWithAudit(
    profile: WorkProfile,
    reason: String = "Initial work profile created"
  ): Result<Long> {
    return runCatching {
      val trimmedReason = reason.trim()
      require(trimmedReason.isNotEmpty()) { "Audit reason cannot be blank." }
      val sanitized = validateProfileFields(profile)
      database.withTransaction {
        val duplicateCount = workProfileDao.countByEmployerName(sanitized.employerName)
        require(duplicateCount == 0) {
          "A Work Profile named '${sanitized.employerName}' already exists. Use a distinct employer label."
        }
        val id = workProfileDao.insert(sanitized.toEntity())
        auditLogDao.insert(
          AuditLogEntryEntity(
            workProfileId = id,
            entityType = AuditEntityType.WORK_PROFILE.name,
            entityId = id,
            action = AuditAction.CREATE.name,
            fieldChangesJson = """{"after":{"employerName":${jsonQuote(sanitized.employerName)},"timeZoneId":${jsonQuote(sanitized.timeZoneId)},"joinDate":${jsonQuote(DateTimeUtils.formatIsoDate(sanitized.joinDate))},"isActive":${sanitized.isActive}}}""",
            reason = trimmedReason,
            createdAtEpochMs = sanitized.createdAtEpochMs
          )
        )
        id
      }
    }
  }

  suspend fun updateProfile(profile: WorkProfile) {
    val sanitized = validateProfileFields(profile)
    database.withTransaction {
      val duplicateCount = workProfileDao.countByEmployerName(sanitized.employerName, excludeId = sanitized.id)
      require(duplicateCount == 0) {
        "Another Work Profile named '${sanitized.employerName}' already exists."
      }
      workProfileDao.update(sanitized.toEntity())
    }
  }

  suspend fun updateProfileWithAudit(profile: WorkProfile, reason: String): Result<Unit> {
    return runCatching {
      val trimmedReason = reason.trim()
      require(trimmedReason.isNotEmpty()) { "Please provide a reason for updating this Work Profile." }
      val sanitized = validateProfileFields(profile)
      database.withTransaction {
        val existing = workProfileDao.getProfileById(sanitized.id)
          ?: throw IllegalArgumentException("Work Profile ${sanitized.id} not found.")
        val duplicateCount = workProfileDao.countByEmployerName(sanitized.employerName, excludeId = sanitized.id)
        require(duplicateCount == 0) {
          "Another Work Profile named '${sanitized.employerName}' already exists."
        }
        workProfileDao.update(sanitized.toEntity())
        auditLogDao.insert(
          AuditLogEntryEntity(
            workProfileId = sanitized.id,
            entityType = AuditEntityType.WORK_PROFILE.name,
            entityId = sanitized.id,
            action = AuditAction.UPDATE.name,
            fieldChangesJson = """{"before":{"employerName":${jsonQuote(existing.employerName)},"timeZoneId":${jsonQuote(existing.timeZoneId)},"joinDate":${jsonQuote(existing.joinDate)},"exitDate":${jsonNullable(existing.exitDate)},"isActive":${existing.isActive}},"after":{"employerName":${jsonQuote(sanitized.employerName)},"timeZoneId":${jsonQuote(sanitized.timeZoneId)},"joinDate":${jsonQuote(DateTimeUtils.formatIsoDate(sanitized.joinDate))},"exitDate":${jsonNullable(sanitized.exitDate?.let(DateTimeUtils::formatIsoDate))},"isActive":${sanitized.isActive}}}""",
            reason = trimmedReason,
            createdAtEpochMs = sanitized.updatedAtEpochMs
          )
        )
      }
    }
  }

  /**
   * Archives or unarchives a Work Profile without altering employment status ([WorkProfile.isActive]).
   * Blocks archiving if an attendance session is currently OPEN for that profile.
   */
  suspend fun setProfileArchived(
    profileId: Long,
    archived: Boolean,
    reason: String,
    updatedAtEpochMs: Long
  ): Result<Unit> {
    return runCatching {
      val trimmedReason = reason.trim()
      require(trimmedReason.isNotEmpty()) { "Audit reason cannot be blank." }
      database.withTransaction {
        val existing = workProfileDao.getProfileById(profileId)
          ?: throw IllegalArgumentException("Work Profile $profileId not found.")
        if (archived) {
          val openSessions = attendanceDao.getOpenSessionsForProfile(profileId)
          check(openSessions.isEmpty()) {
            "Cannot archive '${existing.employerName}' while an attendance session is open. Clock out first."
          }
        }
        workProfileDao.setArchived(
          profileId = profileId,
          archived = archived,
          updatedAt = updatedAtEpochMs
        )
        auditLogDao.insert(
          AuditLogEntryEntity(
            workProfileId = profileId,
            entityType = AuditEntityType.WORK_PROFILE.name,
            entityId = profileId,
            action = if (archived) AuditAction.ARCHIVE.name else AuditAction.RESTORE.name,
            fieldChangesJson = """{"before":{"isArchived":${existing.isArchived},"isActive":${existing.isActive}},"after":{"isArchived":$archived,"isActive":${existing.isActive}}}""",
            reason = trimmedReason,
            createdAtEpochMs = updatedAtEpochMs
          )
        )
      }
    }
  }

  suspend fun createShiftTemplate(template: ShiftTemplate): Long {
    val sanitized = validateShiftTemplateFields(template)
    return database.withTransaction {
      require(workProfileDao.getProfileById(sanitized.workProfileId) != null) {
        "Work Profile ${sanitized.workProfileId} not found."
      }
      val duplicateCount = shiftTemplateDao.countActiveByName(sanitized.workProfileId, sanitized.name)
      require(duplicateCount == 0) {
        "An active shift template named '${sanitized.name}' already exists for this profile."
      }
      if (sanitized.isDefault) {
        shiftTemplateDao.clearDefaultForProfile(sanitized.workProfileId)
      }
      shiftTemplateDao.insert(sanitized.toEntity())
    }
  }

  suspend fun saveShiftTemplateWithAudit(
    template: ShiftTemplate,
    reason: String
  ): Result<Long> {
    return runCatching {
      val trimmedReason = reason.trim()
      require(trimmedReason.isNotEmpty()) { "Audit reason cannot be blank." }
      val sanitized = validateShiftTemplateFields(template)
      database.withTransaction {
        require(workProfileDao.getProfileById(sanitized.workProfileId) != null) {
          "Work Profile ${sanitized.workProfileId} not found."
        }
        val existing = if (sanitized.id > 0L) {
          val found = shiftTemplateDao.getById(sanitized.id)
            ?: throw IllegalArgumentException("Shift template ${sanitized.id} not found.")
          require(found.workProfileId == sanitized.workProfileId) {
            "Shift template cannot be moved to a different Work Profile."
          }
          found
        } else {
          null
        }
        if (!sanitized.isArchived) {
          val duplicateCount = shiftTemplateDao.countActiveByName(
            workProfileId = sanitized.workProfileId,
            name = sanitized.name,
            excludeId = sanitized.id
          )
          require(duplicateCount == 0) {
            "An active shift template named '${sanitized.name}' already exists for this profile."
          }
        }
        if (sanitized.isDefault && !sanitized.isArchived) {
          shiftTemplateDao.clearDefaultForProfile(sanitized.workProfileId)
        }
        val savedId = if (existing == null) {
          shiftTemplateDao.insert(sanitized.toEntity())
        } else {
          shiftTemplateDao.update(sanitized.toEntity())
          sanitized.id
        }
        auditLogDao.insert(
          AuditLogEntryEntity(
            workProfileId = sanitized.workProfileId,
            entityType = AuditEntityType.SHIFT_TEMPLATE.name,
            entityId = savedId,
            action = if (existing == null) AuditAction.CREATE.name else AuditAction.UPDATE.name,
            fieldChangesJson = """{"name":${jsonQuote(sanitized.name)},"startMinutes":${sanitized.startMinutesFromMidnight},"durationMinutes":${sanitized.durationMinutes},"isDefault":${sanitized.isDefault},"overtimeEnabled":${sanitized.overtimeEnabled}}""",
            reason = trimmedReason,
            createdAtEpochMs = sanitized.updatedAtEpochMs
          )
        )
        savedId
      }
    }
  }

  suspend fun setShiftTemplateArchived(
    templateId: Long,
    archived: Boolean,
    reason: String,
    updatedAtEpochMs: Long
  ): Result<Unit> {
    return runCatching {
      val trimmedReason = reason.trim()
      require(trimmedReason.isNotEmpty()) { "Audit reason cannot be blank." }
      database.withTransaction {
        val existing = shiftTemplateDao.getById(templateId)
          ?: throw IllegalArgumentException("Shift template $templateId not found.")
        if (!archived) {
          val duplicateCount = shiftTemplateDao.countActiveByName(
            workProfileId = existing.workProfileId,
            name = existing.name,
            excludeId = existing.id
          )
          require(duplicateCount == 0) {
            "Another active shift template named '${existing.name}' already exists."
          }
        }
        val nextDefault = if (archived) false else existing.isDefault
        shiftTemplateDao.setArchiveState(
          templateId = templateId,
          archived = archived,
          isDefault = nextDefault,
          updatedAt = updatedAtEpochMs
        )
        auditLogDao.insert(
          AuditLogEntryEntity(
            workProfileId = existing.workProfileId,
            entityType = AuditEntityType.SHIFT_TEMPLATE.name,
            entityId = existing.id,
            action = if (archived) AuditAction.ARCHIVE.name else AuditAction.RESTORE.name,
            fieldChangesJson = """{"name":${jsonQuote(existing.name)},"beforeArchived":${existing.isArchived},"afterArchived":$archived,"afterDefault":$nextDefault}""",
            reason = trimmedReason,
            createdAtEpochMs = updatedAtEpochMs
          )
        )
      }
    }
  }

  /**
   * Phase 1 helper preserved for backward compatibility. Inserts a non-overlapping policy version.
   */
  suspend fun createPolicyVersion(candidate: PolicyVersion): Result<Long> {
    return database.withTransaction {
      val existing = policyVersionDao.getPoliciesForProfile(candidate.workProfileId).map { it.toDomain() }
      val nextVersion = if (candidate.versionNumber > 0) {
        candidate.versionNumber
      } else {
        policyVersionDao.getMaxVersionNumber(candidate.workProfileId) + 1
      }
      val normalized = candidate.copy(versionNumber = nextVersion)
      validatePolicyNumbers(normalized)
      when (val validation = PolicyValidator.validateCandidate(normalized, existing)) {
        PolicyValidationResult.Valid -> {
          val id = policyVersionDao.insert(normalized.toEntity())
          Result.success(id)
        }
        is PolicyValidationResult.InvalidRange -> {
          Result.failure(IllegalArgumentException(validation.message))
        }
        is PolicyValidationResult.OverlapDetected -> {
          Result.failure(
            IllegalStateException(
              "Policy overlaps version ${validation.conflictingVersionNumber} " +
                "(${validation.conflictingStart} to ${validation.conflictingEnd ?: "present"})."
            )
          )
        }
      }
    }
  }

  /**
   * Computes validation, prior-policy auto-close preview, projected coverage gaps,
   * and backdated impact summary without mutating any data.
   */
  suspend fun previewPolicySave(
    candidate: PolicyVersion,
    autoClosePriorOpenEnded: Boolean,
    nowEpochMs: Long
  ): Result<PolicySavePreview> {
    return runCatching {
      validatePolicyNumbers(candidate)
      val profile = workProfileDao.getProfileById(candidate.workProfileId)?.toDomain()
        ?: throw IllegalArgumentException("Work Profile ${candidate.workProfileId} not found.")
      validateDefaultShiftTemplate(candidate.defaultShiftTemplateId, candidate.workProfileId)

      val existing = policyVersionDao.getPoliciesForProfile(candidate.workProfileId).map { it.toDomain() }
      val attendance = attendanceDao.getAllForProfile(candidate.workProfileId).map { it.toDomain() }
      val salaries = salaryDao.getAllForProfile(candidate.workProfileId).map { it.toDomain() }

      val autoClose = if (autoClosePriorOpenEnded) {
        PolicyValidator.previewAutoClose(candidate, existing)
      } else {
        null
      }

      val validation = PolicyValidator.validateCandidate(
        candidate = candidate,
        existingVersions = existing,
        autoClosePreview = autoClose
      )

      val profileZone = ZoneId.of(profile.timeZoneId)
      val profileToday = Instant.ofEpochMilli(nowEpochMs).atZone(profileZone).toLocalDate()
      val coverageEnd = profile.exitDate ?: maxOf(profileToday, candidate.effectiveFrom)
      val projectedVersions = PolicyValidator.projectVersionsAfterSave(candidate, existing, autoClose)
      val projectedGaps = PolicyValidator.detectCoverageGaps(
        versions = projectedVersions,
        coverageStart = profile.joinDate,
        coverageEnd = coverageEnd
      )

      val isBackdated = PolicyValidator.isBackdated(candidate.effectiveFrom, profileToday)
      val impact = PolicyValidator.analyzeEffectiveRangeImpact(
        profileTimeZoneId = profile.timeZoneId,
        effectiveFrom = candidate.effectiveFrom,
        effectiveTo = candidate.effectiveTo,
        attendanceRecords = attendance,
        salaryRecords = salaries
      )

      PolicySavePreview(
        validationResult = validation,
        autoClosePreview = autoClose,
        coverageGapsAfterSave = projectedGaps,
        isBackdated = isBackdated,
        profileToday = profileToday,
        impact = impact
      )
    }
  }

  /**
   * Atomically saves a new or edited PolicyVersion with full Phase 2 safeguards:
   * - Validates non-overlap (with optional explicit prior open-ended auto-close).
   * - Defaults to keeping existing records as logged.
   * - If [backdatedAction] == [BackdatedPolicyAction.RELINK_UNFINALIZED_ATTENDANCE], re-links ONLY
   *   eligible unfinalized attendance sessions inside the effective range while strictly preserving
   *   fixed punch timestamps and NEVER touching sessions in FINALIZED/RECONCILED salary cycles.
   * - NEVER modifies FINALIZED, RECONCILED, or DRAFT SalaryRecord snapshots in Phase 2.
   * - Writes the required audit reason and user choice atomically in the same Room transaction.
   */
  suspend fun savePolicyVersionWithSafeguards(
    candidate: PolicyVersion,
    autoClosePriorOpenEnded: Boolean,
    backdatedAction: BackdatedPolicyAction = BackdatedPolicyAction.KEEP_EXISTING_AS_LOGGED,
    auditReason: String,
    nowEpochMs: Long
  ): Result<PolicySaveOutcome> {
    return runCatching {
      validatePolicyNumbers(candidate)
      val trimmedReason = auditReason.trim()
      require(trimmedReason.isNotEmpty()) {
        "An audit reason is required when saving or updating a policy version."
      }

      database.withTransaction {
        val profile = workProfileDao.getProfileById(candidate.workProfileId)?.toDomain()
          ?: throw IllegalArgumentException("Work Profile ${candidate.workProfileId} not found.")
        val existing = policyVersionDao.getPoliciesForProfile(candidate.workProfileId).map { it.toDomain() }
        val attendance = attendanceDao.getAllForProfile(candidate.workProfileId).map { it.toDomain() }
        val salaries = salaryDao.getAllForProfile(candidate.workProfileId).map { it.toDomain() }

        val existingTarget = if (candidate.id > 0L) {
          existing.firstOrNull { it.id == candidate.id }
            ?: throw IllegalArgumentException("Policy version ${candidate.id} not found.")
        } else {
          null
        }

        validateDefaultShiftTemplate(candidate.defaultShiftTemplateId, candidate.workProfileId)

        val normalized = candidate.copy(
          versionNumber = existingTarget?.versionNumber
            ?: if (candidate.versionNumber > 0) candidate.versionNumber
            else policyVersionDao.getMaxVersionNumber(candidate.workProfileId) + 1,
          changeReason = trimmedReason
        )

        val autoClose = if (autoClosePriorOpenEnded) {
          PolicyValidator.previewAutoClose(normalized, existing)
        } else {
          null
        }

        when (val validation = PolicyValidator.validateCandidate(normalized, existing, autoClose)) {
          PolicyValidationResult.Valid -> Unit
          is PolicyValidationResult.InvalidRange -> throw IllegalArgumentException(validation.message)
          is PolicyValidationResult.OverlapDetected -> throw IllegalStateException(
            "Policy overlaps version ${validation.conflictingVersionNumber} " +
              "(${validation.conflictingStart} to ${validation.conflictingEnd ?: "present"})."
          )
        }

        val impact = PolicyValidator.analyzeEffectiveRangeImpact(
          profileTimeZoneId = profile.timeZoneId,
          effectiveFrom = normalized.effectiveFrom,
          effectiveTo = normalized.effectiveTo,
          attendanceRecords = attendance,
          salaryRecords = salaries
        )

        if (autoClose != null) {
          val priorEntity = policyVersionDao.getById(autoClose.priorPolicyId)
            ?: throw IllegalStateException("Prior policy ${autoClose.priorPolicyId} no longer exists.")
          policyVersionDao.update(
            priorEntity.copy(effectiveTo = DateTimeUtils.formatIsoDate(autoClose.proposedEffectiveTo))
          )
        }

        val savedPolicyId = if (existingTarget == null) {
          policyVersionDao.insert(normalized.toEntity())
        } else {
          policyVersionDao.update(normalized.toEntity())
          normalized.id
        }

        val attendanceById = attendance.associateBy { it.id }
        val idsNeedingRelink = impact.affectedUnfinalizedAttendanceIds.filter { id ->
          attendanceById[id]?.policyVersionId != savedPolicyId
        }
        val relinkedCount = if (
          backdatedAction == BackdatedPolicyAction.RELINK_UNFINALIZED_ATTENDANCE &&
          idsNeedingRelink.isNotEmpty()
        ) {
          attendanceDao.updatePolicyVersionForIds(
            sessionIds = idsNeedingRelink,
            policyVersionId = savedPolicyId,
            updatedAtEpochMs = nowEpochMs
          )
          idsNeedingRelink.size
        } else {
          0
        }

        val auditAction = when {
          backdatedAction == BackdatedPolicyAction.RELINK_UNFINALIZED_ATTENDANCE -> AuditAction.BACKDATE_POLICY_APPLY
          existingTarget != null -> AuditAction.UPDATE
          else -> AuditAction.CREATE
        }

        val autoCloseJson = if (autoClose != null) {
          """{"priorPolicyId":${autoClose.priorPolicyId},"priorVersion":${autoClose.priorVersionNumber},"closedEffectiveTo":${jsonQuote(DateTimeUtils.formatIsoDate(autoClose.proposedEffectiveTo))}}"""
        } else {
          "null"
        }

        auditLogDao.insert(
          AuditLogEntryEntity(
            workProfileId = normalized.workProfileId,
            entityType = AuditEntityType.POLICY_VERSION.name,
            entityId = savedPolicyId,
            action = auditAction.name,
            fieldChangesJson = """{"versionNumber":${normalized.versionNumber},"effectiveFrom":${jsonQuote(DateTimeUtils.formatIsoDate(normalized.effectiveFrom))},"effectiveTo":${jsonNullable(normalized.effectiveTo?.let(DateTimeUtils::formatIsoDate))},"autoClose":$autoCloseJson,"backdatedAction":${jsonQuote(backdatedAction.name)},"relinkedAttendanceCount":$relinkedCount,"lockedAttendanceCount":${impact.lockedAttendanceIds.size},"affectedDraftSalaryCount":${impact.affectedDraftSalaryIds.size},"lockedFinalizedSalaryCount":${impact.lockedFinalizedSalaryIds.size}}""",
            reason = trimmedReason,
            createdAtEpochMs = nowEpochMs
          )
        )

        PolicySaveOutcome(
          policyId = savedPolicyId,
          versionNumber = normalized.versionNumber,
          autoClosedPriorPolicyId = autoClose?.priorPolicyId,
          backdatedActionApplied = backdatedAction,
          relinkedAttendanceCount = relinkedCount,
          lockedAttendanceCount = impact.lockedAttendanceIds.size,
          affectedDraftSalaryCount = impact.affectedDraftSalaryIds.size,
          lockedFinalizedSalaryCount = impact.lockedFinalizedSalaryIds.size
        )
      }
    }
  }

  suspend fun resolvePolicyForDate(workProfileId: Long, date: LocalDate): PolicyVersion? {
    val versions = policyVersionDao.getPoliciesForProfile(workProfileId).map { it.toDomain() }
    return PolicyValidator.resolveForDate(versions, date)
  }

  suspend fun detectPolicyGaps(
    workProfileId: Long,
    coverageStart: LocalDate,
    coverageEnd: LocalDate
  ): List<DateRangeGap> {
    val versions = policyVersionDao.getPoliciesForProfile(workProfileId).map { it.toDomain() }
    return PolicyValidator.detectCoverageGaps(versions, coverageStart, coverageEnd)
  }

  private suspend fun validateDefaultShiftTemplate(shiftTemplateId: Long?, workProfileId: Long) {
    if (shiftTemplateId == null) return
    val shiftTemplate = shiftTemplateDao.getById(shiftTemplateId)
      ?: throw IllegalArgumentException("Selected default shift template does not exist.")
    require(shiftTemplate.workProfileId == workProfileId) {
      "Default shift template must belong to the same Work Profile."
    }
  }
}

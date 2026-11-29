package com.example.data.repository

import androidx.room.withTransaction
import com.example.core.time.DateTimeUtils
import com.example.data.local.db.WorkTrackDatabase
import com.example.data.local.db.entity.AuditLogEntryEntity
import com.example.domain.leave.CompOffTimelineValidation
import com.example.domain.leave.LeaveCompOffCalculator
import com.example.domain.leave.LeaveConflictResult
import com.example.domain.leave.LeaveQuotaWarning
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.AuditAction
import com.example.domain.model.AuditEntityType
import com.example.domain.model.DayFraction
import com.example.domain.model.LeaveRecord
import com.example.domain.model.LeaveType
import com.example.domain.model.SalaryStatus
import com.example.domain.policy.PolicyValidator
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class SaveLeaveOutcome(
  val record: LeaveRecord,
  val quotaWarning: LeaveQuotaWarning?,
  val policyVersionNumber: Int
)

data class AddLeaveRequest(
  val workProfileId: Long,
  val date: LocalDate,
  val leaveType: LeaveType,
  val customTypeName: String? = null,
  val dayFraction: DayFraction = DayFraction.FULL,
  val expiresOnOverride: LocalDate? = null,
  val reason: String? = null,
  val auditReason: String? = null,
  val nowEpochMs: Long
)

data class EarnCompOffFromAttendanceRequest(
  val workProfileId: Long,
  val attendanceId: Long,
  val dayFraction: DayFraction = DayFraction.FULL,
  val expiresOnOverride: LocalDate? = null,
  val reason: String? = null,
  val auditReason: String? = null,
  val nowEpochMs: Long
)

data class UpdateLeaveRequest(
  val leaveId: Long,
  val date: LocalDate,
  val leaveType: LeaveType,
  val customTypeName: String? = null,
  val dayFraction: DayFraction = DayFraction.FULL,
  val expiresOnOverride: LocalDate? = null,
  val reason: String? = null,
  val auditReason: String,
  val nowEpochMs: Long
)

data class RemoveLeaveRequest(
  val leaveId: Long,
  val auditReason: String,
  val nowEpochMs: Long
)

class LeaveRepository(
  private val database: WorkTrackDatabase
) {
  private val leaveDao = database.leaveDao()
  private val workProfileDao = database.workProfileDao()
  private val policyVersionDao = database.policyVersionDao()
  private val attendanceDao = database.attendanceDao()
  private val salaryDao = database.salaryDao()
  private val auditLogDao = database.auditLogDao()

  fun observeAllLeavesForProfile(workProfileId: Long): Flow<List<LeaveRecord>> =
    leaveDao.observeAllLeavesForProfile(workProfileId).map { list -> list.map { it.toDomain() } }

  fun observeLeavesInRange(
    workProfileId: Long,
    startDate: LocalDate,
    endDate: LocalDate
  ): Flow<List<LeaveRecord>> =
    leaveDao.observeLeavesInRange(
      workProfileId = workProfileId,
      startDate = DateTimeUtils.formatIsoDate(startDate),
      endDate = DateTimeUtils.formatIsoDate(endDate)
    ).map { list -> list.map { it.toDomain() } }

  suspend fun getById(leaveId: Long): LeaveRecord? =
    leaveDao.getById(leaveId)?.toDomain()

  suspend fun getAllForProfile(workProfileId: Long): List<LeaveRecord> =
    leaveDao.getAllForProfile(workProfileId).map { it.toDomain() }

  /**
   * Phase 1 low-level helpers preserved for backward compatibility.
   */
  suspend fun insertLeave(record: LeaveRecord): Long = leaveDao.insert(record.toEntity())

  suspend fun deleteLeave(leaveId: Long) = leaveDao.deleteById(leaveId)

  /**
   * Transactionally adds a leave entry or manual comp-off credit with effective-dated policy
   * validation, day-level conflict checks, FIFO comp-off timeline verification, locked-cycle
   * enforcement, and atomic audit logging.
   */
  suspend fun addLeaveWithAudit(request: AddLeaveRequest): Result<SaveLeaveOutcome> {
    return runCatching {
      val trimmedReason = request.reason?.trim()?.ifEmpty { null }
      val trimmedAuditReason = request.auditReason?.trim()?.ifEmpty { null }
      if (request.leaveType == LeaveType.COMP_OFF_EARNED) {
        require(!trimmedAuditReason.isNullOrEmpty()) {
          "A non-blank audit reason is required when adding a manual comp-off credit."
        }
      }
      val resolvedAuditReason = trimmedAuditReason
        ?: trimmedReason
        ?: "Logged ${request.leaveType.name.lowercase().replace('_', ' ')} on ${request.date}"

      database.withTransaction {
        val profile = workProfileDao.getProfileById(request.workProfileId)?.toDomain()
          ?: throw IllegalArgumentException("Work Profile ${request.workProfileId} not found.")
        require(!profile.isArchived) {
          "Cannot record leave under archived Work Profile '${profile.employerName}'."
        }

        enforceNotInLockedSalaryCycle(request.workProfileId, request.date)

        val policies = policyVersionDao.getPoliciesForProfile(request.workProfileId).map { it.toDomain() }
        val activePolicy = PolicyValidator.resolveForDate(policies, request.date)
          ?: throw IllegalStateException(
            "No effective-dated policy covers ${request.date} for '${profile.employerName}'. Add or extend a Policy Version first."
          )

        if (isCompOffType(request.leaveType)) {
          check(activePolicy.compOffEnabled) {
            "Comp-off is disabled under Policy v${activePolicy.versionNumber} on ${request.date}."
          }
        }

        val resolvedExpiry = if (request.leaveType == LeaveType.COMP_OFF_EARNED) {
          request.expiresOnOverride ?: LeaveCompOffCalculator.defaultCompOffExpiryDate(request.date, activePolicy)
        } else {
          null
        }
        val cleanedCustomName = if (request.leaveType == LeaveType.CUSTOM) {
          request.customTypeName?.trim()?.ifEmpty { null }
        } else {
          null
        }

        val candidate = LeaveRecord(
          workProfileId = request.workProfileId,
          date = request.date,
          leaveType = request.leaveType,
          customTypeName = cleanedCustomName,
          dayFraction = request.dayFraction,
          linkedAttendanceId = null,
          expiresOn = resolvedExpiry,
          reason = trimmedReason,
          createdAtEpochMs = request.nowEpochMs
        )

        val allExisting = leaveDao.getAllForProfile(request.workProfileId).map { it.toDomain() }
        val isoDate = DateTimeUtils.formatIsoDate(request.date)
        val sameDayLeaves = leaveDao.getLeavesForDate(request.workProfileId, isoDate).map { it.toDomain() }
        val sameDayAttendance = attendanceDao.getSessionsForDate(request.workProfileId, isoDate).map { it.toDomain() }

        enforceConflictClear(
          LeaveCompOffCalculator.validateDayConflicts(
            candidate = candidate,
            sameDayLeaves = sameDayLeaves,
            sameDayAttendance = sameDayAttendance,
            allProfileCompOffEarned = allExisting
          )
        )

        val profileToday = DateTimeUtils.workDateForInstant(request.nowEpochMs, profile.timeZoneId)
        if (isCompOffType(request.leaveType)) {
          enforceValidCompOffTimeline(allExisting + candidate, profileToday)
        }

        val quotaWarning = LeaveCompOffCalculator.evaluateQuotaWarning(
          existingRecords = allExisting,
          policies = policies,
          candidate = candidate,
          profileToday = profileToday
        )

        val savedId = leaveDao.insert(candidate.toEntity())
        val saved = candidate.copy(id = savedId)
        val auditSource = if (request.leaveType == LeaveType.COMP_OFF_EARNED) {
          "MANUAL_COMP_OFF_CREDIT"
        } else {
          "LEAVE_ENTRY"
        }

        auditLogDao.insert(
          AuditLogEntryEntity(
            workProfileId = request.workProfileId,
            entityType = AuditEntityType.LEAVE.name,
            entityId = savedId,
            action = AuditAction.CREATE.name,
            fieldChangesJson = LeaveAuditHelper.createAuditJson(saved, auditSource),
            reason = resolvedAuditReason,
            createdAtEpochMs = request.nowEpochMs
          )
        )

        SaveLeaveOutcome(
          record = saved,
          quotaWarning = quotaWarning,
          policyVersionNumber = activePolicy.versionNumber
        )
      }
    }
  }

  /**
   * Transactionally earns a COMP_OFF_EARNED credit linked to a completed WORK_ON_OFF_DAY
   * attendance session, preventing duplicate credits and cross-profile links.
   */
  suspend fun earnCompOffFromAttendanceWithAudit(
    request: EarnCompOffFromAttendanceRequest
  ): Result<SaveLeaveOutcome> {
    return runCatching {
      database.withTransaction {
        val profile = workProfileDao.getProfileById(request.workProfileId)?.toDomain()
          ?: throw IllegalArgumentException("Work Profile ${request.workProfileId} not found.")
        require(!profile.isArchived) {
          "Cannot credit comp-off under archived Work Profile '${profile.employerName}'."
        }

        val attendance = attendanceDao.getById(request.attendanceId)?.toDomain()
          ?: throw IllegalArgumentException("Attendance session ${request.attendanceId} not found.")
        require(attendance.workProfileId == request.workProfileId) {
          "Attendance session ${request.attendanceId} does not belong to '${profile.employerName}'."
        }
        require(attendance.status == AttendanceStatus.WORK_ON_OFF_DAY) {
          "Comp-off can only be earned from a completed WORK_ON_OFF_DAY attendance session (found ${attendance.status})."
        }

        val workDate = attendance.workDate
        enforceNotInLockedSalaryCycle(request.workProfileId, workDate)

        val policies = policyVersionDao.getPoliciesForProfile(request.workProfileId).map { it.toDomain() }
        val activePolicy = PolicyValidator.resolveForDate(policies, workDate)
          ?: throw IllegalStateException(
            "No effective-dated policy covers $workDate for '${profile.employerName}'. Add or extend a Policy Version first."
          )
        check(activePolicy.compOffEnabled) {
          "Comp-off is disabled under Policy v${activePolicy.versionNumber} on $workDate."
        }

        val existingLinked = leaveDao.getCompOffByLinkedAttendanceId(attendance.id)
        check(existingLinked.isEmpty()) {
          "Attendance session #${attendance.id} already has a comp-off credit (leave #${existingLinked.first().id})."
        }

        val resolvedExpiry = request.expiresOnOverride
          ?: LeaveCompOffCalculator.defaultCompOffExpiryDate(workDate, activePolicy)
        val trimmedReason = request.reason?.trim()?.ifEmpty { null }
          ?: "Earned from off-day session #${attendance.id}"
        val resolvedAuditReason = request.auditReason?.trim()?.ifEmpty { null }
          ?: "Credited comp-off from WORK_ON_OFF_DAY session #${attendance.id}"

        val candidate = LeaveRecord(
          workProfileId = request.workProfileId,
          date = workDate,
          leaveType = LeaveType.COMP_OFF_EARNED,
          customTypeName = null,
          dayFraction = request.dayFraction,
          linkedAttendanceId = attendance.id,
          expiresOn = resolvedExpiry,
          reason = trimmedReason,
          createdAtEpochMs = request.nowEpochMs
        )

        val allExisting = leaveDao.getAllForProfile(request.workProfileId).map { it.toDomain() }
        val isoDate = DateTimeUtils.formatIsoDate(workDate)
        val sameDayLeaves = leaveDao.getLeavesForDate(request.workProfileId, isoDate).map { it.toDomain() }
        val sameDayAttendance = attendanceDao.getSessionsForDate(request.workProfileId, isoDate).map { it.toDomain() }

        enforceConflictClear(
          LeaveCompOffCalculator.validateDayConflicts(
            candidate = candidate,
            sameDayLeaves = sameDayLeaves,
            sameDayAttendance = sameDayAttendance,
            allProfileCompOffEarned = allExisting
          )
        )

        val profileToday = DateTimeUtils.workDateForInstant(request.nowEpochMs, profile.timeZoneId)
        enforceValidCompOffTimeline(allExisting + candidate, profileToday)

        val savedId = leaveDao.insert(candidate.toEntity())
        val saved = candidate.copy(id = savedId)

        auditLogDao.insert(
          AuditLogEntryEntity(
            workProfileId = request.workProfileId,
            entityType = AuditEntityType.LEAVE.name,
            entityId = savedId,
            action = AuditAction.CREATE.name,
            fieldChangesJson = LeaveAuditHelper.createAuditJson(saved, "ATTENDANCE_COMP_OFF_CREDIT"),
            reason = resolvedAuditReason,
            createdAtEpochMs = request.nowEpochMs
          )
        )

        SaveLeaveOutcome(
          record = saved,
          quotaWarning = null,
          policyVersionNumber = activePolicy.versionNumber
        )
      }
    }
  }

  /**
   * Transactionally updates an existing leave or comp-off entry, revalidating policy coverage,
   * day conflicts, full FIFO comp-off timeline, and locked salary cycles, and writes an atomic
   * before/after AuditAction.CORRECT entry.
   */
  suspend fun updateLeaveWithAudit(request: UpdateLeaveRequest): Result<SaveLeaveOutcome> {
    return runCatching {
      val trimmedAuditReason = request.auditReason.trim()
      require(trimmedAuditReason.isNotEmpty()) {
        "A non-blank audit reason is required when editing a leave entry."
      }

      database.withTransaction {
        val existing = leaveDao.getById(request.leaveId)?.toDomain()
          ?: throw IllegalArgumentException("Leave record ${request.leaveId} not found.")
        val profile = workProfileDao.getProfileById(existing.workProfileId)?.toDomain()
          ?: throw IllegalArgumentException("Work Profile ${existing.workProfileId} not found.")
        require(!profile.isArchived) {
          "Cannot edit leave under archived Work Profile '${profile.employerName}'."
        }

        enforceNotInLockedSalaryCycle(existing.workProfileId, existing.date)
        if (request.date != existing.date) {
          enforceNotInLockedSalaryCycle(existing.workProfileId, request.date)
        }

        val policies = policyVersionDao.getPoliciesForProfile(existing.workProfileId).map { it.toDomain() }
        val activePolicy = PolicyValidator.resolveForDate(policies, request.date)
          ?: throw IllegalStateException(
            "No effective-dated policy covers ${request.date} for '${profile.employerName}'. Add or extend a Policy Version first."
          )

        if (isCompOffType(request.leaveType)) {
          check(activePolicy.compOffEnabled) {
            "Comp-off is disabled under Policy v${activePolicy.versionNumber} on ${request.date}."
          }
        }

        val preservedLinkedAttendanceId = if (
          request.leaveType == LeaveType.COMP_OFF_EARNED &&
          request.date == existing.date
        ) {
          existing.linkedAttendanceId
        } else {
          null
        }

        val resolvedExpiry = if (request.leaveType == LeaveType.COMP_OFF_EARNED) {
          request.expiresOnOverride ?: LeaveCompOffCalculator.defaultCompOffExpiryDate(request.date, activePolicy)
        } else {
          null
        }
        val cleanedCustomName = if (request.leaveType == LeaveType.CUSTOM) {
          request.customTypeName?.trim()?.ifEmpty { null }
        } else {
          null
        }

        val updated = existing.copy(
          date = request.date,
          leaveType = request.leaveType,
          customTypeName = cleanedCustomName,
          dayFraction = request.dayFraction,
          linkedAttendanceId = preservedLinkedAttendanceId,
          expiresOn = resolvedExpiry,
          reason = request.reason?.trim()?.ifEmpty { null }
        )

        val allExisting = leaveDao.getAllForProfile(existing.workProfileId).map { it.toDomain() }
        val isoDate = DateTimeUtils.formatIsoDate(request.date)
        val sameDayLeaves = leaveDao.getLeavesForDate(existing.workProfileId, isoDate).map { it.toDomain() }
        val sameDayAttendance = attendanceDao.getSessionsForDate(existing.workProfileId, isoDate).map { it.toDomain() }

        enforceConflictClear(
          LeaveCompOffCalculator.validateDayConflicts(
            candidate = updated,
            sameDayLeaves = sameDayLeaves,
            sameDayAttendance = sameDayAttendance,
            allProfileCompOffEarned = allExisting
          )
        )

        val profileToday = DateTimeUtils.workDateForInstant(request.nowEpochMs, profile.timeZoneId)
        val projected = allExisting.map { if (it.id == existing.id) updated else it }
        if (isCompOffType(existing.leaveType) || isCompOffType(updated.leaveType)) {
          enforceValidCompOffTimeline(projected, profileToday)
        }

        val quotaWarning = LeaveCompOffCalculator.evaluateQuotaWarning(
          existingRecords = allExisting,
          policies = policies,
          candidate = updated,
          profileToday = profileToday
        )

        leaveDao.update(updated.toEntity())

        auditLogDao.insert(
          AuditLogEntryEntity(
            workProfileId = existing.workProfileId,
            entityType = AuditEntityType.LEAVE.name,
            entityId = existing.id,
            action = AuditAction.CORRECT.name,
            fieldChangesJson = LeaveAuditHelper.changeAuditJson(existing, updated),
            reason = trimmedAuditReason,
            createdAtEpochMs = request.nowEpochMs
          )
        )

        SaveLeaveOutcome(
          record = updated,
          quotaWarning = quotaWarning,
          policyVersionNumber = activePolicy.versionNumber
        )
      }
    }
  }

  /**
   * Transactionally removes a leave or comp-off entry after checking archived-profile state,
   * locked salary cycles, and full FIFO comp-off timeline validity, preserving a complete
   * removal snapshot in audit_log_entries.
   */
  suspend fun removeLeaveWithAudit(request: RemoveLeaveRequest): Result<LeaveRecord> {
    return runCatching {
      val trimmedAuditReason = request.auditReason.trim()
      require(trimmedAuditReason.isNotEmpty()) {
        "A non-blank audit reason is required when removing a leave entry."
      }

      database.withTransaction {
        val existing = leaveDao.getById(request.leaveId)?.toDomain()
          ?: throw IllegalArgumentException("Leave record ${request.leaveId} not found.")
        val profile = workProfileDao.getProfileById(existing.workProfileId)?.toDomain()
          ?: throw IllegalArgumentException("Work Profile ${existing.workProfileId} not found.")
        require(!profile.isArchived) {
          "Cannot remove leave under archived Work Profile '${profile.employerName}'."
        }

        enforceNotInLockedSalaryCycle(existing.workProfileId, existing.date)

        if (existing.leaveType == LeaveType.COMP_OFF_EARNED) {
          val allExisting = leaveDao.getAllForProfile(existing.workProfileId).map { it.toDomain() }
          val projected = allExisting.filter { it.id != existing.id }
          val profileToday = DateTimeUtils.workDateForInstant(request.nowEpochMs, profile.timeZoneId)
          enforceValidCompOffTimeline(projected, profileToday)
        }

        auditLogDao.insert(
          AuditLogEntryEntity(
            workProfileId = existing.workProfileId,
            entityType = AuditEntityType.LEAVE.name,
            entityId = existing.id,
            action = AuditAction.CORRECT.name,
            fieldChangesJson = LeaveAuditHelper.removeAuditJson(existing),
            reason = trimmedAuditReason,
            createdAtEpochMs = request.nowEpochMs
          )
        )
        leaveDao.deleteById(existing.id)
        existing
      }
    }
  }

  private fun isCompOffType(type: LeaveType): Boolean =
    type == LeaveType.COMP_OFF_EARNED || type == LeaveType.COMP_OFF_USED

  private fun enforceConflictClear(result: LeaveConflictResult) {
    when (result) {
      LeaveConflictResult.Clear -> Unit
      is LeaveConflictResult.InvalidCustomTypeName -> throw IllegalArgumentException(result.message)
      is LeaveConflictResult.InvalidExpiryDate -> throw IllegalArgumentException(result.message)
      is LeaveConflictResult.DuplicateLinkedAttendanceCredit -> {
        throw IllegalStateException(
          "Attendance session #${result.linkedAttendanceId} already has a comp-off credit (leave #${result.existingLeaveId})."
        )
      }
      is LeaveConflictResult.OverlappingSameDayLeave -> throw IllegalStateException(result.message)
      is LeaveConflictResult.ConflictsWithAttendanceSession -> throw IllegalStateException(result.message)
    }
  }

  private fun enforceValidCompOffTimeline(
    projectedRecords: List<LeaveRecord>,
    asOfDate: LocalDate
  ) {
    when (val validation = LeaveCompOffCalculator.validateCompOffTimeline(projectedRecords, asOfDate)) {
      is CompOffTimelineValidation.Valid -> Unit
      is CompOffTimelineValidation.InsufficientBalance -> {
        val s = validation.firstShortfall
        throw IllegalStateException(
          "Insufficient unexpired comp-off balance on ${s.usageDate}: requested " +
            "${LeaveCompOffCalculator.formatHalfUnits(s.requestedHalfUnits)} day(s), " +
            "only ${LeaveCompOffCalculator.formatHalfUnits(s.availableHalfUnits)} day(s) available."
        )
      }
    }
  }

  private suspend fun enforceNotInLockedSalaryCycle(
    workProfileId: Long,
    date: LocalDate
  ) {
    val lockedCycles = salaryDao.getAllForProfile(workProfileId)
      .map { it.toDomain() }
      .filter { it.status == SalaryStatus.FINALIZED || it.status == SalaryStatus.RECONCILED }
    val conflicting = lockedCycles.firstOrNull { cycle ->
      PolicyValidator.rangesOverlap(date, date, cycle.cycleStartDate, cycle.cycleEndDate)
    }
    if (conflicting != null) {
      throw IllegalStateException(
        "Cannot modify leave inside ${conflicting.status.name.lowercase()} salary cycle " +
          "${conflicting.cycleStartDate} to ${conflicting.cycleEndDate}."
      )
    }
  }
}

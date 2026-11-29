package com.example.data.repository

import androidx.room.withTransaction
import com.example.core.time.DateTimeUtils
import com.example.data.local.db.WorkTrackDatabase
import com.example.data.local.db.entity.AuditLogEntryEntity
import com.example.domain.attendance.AttendanceEvaluator
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.AuditAction
import com.example.domain.model.AuditEntityType
import com.example.domain.model.SalaryRecord
import com.example.domain.model.SalaryStatus
import com.example.domain.policy.PolicyValidator
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

sealed class OpenSessionResult {
  data class Created(
    val sessionId: Long,
    val otherProfileOpenSessionIds: List<Long>
  ) : OpenSessionResult()

  data class AlreadyOpenInProfile(val existingSessionId: Long) : OpenSessionResult()

  data class OverlappingCompletedSession(val conflictingSessionIds: List<Long>) : OpenSessionResult()
}

data class ClockInOutcome(
  val session: AttendanceRecord,
  val policyVersionNumber: Int,
  val otherProfileOpenSessionIds: List<Long>
)

data class PastSessionRequest(
  val workProfileId: Long,
  val shiftTemplateId: Long?,
  val clockInEpochMs: Long,
  val clockInOffsetSeconds: Int,
  val clockOutEpochMs: Long,
  val clockOutOffsetSeconds: Int,
  val overrideWorkedMinutes: Int? = null,
  val overrideOvertimeMinutes: Int? = null,
  val overrideStatus: AttendanceStatus? = null,
  val canteenUsedCount: Int? = null,
  val notes: String? = null,
  val auditReason: String,
  val nowEpochMs: Long
)

data class AttendanceCorrectionRequest(
  val sessionId: Long,
  val shiftTemplateId: Long?,
  val clockInEpochMs: Long,
  val clockInOffsetSeconds: Int,
  val clockOutEpochMs: Long?,
  val clockOutOffsetSeconds: Int?,
  val overrideWorkedMinutes: Int? = null,
  val overrideOvertimeMinutes: Int? = null,
  val overrideStatus: AttendanceStatus? = null,
  val canteenUsedCount: Int,
  val notes: String?,
  val auditReason: String,
  val nowEpochMs: Long
)

class AttendanceRepository(
  private val database: WorkTrackDatabase
) {
  private val attendanceDao = database.attendanceDao()
  private val workProfileDao = database.workProfileDao()
  private val shiftTemplateDao = database.shiftTemplateDao()
  private val policyVersionDao = database.policyVersionDao()
  private val salaryDao = database.salaryDao()
  private val auditLogDao = database.auditLogDao()

  fun observeAllForProfile(workProfileId: Long): Flow<List<AttendanceRecord>> =
    attendanceDao.observeAllForProfile(workProfileId).map { list -> list.map { it.toDomain() } }

  fun observeOpenSessionForProfile(workProfileId: Long): Flow<AttendanceRecord?> =
    attendanceDao.observeOpenSessionForProfile(workProfileId).map { it?.toDomain() }

  fun observeSessionsInRange(
    workProfileId: Long,
    startDate: LocalDate,
    endDate: LocalDate
  ): Flow<List<AttendanceRecord>> =
    attendanceDao.observeSessionsInRange(
      workProfileId = workProfileId,
      startDate = DateTimeUtils.formatIsoDate(startDate),
      endDate = DateTimeUtils.formatIsoDate(endDate)
    ).map { list -> list.map { it.toDomain() } }

  fun observeAllOpenSessions(): Flow<List<AttendanceRecord>> =
    attendanceDao.observeAllOpenSessions().map { list -> list.map { it.toDomain() } }

  fun observeTotalSessionCount(): Flow<Int> = attendanceDao.observeTotalSessionCount()

  suspend fun getById(sessionId: Long): AttendanceRecord? =
    attendanceDao.getById(sessionId)?.toDomain()

  suspend fun getSessionsForDate(workProfileId: Long, workDate: LocalDate): List<AttendanceRecord> =
    attendanceDao.getSessionsForDate(workProfileId, DateTimeUtils.formatIsoDate(workDate))
      .map { it.toDomain() }

  /**
   * Phase 1/2 low-level helper preserved for backward compatibility.
   */
  suspend fun startOpenSession(record: AttendanceRecord): OpenSessionResult {
    require(record.status == AttendanceStatus.OPEN) {
      "startOpenSession requires status = AttendanceStatus.OPEN."
    }
    val clockInMs = requireNotNull(record.clockInEpochMs) {
      "Open session requires a fixed clockInEpochMs timestamp."
    }
    return database.withTransaction {
      val openInSameProfile = attendanceDao.getOpenSessionsForProfile(record.workProfileId)
      if (openInSameProfile.isNotEmpty()) {
        return@withTransaction OpenSessionResult.AlreadyOpenInProfile(openInSameProfile.first().id)
      }

      val overlapping = attendanceDao.getOverlappingCompletedSessions(
        workProfileId = record.workProfileId,
        startEpochMs = clockInMs,
        endEpochMs = clockInMs + 1L
      )
      if (overlapping.isNotEmpty()) {
        return@withTransaction OpenSessionResult.OverlappingCompletedSession(
          overlapping.map { it.id }
        )
      }

      val otherProfileOpen = attendanceDao.getOpenSessionsInOtherProfiles(record.workProfileId)
      val isoDate = DateTimeUtils.formatIsoDate(record.workDate)
      val nextSequence = attendanceDao.getMaxSessionSequence(record.workProfileId, isoDate) + 1
      val id = attendanceDao.insert(
        record.copy(sessionSequence = nextSequence).toEntity()
      )
      OpenSessionResult.Created(
        sessionId = id,
        otherProfileOpenSessionIds = otherProfileOpen.map { it.id }
      )
    }
  }

  /**
   * Phase 1/2 low-level helper preserved and hardened to require status == OPEN.
   */
  suspend fun closeSession(
    sessionId: Long,
    clockOutEpochMs: Long,
    clockOutOffsetSeconds: Int,
    finalStatus: AttendanceStatus,
    workedMinutes: Int,
    overtimeMinutes: Int,
    updatedAtEpochMs: Long
  ): Result<AttendanceRecord> {
    require(finalStatus != AttendanceStatus.OPEN) {
      "Closed session must use a non-OPEN AttendanceStatus."
    }
    return database.withTransaction {
      val existing = attendanceDao.getById(sessionId)?.toDomain()
        ?: return@withTransaction Result.failure(IllegalArgumentException("Session $sessionId not found."))
      if (existing.status != AttendanceStatus.OPEN) {
        return@withTransaction Result.failure(
          IllegalStateException("Session $sessionId is already closed (${existing.status}).")
        )
      }
      val clockInMs = existing.clockInEpochMs
        ?: return@withTransaction Result.failure(IllegalStateException("Session $sessionId has no clock-in timestamp."))
      if (clockOutEpochMs < clockInMs) {
        return@withTransaction Result.failure(
          IllegalArgumentException("Clock-out timestamp cannot be earlier than clock-in timestamp.")
        )
      }

      val overlapEnd = maxOf(clockOutEpochMs, clockInMs + 1L)
      val overlapping = attendanceDao.getOverlappingCompletedSessions(
        workProfileId = existing.workProfileId,
        startEpochMs = clockInMs,
        endEpochMs = overlapEnd,
        excludeSessionId = existing.id
      )
      if (overlapping.isNotEmpty()) {
        return@withTransaction Result.failure(
          IllegalStateException("Clock-out interval overlaps another completed attendance session.")
        )
      }

      val updated = existing.copy(
        status = finalStatus,
        clockOutEpochMs = clockOutEpochMs,
        clockOutOffsetSeconds = clockOutOffsetSeconds,
        workedMinutes = workedMinutes,
        overtimeMinutes = overtimeMinutes,
        updatedAtEpochMs = updatedAtEpochMs
      )
      attendanceDao.update(updated.toEntity())
      Result.success(updated)
    }
  }

  /**
   * Phase 3 Clock In: resolves effective-dated policy on workDate, enforces at most one OPEN
   * session per Work Profile, prevents overlaps, anchors fixed timestamp & timezone, and logs audit atomically.
   */
  suspend fun clockInWithPolicy(
    workProfileId: Long,
    shiftTemplateId: Long?,
    nowEpochMs: Long,
    deviceOffsetSeconds: Int,
    notes: String? = null
  ): Result<ClockInOutcome> {
    return runCatching {
      database.withTransaction {
        val profile = workProfileDao.getProfileById(workProfileId)?.toDomain()
          ?: throw IllegalArgumentException("Work Profile $workProfileId not found.")
        require(!profile.isArchived) {
          "Cannot clock in under archived Work Profile '${profile.employerName}'."
        }

        val openInProfile = attendanceDao.getOpenSessionsForProfile(workProfileId)
        check(openInProfile.isEmpty()) {
          "An attendance session is already open for '${profile.employerName}'. Clock out before starting another."
        }

        val workDate = DateTimeUtils.workDateForInstant(nowEpochMs, profile.timeZoneId)
        enforceNotInLockedSalaryCycle(workProfileId, workDate, workDate)
        val policies = policyVersionDao.getPoliciesForProfile(workProfileId).map { it.toDomain() }
        val activePolicy = PolicyValidator.resolveForDate(policies, workDate)
          ?: throw IllegalStateException(
            "No active policy covers $workDate for '${profile.employerName}'. Add or extend a Policy Version first."
          )

        val effectiveShiftId = shiftTemplateId ?: activePolicy.defaultShiftTemplateId
        val shift = effectiveShiftId?.let { id ->
          val found = shiftTemplateDao.getById(id)?.toDomain()
            ?: throw IllegalArgumentException("Selected shift template does not exist.")
          require(found.workProfileId == workProfileId) {
            "Selected shift template does not belong to '${profile.employerName}'."
          }
          require(!found.isArchived) {
            "Cannot clock in using archived shift template '${found.name}'."
          }
          found
        }

        val overlapping = attendanceDao.getOverlappingCompletedSessions(
          workProfileId = workProfileId,
          startEpochMs = nowEpochMs,
          endEpochMs = nowEpochMs + 1L
        )
        check(overlapping.isEmpty()) {
          "Check-in timestamp overlaps an existing completed attendance session for '${profile.employerName}'."
        }

        val otherProfileOpen = attendanceDao.getOpenSessionsInOtherProfiles(workProfileId)
        val isoDate = DateTimeUtils.formatIsoDate(workDate)
        val nextSequence = attendanceDao.getMaxSessionSequence(workProfileId, isoDate) + 1
        val late = AttendanceEvaluator.isClockInLate(nowEpochMs, workDate, profile.timeZoneId, shift)
        val trimmedNotes = notes?.trim()?.ifEmpty { null }

        val newRecord = AttendanceRecord(
          workProfileId = workProfileId,
          shiftTemplateId = shift?.id,
          policyVersionId = activePolicy.id,
          workDate = workDate,
          sessionSequence = nextSequence,
          profileTimeZoneId = profile.timeZoneId,
          status = AttendanceStatus.OPEN,
          clockInEpochMs = nowEpochMs,
          clockInOffsetSeconds = deviceOffsetSeconds,
          isLate = late,
          notes = trimmedNotes,
          createdAtEpochMs = nowEpochMs,
          updatedAtEpochMs = nowEpochMs
        )
        val savedId = attendanceDao.insert(newRecord.toEntity())
        val saved = newRecord.copy(id = savedId)

        auditLogDao.insert(
          AuditLogEntryEntity(
            workProfileId = workProfileId,
            entityType = AuditEntityType.ATTENDANCE.name,
            entityId = savedId,
            action = AuditAction.CREATE.name,
            fieldChangesJson = AttendanceAuditHelper.createAuditJson(saved, "CLOCK_IN"),
            reason = "Clocked in via device clock",
            createdAtEpochMs = nowEpochMs
          )
        )

        ClockInOutcome(
          session = saved,
          policyVersionNumber = activePolicy.versionNumber,
          otherProfileOpenSessionIds = otherProfileOpen.map { it.id }
        )
      }
    }
  }

  /**
   * Phase 3 Clock Out: closes the single OPEN session for [workProfileId] using the anchored
   * PolicyVersion and ShiftTemplate, strictly preserving anchored workDate/timezone/policyVersionId.
   */
  suspend fun clockOutWithPolicy(
    workProfileId: Long,
    nowEpochMs: Long,
    deviceOffsetSeconds: Int,
    notes: String? = null
  ): Result<AttendanceRecord> {
    return runCatching {
      database.withTransaction {
        val openSessions = attendanceDao.getOpenSessionsForProfile(workProfileId)
        val existing = openSessions.firstOrNull()?.toDomain()
          ?: throw IllegalStateException("No open attendance session found to clock out.")
        val clockInMs = existing.clockInEpochMs
          ?: throw IllegalStateException("Open session ${existing.id} is missing a clock-in timestamp.")
        require(nowEpochMs >= clockInMs) {
          "Clock-out timestamp cannot be earlier than clock-in timestamp."
        }

        val overlapEnd = maxOf(nowEpochMs, clockInMs + 1L)
        val overlapping = attendanceDao.getOverlappingCompletedSessions(
          workProfileId = workProfileId,
          startEpochMs = clockInMs,
          endEpochMs = overlapEnd,
          excludeSessionId = existing.id
        )
        check(overlapping.isEmpty()) {
          "Clock-out interval overlaps another completed attendance session."
        }

        val endDate = DateTimeUtils.workDateForInstant(nowEpochMs, existing.profileTimeZoneId)
        enforceNotInLockedSalaryCycle(workProfileId, existing.workDate, endDate)

        val anchoredPolicy = policyVersionDao.getById(existing.policyVersionId)?.toDomain()
          ?: throw IllegalStateException("Anchored policy version ${existing.policyVersionId} not found.")
        val shift = existing.shiftTemplateId?.let { shiftTemplateDao.getById(it)?.toDomain() }

        val eval = AttendanceEvaluator.evaluateCompletedSession(
          workDate = existing.workDate,
          profileTimeZoneId = existing.profileTimeZoneId,
          clockInEpochMs = clockInMs,
          clockOutEpochMs = nowEpochMs,
          policy = anchoredPolicy,
          shift = shift
        )
        val mergedNotes = notes?.trim()?.ifEmpty { null } ?: existing.notes

        val updated = existing.copy(
          status = eval.status,
          clockOutEpochMs = nowEpochMs,
          clockOutOffsetSeconds = deviceOffsetSeconds,
          workedMinutes = eval.workedMinutes,
          overtimeMinutes = eval.overtimeMinutes,
          overtimeOverridden = false,
          isLate = eval.isLate,
          canteenUsedCount = eval.defaultCanteenUsedCount,
          notes = mergedNotes,
          updatedAtEpochMs = nowEpochMs
        )
        attendanceDao.update(updated.toEntity())

        auditLogDao.insert(
          AuditLogEntryEntity(
            workProfileId = workProfileId,
            entityType = AuditEntityType.ATTENDANCE.name,
            entityId = existing.id,
            action = AuditAction.UPDATE.name,
            fieldChangesJson = AttendanceAuditHelper.changeAuditJson(existing, updated),
            reason = "Clocked out via device clock",
            createdAtEpochMs = nowEpochMs
          )
        )

        updated
      }
    }
  }

  /**
   * Secondary Phase 3 flow: logs a completed past attendance session with mandatory audit reason,
   * effective-dated policy validation, overlap checks, and finalized-cycle lock enforcement.
   */
  suspend fun addPastSessionWithAudit(request: PastSessionRequest): Result<AttendanceRecord> {
    return runCatching {
      val trimmedReason = request.auditReason.trim()
      require(trimmedReason.isNotEmpty()) {
        "An audit reason is required when adding a past attendance session."
      }
      require(request.clockOutEpochMs >= request.clockInEpochMs) {
        "Clock-out time cannot be earlier than clock-in time."
      }
      require(request.clockOutEpochMs <= request.nowEpochMs) {
        "Past attendance session cannot end in the future."
      }
      if (request.overrideWorkedMinutes != null) {
        require(request.overrideWorkedMinutes >= 0) { "Worked minutes cannot be negative." }
      }
      if (request.overrideOvertimeMinutes != null) {
        require(request.overrideOvertimeMinutes >= 0) { "Overtime minutes cannot be negative." }
      }
      if (request.canteenUsedCount != null) {
        require(request.canteenUsedCount >= 0) { "Canteen count cannot be negative." }
      }

      database.withTransaction {
        val profile = workProfileDao.getProfileById(request.workProfileId)?.toDomain()
          ?: throw IllegalArgumentException("Work Profile ${request.workProfileId} not found.")
        require(!profile.isArchived) {
          "Cannot add attendance under archived Work Profile '${profile.employerName}'."
        }

        val workDate = DateTimeUtils.workDateForInstant(request.clockInEpochMs, profile.timeZoneId)
        val endDate = DateTimeUtils.workDateForInstant(request.clockOutEpochMs, profile.timeZoneId)
        enforceNotInLockedSalaryCycle(request.workProfileId, workDate, endDate)

        val policies = policyVersionDao.getPoliciesForProfile(request.workProfileId).map { it.toDomain() }
        val activePolicy = PolicyValidator.resolveForDate(policies, workDate)
          ?: throw IllegalStateException(
            "No effective-dated policy covers $workDate for '${profile.employerName}'. Add or extend a policy first."
          )

        val shift = request.shiftTemplateId?.let { id ->
          val found = shiftTemplateDao.getById(id)?.toDomain()
            ?: throw IllegalArgumentException("Selected shift template does not exist.")
          require(found.workProfileId == request.workProfileId) {
            "Shift template must belong to the same Work Profile."
          }
          found
        }

        checkNoSessionOverlap(
          workProfileId = request.workProfileId,
          startEpochMs = request.clockInEpochMs,
          endEpochMs = request.clockOutEpochMs,
          excludeSessionId = -1L
        )

        val eval = AttendanceEvaluator.evaluateCompletedSession(
          workDate = workDate,
          profileTimeZoneId = profile.timeZoneId,
          clockInEpochMs = request.clockInEpochMs,
          clockOutEpochMs = request.clockOutEpochMs,
          policy = activePolicy,
          shift = shift,
          overrideWorkedMinutes = request.overrideWorkedMinutes,
          overrideOvertimeMinutes = request.overrideOvertimeMinutes,
          overrideStatus = request.overrideStatus
        )

        val isoDate = DateTimeUtils.formatIsoDate(workDate)
        val nextSequence = attendanceDao.getMaxSessionSequence(request.workProfileId, isoDate) + 1
        val newRecord = AttendanceRecord(
          workProfileId = request.workProfileId,
          shiftTemplateId = shift?.id,
          policyVersionId = activePolicy.id,
          workDate = workDate,
          sessionSequence = nextSequence,
          profileTimeZoneId = profile.timeZoneId,
          status = eval.status,
          clockInEpochMs = request.clockInEpochMs,
          clockInOffsetSeconds = request.clockInOffsetSeconds,
          clockOutEpochMs = request.clockOutEpochMs,
          clockOutOffsetSeconds = request.clockOutOffsetSeconds,
          workedMinutes = eval.workedMinutes,
          overtimeMinutes = eval.overtimeMinutes,
          overtimeOverridden = eval.overtimeOverridden,
          isLate = eval.isLate,
          canteenUsedCount = request.canteenUsedCount ?: eval.defaultCanteenUsedCount,
          isCorrected = false,
          notes = request.notes?.trim()?.ifEmpty { null },
          createdAtEpochMs = request.nowEpochMs,
          updatedAtEpochMs = request.nowEpochMs
        )

        val savedId = attendanceDao.insert(newRecord.toEntity())
        val saved = newRecord.copy(id = savedId)

        auditLogDao.insert(
          AuditLogEntryEntity(
            workProfileId = request.workProfileId,
            entityType = AuditEntityType.ATTENDANCE.name,
            entityId = savedId,
            action = AuditAction.CREATE.name,
            fieldChangesJson = AttendanceAuditHelper.createAuditJson(saved, "MANUAL_PAST_SESSION"),
            reason = trimmedReason,
            createdAtEpochMs = request.nowEpochMs
          )
        )
        saved
      }
    }
  }

  /**
   * Explicit correction workflow: validates timestamps, overlap, mandatory audit reason, and
   * finalized/reconciled salary cycle lock; sets isCorrected = true; preserves original values
   * atomically in audit_log_entries with AuditAction.CORRECT and the correction timestamp.
   */
  suspend fun correctSessionWithAudit(request: AttendanceCorrectionRequest): Result<AttendanceRecord> {
    return runCatching {
      val trimmedReason = request.auditReason.trim()
      require(trimmedReason.isNotEmpty()) {
        "A correction reason is required for the audit log."
      }
      require(request.canteenUsedCount >= 0) { "Canteen count cannot be negative." }
      if (request.overrideWorkedMinutes != null) {
        require(request.overrideWorkedMinutes >= 0) { "Worked minutes cannot be negative." }
      }
      if (request.overrideOvertimeMinutes != null) {
        require(request.overrideOvertimeMinutes >= 0) { "Overtime minutes cannot be negative." }
      }
      if (request.clockOutEpochMs != null) {
        require(request.clockOutEpochMs >= request.clockInEpochMs) {
          "Clock-out time cannot be earlier than clock-in time."
        }
      }

      database.withTransaction {
        val existing = attendanceDao.getById(request.sessionId)?.toDomain()
          ?: throw IllegalArgumentException("Attendance session ${request.sessionId} not found.")

        val existingEndDate = existing.clockOutEpochMs?.let {
          DateTimeUtils.workDateForInstant(it, existing.profileTimeZoneId)
        } ?: existing.workDate
        enforceNotInLockedSalaryCycle(existing.workProfileId, existing.workDate, existingEndDate)

        val newWorkDate = DateTimeUtils.workDateForInstant(request.clockInEpochMs, existing.profileTimeZoneId)
        val newEndDate = request.clockOutEpochMs?.let {
          DateTimeUtils.workDateForInstant(it, existing.profileTimeZoneId)
        } ?: newWorkDate
        enforceNotInLockedSalaryCycle(existing.workProfileId, newWorkDate, newEndDate)

        val shift = request.shiftTemplateId?.let { id ->
          val found = shiftTemplateDao.getById(id)?.toDomain()
            ?: throw IllegalArgumentException("Selected shift template does not exist.")
          require(found.workProfileId == existing.workProfileId) {
            "Shift template must belong to the same Work Profile."
          }
          found
        }

        val effectivePolicy = if (newWorkDate == existing.workDate) {
          policyVersionDao.getById(existing.policyVersionId)?.toDomain()
            ?: throw IllegalStateException("Anchored policy version ${existing.policyVersionId} not found.")
        } else {
          val policies = policyVersionDao.getPoliciesForProfile(existing.workProfileId).map { it.toDomain() }
          PolicyValidator.resolveForDate(policies, newWorkDate)
            ?: throw IllegalStateException(
              "No effective-dated policy covers $newWorkDate. Add or extend a Policy Version first."
            )
        }

        val targetSequence = if (newWorkDate == existing.workDate) {
          existing.sessionSequence
        } else {
          attendanceDao.getMaxSessionSequence(
            existing.workProfileId,
            DateTimeUtils.formatIsoDate(newWorkDate)
          ) + 1
        }

        if (request.clockOutEpochMs == null) {
          // Keeping session OPEN: ensure no other OPEN session exists in this profile and no overlap at clock-in
          val otherOpen = attendanceDao.getOpenSessionsForProfile(existing.workProfileId)
            .filter { it.id != existing.id }
          check(otherOpen.isEmpty()) {
            "Cannot leave this session OPEN because another session is already open for this Work Profile."
          }
          checkNoSessionOverlap(
            workProfileId = existing.workProfileId,
            startEpochMs = request.clockInEpochMs,
            endEpochMs = request.clockInEpochMs + 1L,
            excludeSessionId = existing.id
          )
        } else {
          checkNoSessionOverlap(
            workProfileId = existing.workProfileId,
            startEpochMs = request.clockInEpochMs,
            endEpochMs = request.clockOutEpochMs,
            excludeSessionId = existing.id
          )
        }

        val updated = if (request.clockOutEpochMs == null) {
          val late = AttendanceEvaluator.isClockInLate(
            clockInEpochMs = request.clockInEpochMs,
            workDate = newWorkDate,
            profileTimeZoneId = existing.profileTimeZoneId,
            shift = shift
          )
          existing.copy(
            shiftTemplateId = shift?.id,
            policyVersionId = effectivePolicy.id,
            workDate = newWorkDate,
            sessionSequence = targetSequence,
            status = AttendanceStatus.OPEN,
            clockInEpochMs = request.clockInEpochMs,
            clockInOffsetSeconds = request.clockInOffsetSeconds,
            clockOutEpochMs = null,
            clockOutOffsetSeconds = null,
            workedMinutes = null,
            overtimeMinutes = 0,
            overtimeOverridden = false,
            isLate = late,
            canteenUsedCount = request.canteenUsedCount,
            isCorrected = true,
            notes = request.notes?.trim()?.ifEmpty { null },
            updatedAtEpochMs = request.nowEpochMs
          )
        } else {
          val eval = AttendanceEvaluator.evaluateCompletedSession(
            workDate = newWorkDate,
            profileTimeZoneId = existing.profileTimeZoneId,
            clockInEpochMs = request.clockInEpochMs,
            clockOutEpochMs = request.clockOutEpochMs,
            policy = effectivePolicy,
            shift = shift,
            overrideWorkedMinutes = request.overrideWorkedMinutes,
            overrideOvertimeMinutes = request.overrideOvertimeMinutes,
            overrideStatus = request.overrideStatus
          )
          existing.copy(
            shiftTemplateId = shift?.id,
            policyVersionId = effectivePolicy.id,
            workDate = newWorkDate,
            sessionSequence = targetSequence,
            status = eval.status,
            clockInEpochMs = request.clockInEpochMs,
            clockInOffsetSeconds = request.clockInOffsetSeconds,
            clockOutEpochMs = request.clockOutEpochMs,
            clockOutOffsetSeconds = request.clockOutOffsetSeconds ?: existing.clockOutOffsetSeconds ?: request.clockInOffsetSeconds,
            workedMinutes = eval.workedMinutes,
            overtimeMinutes = eval.overtimeMinutes,
            overtimeOverridden = eval.overtimeOverridden,
            isLate = eval.isLate,
            canteenUsedCount = request.canteenUsedCount,
            isCorrected = true,
            notes = request.notes?.trim()?.ifEmpty { null },
            updatedAtEpochMs = request.nowEpochMs
          )
        }

        attendanceDao.update(updated.toEntity())

        auditLogDao.insert(
          AuditLogEntryEntity(
            workProfileId = existing.workProfileId,
            entityType = AuditEntityType.ATTENDANCE.name,
            entityId = existing.id,
            action = AuditAction.CORRECT.name,
            fieldChangesJson = AttendanceAuditHelper.changeAuditJson(existing, updated),
            reason = trimmedReason,
            createdAtEpochMs = request.nowEpochMs
          )
        )

        updated
      }
    }
  }

  private suspend fun checkNoSessionOverlap(
    workProfileId: Long,
    startEpochMs: Long,
    endEpochMs: Long,
    excludeSessionId: Long
  ) {
    val effectiveEnd = maxOf(endEpochMs, startEpochMs + 1L)
    val overlappingCompleted = attendanceDao.getOverlappingCompletedSessions(
      workProfileId = workProfileId,
      startEpochMs = startEpochMs,
      endEpochMs = effectiveEnd,
      excludeSessionId = excludeSessionId
    )
    check(overlappingCompleted.isEmpty()) {
      "This attendance interval overlaps an existing completed session for this Work Profile."
    }
    val openSessions = attendanceDao.getOpenSessionsForProfile(workProfileId)
      .filter { it.id != excludeSessionId }
    val overlapsOpen = openSessions.any { open ->
      val openStart = open.clockInEpochMs ?: return@any false
      effectiveEnd > openStart
    }
    check(!overlapsOpen) {
      "This attendance interval overlaps the currently open session for this Work Profile."
    }
  }

  private suspend fun enforceNotInLockedSalaryCycle(
    workProfileId: Long,
    startDate: LocalDate,
    endDate: LocalDate
  ) {
    val safeEnd = if (endDate.isBefore(startDate)) startDate else endDate
    val lockedCycles: List<SalaryRecord> = salaryDao.getAllForProfile(workProfileId)
      .map { it.toDomain() }
      .filter { it.status == SalaryStatus.FINALIZED || it.status == SalaryStatus.RECONCILED }
    val conflicting = lockedCycles.firstOrNull { cycle ->
      PolicyValidator.rangesOverlap(startDate, safeEnd, cycle.cycleStartDate, cycle.cycleEndDate)
    }
    if (conflicting != null) {
      throw IllegalStateException(
        "Cannot modify attendance inside ${conflicting.status.name.lowercase()} salary cycle " +
          "${conflicting.cycleStartDate} to ${conflicting.cycleEndDate}."
      )
    }
  }
}

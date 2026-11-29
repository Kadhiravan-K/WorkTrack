package com.example.domain.policy

import com.example.core.time.DateTimeUtils
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.PolicyVersion
import com.example.domain.model.SalaryRecord
import com.example.domain.model.SalaryStatus
import java.time.LocalDate

data class DateRangeGap(
  val startDate: LocalDate,
  val endDate: LocalDate
)

data class AutoClosePreview(
  val priorPolicyId: Long,
  val priorVersionNumber: Int,
  val priorEffectiveFrom: LocalDate,
  val proposedEffectiveTo: LocalDate
)

enum class BackdatedPolicyAction {
  KEEP_EXISTING_AS_LOGGED,
  RELINK_UNFINALIZED_ATTENDANCE
}

data class BackdatedPolicyImpact(
  val affectedUnfinalizedAttendanceIds: List<Long>,
  val lockedAttendanceIds: List<Long>,
  val overnightBoundaryAttendanceIds: List<Long>,
  val affectedDraftSalaryIds: List<Long>,
  val lockedFinalizedSalaryIds: List<Long>
) {
  val totalAffectedAttendanceCount: Int
    get() = affectedUnfinalizedAttendanceIds.size + lockedAttendanceIds.size

  val hasAnyExistingRecordsInRange: Boolean
    get() = totalAffectedAttendanceCount > 0 ||
      affectedDraftSalaryIds.isNotEmpty() ||
      lockedFinalizedSalaryIds.isNotEmpty()
}

sealed class PolicyValidationResult {
  data object Valid : PolicyValidationResult()

  data class InvalidRange(val message: String) : PolicyValidationResult()

  data class OverlapDetected(
    val conflictingVersionNumber: Int,
    val conflictingStart: LocalDate,
    val conflictingEnd: LocalDate?
  ) : PolicyValidationResult()
}

/**
 * Pure Kotlin policy versioning validator, auto-close planner, coverage-gap detector,
 * and backdated-change impact analyzer.
 *
 * Semantics: [PolicyVersion.effectiveFrom] and [PolicyVersion.effectiveTo] are both INCLUSIVE.
 * A null [PolicyVersion.effectiveTo] represents an open-ended range extending forward indefinitely.
 */
object PolicyValidator {

  fun isDateInPolicyRange(
    date: LocalDate,
    effectiveFrom: LocalDate,
    effectiveTo: LocalDate?
  ): Boolean {
    return !date.isBefore(effectiveFrom) &&
      (effectiveTo == null || !date.isAfter(effectiveTo))
  }

  /**
   * Computes whether an existing open-ended policy version can be auto-closed to
   * (candidate.effectiveFrom - 1 day) to make room for [candidate].
   */
  fun previewAutoClose(
    candidate: PolicyVersion,
    existingVersions: List<PolicyVersion>
  ): AutoClosePreview? {
    val openEndedPrior = existingVersions
      .filter { it.id != candidate.id && it.workProfileId == candidate.workProfileId }
      .filter { it.effectiveTo == null && it.effectiveFrom.isBefore(candidate.effectiveFrom) }
      .maxByOrNull { it.effectiveFrom }
      ?: return null

    val proposedEnd = candidate.effectiveFrom.minusDays(1)
    if (proposedEnd.isBefore(openEndedPrior.effectiveFrom)) return null

    return AutoClosePreview(
      priorPolicyId = openEndedPrior.id,
      priorVersionNumber = openEndedPrior.versionNumber,
      priorEffectiveFrom = openEndedPrior.effectiveFrom,
      proposedEffectiveTo = proposedEnd
    )
  }

  fun validateCandidate(
    candidate: PolicyVersion,
    existingVersions: List<PolicyVersion>,
    autoClosePreview: AutoClosePreview? = null
  ): PolicyValidationResult {
    if (candidate.effectiveTo != null && candidate.effectiveTo.isBefore(candidate.effectiveFrom)) {
      return PolicyValidationResult.InvalidRange(
        "Policy effectiveTo (${candidate.effectiveTo}) cannot be before effectiveFrom (${candidate.effectiveFrom})."
      )
    }

    val adjustedPeers = existingVersions
      .filter { it.id != candidate.id && it.workProfileId == candidate.workProfileId }
      .map { peer ->
        if (autoClosePreview != null && peer.id == autoClosePreview.priorPolicyId) {
          peer.copy(effectiveTo = autoClosePreview.proposedEffectiveTo)
        } else {
          peer
        }
      }

    for (other in adjustedPeers) {
      if (rangesOverlap(candidate.effectiveFrom, candidate.effectiveTo, other.effectiveFrom, other.effectiveTo)) {
        return PolicyValidationResult.OverlapDetected(
          conflictingVersionNumber = other.versionNumber,
          conflictingStart = other.effectiveFrom,
          conflictingEnd = other.effectiveTo
        )
      }
    }

    return PolicyValidationResult.Valid
  }

  fun projectVersionsAfterSave(
    candidate: PolicyVersion,
    existingVersions: List<PolicyVersion>,
    autoClosePreview: AutoClosePreview?
  ): List<PolicyVersion> {
    val updatedPeers = existingVersions
      .filter { it.id != candidate.id && it.workProfileId == candidate.workProfileId }
      .map { peer ->
        if (autoClosePreview != null && peer.id == autoClosePreview.priorPolicyId) {
          peer.copy(effectiveTo = autoClosePreview.proposedEffectiveTo)
        } else {
          peer
        }
      }
    return (updatedPeers + candidate).sortedBy { it.effectiveFrom }
  }

  fun rangesOverlap(
    startA: LocalDate,
    endA: LocalDate?,
    startB: LocalDate,
    endB: LocalDate?
  ): Boolean {
    val aEndsBeforeBStarts = endA != null && endA.isBefore(startB)
    val bEndsBeforeAStarts = endB != null && endB.isBefore(startA)
    return !aEndsBeforeBStarts && !bEndsBeforeAStarts
  }

  /**
   * Resolves the single active policy for [targetDate], or null if there is a coverage gap.
   */
  fun resolveForDate(
    versions: List<PolicyVersion>,
    targetDate: LocalDate
  ): PolicyVersion? {
    return versions.firstOrNull { version ->
      isDateInPolicyRange(targetDate, version.effectiveFrom, version.effectiveTo)
    }
  }

  /**
   * Detects any uncovered date gaps within [coverageStart..coverageEnd] inclusive.
   */
  fun detectCoverageGaps(
    versions: List<PolicyVersion>,
    coverageStart: LocalDate,
    coverageEnd: LocalDate
  ): List<DateRangeGap> {
    if (coverageEnd.isBefore(coverageStart)) return emptyList()
    if (versions.isEmpty()) return listOf(DateRangeGap(coverageStart, coverageEnd))

    val sorted = versions.sortedBy { it.effectiveFrom }
    val gaps = mutableListOf<DateRangeGap>()
    var cursor = coverageStart

    for (version in sorted) {
      val vStart = version.effectiveFrom
      val vEnd = version.effectiveTo ?: coverageEnd

      if (vEnd.isBefore(cursor)) continue
      if (vStart.isAfter(coverageEnd)) break

      if (vStart.isAfter(cursor)) {
        gaps.add(DateRangeGap(cursor, vStart.minusDays(1)))
      }

      val nextCursor = if (vEnd.isAfter(coverageEnd)) coverageEnd.plusDays(1) else vEnd.plusDays(1)
      if (nextCursor.isAfter(cursor)) {
        cursor = nextCursor
      }
      if (cursor.isAfter(coverageEnd)) break
    }

    if (!cursor.isAfter(coverageEnd)) {
      gaps.add(DateRangeGap(cursor, coverageEnd))
    }

    return gaps
  }

  /**
   * Returns true if [candidateEffectiveFrom] is strictly earlier than [referenceToday]
   * (evaluated in the Work Profile's configured timezone).
   */
  fun isBackdated(candidateEffectiveFrom: LocalDate, referenceToday: LocalDate): Boolean {
    return candidateEffectiveFrom.isBefore(referenceToday)
  }

  /**
   * Analyzes which existing attendance sessions and salary cycles fall inside or cross
   * [effectiveFrom..effectiveTo] (inclusive) using [profileTimeZoneId].
   *
   * - Overnight sessions whose clock-out date in [profileTimeZoneId] enters the policy range
   *   are included in impact detection and flagged in [BackdatedPolicyImpact.overnightBoundaryAttendanceIds].
   * - Sessions overlapping any FINALIZED or RECONCILED salary cycle are strictly separated into
   *   [BackdatedPolicyImpact.lockedAttendanceIds] and are NEVER eligible for re-linking.
   */
  fun analyzeEffectiveRangeImpact(
    profileTimeZoneId: String,
    effectiveFrom: LocalDate,
    effectiveTo: LocalDate?,
    attendanceRecords: List<AttendanceRecord>,
    salaryRecords: List<SalaryRecord>
  ): BackdatedPolicyImpact {
    val lockedCycles = salaryRecords.filter {
      it.status == SalaryStatus.FINALIZED || it.status == SalaryStatus.RECONCILED
    }
    val draftCycles = salaryRecords.filter { it.status == SalaryStatus.DRAFT_ESTIMATE }

    val affectedDraftSalaryIds = draftCycles
      .filter { rangesOverlap(it.cycleStartDate, it.cycleEndDate, effectiveFrom, effectiveTo) }
      .map { it.id }

    val lockedFinalizedSalaryIds = lockedCycles
      .filter { rangesOverlap(it.cycleStartDate, it.cycleEndDate, effectiveFrom, effectiveTo) }
      .map { it.id }

    val unfinalizedAttendanceIds = mutableListOf<Long>()
    val lockedAttendanceIds = mutableListOf<Long>()
    val overnightBoundaryIds = mutableListOf<Long>()

    for (session in attendanceRecords) {
      val anchoredInRange = isDateInPolicyRange(session.workDate, effectiveFrom, effectiveTo)
      val clockOutDate = session.clockOutEpochMs?.let {
        DateTimeUtils.workDateForInstant(it, profileTimeZoneId)
      }
      val effectiveEndDate = if (clockOutDate != null && !clockOutDate.isBefore(session.workDate)) {
        clockOutDate
      } else {
        session.workDate
      }
      val overnightCrossesIntoRange = effectiveEndDate.isAfter(session.workDate) &&
        !anchoredInRange &&
        rangesOverlap(session.workDate, effectiveEndDate, effectiveFrom, effectiveTo)

      if (!anchoredInRange && !overnightCrossesIntoRange) continue

      if (overnightCrossesIntoRange) {
        overnightBoundaryIds.add(session.id)
      }

      val inLockedSalaryCycle = lockedCycles.any { cycle ->
        rangesOverlap(session.workDate, effectiveEndDate, cycle.cycleStartDate, cycle.cycleEndDate)
      }

      if (inLockedSalaryCycle) {
        lockedAttendanceIds.add(session.id)
      } else {
        unfinalizedAttendanceIds.add(session.id)
      }
    }

    return BackdatedPolicyImpact(
      affectedUnfinalizedAttendanceIds = unfinalizedAttendanceIds,
      lockedAttendanceIds = lockedAttendanceIds,
      overnightBoundaryAttendanceIds = overnightBoundaryIds,
      affectedDraftSalaryIds = affectedDraftSalaryIds,
      lockedFinalizedSalaryIds = lockedFinalizedSalaryIds
    )
  }
}

package com.example.domain.policy

import com.example.core.time.DateTimeUtils
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.PolicyVersion
import com.example.domain.model.SalaryRecord
import com.example.domain.model.SalaryStatus
import com.example.domain.model.ShiftTemplate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

enum class BackdateHandlingChoice {
  /** Default safe choice: keep all historical attendance and salary rows untouched. */
  KEEP_EXISTING_AS_LOGGED,

  /**
   * Explicitly opted-in choice: re-link policyVersionId ONLY on eligible unfinalized attendance
   * records whose anchored workDate falls inside [effectiveFrom, effectiveTo] inclusive.
   * Fixed punch timestamps and finalized/reconciled salary snapshots are never modified.
   * Draft salary recalculation is deferred to Phase 5 and recorded in the audit log.
   */
  RELINK_UNFINALIZED_ATTENDANCE
}

data class PriorPolicyAutoClosePreview(
  val priorPolicyId: Long,
  val priorVersionNumber: Int,
  val priorEffectiveFrom: LocalDate,
  val proposedEffectiveTo: LocalDate
)

data class BackdateImpactSummary(
  val isBackdated: Boolean,
  val effectiveFrom: LocalDate,
  val effectiveTo: LocalDate?,
  val eligibleUnfinalizedAttendanceIds: List<Long>,
  val lockedAttendanceIds: List<Long>,
  val overnightBoundaryCrossingIds: List<Long>,
  val affectedDraftSalaryCycles: List<SalaryRecord>,
  val affectedLockedSalaryCycles: List<SalaryRecord>
) {
  val hasAffectedRecords: Boolean
    get() = eligibleUnfinalizedAttendanceIds.isNotEmpty() ||
      lockedAttendanceIds.isNotEmpty() ||
      overnightBoundaryCrossingIds.isNotEmpty() ||
      affectedDraftSalaryCycles.isNotEmpty() ||
      affectedLockedSalaryCycles.isNotEmpty()

  val requiresBackdateConfirmation: Boolean
    get() = isBackdated || hasAffectedRecords
}

data class ShiftScheduleSummary(
  val startMinutes: Int,
  val endMinutesWrapped: Int,
  val crossesMidnight: Boolean,
  val grossDurationMinutes: Int,
  val netScheduledMinutes: Int
) {
  fun formatRange(use24HourClock: Boolean): String {
    val startStr = formatClockMinutes(startMinutes, use24HourClock)
    val endStr = formatClockMinutes(endMinutesWrapped, use24HourClock)
    return if (crossesMidnight) "$startStr – $endStr (+1d)" else "$startStr – $endStr"
  }

  companion object {
    fun fromTemplate(template: ShiftTemplate): ShiftScheduleSummary {
      return fromSchedule(
        startMinutes = template.startMinutesFromMidnight,
        durationMinutes = template.durationMinutes,
        breakMinutes = template.breakMinutes
      )
    }

    fun fromSchedule(
      startMinutes: Int,
      durationMinutes: Int,
      breakMinutes: Int
    ): ShiftScheduleSummary {
      val totalEnd = startMinutes + durationMinutes
      val crossesMidnight = totalEnd >= 24 * 60
      val wrappedEnd = totalEnd % (24 * 60)
      val netMinutes = (durationMinutes - breakMinutes).coerceAtLeast(0)
      return ShiftScheduleSummary(
        startMinutes = startMinutes,
        endMinutesWrapped = wrappedEnd,
        crossesMidnight = crossesMidnight,
        grossDurationMinutes = durationMinutes,
        netScheduledMinutes = netMinutes
      )
    }

    fun formatClockMinutes(minutesFromMidnight: Int, use24HourClock: Boolean): String {
      val safe = ((minutesFromMidnight % 1440) + 1440) % 1440
      val hour = safe / 60
      val minute = safe % 60
      return if (use24HourClock) {
        String.format(Locale.US, "%02d:%02d", hour, minute)
      } else {
        val period = if (hour < 12) "AM" else "PM"
        val displayHour = when {
          hour == 0 -> 12
          hour > 12 -> hour - 12
          else -> hour
        }
        String.format(Locale.US, "%d:%02d %s", displayHour, minute, period)
      }
    }
  }
}

/**
 * Pure Kotlin evaluator for policy auto-close previews and backdated-policy impact analysis.
 * Uses inclusive [effectiveFrom, effectiveTo] date semantics and the Work Profile's timezone.
 */
object PolicyImpactEvaluator {

  /**
   * Finds an existing open-ended policy version that started strictly before [candidateEffectiveFrom]
   * and can be auto-closed inclusively on [candidateEffectiveFrom.minusDays(1)].
   */
  fun findAutoCloseCandidate(
    existingVersions: List<PolicyVersion>,
    candidateEffectiveFrom: LocalDate,
    excludePolicyId: Long = 0L
  ): PriorPolicyAutoClosePreview? {
    val openEndedPrior = existingVersions
      .filter { it.id != excludePolicyId && it.effectiveTo == null && it.effectiveFrom.isBefore(candidateEffectiveFrom) }
      .maxByOrNull { it.effectiveFrom }
      ?: return null

    return PriorPolicyAutoClosePreview(
      priorPolicyId = openEndedPrior.id,
      priorVersionNumber = openEndedPrior.versionNumber,
      priorEffectiveFrom = openEndedPrior.effectiveFrom,
      proposedEffectiveTo = candidateEffectiveFrom.minusDays(1)
    )
  }

  fun isDateInInclusiveRange(
    date: LocalDate,
    start: LocalDate,
    end: LocalDate?
  ): Boolean {
    return !date.isBefore(start) && (end == null || !date.isAfter(end))
  }

  /**
   * Evaluates exact impact of a candidate policy range [effectiveFrom, effectiveTo] (inclusive)
   * evaluated in [profileTimeZoneId]:
   *
   * - Salary cycles overlapping [effectiveFrom, effectiveTo] (including cycles crossing a boundary)
   *   are partitioned into DRAFT_ESTIMATE vs. immutable FINALIZED/RECONCILED cycles.
   * - Attendance sessions are governed by their anchored workDate (determined at Clock In in the
   *   profile timezone). Sessions with workDate inside [effectiveFrom, effectiveTo] are eligible
   *   for policy re-linking ONLY if their workDate does NOT fall inside any FINALIZED/RECONCILED
   *   salary cycle.
   * - Overnight sessions anchored on workDate = effectiveFrom - 1 whose clockOutEpochMs crosses
   *   into effectiveFrom (in profileTimeZoneId) remain governed by their start-date policy and
   *   are reported separately for transparency.
   */
  fun evaluateImpact(
    effectiveFrom: LocalDate,
    effectiveTo: LocalDate?,
    referenceTodayInProfileZone: LocalDate,
    profileTimeZoneId: String,
    sessionsInRange: List<AttendanceRecord>,
    previousDaySessions: List<AttendanceRecord>,
    overlappingSalaryCycles: List<SalaryRecord>
  ): BackdateImpactSummary {
    val lockedCycles = overlappingSalaryCycles.filter {
      it.status == SalaryStatus.FINALIZED || it.status == SalaryStatus.RECONCILED
    }
    val draftCycles = overlappingSalaryCycles.filter {
      it.status == SalaryStatus.DRAFT_ESTIMATE
    }

    val eligibleAttendanceIds = mutableListOf<Long>()
    val lockedAttendanceIds = mutableListOf<Long>()

    for (session in sessionsInRange) {
      if (!isDateInInclusiveRange(session.workDate, effectiveFrom, effectiveTo)) continue
      val insideLockedCycle = lockedCycles.any { cycle ->
        isDateInInclusiveRange(session.workDate, cycle.cycleStartDate, cycle.cycleEndDate)
      }
      if (insideLockedCycle) {
        lockedAttendanceIds.add(session.id)
      } else {
        eligibleAttendanceIds.add(session.id)
      }
    }

    val profileZone = DateTimeUtils.parseZoneIdOrDefault(profileTimeZoneId, ZoneId.of("UTC"))
    val overnightCrossingIds = previousDaySessions
      .filter { session ->
        val clockOutMs = session.clockOutEpochMs ?: return@filter false
        val clockOutDateInProfileZone = Instant.ofEpochMilli(clockOutMs).atZone(profileZone).toLocalDate()
        !clockOutDateInProfileZone.isBefore(effectiveFrom)
      }
      .map { it.id }

    return BackdateImpactSummary(
      isBackdated = PolicyValidator.isBackdated(effectiveFrom, referenceTodayInProfileZone),
      effectiveFrom = effectiveFrom,
      effectiveTo = effectiveTo,
      eligibleUnfinalizedAttendanceIds = eligibleAttendanceIds,
      lockedAttendanceIds = lockedAttendanceIds,
      overnightBoundaryCrossingIds = overnightCrossingIds,
      affectedDraftSalaryCycles = draftCycles,
      affectedLockedSalaryCycles = lockedCycles
    )
  }
}

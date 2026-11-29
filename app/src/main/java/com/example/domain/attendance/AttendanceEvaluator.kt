package com.example.domain.attendance

import com.example.domain.model.AlternateSaturdayRule
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.CanteenChargeMode
import com.example.domain.model.PolicyVersion
import com.example.domain.model.ShiftTemplate
import com.example.domain.model.WeeklyOffMask
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

data class AttendanceEvaluation(
  val rawElapsedMinutes: Int,
  val breakDeductedMinutes: Int,
  val workedMinutes: Int,
  val overtimeMinutes: Int,
  val overtimeOverridden: Boolean,
  val isLate: Boolean,
  val status: AttendanceStatus,
  val defaultCanteenUsedCount: Int
)

/**
 * Pure Kotlin attendance evaluation rules driven strictly by the anchored effective-dated
 * [PolicyVersion] and optional [ShiftTemplate] in the Work Profile's configured timezone.
 */
object AttendanceEvaluator {

  /**
   * Returns true if [date] is configured as a weekly off or alternate-Saturday off
   * under [policy].
   */
  fun isScheduledOffDay(date: LocalDate, policy: PolicyVersion): Boolean {
    if (WeeklyOffMask.isOff(policy.weeklyOffDaysMask, date.dayOfWeek)) {
      return true
    }
    if (date.dayOfWeek == DayOfWeek.SATURDAY) {
      val occurrenceOfMonth = ((date.dayOfMonth - 1) / 7) + 1
      return when (policy.alternateSaturdayRule) {
        AlternateSaturdayRule.NONE -> false
        AlternateSaturdayRule.ALL_SATURDAYS_OFF -> true
        AlternateSaturdayRule.FIRST_AND_THIRD_OFF -> occurrenceOfMonth == 1 || occurrenceOfMonth == 3
        AlternateSaturdayRule.SECOND_AND_FOURTH_OFF -> occurrenceOfMonth == 2 || occurrenceOfMonth == 4
      }
    }
    return false
  }

  /**
   * Approved break deduction rule:
   * Deduct configured [ShiftTemplate.breakMinutes] ONLY when [rawElapsedMinutes] strictly exceeds
   * (halfDayThresholdMinutes + breakMinutes), so short shifts and exact boundary punches are not
   * unfairly reduced.
   */
  fun computeBreakDeductedMinutes(
    rawElapsedMinutes: Int,
    shift: ShiftTemplate?
  ): Int {
    if (shift == null || shift.breakMinutes <= 0) return 0
    val deductionThreshold = shift.halfDayThresholdMinutes + shift.breakMinutes
    return if (rawElapsedMinutes > deductionThreshold) shift.breakMinutes else 0
  }

  fun computeNetWorkedMinutes(
    rawElapsedMinutes: Int,
    shift: ShiftTemplate?
  ): Int {
    val safeRaw = rawElapsedMinutes.coerceAtLeast(0)
    val deducted = computeBreakDeductedMinutes(safeRaw, shift)
    return (safeRaw - deducted).coerceAtLeast(0)
  }

  /**
   * Checks whether [clockInEpochMs] is strictly later than shift start + [ShiftTemplate.graceLateMinutes]
   * on [workDate] in [profileTimeZoneId].
   */
  fun isClockInLate(
    clockInEpochMs: Long,
    workDate: LocalDate,
    profileTimeZoneId: String,
    shift: ShiftTemplate?
  ): Boolean {
    if (shift == null) return false
    val zone = ZoneId.of(profileTimeZoneId)
    val shiftStartTime = LocalTime.of(
      shift.startMinutesFromMidnight / 60,
      shift.startMinutesFromMidnight % 60
    )
    val scheduledStart = ZonedDateTime.of(workDate, shiftStartTime, zone)
    val graceDeadline = scheduledStart.plusMinutes(shift.graceLateMinutes.toLong()).toInstant()
    return Instant.ofEpochMilli(clockInEpochMs).isAfter(graceDeadline)
  }

  /**
   * Computes net worked minutes, overtime, lateness, and attendance status for a completed
   * check-in / check-out interval using the anchored [policy] and optional [shift].
   */
  fun evaluateCompletedSession(
    workDate: LocalDate,
    profileTimeZoneId: String,
    clockInEpochMs: Long,
    clockOutEpochMs: Long,
    policy: PolicyVersion,
    shift: ShiftTemplate?,
    overrideWorkedMinutes: Int? = null,
    overrideOvertimeMinutes: Int? = null,
    overrideStatus: AttendanceStatus? = null
  ): AttendanceEvaluation {
    require(clockOutEpochMs >= clockInEpochMs) {
      "Clock-out timestamp cannot be earlier than clock-in timestamp."
    }
    val rawElapsedMinutes = ((clockOutEpochMs - clockInEpochMs) / 60_000L).toInt().coerceAtLeast(0)
    val breakDeducted = if (overrideWorkedMinutes != null) {
      0
    } else {
      computeBreakDeductedMinutes(rawElapsedMinutes, shift)
    }
    val workedMinutes = (overrideWorkedMinutes ?: (rawElapsedMinutes - breakDeducted)).coerceAtLeast(0)

    val calculatedOvertime = computeOvertimeMinutes(workedMinutes, policy, shift)
    val overtimeOverridden = overrideOvertimeMinutes != null
    val finalOvertime = (overrideOvertimeMinutes ?: calculatedOvertime).coerceAtLeast(0)

    val late = isClockInLate(clockInEpochMs, workDate, profileTimeZoneId, shift)
    val offDay = isScheduledOffDay(workDate, policy)

    val autoStatus = when {
      offDay -> AttendanceStatus.WORK_ON_OFF_DAY
      shift != null && workedMinutes < shift.halfDayThresholdMinutes -> AttendanceStatus.HALF_DAY
      else -> AttendanceStatus.PRESENT
    }
    val finalStatus = overrideStatus?.takeIf { it != AttendanceStatus.OPEN } ?: autoStatus

    val defaultCanteen = when (policy.canteenChargeMode) {
      CanteenChargeMode.PER_PRESENT_DAY -> {
        if (finalStatus == AttendanceStatus.PRESENT ||
          finalStatus == AttendanceStatus.HALF_DAY ||
          finalStatus == AttendanceStatus.WORK_ON_OFF_DAY
        ) 1 else 0
      }
      else -> 0
    }

    return AttendanceEvaluation(
      rawElapsedMinutes = rawElapsedMinutes,
      breakDeductedMinutes = breakDeducted,
      workedMinutes = workedMinutes,
      overtimeMinutes = finalOvertime,
      overtimeOverridden = overtimeOverridden,
      isLate = late,
      status = finalStatus,
      defaultCanteenUsedCount = defaultCanteen
    )
  }

  private fun computeOvertimeMinutes(
    workedMinutes: Int,
    policy: PolicyVersion,
    shift: ShiftTemplate?
  ): Int {
    if (shift != null) {
      if (!shift.overtimeEnabled) return 0
      val scheduledNet = (shift.durationMinutes - shift.breakMinutes).coerceAtLeast(0)
      val extra = workedMinutes - scheduledNet
      return if (extra >= shift.overtimeThresholdMinutes && extra > 0) extra else 0
    }
    val defaultDayMinutes = 8 * 60
    val extra = workedMinutes - defaultDayMinutes
    return if (extra >= policy.defaultOvertimeThresholdMinutes && extra > 0) extra else 0
  }

  fun formatMinutesSummary(minutes: Int): String {
    val safe = minutes.coerceAtLeast(0)
    val h = safe / 60
    val m = safe % 60
    return when {
      h == 0 -> "${m}m"
      m == 0 -> "${h}h"
      else -> "${h}h ${m}m"
    }
  }
}

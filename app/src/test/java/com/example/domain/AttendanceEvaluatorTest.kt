package com.example.domain

import com.example.domain.attendance.AttendanceEvaluator
import com.example.domain.model.AlternateSaturdayRule
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.CanteenChargeMode
import com.example.domain.model.PolicyVersion
import com.example.domain.model.ShiftTemplate
import com.example.domain.model.WeeklyOffMask
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttendanceEvaluatorTest {

  private val zoneId = "Asia/Kolkata"
  private val zone = ZoneId.of(zoneId)

  private fun shift(
    startMinutes: Int = 9 * 60,
    durationMinutes: Int = 9 * 60,
    breakMinutes: Int = 30,
    graceLateMinutes: Int = 15,
    halfDayThresholdMinutes: Int = 240,
    overtimeEnabled: Boolean = true,
    overtimeThresholdMinutes: Int = 30
  ) = ShiftTemplate(
    id = 10L,
    workProfileId = 1L,
    name = "General",
    startMinutesFromMidnight = startMinutes,
    durationMinutes = durationMinutes,
    breakMinutes = breakMinutes,
    graceLateMinutes = graceLateMinutes,
    halfDayThresholdMinutes = halfDayThresholdMinutes,
    overtimeEnabled = overtimeEnabled,
    overtimeThresholdMinutes = overtimeThresholdMinutes,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  private fun policy(
    weeklyOffMask: Int = WeeklyOffMask.fromDays(setOf(DayOfWeek.SUNDAY)),
    altSat: AlternateSaturdayRule = AlternateSaturdayRule.SECOND_AND_FOURTH_OFF,
    canteenMode: CanteenChargeMode = CanteenChargeMode.PER_PRESENT_DAY
  ) = PolicyVersion(
    id = 100L,
    workProfileId = 1L,
    versionNumber = 1,
    effectiveFrom = LocalDate.parse("2026-01-01"),
    weeklyOffDaysMask = weeklyOffMask,
    alternateSaturdayRule = altSat,
    canteenChargeMode = canteenMode,
    createdAtEpochMs = 1L
  )

  private fun epochMs(date: String, hour: Int, minute: Int): Long =
    ZonedDateTime.of(LocalDate.parse(date), LocalTime.of(hour, minute), zone).toInstant().toEpochMilli()

  @Test
  fun `short shift below half-day plus break does not deduct break and classifies half day`() {
    val s = shift(halfDayThresholdMinutes = 240, breakMinutes = 30)
    // Raw elapsed = 200m (< 270m threshold and < 240m half-day)
    val inMs = epochMs("2026-05-18", 9, 0)
    val outMs = inMs + 200L * 60_000L

    val eval = AttendanceEvaluator.evaluateCompletedSession(
      workDate = LocalDate.parse("2026-05-18"),
      profileTimeZoneId = zoneId,
      clockInEpochMs = inMs,
      clockOutEpochMs = outMs,
      policy = policy(),
      shift = s
    )

    assertEquals(200, eval.rawElapsedMinutes)
    assertEquals(0, eval.breakDeductedMinutes)
    assertEquals(200, eval.workedMinutes)
    assertEquals(AttendanceStatus.HALF_DAY, eval.status)
    assertEquals(0, eval.overtimeMinutes)
    assertEquals(1, eval.defaultCanteenUsedCount)
  }

  @Test
  fun `exact threshold boundary half-day plus break does not deduct break`() {
    val s = shift(halfDayThresholdMinutes = 240, breakMinutes = 30)
    // Raw elapsed = 270m == 240 + 30 -> strictly greater required, so 0 break deducted
    val inMs = epochMs("2026-05-18", 9, 0)
    val outMs = inMs + 270L * 60_000L

    val eval = AttendanceEvaluator.evaluateCompletedSession(
      workDate = LocalDate.parse("2026-05-18"),
      profileTimeZoneId = zoneId,
      clockInEpochMs = inMs,
      clockOutEpochMs = outMs,
      policy = policy(),
      shift = s
    )

    assertEquals(270, eval.rawElapsedMinutes)
    assertEquals(0, eval.breakDeductedMinutes)
    assertEquals(270, eval.workedMinutes)
    assertEquals(AttendanceStatus.PRESENT, eval.status)
  }

  @Test
  fun `one minute above threshold boundary deducts configured break`() {
    val s = shift(halfDayThresholdMinutes = 240, breakMinutes = 30)
    // Raw elapsed = 271m > 270m -> 30m break deducted => 241m worked (still >= 240m PRESENT)
    val inMs = epochMs("2026-05-18", 9, 0)
    val outMs = inMs + 271L * 60_000L

    val eval = AttendanceEvaluator.evaluateCompletedSession(
      workDate = LocalDate.parse("2026-05-18"),
      profileTimeZoneId = zoneId,
      clockInEpochMs = inMs,
      clockOutEpochMs = outMs,
      policy = policy(),
      shift = s
    )

    assertEquals(271, eval.rawElapsedMinutes)
    assertEquals(30, eval.breakDeductedMinutes)
    assertEquals(241, eval.workedMinutes)
    assertEquals(AttendanceStatus.PRESENT, eval.status)
  }

  @Test
  fun `normal full shift deducts break and computes overtime when above shift threshold`() {
    val s = shift(
      durationMinutes = 540, // 9h gross -> 8h30m (510m) net scheduled
      breakMinutes = 30,
      overtimeEnabled = true,
      overtimeThresholdMinutes = 30
    )
    // Worked 10h gross (600m) - 30m break = 570m net -> 60m extra >= 30m threshold => 60m OT
    val inMs = epochMs("2026-05-18", 9, 0)
    val outMs = epochMs("2026-05-18", 19, 0)

    val eval = AttendanceEvaluator.evaluateCompletedSession(
      workDate = LocalDate.parse("2026-05-18"),
      profileTimeZoneId = zoneId,
      clockInEpochMs = inMs,
      clockOutEpochMs = outMs,
      policy = policy(),
      shift = s
    )

    assertEquals(600, eval.rawElapsedMinutes)
    assertEquals(30, eval.breakDeductedMinutes)
    assertEquals(570, eval.workedMinutes)
    assertEquals(60, eval.overtimeMinutes)
    assertFalse(eval.overtimeOverridden)
    assertEquals(AttendanceStatus.PRESENT, eval.status)
  }

  @Test
  fun `explicit worked and overtime correction overrides bypass automatic break deduction`() {
    val s = shift(halfDayThresholdMinutes = 240, breakMinutes = 30)
    val inMs = epochMs("2026-05-18", 9, 0)
    val outMs = epochMs("2026-05-18", 18, 0) // 540m raw

    val eval = AttendanceEvaluator.evaluateCompletedSession(
      workDate = LocalDate.parse("2026-05-18"),
      profileTimeZoneId = zoneId,
      clockInEpochMs = inMs,
      clockOutEpochMs = outMs,
      policy = policy(),
      shift = s,
      overrideWorkedMinutes = 540, // explicitly worked through lunch
      overrideOvertimeMinutes = 45,
      overrideStatus = AttendanceStatus.PRESENT
    )

    assertEquals(0, eval.breakDeductedMinutes)
    assertEquals(540, eval.workedMinutes)
    assertEquals(45, eval.overtimeMinutes)
    assertTrue(eval.overtimeOverridden)
    assertEquals(AttendanceStatus.PRESENT, eval.status)
  }

  @Test
  fun `lateness respects graceLateMinutes boundary in profile timezone`() {
    val s = shift(startMinutes = 9 * 60, graceLateMinutes = 15)
    val workDate = LocalDate.parse("2026-05-18")

    // Exactly 09:15 -> on time
    assertFalse(AttendanceEvaluator.isClockInLate(epochMs("2026-05-18", 9, 15), workDate, zoneId, s))
    // 09:16 -> late
    assertTrue(AttendanceEvaluator.isClockInLate(epochMs("2026-05-18", 9, 16), workDate, zoneId, s))
  }

  @Test
  fun `scheduled weekly off and second saturday classify as WORK_ON_OFF_DAY`() {
    val pol = policy(
      weeklyOffMask = WeeklyOffMask.fromDays(setOf(DayOfWeek.SUNDAY)),
      altSat = AlternateSaturdayRule.SECOND_AND_FOURTH_OFF
    )
    // 2026-05-09 is the 2nd Saturday of May 2026
    assertTrue(AttendanceEvaluator.isScheduledOffDay(LocalDate.parse("2026-05-09"), pol))
    // 2026-05-16 is the 3rd Saturday of May 2026 -> working Saturday
    assertFalse(AttendanceEvaluator.isScheduledOffDay(LocalDate.parse("2026-05-16"), pol))
    // 2026-05-10 is Sunday -> weekly off
    assertTrue(AttendanceEvaluator.isScheduledOffDay(LocalDate.parse("2026-05-10"), pol))

    val eval = AttendanceEvaluator.evaluateCompletedSession(
      workDate = LocalDate.parse("2026-05-09"),
      profileTimeZoneId = zoneId,
      clockInEpochMs = epochMs("2026-05-09", 9, 0),
      clockOutEpochMs = epochMs("2026-05-09", 18, 0),
      policy = pol,
      shift = shift()
    )
    assertEquals(AttendanceStatus.WORK_ON_OFF_DAY, eval.status)
  }

  @Test
  fun `overnight shift anchored to check-in date evaluates net duration without negative wrap`() {
    val nightShift = shift(
      startMinutes = 22 * 60,
      durationMinutes = 9 * 60,
      breakMinutes = 30,
      halfDayThresholdMinutes = 240,
      overtimeEnabled = false
    )
    val inMs = epochMs("2026-05-18", 22, 5)
    val outMs = epochMs("2026-05-19", 7, 5)

    val eval = AttendanceEvaluator.evaluateCompletedSession(
      workDate = LocalDate.parse("2026-05-18"),
      profileTimeZoneId = zoneId,
      clockInEpochMs = inMs,
      clockOutEpochMs = outMs,
      policy = policy(),
      shift = nightShift
    )

    assertEquals(540, eval.rawElapsedMinutes)
    assertEquals(30, eval.breakDeductedMinutes)
    assertEquals(510, eval.workedMinutes)
    assertEquals(0, eval.overtimeMinutes)
    assertFalse(eval.isLate)
    assertEquals(AttendanceStatus.PRESENT, eval.status)
  }
}

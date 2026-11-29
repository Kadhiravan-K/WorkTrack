package com.example.domain

import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.PolicyVersion
import com.example.domain.model.SalaryRecord
import com.example.domain.model.SalaryStatus
import com.example.domain.model.ShiftTimeUtils
import com.example.domain.model.WeeklyOffMask
import com.example.domain.policy.DateRangeGap
import com.example.domain.policy.PolicyValidationResult
import com.example.domain.policy.PolicyValidator
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PolicyValidatorTest {

  private fun samplePolicy(
    id: Long,
    versionNumber: Int,
    from: String,
    to: String? = null
  ) = PolicyVersion(
    id = id,
    workProfileId = 1L,
    versionNumber = versionNumber,
    effectiveFrom = LocalDate.parse(from),
    effectiveTo = to?.let(LocalDate::parse),
    createdAtEpochMs = 1_700_000_000_000L
  )

  @Test
  fun `rejects overlapping policy effective date ranges including inclusive effectiveTo boundary`() {
    val existing = listOf(
      samplePolicy(id = 1L, versionNumber = 1, from = "2026-01-01", to = "2026-03-31")
    )
    // Collides on exact inclusive boundary day 2026-03-31
    val boundaryOverlap = samplePolicy(id = 0L, versionNumber = 2, from = "2026-03-31", to = null)

    val result = PolicyValidator.validateCandidate(boundaryOverlap, existing)
    assertTrue(result is PolicyValidationResult.OverlapDetected)
    val overlap = result as PolicyValidationResult.OverlapDetected
    assertEquals(1, overlap.conflictingVersionNumber)
  }

  @Test
  fun `allows contiguous non-overlapping policy versions across month and year boundaries`() {
    val existing = listOf(
      samplePolicy(id = 1L, versionNumber = 1, from = "2026-01-01", to = "2026-12-31")
    )
    val next = samplePolicy(id = 0L, versionNumber = 2, from = "2027-01-01", to = null)

    val result = PolicyValidator.validateCandidate(next, existing)
    assertEquals(PolicyValidationResult.Valid, result)
    assertTrue(
      PolicyValidator.detectCoverageGaps(
        existing + next,
        LocalDate.parse("2026-01-01"),
        LocalDate.parse("2027-02-01")
      ).isEmpty()
    )
  }

  @Test
  fun `handles leap day auto-close and exact single leap-day coverage gap`() {
    val openEnded = listOf(
      samplePolicy(id = 1L, versionNumber = 1, from = "2024-01-01", to = null)
    )
    val marchCandidate = samplePolicy(id = 0L, versionNumber = 2, from = "2024-03-01", to = null)

    val autoClose = PolicyValidator.previewAutoClose(marchCandidate, openEnded)
    assertNotNull(autoClose)
    assertEquals(LocalDate.parse("2024-02-29"), autoClose!!.proposedEffectiveTo)
    assertEquals(
      PolicyValidationResult.Valid,
      PolicyValidator.validateCandidate(marchCandidate, openEnded, autoClose)
    )

    // Gap strictly on leap day 2024-02-29
    val gappedVersions = listOf(
      samplePolicy(id = 1L, versionNumber = 1, from = "2024-01-01", to = "2024-02-28"),
      samplePolicy(id = 2L, versionNumber = 2, from = "2024-03-01", to = null)
    )
    val gaps = PolicyValidator.detectCoverageGaps(
      versions = gappedVersions,
      coverageStart = LocalDate.parse("2024-01-01"),
      coverageEnd = LocalDate.parse("2024-03-15")
    )
    assertEquals(
      listOf(DateRangeGap(LocalDate.parse("2024-02-29"), LocalDate.parse("2024-02-29"))),
      gaps
    )
  }

  @Test
  fun `rejects inverted date range where effectiveTo precedes effectiveFrom`() {
    val invalid = samplePolicy(id = 0L, versionNumber = 1, from = "2026-05-10", to = "2026-05-01")
    val result = PolicyValidator.validateCandidate(invalid, emptyList())
    assertTrue(result is PolicyValidationResult.InvalidRange)
  }

  @Test
  fun `detects leading middle and trailing coverage gaps`() {
    val versions = listOf(
      samplePolicy(id = 1L, versionNumber = 1, from = "2026-01-10", to = "2026-01-20"),
      samplePolicy(id = 2L, versionNumber = 2, from = "2026-01-25", to = "2026-02-10")
    )
    val gaps = PolicyValidator.detectCoverageGaps(
      versions = versions,
      coverageStart = LocalDate.parse("2026-01-01"),
      coverageEnd = LocalDate.parse("2026-02-28")
    )
    assertEquals(
      listOf(
        DateRangeGap(LocalDate.parse("2026-01-01"), LocalDate.parse("2026-01-09")),
        DateRangeGap(LocalDate.parse("2026-01-21"), LocalDate.parse("2026-01-24")),
        DateRangeGap(LocalDate.parse("2026-02-11"), LocalDate.parse("2026-02-28"))
      ),
      gaps
    )
  }

  @Test
  fun `resolves correct effective policy for date and returns null in gap`() {
    val versions = listOf(
      samplePolicy(id = 1L, versionNumber = 1, from = "2026-01-01", to = "2026-03-31"),
      samplePolicy(id = 2L, versionNumber = 2, from = "2026-04-05", to = null)
    )

    assertEquals(1, PolicyValidator.resolveForDate(versions, LocalDate.parse("2026-03-31"))?.versionNumber)
    assertNull(PolicyValidator.resolveForDate(versions, LocalDate.parse("2026-04-02")))
    assertEquals(2, PolicyValidator.resolveForDate(versions, LocalDate.parse("2026-04-05"))?.versionNumber)
  }

  @Test
  fun `flags past effectiveFrom date as backdated`() {
    val today = LocalDate.parse("2026-05-15")
    assertTrue(PolicyValidator.isBackdated(LocalDate.parse("2026-05-01"), today))
    assertFalse(PolicyValidator.isBackdated(LocalDate.parse("2026-05-15"), today))
    assertFalse(PolicyValidator.isBackdated(LocalDate.parse("2026-06-01"), today))
  }

  @Test
  fun `analyzes backdated impact including overnight profile-timezone crossing and locked cycles`() {
    // Overnight session starts 2026-04-09 22:00 IST, ends 2026-04-10 06:30 IST (crosses into Apr 10 policy!)
    val overnightSession = AttendanceRecord(
      id = 101L,
      workProfileId = 1L,
      policyVersionId = 1L,
      workDate = LocalDate.parse("2026-04-09"),
      profileTimeZoneId = "Asia/Kolkata",
      status = AttendanceStatus.PRESENT,
      clockInEpochMs = Instant.parse("2026-04-09T16:30:00Z").toEpochMilli(),
      clockInOffsetSeconds = 19_800,
      clockOutEpochMs = Instant.parse("2026-04-10T01:00:00Z").toEpochMilli(),
      clockOutOffsetSeconds = 19_800,
      createdAtEpochMs = 1L,
      updatedAtEpochMs = 1L
    )
    // Session inside finalized cycle (2026-03-26..2026-04-25) -> MUST be locked
    val lockedSession = AttendanceRecord(
      id = 102L,
      workProfileId = 1L,
      policyVersionId = 1L,
      workDate = LocalDate.parse("2026-04-15"),
      profileTimeZoneId = "Asia/Kolkata",
      status = AttendanceStatus.PRESENT,
      clockInEpochMs = Instant.parse("2026-04-15T03:30:00Z").toEpochMilli(),
      clockInOffsetSeconds = 19_800,
      clockOutEpochMs = Instant.parse("2026-04-15T12:30:00Z").toEpochMilli(),
      clockOutOffsetSeconds = 19_800,
      createdAtEpochMs = 1L,
      updatedAtEpochMs = 1L
    )
    // Unfinalized session inside draft cycle (2026-04-26..2026-05-25)
    val draftCycleSession = AttendanceRecord(
      id = 103L,
      workProfileId = 1L,
      policyVersionId = 1L,
      workDate = LocalDate.parse("2026-05-02"),
      profileTimeZoneId = "Asia/Kolkata",
      status = AttendanceStatus.PRESENT,
      clockInEpochMs = Instant.parse("2026-05-02T03:30:00Z").toEpochMilli(),
      clockInOffsetSeconds = 19_800,
      clockOutEpochMs = Instant.parse("2026-05-02T12:30:00Z").toEpochMilli(),
      clockOutOffsetSeconds = 19_800,
      createdAtEpochMs = 1L,
      updatedAtEpochMs = 1L
    )

    val finalizedCycle = SalaryRecord(
      id = 201L,
      workProfileId = 1L,
      cycleStartDate = LocalDate.parse("2026-03-26"),
      cycleEndDate = LocalDate.parse("2026-04-25"),
      cycleDisplayLabel = "Mar 26 – Apr 25",
      cycleYearMonth = "2026-04",
      status = SalaryStatus.FINALIZED,
      updatedAtEpochMs = 1L
    )
    val draftCycle = SalaryRecord(
      id = 202L,
      workProfileId = 1L,
      cycleStartDate = LocalDate.parse("2026-04-26"),
      cycleEndDate = LocalDate.parse("2026-05-25"),
      cycleDisplayLabel = "Apr 26 – May 25",
      cycleYearMonth = "2026-05",
      status = SalaryStatus.DRAFT_ESTIMATE,
      updatedAtEpochMs = 1L
    )

    val impact = PolicyValidator.analyzeEffectiveRangeImpact(
      profileTimeZoneId = "Asia/Kolkata",
      effectiveFrom = LocalDate.parse("2026-04-10"),
      effectiveTo = null,
      attendanceRecords = listOf(overnightSession, lockedSession, draftCycleSession),
      salaryRecords = listOf(finalizedCycle, draftCycle)
    )

    // Session 101 crosses into Apr 10 (overnight) AND falls inside finalizedCycle (Mar 26..Apr 25), so locked!
    assertEquals(listOf(101L), impact.overnightBoundaryAttendanceIds)
    assertEquals(listOf(101L, 102L), impact.lockedAttendanceIds)
    assertEquals(listOf(103L), impact.affectedUnfinalizedAttendanceIds)
    assertEquals(listOf(202L), impact.affectedDraftSalaryIds)
    assertEquals(listOf(201L), impact.lockedFinalizedSalaryIds)
  }

  @Test
  fun `detects overnight shift templates and weekly-off bitmask toggles cleanly`() {
    assertTrue(ShiftTimeUtils.isOvernight(startMinutesFromMidnight = 22 * 60, durationMinutes = 510))
    assertFalse(ShiftTimeUtils.isOvernight(startMinutesFromMidnight = 9 * 60, durationMinutes = 540))

    val mask = WeeklyOffMask.fromDays(setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY))
    assertTrue(WeeklyOffMask.isOff(mask, DayOfWeek.SATURDAY))
    assertFalse(WeeklyOffMask.isOff(mask, DayOfWeek.MONDAY))
    assertEquals("Sat, Sun", WeeklyOffMask.formatShort(mask))
  }

  @Test
  fun `handles non-leap Feb 28 and year-boundary Dec 31 auto-close accurately`() {
    val open2025 = listOf(samplePolicy(id = 1L, versionNumber = 1, from = "2025-01-01", to = null))
    val mar2025 = samplePolicy(id = 0L, versionNumber = 2, from = "2025-03-01", to = null)
    assertEquals(
      LocalDate.parse("2025-02-28"),
      PolicyValidator.previewAutoClose(mar2025, open2025)!!.proposedEffectiveTo
    )

    val open2026 = listOf(samplePolicy(id = 2L, versionNumber = 1, from = "2026-01-01", to = null))
    val jan2027 = samplePolicy(id = 0L, versionNumber = 2, from = "2027-01-01", to = null)
    assertEquals(
      LocalDate.parse("2026-12-31"),
      PolicyValidator.previewAutoClose(jan2027, open2026)!!.proposedEffectiveTo
    )
  }

  @Test
  fun `evaluates overnight policy crossing using profile timezone and locks RECONCILED cycles`() {
    // 2026-04-09T19:00:00Z is 2026-04-09 19:00 UTC, but 2026-04-10 00:30 in Asia/Kolkata
    val session = AttendanceRecord(
      id = 301L,
      workProfileId = 1L,
      policyVersionId = 1L,
      workDate = LocalDate.parse("2026-04-09"),
      profileTimeZoneId = "Asia/Kolkata",
      status = AttendanceStatus.PRESENT,
      clockInEpochMs = Instant.parse("2026-04-09T13:30:00Z").toEpochMilli(),
      clockInOffsetSeconds = 19_800,
      clockOutEpochMs = Instant.parse("2026-04-09T19:00:00Z").toEpochMilli(),
      clockOutOffsetSeconds = 19_800,
      createdAtEpochMs = 1L,
      updatedAtEpochMs = 1L
    )

    // In Asia/Kolkata, clock-out is on 2026-04-10 -> crosses into 2026-04-10 policy!
    val istImpact = PolicyValidator.analyzeEffectiveRangeImpact(
      profileTimeZoneId = "Asia/Kolkata",
      effectiveFrom = LocalDate.parse("2026-04-10"),
      effectiveTo = null,
      attendanceRecords = listOf(session),
      salaryRecords = emptyList()
    )
    assertEquals(listOf(301L), istImpact.overnightBoundaryAttendanceIds)
    assertEquals(listOf(301L), istImpact.affectedUnfinalizedAttendanceIds)

    // In UTC, clock-out is still 2026-04-09 -> does NOT cross into 2026-04-10 policy!
    val utcImpact = PolicyValidator.analyzeEffectiveRangeImpact(
      profileTimeZoneId = "UTC",
      effectiveFrom = LocalDate.parse("2026-04-10"),
      effectiveTo = null,
      attendanceRecords = listOf(session),
      salaryRecords = emptyList()
    )
    assertTrue(utcImpact.overnightBoundaryAttendanceIds.isEmpty())
    assertTrue(utcImpact.affectedUnfinalizedAttendanceIds.isEmpty())

    // RECONCILED salary cycle locks sessions identically to FINALIZED
    val reconciledCycle = SalaryRecord(
      id = 401L,
      workProfileId = 1L,
      cycleStartDate = LocalDate.parse("2026-04-01"),
      cycleEndDate = LocalDate.parse("2026-04-30"),
      cycleDisplayLabel = "Apr 2026",
      cycleYearMonth = "2026-04",
      status = SalaryStatus.RECONCILED,
      updatedAtEpochMs = 1L
    )
    val reconciledImpact = PolicyValidator.analyzeEffectiveRangeImpact(
      profileTimeZoneId = "Asia/Kolkata",
      effectiveFrom = LocalDate.parse("2026-04-10"),
      effectiveTo = null,
      attendanceRecords = listOf(session),
      salaryRecords = listOf(reconciledCycle)
    )
    assertEquals(listOf(301L), reconciledImpact.lockedAttendanceIds)
    assertTrue(reconciledImpact.affectedUnfinalizedAttendanceIds.isEmpty())
    assertEquals(listOf(401L), reconciledImpact.lockedFinalizedSalaryIds)
  }
}

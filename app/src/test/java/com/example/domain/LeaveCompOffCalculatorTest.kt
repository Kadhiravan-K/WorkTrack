package com.example.domain

import com.example.domain.leave.CompOffTimelineValidation
import com.example.domain.leave.LeaveCompOffCalculator
import com.example.domain.leave.LeaveConflictResult
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.DayFraction
import com.example.domain.model.LeaveQuotasConfig
import com.example.domain.model.LeaveRecord
import com.example.domain.model.LeaveType
import com.example.domain.model.PolicyJsonCodec
import com.example.domain.model.PolicyVersion
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LeaveCompOffCalculatorTest {

  private fun policy(
    id: Long,
    versionNumber: Int,
    effectiveFrom: String,
    effectiveTo: String? = null,
    casual: Int = 12,
    sick: Int = 6,
    earned: Int = 15,
    compOffEnabled: Boolean = true,
    compOffExpiryDays: Int? = 60
  ) = PolicyVersion(
    id = id,
    workProfileId = 1L,
    versionNumber = versionNumber,
    effectiveFrom = LocalDate.parse(effectiveFrom),
    effectiveTo = effectiveTo?.let(LocalDate::parse),
    leaveQuotasJson = PolicyJsonCodec.encodeLeaveQuotas(
      LeaveQuotasConfig(casualDays = casual, sickDays = sick, earnedDays = earned)
    ),
    compOffEnabled = compOffEnabled,
    compOffExpiryDays = compOffExpiryDays,
    createdAtEpochMs = id * 1000L
  )

  private fun leave(
    id: Long,
    date: String,
    type: LeaveType,
    fraction: DayFraction = DayFraction.FULL,
    customName: String? = null,
    linkedAttendanceId: Long? = null,
    expiresOn: String? = null,
    createdAtEpochMs: Long = id * 1000L
  ) = LeaveRecord(
    id = id,
    workProfileId = 1L,
    date = LocalDate.parse(date),
    leaveType = type,
    customTypeName = customName,
    dayFraction = fraction,
    linkedAttendanceId = linkedAttendanceId,
    expiresOn = expiresOn?.let(LocalDate::parse),
    reason = "Test entry",
    createdAtEpochMs = createdAtEpochMs
  )

  private fun attendance(
    id: Long,
    workDate: String,
    status: AttendanceStatus
  ) = AttendanceRecord(
    id = id,
    workProfileId = 1L,
    policyVersionId = 100L,
    workDate = LocalDate.parse(workDate),
    sessionSequence = 1,
    profileTimeZoneId = "Asia/Kolkata",
    status = status,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  @Test
  fun `integer half-day units map exact full and half fractions and format cleanly`() {
    assertEquals(2, LeaveCompOffCalculator.halfUnitsOf(DayFraction.FULL))
    assertEquals(1, LeaveCompOffCalculator.halfUnitsOf(DayFraction.FIRST_HALF))
    assertEquals(1, LeaveCompOffCalculator.halfUnitsOf(DayFraction.SECOND_HALF))

    assertEquals(1.0, LeaveCompOffCalculator.halfUnitsToDays(2), 0.0)
    assertEquals(0.5, LeaveCompOffCalculator.halfUnitsToDays(1), 0.0)
    assertEquals(2.5, LeaveCompOffCalculator.halfUnitsToDays(5), 0.0)

    assertEquals("0", LeaveCompOffCalculator.formatHalfUnits(0))
    assertEquals("0.5", LeaveCompOffCalculator.formatHalfUnits(1))
    assertEquals("1", LeaveCompOffCalculator.formatHalfUnits(2))
    assertEquals("1.5", LeaveCompOffCalculator.formatHalfUnits(3))
    assertEquals("-0.5", LeaveCompOffCalculator.formatHalfUnits(-1))
    assertEquals("-2", LeaveCompOffCalculator.formatHalfUnits(-4))
  }

  @Test
  fun `annual quota summary tracks calendar year identifies source policy and warns when over quota`() {
    val v1 = policy(10L, 1, "2026-01-01", "2026-06-30", casual = 6, sick = 4, earned = 10)
    val v2 = policy(11L, 2, "2026-07-01", null, casual = 8, sick = 6, earned = 12)
    val policies = listOf(v1, v2)

    val records = listOf(
      // Prior year record must be excluded from 2026 summary
      leave(1L, "2025-12-31", LeaveType.CASUAL, DayFraction.FULL),
      // 2026 records
      leave(2L, "2026-02-10", LeaveType.CASUAL, DayFraction.FULL),
      leave(3L, "2026-03-05", LeaveType.CASUAL, DayFraction.FIRST_HALF),
      leave(4L, "2026-04-01", LeaveType.SICK, DayFraction.SECOND_HALF),
      leave(5L, "2026-05-12", LeaveType.UNPAID_LOP, DayFraction.FULL),
      leave(6L, "2026-01-26", LeaveType.PUBLIC_HOLIDAY, DayFraction.FULL),
      leave(7L, "2026-05-14", LeaveType.CUSTOM, DayFraction.FIRST_HALF, customName = "Paternity")
    )

    // Viewing 2026 while profileToday is 2026-05-20 -> resolves v1 (effective Jan 1..Jun 30)
    val summaryMay = LeaveCompOffCalculator.computeAnnualQuotaSummary(
      records = records,
      policies = policies,
      year = 2026,
      profileToday = LocalDate.parse("2026-05-20")
    )
    assertEquals(10L, summaryMay.sourcePolicyId)
    assertEquals(1, summaryMay.sourcePolicyVersionNumber)
    assertEquals(12, summaryMay.casual.quotaHalfUnits) // 6 days
    assertEquals(3, summaryMay.casual.usedHalfUnits)   // 1.5 days
    assertEquals(9, summaryMay.casual.remainingHalfUnits) // 4.5 days
    assertEquals(4.5, summaryMay.casual.remainingDays, 0.0)
    assertFalse(summaryMay.casual.isOverQuota)
    assertEquals(1, summaryMay.sick.usedHalfUnits)
    assertEquals(2, summaryMay.unpaidLopHalfUnits)
    assertEquals(2, summaryMay.publicHolidayHalfUnits)
    assertEquals(1, summaryMay.customLeaveHalfUnits)

    // Viewing 2026 when profileToday is 2026-08-01 -> resolves v2 (effective Jul 1..open)
    val summaryAug = LeaveCompOffCalculator.computeAnnualQuotaSummary(
      records = records,
      policies = policies,
      year = 2026,
      profileToday = LocalDate.parse("2026-08-01")
    )
    assertEquals(11L, summaryAug.sourcePolicyId)
    assertEquals(2, summaryAug.sourcePolicyVersionNumber)
    assertEquals(16, summaryAug.casual.quotaHalfUnits) // 8 days

    // Over-quota warning fires cleanly without blocking
    val tightPolicy = listOf(policy(20L, 1, "2026-01-01", null, casual = 1, sick = 2, earned = 2))
    val warning = LeaveCompOffCalculator.evaluateQuotaWarning(
      existingRecords = listOf(leave(1L, "2026-03-01", LeaveType.CASUAL, DayFraction.FULL)),
      policies = tightPolicy,
      candidate = leave(0L, "2026-03-02", LeaveType.CASUAL, DayFraction.FIRST_HALF),
      profileToday = LocalDate.parse("2026-03-02")
    )
    assertNotNull(warning)
    assertEquals(2, warning!!.quotaHalfUnits)
    assertEquals(3, warning.projectedUsedHalfUnits)
    assertEquals(1, warning.overQuotaHalfUnits)
    assertEquals(0.5, warning.overQuotaDays, 0.0)
    assertEquals(1, warning.sourcePolicyVersionNumber)
  }

  @Test
  fun `annual quota falls back to latest policy overlapping partial employment year`() {
    // Employee left on 2026-04-30 so Dec 31 has no policy; should fall back to v1 covering Jan..Apr
    val v1 = policy(30L, 1, "2026-01-01", "2026-04-30", casual = 5, sick = 3, earned = 4)
    val summary = LeaveCompOffCalculator.computeAnnualQuotaSummary(
      records = emptyList(),
      policies = listOf(v1),
      year = 2026,
      profileToday = LocalDate.parse("2027-01-10")
    )
    assertEquals(30L, summary.sourcePolicyId)
    assertEquals(1, summary.sourcePolicyVersionNumber)
    assertEquals(10, summary.casual.quotaHalfUnits)
  }

  @Test
  fun `FIFO comp-off consumes earliest expiring credits first and splits partial half-day credits`() {
    val records = listOf(
      // Credit A: earned May 1, NO expiry (1.0 day = 2 half-units)
      leave(1L, "2026-05-01", LeaveType.COMP_OFF_EARNED, DayFraction.FULL, expiresOn = null),
      // Credit B: earned May 5, expires May 20 (0.5 day = 1 half-unit) -> should be consumed FIRST
      leave(2L, "2026-05-05", LeaveType.COMP_OFF_EARNED, DayFraction.FIRST_HALF, expiresOn = "2026-05-20"),
      // Credit C: earned May 3, expires May 25 (1.0 day = 2 half-units) -> should be consumed SECOND
      leave(3L, "2026-05-03", LeaveType.COMP_OFF_EARNED, DayFraction.FULL, expiresOn = "2026-05-25"),
      // Usage 1: May 10 for FULL day (2 half-units) -> takes 1 from Credit B (exp May 20) + 1 from Credit C (exp May 25)
      leave(10L, "2026-05-10", LeaveType.COMP_OFF_USED, DayFraction.FULL)
    )

    val summary = LeaveCompOffCalculator.evaluateCompOffLedger(
      records = records,
      asOfDate = LocalDate.parse("2026-05-15"),
      expiringSoonWindowDays = 14L
    )

    assertTrue(summary.isTimelineValid)
    assertEquals(5, summary.totalEarnedHalfUnits) // 2.5 days
    assertEquals(2, summary.totalUsedHalfUnits)   // 1.0 day
    assertEquals(0, summary.totalExpiredHalfUnits)
    assertEquals(3, summary.availableHalfUnits)   // 1.5 days remaining (0.5 in C + 1.0 in A)
    assertEquals(1.5, summary.availableDays, 0.0)

    // Verify exact FIFO allocation sequence
    assertEquals(2, summary.allocations.size)
    assertEquals(2L, summary.allocations[0].creditRecordId)
    assertEquals(1, summary.allocations[0].allocatedHalfUnits)
    assertEquals(3L, summary.allocations[1].creditRecordId)
    assertEquals(1, summary.allocations[1].allocatedHalfUnits)

    // Expiring soon: Credit C has 1 half-unit expiring May 25 (within 14 days of May 15)
    assertEquals(LocalDate.parse("2026-05-25"), summary.nextExpiringDate)
    assertEquals(1, summary.expiringSoonHalfUnits)
  }

  @Test
  fun `comp-off respects inclusive expiry boundary rejects expired and future-earned credits`() {
    val credit = leave(1L, "2026-05-10", LeaveType.COMP_OFF_EARNED, DayFraction.FULL, expiresOn = "2026-05-20")

    // Usage BEFORE earned date (May 9) must fail
    val beforeEarned = LeaveCompOffCalculator.validateCompOffTimeline(
      projectedRecords = listOf(credit, leave(2L, "2026-05-09", LeaveType.COMP_OFF_USED, DayFraction.FIRST_HALF)),
      asOfDate = LocalDate.parse("2026-05-15")
    )
    assertTrue(beforeEarned is CompOffTimelineValidation.InsufficientBalance)

    // Usage ON exact earned date (May 10) succeeds
    val onEarnedDate = LeaveCompOffCalculator.validateCompOffTimeline(
      projectedRecords = listOf(credit, leave(3L, "2026-05-10", LeaveType.COMP_OFF_USED, DayFraction.FIRST_HALF)),
      asOfDate = LocalDate.parse("2026-05-10")
    )
    assertTrue(onEarnedDate is CompOffTimelineValidation.Valid)

    // Usage ON exact expiry date (May 20, inclusive) succeeds
    val onExpiryDate = LeaveCompOffCalculator.validateCompOffTimeline(
      projectedRecords = listOf(credit, leave(4L, "2026-05-20", LeaveType.COMP_OFF_USED, DayFraction.FULL)),
      asOfDate = LocalDate.parse("2026-05-20")
    )
    assertTrue(onExpiryDate is CompOffTimelineValidation.Valid)

    // Usage ONE DAY AFTER expiry (May 21) fails
    val afterExpiry = LeaveCompOffCalculator.validateCompOffTimeline(
      projectedRecords = listOf(credit, leave(5L, "2026-05-21", LeaveType.COMP_OFF_USED, DayFraction.FIRST_HALF)),
      asOfDate = LocalDate.parse("2026-05-21")
    )
    assertTrue(afterExpiry is CompOffTimelineValidation.InsufficientBalance)
    val shortfall = (afterExpiry as CompOffTimelineValidation.InsufficientBalance).firstShortfall
    assertEquals(1, shortfall.shortfallHalfUnits)
    assertEquals(0, shortfall.availableHalfUnits)

    // Ledger summary on May 21 with unused credit reports it expired and 0 available
    val expiredLedger = LeaveCompOffCalculator.evaluateCompOffLedger(
      records = listOf(credit),
      asOfDate = LocalDate.parse("2026-05-21")
    )
    assertEquals(2, expiredLedger.totalExpiredHalfUnits)
    assertEquals(0, expiredLedger.availableHalfUnits)

    // Ledger summary on May 5 reports future-earned credit separately from available
    val futureLedger = LeaveCompOffCalculator.evaluateCompOffLedger(
      records = listOf(credit),
      asOfDate = LocalDate.parse("2026-05-05")
    )
    assertEquals(0, futureLedger.totalEarnedHalfUnits)
    assertEquals(2, futureLedger.futureEarnedHalfUnits)
    assertEquals(0, futureLedger.availableHalfUnits)
  }

  @Test
  fun `comp-off expiry handles leap day February 29 and non-leap year boundaries accurately`() {
    val pol60 = policy(1L, 1, "2024-01-01", compOffExpiryDays = 30)
    // 2024 is a leap year: Jan 30 + 30 days = Feb 29, 2024
    assertEquals(
      LocalDate.parse("2024-02-29"),
      LeaveCompOffCalculator.defaultCompOffExpiryDate(LocalDate.parse("2024-01-30"), pol60)
    )
    // 2025 is non-leap: Jan 30 + 30 days = Mar 1, 2025
    assertEquals(
      LocalDate.parse("2025-03-01"),
      LeaveCompOffCalculator.defaultCompOffExpiryDate(LocalDate.parse("2025-01-30"), pol60)
    )
    // Leap day earned + 365 days = Feb 28, 2025
    val pol365 = policy(2L, 1, "2024-01-01", compOffExpiryDays = 365)
    assertEquals(
      LocalDate.parse("2025-02-28"),
      LeaveCompOffCalculator.defaultCompOffExpiryDate(LocalDate.parse("2024-02-29"), pol365)
    )
    // Null expiry days -> no expiry
    val polNoExpiry = policy(3L, 1, "2024-01-01", compOffExpiryDays = null)
    assertNull(LeaveCompOffCalculator.defaultCompOffExpiryDate(LocalDate.parse("2024-02-29"), polNoExpiry))
  }

  @Test
  fun `retroactively removing or reducing an earlier credit invalidates dependent future usage`() {
    val credit = leave(1L, "2026-05-01", LeaveType.COMP_OFF_EARNED, DayFraction.FULL, expiresOn = "2026-06-30")
    val usage = leave(2L, "2026-05-15", LeaveType.COMP_OFF_USED, DayFraction.FULL)

    assertTrue(
      LeaveCompOffCalculator.validateCompOffTimeline(
        projectedRecords = listOf(credit, usage),
        asOfDate = LocalDate.parse("2026-05-20")
      ) is CompOffTimelineValidation.Valid
    )

    // Reducing credit to FIRST_HALF (1 unit) leaves usage (2 units) short by 1 half-unit
    val reduced = credit.copy(dayFraction = DayFraction.FIRST_HALF)
    val afterReduce = LeaveCompOffCalculator.validateCompOffTimeline(
      projectedRecords = listOf(reduced, usage),
      asOfDate = LocalDate.parse("2026-05-20")
    )
    assertTrue(afterReduce is CompOffTimelineValidation.InsufficientBalance)
    assertEquals(1, (afterReduce as CompOffTimelineValidation.InsufficientBalance).firstShortfall.shortfallHalfUnits)
  }

  @Test
  fun `day conflict validation enforces full vs half-day leaves attendance rules and comp-off coexistence`() {
    val firstHalfCl = leave(1L, "2026-05-18", LeaveType.CASUAL, DayFraction.FIRST_HALF)

    // FIRST_HALF + SECOND_HALF on same day with no attendance -> allowed
    val secondHalfSl = leave(0L, "2026-05-18", LeaveType.SICK, DayFraction.SECOND_HALF)
    assertEquals(
      LeaveConflictResult.Clear,
      LeaveCompOffCalculator.validateDayConflicts(secondHalfSl, listOf(firstHalfCl), emptyList())
    )

    // Duplicate FIRST_HALF + FIRST_HALF -> conflict
    val dupFirstHalf = leave(0L, "2026-05-18", LeaveType.SICK, DayFraction.FIRST_HALF)
    assertTrue(
      LeaveCompOffCalculator.validateDayConflicts(dupFirstHalf, listOf(firstHalfCl), emptyList())
        is LeaveConflictResult.OverlappingSameDayLeave
    )

    // FULL leave on a day with FIRST_HALF leave -> conflict
    val fullLeave = leave(0L, "2026-05-18", LeaveType.EARNED, DayFraction.FULL)
    assertTrue(
      LeaveCompOffCalculator.validateDayConflicts(fullLeave, listOf(firstHalfCl), emptyList())
        is LeaveConflictResult.OverlappingSameDayLeave
    )

    // Editing an existing leave in place (same id) does not conflict with itself
    val editedSameId = firstHalfCl.copy(leaveType = LeaveType.SICK)
    assertEquals(
      LeaveConflictResult.Clear,
      LeaveCompOffCalculator.validateDayConflicts(editedSameId, listOf(firstHalfCl), emptyList())
    )

    // FULL time-off leave on a day with PRESENT or OPEN attendance -> conflict
    val presentSession = attendance(50L, "2026-05-18", AttendanceStatus.PRESENT)
    val openSession = attendance(51L, "2026-05-19", AttendanceStatus.OPEN)
    assertTrue(
      LeaveCompOffCalculator.validateDayConflicts(fullLeave, emptyList(), listOf(presentSession))
        is LeaveConflictResult.ConflictsWithAttendanceSession
    )
    assertTrue(
      LeaveCompOffCalculator.validateDayConflicts(
        leave(0L, "2026-05-19", LeaveType.CASUAL, DayFraction.FULL),
        emptyList(),
        listOf(openSession)
      ) is LeaveConflictResult.ConflictsWithAttendanceSession
    )

    // Single half-day leave alongside half-day/worked attendance -> allowed
    assertEquals(
      LeaveConflictResult.Clear,
      LeaveCompOffCalculator.validateDayConflicts(
        leave(0L, "2026-05-18", LeaveType.CASUAL, DayFraction.FIRST_HALF),
        emptyList(),
        listOf(presentSession)
      )
    )

    // Combined FIRST_HALF + SECOND_HALF (= full day off) alongside attendance -> blocked
    assertTrue(
      LeaveCompOffCalculator.validateDayConflicts(
        secondHalfSl,
        listOf(firstHalfCl),
        listOf(presentSession)
      ) is LeaveConflictResult.ConflictsWithAttendanceSession
    )

    // COMP_OFF_EARNED coexists with WORK_ON_OFF_DAY attendance
    val offDayWork = attendance(60L, "2026-05-09", AttendanceStatus.WORK_ON_OFF_DAY)
    val compOffCredit = leave(
      0L,
      "2026-05-09",
      LeaveType.COMP_OFF_EARNED,
      DayFraction.FULL,
      linkedAttendanceId = 60L,
      expiresOn = "2026-07-08"
    )
    assertEquals(
      LeaveConflictResult.Clear,
      LeaveCompOffCalculator.validateDayConflicts(compOffCredit, emptyList(), listOf(offDayWork))
    )

    // Duplicate COMP_OFF_EARNED for same linkedAttendanceId -> blocked
    val existingCredit = compOffCredit.copy(id = 99L)
    assertTrue(
      LeaveCompOffCalculator.validateDayConflicts(
        candidate = compOffCredit,
        sameDayLeaves = listOf(existingCredit),
        sameDayAttendance = listOf(offDayWork),
        allProfileCompOffEarned = listOf(existingCredit)
      ) is LeaveConflictResult.DuplicateLinkedAttendanceCredit
    )

    // Custom leave requires non-blank customTypeName; COMP_OFF_EARNED rejects expiresOn < date
    assertTrue(
      LeaveCompOffCalculator.validateDayConflicts(
        leave(0L, "2026-05-18", LeaveType.CUSTOM, customName = "  "),
        emptyList(),
        emptyList()
      ) is LeaveConflictResult.InvalidCustomTypeName
    )
    assertTrue(
      LeaveCompOffCalculator.validateDayConflicts(
        leave(0L, "2026-05-18", LeaveType.COMP_OFF_EARNED, expiresOn = "2026-05-17"),
        emptyList(),
        emptyList()
      ) is LeaveConflictResult.InvalidExpiryDate
    )
  }
}

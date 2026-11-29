package com.example.data

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.WorkTrackDatabase
import com.example.data.repository.AttendanceRepository
import com.example.data.repository.AuditRepository
import com.example.data.repository.EpfRepository
import com.example.data.repository.OpenSessionResult
import com.example.data.repository.SalaryRepository
import com.example.data.repository.WorkProfileRepository
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.AuditAction
import com.example.domain.model.AuditEntityType
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.EpfPassbookStatus
import com.example.domain.model.EpfRecord
import com.example.domain.model.PolicyVersion
import com.example.domain.model.SalaryRecord
import com.example.domain.model.SalaryStatus
import com.example.domain.model.ShiftTemplate
import com.example.domain.model.WorkProfile
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkTrackDatabaseTest {

  private lateinit var db: WorkTrackDatabase
  private lateinit var workProfileRepository: WorkProfileRepository
  private lateinit var attendanceRepository: AttendanceRepository
  private lateinit var salaryRepository: SalaryRepository
  private lateinit var epfRepository: EpfRepository
  private lateinit var auditRepository: AuditRepository

  private val baseEpochMs = Instant.parse("2026-04-10T03:30:00Z").toEpochMilli()

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, WorkTrackDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    workProfileRepository = WorkProfileRepository(db)
    attendanceRepository = AttendanceRepository(db)
    salaryRepository = SalaryRepository(db)
    epfRepository = EpfRepository(db)
    auditRepository = AuditRepository(db)
  }

  @After
  fun tearDown() {
    db.close()
  }

  private suspend fun seedProfileAndPolicy(employerLabel: String = "Employer Alpha"): Pair<Long, Long> {
    val profileId = workProfileRepository.createProfile(
      WorkProfile(
        employerName = employerLabel,
        timeZoneId = "Asia/Kolkata",
        joinDate = LocalDate.parse("2026-01-01"),
        createdAtEpochMs = baseEpochMs,
        updatedAtEpochMs = baseEpochMs
      )
    )
    val policyId = workProfileRepository.createPolicyVersion(
      PolicyVersion(
        workProfileId = profileId,
        versionNumber = 1,
        effectiveFrom = LocalDate.parse("2026-01-01"),
        payCycleStartDay = 26,
        payDateDay = 1,
        createdAtEpochMs = baseEpochMs
      )
    ).getOrThrow()
    return profileId to policyId
  }

  @Test
  fun `supports multiple shifts on the same workDate and enforces one open session per profile`() = runTest {
    val (profileId, policyId) = seedProfileAndPolicy("Employer A")
    val morningShiftId = workProfileRepository.createShiftTemplate(
      ShiftTemplate(
        workProfileId = profileId,
        name = "Morning",
        startMinutesFromMidnight = 8 * 60,
        durationMinutes = 240,
        isDefault = true,
        createdAtEpochMs = baseEpochMs,
        updatedAtEpochMs = baseEpochMs
      )
    )
    val eveningShiftId = workProfileRepository.createShiftTemplate(
      ShiftTemplate(
        workProfileId = profileId,
        name = "Evening",
        startMinutesFromMidnight = 16 * 60,
        durationMinutes = 240,
        isDefault = false,
        createdAtEpochMs = baseEpochMs,
        updatedAtEpochMs = baseEpochMs
      )
    )

    val workDate = LocalDate.parse("2026-04-10")
    val firstStart = attendanceRepository.startOpenSession(
      AttendanceRecord(
        workProfileId = profileId,
        shiftTemplateId = morningShiftId,
        policyVersionId = policyId,
        workDate = workDate,
        profileTimeZoneId = "Asia/Kolkata",
        status = AttendanceStatus.OPEN,
        clockInEpochMs = baseEpochMs,
        clockInOffsetSeconds = 19_800,
        createdAtEpochMs = baseEpochMs,
        updatedAtEpochMs = baseEpochMs
      )
    )
    assertTrue(firstStart is OpenSessionResult.Created)
    val firstId = (firstStart as OpenSessionResult.Created).sessionId

    // Second open session in same profile MUST be rejected
    val duplicateOpen = attendanceRepository.startOpenSession(
      AttendanceRecord(
        workProfileId = profileId,
        shiftTemplateId = eveningShiftId,
        policyVersionId = policyId,
        workDate = workDate,
        profileTimeZoneId = "Asia/Kolkata",
        status = AttendanceStatus.OPEN,
        clockInEpochMs = baseEpochMs + 60_000L,
        clockInOffsetSeconds = 19_800,
        createdAtEpochMs = baseEpochMs + 60_000L,
        updatedAtEpochMs = baseEpochMs + 60_000L
      )
    )
    assertTrue(duplicateOpen is OpenSessionResult.AlreadyOpenInProfile)

    // Close first shift after 4 hours
    val closeFirst = attendanceRepository.closeSession(
      sessionId = firstId,
      clockOutEpochMs = baseEpochMs + 4 * 3_600_000L,
      clockOutOffsetSeconds = 19_800,
      finalStatus = AttendanceStatus.PRESENT,
      workedMinutes = 240,
      overtimeMinutes = 0,
      updatedAtEpochMs = baseEpochMs + 4 * 3_600_000L
    )
    assertTrue(closeFirst.isSuccess)

    // Now open second shift on the SAME workDate (sequence 2)
    val secondStart = attendanceRepository.startOpenSession(
      AttendanceRecord(
        workProfileId = profileId,
        shiftTemplateId = eveningShiftId,
        policyVersionId = policyId,
        workDate = workDate,
        profileTimeZoneId = "Asia/Kolkata",
        status = AttendanceStatus.OPEN,
        clockInEpochMs = baseEpochMs + 8 * 3_600_000L,
        clockInOffsetSeconds = 19_800,
        createdAtEpochMs = baseEpochMs + 8 * 3_600_000L,
        updatedAtEpochMs = baseEpochMs + 8 * 3_600_000L
      )
    )
    assertTrue(secondStart is OpenSessionResult.Created)

    val daySessions = attendanceRepository.getSessionsForDate(profileId, workDate)
    assertEquals(2, daySessions.size)
    assertEquals(listOf(1, 2), daySessions.map { it.sessionSequence })
  }

  @Test
  fun `allows open session in second profile and surfaces non-blocking warning`() = runTest {
    val (profileA, policyA) = seedProfileAndPolicy("Employer A")
    val (profileB, policyB) = seedProfileAndPolicy("Employer B")
    val workDate = LocalDate.parse("2026-04-10")

    val openA = attendanceRepository.startOpenSession(
      AttendanceRecord(
        workProfileId = profileA,
        policyVersionId = policyA,
        workDate = workDate,
        profileTimeZoneId = "Asia/Kolkata",
        status = AttendanceStatus.OPEN,
        clockInEpochMs = baseEpochMs,
        clockInOffsetSeconds = 19_800,
        createdAtEpochMs = baseEpochMs,
        updatedAtEpochMs = baseEpochMs
      )
    ) as OpenSessionResult.Created

    val openB = attendanceRepository.startOpenSession(
      AttendanceRecord(
        workProfileId = profileB,
        policyVersionId = policyB,
        workDate = workDate,
        profileTimeZoneId = "Asia/Kolkata",
        status = AttendanceStatus.OPEN,
        clockInEpochMs = baseEpochMs + 120_000L,
        clockInOffsetSeconds = 19_800,
        createdAtEpochMs = baseEpochMs + 120_000L,
        updatedAtEpochMs = baseEpochMs + 120_000L
      )
    )
    assertTrue(openB is OpenSessionResult.Created)
    assertEquals(listOf(openA.sessionId), (openB as OpenSessionResult.Created).otherProfileOpenSessionIds)
  }

  @Test
  fun `preserves anchored workDate when closing night shift after midnight and timezone change`() = runTest {
    val (profileId, policyId) = seedProfileAndPolicy("Night Shift Co")
    val nightIn = Instant.parse("2026-04-10T16:30:00Z").toEpochMilli() // 22:00 IST on Apr 10
    val nightOut = Instant.parse("2026-04-11T01:00:00Z").toEpochMilli() // 06:30 IST on Apr 11

    val created = attendanceRepository.startOpenSession(
      AttendanceRecord(
        workProfileId = profileId,
        policyVersionId = policyId,
        workDate = LocalDate.parse("2026-04-10"),
        profileTimeZoneId = "Asia/Kolkata",
        status = AttendanceStatus.OPEN,
        clockInEpochMs = nightIn,
        clockInOffsetSeconds = 19_800,
        createdAtEpochMs = nightIn,
        updatedAtEpochMs = nightIn
      )
    ) as OpenSessionResult.Created

    val closed = attendanceRepository.closeSession(
      sessionId = created.sessionId,
      clockOutEpochMs = nightOut,
      clockOutOffsetSeconds = 0, // Even if device offset changed to UTC while traveling
      finalStatus = AttendanceStatus.PRESENT,
      workedMinutes = 510,
      overtimeMinutes = 30,
      updatedAtEpochMs = nightOut
    ).getOrThrow()

    assertEquals(LocalDate.parse("2026-04-10"), closed.workDate)
    assertEquals("Asia/Kolkata", closed.profileTimeZoneId)
    assertEquals(0, closed.clockOutOffsetSeconds)
  }

  @Test
  fun `keys salary cycles by start and end dates and blocks silent edits to finalized snapshots`() = runTest {
    val (profileId, _) = seedProfileAndPolicy("Cycle Corp")

    val cycle1 = SalaryRecord(
      workProfileId = profileId,
      cycleStartDate = LocalDate.parse("2026-03-26"),
      cycleEndDate = LocalDate.parse("2026-04-25"),
      cycleDisplayLabel = "Mar 26 – Apr 25, 2026",
      cycleYearMonth = "2026-04",
      estimatedNetPaise = 4_500_000L,
      status = SalaryStatus.FINALIZED,
      finalizedAtEpochMs = baseEpochMs,
      updatedAtEpochMs = baseEpochMs
    )
    assertTrue(salaryRepository.upsertDraftCycle(cycle1).isSuccess)

    // Another non-overlapping partial cycle in the same display month ("2026-04") is allowed
    val partialExitCycle = cycle1.copy(
      id = 0L,
      cycleStartDate = LocalDate.parse("2026-04-26"),
      cycleEndDate = LocalDate.parse("2026-04-30"),
      cycleDisplayLabel = "Apr 26 – Apr 30, 2026 (Final)",
      cycleYearMonth = "2026-04",
      status = SalaryStatus.DRAFT_ESTIMATE
    )
    assertTrue(salaryRepository.upsertDraftCycle(partialExitCycle).isSuccess)

    // Attempting to silently overwrite the FINALIZED cycle fails
    val silentOverwrite = salaryRepository.upsertDraftCycle(
      cycle1.copy(estimatedNetPaise = 5_000_000L, status = SalaryStatus.DRAFT_ESTIMATE)
    )
    assertTrue(silentOverwrite.isFailure)

    // Overlapping cycle fails
    val overlappingCycle = cycle1.copy(
      id = 0L,
      cycleStartDate = LocalDate.parse("2026-04-10"),
      cycleEndDate = LocalDate.parse("2026-05-09"),
      status = SalaryStatus.DRAFT_ESTIMATE
    )
    assertTrue(salaryRepository.upsertDraftCycle(overlappingCycle).isFailure)
  }

  @Test
  fun `keeps EPF estimates separate from passbook verification and never auto-verifies`() = runTest {
    val (profileId, _) = seedProfileAndPolicy("EPF Corp")

    epfRepository.upsertEstimate(
      EpfRecord(
        workProfileId = profileId,
        periodStartDate = LocalDate.parse("2026-03-26"),
        periodEndDate = LocalDate.parse("2026-04-25"),
        wageMonthLabel = "Apr 2026",
        estimatedEpfWagesPaise = 1_500_000L,
        estimatedEmployeePaise = 180_000L,
        estimatedEmployerEpfPaise = 55_100L,
        estimatedEmployerEpsPaise = 125_000L,
        assumptionsSnapshotJson = """{"wageBasis":"BASIC_ONLY","ceilingPaise":1500000,"rounding":"NEAREST_RUPEE"}""",
        passbookStatus = EpfPassbookStatus.NOT_VERIFIED,
        updatedAtEpochMs = baseEpochMs
      )
    )

    val stored = epfRepository.getByPeriod(
      profileId,
      LocalDate.parse("2026-03-26"),
      LocalDate.parse("2026-04-25")
    )
    assertNotNull(stored)
    assertEquals(EpfPassbookStatus.NOT_VERIFIED, stored!!.passbookStatus)
    assertNull(stored.verifiedEmployeePaise)
    assertNull(stored.deductedEmployeePaise)
    assertTrue(stored.assumptionsSnapshotJson.contains("NEAREST_RUPEE"))
  }

  @Test
  fun `protects work profile deletion via RESTRICT foreign key and enforces audit reason`() = runTest {
    val (profileId, _) = seedProfileAndPolicy("Protected Employer")

    val auditId = auditRepository.append(
      AuditLogEntry(
        workProfileId = profileId,
        entityType = AuditEntityType.WORK_PROFILE,
        entityId = profileId,
        action = AuditAction.CREATE,
        fieldChangesJson = """{"after":{"employerName":"Protected Employer"}}""",
        reason = "Initial profile setup",
        createdAtEpochMs = baseEpochMs
      )
    )
    assertTrue(auditId > 0L)

    var restricted = false
    try {
      db.workProfileDao().deleteById(profileId)
    } catch (_: SQLiteConstraintException) {
      restricted = true
    }
    assertTrue("Deleting a profile with child records must fail under RESTRICT FK.", restricted)
  }
}

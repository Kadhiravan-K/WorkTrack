package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.WorkTrackDatabase
import com.example.data.repository.AddLeaveRequest
import com.example.data.repository.AttendanceRepository
import com.example.data.repository.AuditRepository
import com.example.data.repository.EarnCompOffFromAttendanceRequest
import com.example.data.repository.LeaveRepository
import com.example.data.repository.RemoveLeaveRequest
import com.example.data.repository.SalaryRepository
import com.example.data.repository.UpdateLeaveRequest
import com.example.data.repository.WorkProfileRepository
import com.example.domain.model.AlternateSaturdayRule
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.AuditAction
import com.example.domain.model.AuditEntityType
import com.example.domain.model.DayFraction
import com.example.domain.model.LeaveQuotasConfig
import com.example.domain.model.LeaveRecord
import com.example.domain.model.LeaveType
import com.example.domain.model.PolicyJsonCodec
import com.example.domain.model.PolicyVersion
import com.example.domain.model.SalaryRecord
import com.example.domain.model.SalaryStatus
import com.example.domain.model.ShiftTemplate
import com.example.domain.model.WeeklyOffMask
import com.example.domain.model.WorkProfile
import com.example.domain.policy.BackdatedPolicyAction
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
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
class Phase4LeaveIntegrityTest {

  private lateinit var db: WorkTrackDatabase
  private lateinit var profileRepo: WorkProfileRepository
  private lateinit var attendanceRepo: AttendanceRepository
  private lateinit var leaveRepo: LeaveRepository
  private lateinit var salaryRepo: SalaryRepository
  private lateinit var auditRepo: AuditRepository

  private val zoneId = "Asia/Kolkata"
  private val zone = ZoneId.of(zoneId)
  private val istOffset = 19_800

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, WorkTrackDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    profileRepo = WorkProfileRepository(db)
    attendanceRepo = AttendanceRepository(db)
    leaveRepo = LeaveRepository(db)
    salaryRepo = SalaryRepository(db)
    auditRepo = AuditRepository(db)
  }

  @After
  fun tearDown() {
    db.close()
  }

  private fun epochMs(date: String, hour: Int, minute: Int): Long =
    ZonedDateTime.of(LocalDate.parse(date), LocalTime.of(hour, minute), zone).toInstant().toEpochMilli()

  private suspend fun seedProfile(
    name: String = "Horizon Textiles",
    effectiveFrom: String = "2026-01-01",
    effectiveTo: String? = null,
    casualQuota: Int = 1,
    sickQuota: Int = 4,
    earnedQuota: Int = 10,
    compOffEnabled: Boolean = true,
    compOffExpiryDays: Int? = 60
  ): Triple<Long, Long, Long> {
    val now = epochMs("2026-01-01", 8, 0)
    val profileId = profileRepo.createProfileWithAudit(
      WorkProfile(
        employerName = name,
        timeZoneId = zoneId,
        joinDate = LocalDate.parse("2026-01-01"),
        isActive = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now
      ),
      "Seed profile"
    ).getOrThrow()

    val shiftId = profileRepo.saveShiftTemplateWithAudit(
      ShiftTemplate(
        workProfileId = profileId,
        name = "General",
        startMinutesFromMidnight = 9 * 60,
        durationMinutes = 9 * 60,
        breakMinutes = 30,
        halfDayThresholdMinutes = 240,
        isDefault = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now
      ),
      "Seed shift"
    ).getOrThrow()

    val policyOutcome = profileRepo.savePolicyVersionWithSafeguards(
      candidate = PolicyVersion(
        workProfileId = profileId,
        versionNumber = 1,
        effectiveFrom = LocalDate.parse(effectiveFrom),
        effectiveTo = effectiveTo?.let(LocalDate::parse),
        defaultShiftTemplateId = shiftId,
        weeklyOffDaysMask = WeeklyOffMask.fromDays(setOf(DayOfWeek.SUNDAY)),
        alternateSaturdayRule = AlternateSaturdayRule.SECOND_AND_FOURTH_OFF,
        leaveQuotasJson = PolicyJsonCodec.encodeLeaveQuotas(
          LeaveQuotasConfig(casualDays = casualQuota, sickDays = sickQuota, earnedDays = earnedQuota)
        ),
        compOffEnabled = compOffEnabled,
        compOffExpiryDays = compOffExpiryDays,
        createdAtEpochMs = now
      ),
      autoClosePriorOpenEnded = false,
      backdatedAction = BackdatedPolicyAction.KEEP_EXISTING_AS_LOGGED,
      auditReason = "Seed policy",
      nowEpochMs = now
    ).getOrThrow()

    return Triple(profileId, shiftId, policyOutcome.policyId)
  }

  @Test
  fun `add edit and remove write atomic before after and removal audit snapshots and allow over-quota warning`() = runTest {
    val (profileId, _, _) = seedProfile(casualQuota = 1)
    val t1 = epochMs("2026-05-11", 10, 0)
    val t2 = epochMs("2026-05-12", 10, 0)
    val t3 = epochMs("2026-05-13", 10, 0)

    // First FULL casual leave hits 1.0/1.0 quota -> no warning
    val first = leaveRepo.addLeaveWithAudit(
      AddLeaveRequest(
        workProfileId = profileId,
        date = LocalDate.parse("2026-05-11"),
        leaveType = LeaveType.CASUAL,
        dayFraction = DayFraction.FULL,
        reason = "Family errand",
        nowEpochMs = t1
      )
    ).getOrThrow()
    assertNull(first.quotaWarning)

    // Second FIRST_HALF casual leave exceeds quota (1.5 > 1.0) -> allowed with warning
    val second = leaveRepo.addLeaveWithAudit(
      AddLeaveRequest(
        workProfileId = profileId,
        date = LocalDate.parse("2026-05-12"),
        leaveType = LeaveType.CASUAL,
        dayFraction = DayFraction.FIRST_HALF,
        reason = "Dentist visit",
        nowEpochMs = t2
      )
    ).getOrThrow()
    assertNotNull(second.quotaWarning)
    assertEquals(1, second.quotaWarning!!.overQuotaHalfUnits)
    assertEquals(1, second.quotaWarning!!.sourcePolicyVersionNumber)

    // Edit second leave -> change to SICK SECOND_HALF with required reason
    val editBlankReason = leaveRepo.updateLeaveWithAudit(
      UpdateLeaveRequest(
        leaveId = second.record.id,
        date = LocalDate.parse("2026-05-12"),
        leaveType = LeaveType.SICK,
        dayFraction = DayFraction.SECOND_HALF,
        reason = "Updated",
        auditReason = "   ",
        nowEpochMs = t3
      )
    )
    assertTrue(editBlankReason.isFailure)

    val edited = leaveRepo.updateLeaveWithAudit(
      UpdateLeaveRequest(
        leaveId = second.record.id,
        date = LocalDate.parse("2026-05-12"),
        leaveType = LeaveType.SICK,
        dayFraction = DayFraction.SECOND_HALF,
        reason = "Fever in afternoon",
        auditReason = "Reclassified casual to sick leave",
        nowEpochMs = t3
      )
    ).getOrThrow()
    assertEquals(LeaveType.SICK, edited.record.leaveType)
    assertEquals(DayFraction.SECOND_HALF, edited.record.dayFraction)

    // Remove requires non-blank audit reason
    assertTrue(
      leaveRepo.removeLeaveWithAudit(
        RemoveLeaveRequest(leaveId = edited.record.id, auditReason = " ", nowEpochMs = t3 + 1000L)
      ).isFailure
    )

    // Remove succeeds and preserves full removal audit snapshot even after row deletion
    val removeTime = t3 + 5_000L
    leaveRepo.removeLeaveWithAudit(
      RemoveLeaveRequest(
        leaveId = edited.record.id,
        auditReason = "Entered on wrong date",
        nowEpochMs = removeTime
      )
    ).getOrThrow()
    assertNull(leaveRepo.getById(edited.record.id))

    val entityAudits = auditRepo.observeForEntity(profileId, AuditEntityType.LEAVE, edited.record.id).first()
    assertEquals(3, entityAudits.size) // CREATE, CORRECT (edit), CORRECT (remove)
    val removeAudit = entityAudits.first()
    assertEquals(AuditAction.CORRECT, removeAudit.action)
    assertEquals("Entered on wrong date", removeAudit.reason)
    assertEquals(removeTime, removeAudit.createdAtEpochMs)
    val removeJson = JSONObject(removeAudit.fieldChangesJson)
    assertTrue(removeJson.getBoolean("removed"))
    assertTrue(removeJson.isNull("after"))
    assertEquals("SICK", removeJson.getJSONObject("before").getString("leaveType"))

    val editAudit = entityAudits[1]
    val editJson = JSONObject(editAudit.fieldChangesJson)
    assertEquals("CASUAL", editJson.getJSONObject("before").getString("leaveType"))
    assertEquals("SICK", editJson.getJSONObject("after").getString("leaveType"))
  }

  @Test
  fun `comp-off from attendance prevents duplicates cross-profile links and ineligible sessions`() = runTest {
    val (profileA, shiftA, _) = seedProfile("Employer Alpha", compOffExpiryDays = 30)
    val (profileB, shiftB, _) = seedProfile("Employer Beta", compOffExpiryDays = 30)

    // Sunday 2026-05-10 -> WORK_ON_OFF_DAY session in Profile A
    attendanceRepo.clockInWithPolicy(profileA, shiftA, epochMs("2026-05-10", 9, 0), istOffset).getOrThrow()
    val offDaySession = attendanceRepo.clockOutWithPolicy(profileA, epochMs("2026-05-10", 18, 0), istOffset).getOrThrow()
    assertEquals(AttendanceStatus.WORK_ON_OFF_DAY, offDaySession.status)

    // Monday 2026-05-11 -> normal PRESENT session in Profile A (ineligible)
    attendanceRepo.clockInWithPolicy(profileA, shiftA, epochMs("2026-05-11", 9, 0), istOffset).getOrThrow()
    val normalSession = attendanceRepo.clockOutWithPolicy(profileA, epochMs("2026-05-11", 18, 0), istOffset).getOrThrow()
    assertEquals(AttendanceStatus.PRESENT, normalSession.status)

    // Open session in Profile B (ineligible)
    val openSessionB = attendanceRepo.clockInWithPolicy(profileB, shiftB, epochMs("2026-05-10", 9, 0), istOffset).getOrThrow().session

    val now = epochMs("2026-05-12", 10, 0)

    // Ineligible PRESENT session rejected
    assertTrue(
      leaveRepo.earnCompOffFromAttendanceWithAudit(
        EarnCompOffFromAttendanceRequest(profileA, normalSession.id, nowEpochMs = now)
      ).isFailure
    )
    // Cross-profile link rejected
    assertTrue(
      leaveRepo.earnCompOffFromAttendanceWithAudit(
        EarnCompOffFromAttendanceRequest(profileB, offDaySession.id, nowEpochMs = now)
      ).isFailure
    )
    // Open session rejected
    assertTrue(
      leaveRepo.earnCompOffFromAttendanceWithAudit(
        EarnCompOffFromAttendanceRequest(profileB, openSessionB.id, nowEpochMs = now)
      ).isFailure
    )

    // Eligible WORK_ON_OFF_DAY succeeds and auto-sets expiresOn = 2026-05-10 + 30 days = 2026-06-09
    val credit = leaveRepo.earnCompOffFromAttendanceWithAudit(
      EarnCompOffFromAttendanceRequest(profileA, offDaySession.id, DayFraction.FULL, nowEpochMs = now)
    ).getOrThrow()
    assertEquals(LeaveType.COMP_OFF_EARNED, credit.record.leaveType)
    assertEquals(offDaySession.id, credit.record.linkedAttendanceId)
    assertEquals(LocalDate.parse("2026-06-09"), credit.record.expiresOn)

    // Duplicate credit for same attendance session rejected leaving DB unchanged
    assertTrue(
      leaveRepo.earnCompOffFromAttendanceWithAudit(
        EarnCompOffFromAttendanceRequest(profileA, offDaySession.id, DayFraction.FIRST_HALF, nowEpochMs = now + 1000L)
      ).isFailure
    )
    assertEquals(1, leaveRepo.getAllForProfile(profileA).size)

    // Manual COMP_OFF_EARNED requires non-blank auditReason
    assertTrue(
      leaveRepo.addLeaveWithAudit(
        AddLeaveRequest(
          workProfileId = profileA,
          date = LocalDate.parse("2026-05-17"),
          leaveType = LeaveType.COMP_OFF_EARNED,
          auditReason = "  ",
          nowEpochMs = now
        )
      ).isFailure
    )
    val manual = leaveRepo.addLeaveWithAudit(
      AddLeaveRequest(
        workProfileId = profileA,
        date = LocalDate.parse("2026-05-17"),
        leaveType = LeaveType.COMP_OFF_EARNED,
        dayFraction = DayFraction.FIRST_HALF,
        auditReason = "Manager approved weekend release support",
        nowEpochMs = now
      )
    ).getOrThrow()
    assertNull(manual.record.linkedAttendanceId)
    assertEquals(LocalDate.parse("2026-06-16"), manual.record.expiresOn)
  }

  @Test
  fun `enforces policy coverage comp-off enablement and full FIFO timeline revalidation on edit and remove`() = runTest {
    val (profileDisabled, _, _) = seedProfile(
      name = "No CompOff Ltd",
      effectiveFrom = "2026-05-01",
      effectiveTo = "2026-05-31",
      compOffEnabled = false
    )
    val now = epochMs("2026-05-20", 10, 0)

    // Policy gap rejected
    assertTrue(
      leaveRepo.addLeaveWithAudit(
        AddLeaveRequest(
          workProfileId = profileDisabled,
          date = LocalDate.parse("2026-04-15"),
          leaveType = LeaveType.CASUAL,
          nowEpochMs = now
        )
      ).isFailure
    )
    // Comp-off disabled rejected
    assertTrue(
      leaveRepo.addLeaveWithAudit(
        AddLeaveRequest(
          workProfileId = profileDisabled,
          date = LocalDate.parse("2026-05-10"),
          leaveType = LeaveType.COMP_OFF_EARNED,
          auditReason = "Manual credit",
          nowEpochMs = now
        )
      ).isFailure
    )

    // Profile with comp-off enabled
    val (profileId, _, _) = seedProfile(name = "CompOff Corp", compOffEnabled = true, compOffExpiryDays = 30)

    // Spending comp-off with zero balance fails
    assertTrue(
      leaveRepo.addLeaveWithAudit(
        AddLeaveRequest(
          workProfileId = profileId,
          date = LocalDate.parse("2026-05-15"),
          leaveType = LeaveType.COMP_OFF_USED,
          dayFraction = DayFraction.FIRST_HALF,
          nowEpochMs = now
        )
      ).isFailure
    )

    // Earn 1.0 on May 10 (expires Jun 9) and spend 1.0 on May 15
    val credit = leaveRepo.addLeaveWithAudit(
      AddLeaveRequest(
        workProfileId = profileId,
        date = LocalDate.parse("2026-05-10"),
        leaveType = LeaveType.COMP_OFF_EARNED,
        dayFraction = DayFraction.FULL,
        auditReason = "Sunday deployment",
        nowEpochMs = now
      )
    ).getOrThrow().record

    val usage = leaveRepo.addLeaveWithAudit(
      AddLeaveRequest(
        workProfileId = profileId,
        date = LocalDate.parse("2026-05-15"),
        leaveType = LeaveType.COMP_OFF_USED,
        dayFraction = DayFraction.FULL,
        nowEpochMs = now + 1000L
      )
    ).getOrThrow().record

    // Attempting to spend another 0.5 fails
    assertTrue(
      leaveRepo.addLeaveWithAudit(
        AddLeaveRequest(
          workProfileId = profileId,
          date = LocalDate.parse("2026-05-16"),
          leaveType = LeaveType.COMP_OFF_USED,
          dayFraction = DayFraction.FIRST_HALF,
          nowEpochMs = now + 2000L
        )
      ).isFailure
    )

    // Editing credit to FIRST_HALF (0.5) would leave May 15 usage (1.0) uncovered -> MUST FAIL
    assertTrue(
      leaveRepo.updateLeaveWithAudit(
        UpdateLeaveRequest(
          leaveId = credit.id,
          date = credit.date,
          leaveType = LeaveType.COMP_OFF_EARNED,
          dayFraction = DayFraction.FIRST_HALF,
          expiresOnOverride = credit.expiresOn,
          auditReason = "Try shrinking credit",
          nowEpochMs = now + 3000L
        )
      ).isFailure
    )
    assertEquals(DayFraction.FULL, leaveRepo.getById(credit.id)?.dayFraction)

    // Shortening credit expiry to May 14 (before May 15 usage) -> MUST FAIL
    assertTrue(
      leaveRepo.updateLeaveWithAudit(
        UpdateLeaveRequest(
          leaveId = credit.id,
          date = credit.date,
          leaveType = LeaveType.COMP_OFF_EARNED,
          dayFraction = DayFraction.FULL,
          expiresOnOverride = LocalDate.parse("2026-05-14"),
          auditReason = "Try early expiry",
          nowEpochMs = now + 4000L
        )
      ).isFailure
    )

    // Removing credit while May 15 usage depends on it -> MUST FAIL
    assertTrue(
      leaveRepo.removeLeaveWithAudit(
        RemoveLeaveRequest(credit.id, "Try deleting used credit", now + 5000L)
      ).isFailure
    )
    assertNotNull(leaveRepo.getById(credit.id))

    // Removing the usage FIRST allows removing the credit cleanly
    leaveRepo.removeLeaveWithAudit(RemoveLeaveRequest(usage.id, "Cancel comp-off usage", now + 6000L)).getOrThrow()
    leaveRepo.removeLeaveWithAudit(RemoveLeaveRequest(credit.id, "Cancel unused credit", now + 7000L)).getOrThrow()
    assertTrue(leaveRepo.getAllForProfile(profileId).isEmpty())
  }

  @Test
  fun `enforces leave attendance conflicts archived profile restrictions and locked salary cycles`() = runTest {
    val (profileId, shiftId, _) = seedProfile("Locked Cycle Co")
    val now = epochMs("2026-05-20", 10, 0)

    // Completed PRESENT attendance on May 18
    attendanceRepo.clockInWithPolicy(profileId, shiftId, epochMs("2026-05-18", 9, 0), istOffset).getOrThrow()
    attendanceRepo.clockOutWithPolicy(profileId, epochMs("2026-05-18", 13, 0), istOffset).getOrThrow()

    // FULL leave on May 18 blocked due to attendance
    assertTrue(
      leaveRepo.addLeaveWithAudit(
        AddLeaveRequest(profileId, LocalDate.parse("2026-05-18"), LeaveType.CASUAL, dayFraction = DayFraction.FULL, nowEpochMs = now)
      ).isFailure
    )

    // Single half-day leave on May 18 allowed alongside attendance
    val halfLeave = leaveRepo.addLeaveWithAudit(
      AddLeaveRequest(profileId, LocalDate.parse("2026-05-18"), LeaveType.CASUAL, dayFraction = DayFraction.SECOND_HALF, nowEpochMs = now)
    ).getOrThrow().record

    // Adding FIRST_HALF on May 18 too (= combined full day off alongside attendance) blocked
    assertTrue(
      leaveRepo.addLeaveWithAudit(
        AddLeaveRequest(profileId, LocalDate.parse("2026-05-18"), LeaveType.SICK, dayFraction = DayFraction.FIRST_HALF, nowEpochMs = now)
      ).isFailure
    )

    // Duplicate SECOND_HALF on clean day May 19 blocked; FIRST_HALF + SECOND_HALF on May 19 allowed
    leaveRepo.addLeaveWithAudit(
      AddLeaveRequest(profileId, LocalDate.parse("2026-05-19"), LeaveType.CASUAL, dayFraction = DayFraction.FIRST_HALF, nowEpochMs = now)
    ).getOrThrow()
    leaveRepo.addLeaveWithAudit(
      AddLeaveRequest(profileId, LocalDate.parse("2026-05-19"), LeaveType.SICK, dayFraction = DayFraction.SECOND_HALF, nowEpochMs = now)
    ).getOrThrow()
    assertTrue(
      leaveRepo.addLeaveWithAudit(
        AddLeaveRequest(profileId, LocalDate.parse("2026-05-19"), LeaveType.EARNED, dayFraction = DayFraction.SECOND_HALF, nowEpochMs = now)
      ).isFailure
    )

    // Lock May 1..15 as FINALIZED -> add/edit/remove inside May 1..15 rejected
    val may5Leave = leaveRepo.addLeaveWithAudit(
      AddLeaveRequest(profileId, LocalDate.parse("2026-05-05"), LeaveType.CASUAL, nowEpochMs = now)
    ).getOrThrow().record

    salaryRepo.upsertDraftCycle(
      SalaryRecord(
        workProfileId = profileId,
        cycleStartDate = LocalDate.parse("2026-05-01"),
        cycleEndDate = LocalDate.parse("2026-05-15"),
        cycleDisplayLabel = "May 1-15",
        cycleYearMonth = "2026-05",
        status = SalaryStatus.FINALIZED,
        finalizedAtEpochMs = now,
        updatedAtEpochMs = now
      )
    ).getOrThrow()

    assertTrue(
      leaveRepo.addLeaveWithAudit(
        AddLeaveRequest(profileId, LocalDate.parse("2026-05-06"), LeaveType.SICK, nowEpochMs = now)
      ).isFailure
    )
    assertTrue(
      leaveRepo.updateLeaveWithAudit(
        UpdateLeaveRequest(may5Leave.id, LocalDate.parse("2026-05-05"), LeaveType.SICK, auditReason = "Try edit locked", nowEpochMs = now)
      ).isFailure
    )
    assertTrue(
      leaveRepo.updateLeaveWithAudit(
        UpdateLeaveRequest(halfLeave.id, LocalDate.parse("2026-05-06"), LeaveType.CASUAL, auditReason = "Try moving into locked", nowEpochMs = now)
      ).isFailure
    )
    assertTrue(
      leaveRepo.removeLeaveWithAudit(
        RemoveLeaveRequest(may5Leave.id, "Try remove locked", now)
      ).isFailure
    )

    // Archived profile blocks mutations
    profileRepo.setProfileArchived(profileId, archived = true, reason = "Changed employer", updatedAtEpochMs = now).getOrThrow()
    assertTrue(
      leaveRepo.addLeaveWithAudit(
        AddLeaveRequest(profileId, LocalDate.parse("2026-05-22"), LeaveType.CASUAL, nowEpochMs = now)
      ).isFailure
    )
    assertTrue(
      leaveRepo.removeLeaveWithAudit(
        RemoveLeaveRequest(halfLeave.id, "Try remove archived", now)
      ).isFailure
    )
  }

  @Test
  fun `preserves Phase 1 low-level LeaveRepository API and deterministic date DESC id DESC ordering`() = runTest {
    val (profileId, _, _) = seedProfile("Compat Corp")
    val now = epochMs("2026-05-20", 10, 0)

    val id1 = leaveRepo.insertLeave(
      LeaveRecord(
        workProfileId = profileId,
        date = LocalDate.parse("2026-05-10"),
        leaveType = LeaveType.CASUAL,
        dayFraction = DayFraction.FIRST_HALF,
        createdAtEpochMs = now
      )
    )
    val id2 = leaveRepo.insertLeave(
      LeaveRecord(
        workProfileId = profileId,
        date = LocalDate.parse("2026-05-10"),
        leaveType = LeaveType.SICK,
        dayFraction = DayFraction.SECOND_HALF,
        createdAtEpochMs = now + 1000L
      )
    )
    val id3 = leaveRepo.insertLeave(
      LeaveRecord(
        workProfileId = profileId,
        date = LocalDate.parse("2026-05-12"),
        leaveType = LeaveType.EARNED,
        dayFraction = DayFraction.FULL,
        createdAtEpochMs = now + 2000L
      )
    )

    val observedAll = leaveRepo.observeAllLeavesForProfile(profileId).first()
    assertEquals(listOf(id3, id2, id1), observedAll.map { it.id })

    val observedRange = leaveRepo.observeLeavesInRange(
      profileId,
      LocalDate.parse("2026-05-10"),
      LocalDate.parse("2026-05-10")
    ).first()
    assertEquals(listOf(id2, id1), observedRange.map { it.id })

    leaveRepo.deleteLeave(id2)
    assertEquals(listOf(id3, id1), leaveRepo.observeAllLeavesForProfile(profileId).first().map { it.id })
  }
}

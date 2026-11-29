package com.example.data

import android.content.Context
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.time.ClockProvider
import com.example.data.local.db.WorkTrackDatabase
import com.example.data.local.prefs.UserPreferencesDataStore
import com.example.data.repository.AttendanceCorrectionRequest
import com.example.data.repository.AttendanceRepository
import com.example.data.repository.AuditRepository
import com.example.data.repository.PastSessionRequest
import com.example.data.repository.SalaryRepository
import com.example.data.repository.WorkProfileRepository
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.AuditAction
import com.example.domain.model.AuditEntityType
import com.example.domain.model.PolicyVersion
import com.example.domain.model.SalaryRecord
import com.example.domain.model.SalaryStatus
import com.example.domain.model.ShiftTemplate
import com.example.domain.model.WorkProfile
import com.example.domain.policy.BackdatedPolicyAction
import com.example.ui.attendance.AttendanceViewModel
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3AttendanceIntegrityTest {

  private lateinit var context: Context
  private lateinit var db: WorkTrackDatabase
  private lateinit var profileRepo: WorkProfileRepository
  private lateinit var attendanceRepo: AttendanceRepository
  private lateinit var salaryRepo: SalaryRepository
  private lateinit var auditRepo: AuditRepository

  private val zoneId = "Asia/Kolkata"
  private val zone = ZoneId.of(zoneId)
  private val istOffset = 19_800

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, WorkTrackDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    profileRepo = WorkProfileRepository(db)
    attendanceRepo = AttendanceRepository(db)
    salaryRepo = SalaryRepository(db)
    auditRepo = AuditRepository(db)
  }

  @After
  fun tearDown() {
    db.close()
  }

  private fun epochMs(date: String, hour: Int, minute: Int, zoneObj: ZoneId = zone): Long =
    ZonedDateTime.of(LocalDate.parse(date), LocalTime.of(hour, minute), zoneObj).toInstant().toEpochMilli()

  private suspend fun seedProfileWithPolicyAndShift(
    name: String = "Apex Engineering",
    effectiveFrom: String = "2026-01-01",
    effectiveTo: String? = null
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
        name = "General Shift",
        startMinutesFromMidnight = 9 * 60,
        durationMinutes = 9 * 60,
        breakMinutes = 30,
        graceLateMinutes = 15,
        halfDayThresholdMinutes = 240,
        overtimeEnabled = true,
        overtimeThresholdMinutes = 30,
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
  fun `clock in and clock out persist fixed timestamps support multiple shifts per day and order newest first`() = runTest {
    val (profileId, shiftId, policyId) = seedProfileWithPolicyAndShift()

    // Shift #1: 09:00 -> 13:00 (240m raw <= 270m threshold -> 0 break deducted, 240m worked -> PRESENT)
    val in1 = epochMs("2026-05-18", 9, 0)
    val out1 = epochMs("2026-05-18", 13, 0)
    val open1 = attendanceRepo.clockInWithPolicy(profileId, shiftId, in1, istOffset).getOrThrow()
    assertEquals(1, open1.session.sessionSequence)
    assertEquals(policyId, open1.session.policyVersionId)
    assertEquals(AttendanceStatus.OPEN, open1.session.status)
    assertFalse(open1.session.isLate)

    val closed1 = attendanceRepo.clockOutWithPolicy(profileId, out1, istOffset).getOrThrow()
    assertEquals(in1, closed1.clockInEpochMs)
    assertEquals(out1, closed1.clockOutEpochMs)
    assertEquals(istOffset, closed1.clockInOffsetSeconds)
    assertEquals(istOffset, closed1.clockOutOffsetSeconds)
    assertEquals(240, closed1.workedMinutes)
    assertEquals(AttendanceStatus.PRESENT, closed1.status)

    // Shift #2 on same day: 14:00 -> 19:00 (300m raw > 270m -> 30m break deducted => 270m worked)
    val in2 = epochMs("2026-05-18", 14, 0)
    val out2 = epochMs("2026-05-18", 19, 0)
    val open2 = attendanceRepo.clockInWithPolicy(profileId, shiftId, in2, istOffset).getOrThrow()
    assertEquals(2, open2.session.sessionSequence)
    val closed2 = attendanceRepo.clockOutWithPolicy(profileId, out2, istOffset).getOrThrow()
    assertEquals(270, closed2.workedMinutes)

    // Shift on next day
    val in3 = epochMs("2026-05-19", 9, 5)
    val out3 = epochMs("2026-05-19", 18, 5)
    attendanceRepo.clockInWithPolicy(profileId, shiftId, in3, istOffset).getOrThrow()
    val closed3 = attendanceRepo.clockOutWithPolicy(profileId, out3, istOffset).getOrThrow()

    val history = attendanceRepo.observeAllForProfile(profileId).first()
    assertEquals(listOf(closed3.id, closed2.id, closed1.id), history.map { it.id })
  }

  @Test
  fun `rejects invalid duplicate clock in missing open clock out overlap and policy gap`() = runTest {
    val (profileId, shiftId, _) = seedProfileWithPolicyAndShift(
      effectiveFrom = "2026-05-10",
      effectiveTo = "2026-05-20"
    )

    // Clock-out without an open check-in fails
    assertTrue(attendanceRepo.clockOutWithPolicy(profileId, epochMs("2026-05-18", 18, 0), istOffset).isFailure)

    // Clock-in outside effective policy date range fails
    assertTrue(attendanceRepo.clockInWithPolicy(profileId, shiftId, epochMs("2026-05-25", 9, 0), istOffset).isFailure)

    // Valid Clock-In
    val inMs = epochMs("2026-05-18", 9, 0)
    val outcome = attendanceRepo.clockInWithPolicy(profileId, shiftId, inMs, istOffset).getOrThrow()

    // Duplicate Clock-In in same profile fails
    assertTrue(attendanceRepo.clockInWithPolicy(profileId, shiftId, epochMs("2026-05-18", 10, 0), istOffset).isFailure)

    // Clock-Out earlier than Clock-In fails
    assertTrue(attendanceRepo.clockOutWithPolicy(profileId, epochMs("2026-05-18", 8, 30), istOffset).isFailure)

    // Valid Clock-Out
    attendanceRepo.clockOutWithPolicy(profileId, epochMs("2026-05-18", 18, 0), istOffset).getOrThrow()

    // Closing already-closed session fails
    assertTrue(
      attendanceRepo.closeSession(
        sessionId = outcome.session.id,
        clockOutEpochMs = epochMs("2026-05-18", 18, 30),
        clockOutOffsetSeconds = istOffset,
        finalStatus = AttendanceStatus.PRESENT,
        workedMinutes = 510,
        overtimeMinutes = 0,
        updatedAtEpochMs = epochMs("2026-05-18", 18, 30)
      ).isFailure
    )

    // Clock-In overlapping completed session (09:00..18:00) fails
    assertTrue(attendanceRepo.clockInWithPolicy(profileId, shiftId, epochMs("2026-05-18", 15, 0), istOffset).isFailure)
  }

  @Test
  fun `allows simultaneous open session in another profile and returns non-blocking warning ids`() = runTest {
    val (profileA, shiftA, _) = seedProfileWithPolicyAndShift("Employer Alpha")
    val (profileB, shiftB, _) = seedProfileWithPolicyAndShift("Employer Beta")

    val openA = attendanceRepo.clockInWithPolicy(profileA, shiftA, epochMs("2026-05-18", 9, 0), istOffset).getOrThrow()
    assertTrue(openA.otherProfileOpenSessionIds.isEmpty())

    val openB = attendanceRepo.clockInWithPolicy(profileB, shiftB, epochMs("2026-05-18", 10, 0), istOffset).getOrThrow()
    assertEquals(listOf(openA.session.id), openB.otherProfileOpenSessionIds)
  }

  @Test
  fun `secondary add past session enforces audit reason future check overlap policy and locked cycle`() = runTest {
    val (profileId, shiftId, _) = seedProfileWithPolicyAndShift(
      effectiveFrom = "2026-05-01",
      effectiveTo = "2026-05-31"
    )
    val nowMs = epochMs("2026-05-20", 12, 0)

    // Blank audit reason rejected
    assertTrue(
      attendanceRepo.addPastSessionWithAudit(
        PastSessionRequest(
          workProfileId = profileId,
          shiftTemplateId = shiftId,
          clockInEpochMs = epochMs("2026-05-15", 9, 0),
          clockInOffsetSeconds = istOffset,
          clockOutEpochMs = epochMs("2026-05-15", 18, 0),
          clockOutOffsetSeconds = istOffset,
          auditReason = "   ",
          nowEpochMs = nowMs
        )
      ).isFailure
    )

    // Future end timestamp rejected
    assertTrue(
      attendanceRepo.addPastSessionWithAudit(
        PastSessionRequest(
          workProfileId = profileId,
          shiftTemplateId = shiftId,
          clockInEpochMs = epochMs("2026-05-20", 9, 0),
          clockInOffsetSeconds = istOffset,
          clockOutEpochMs = epochMs("2026-05-20", 18, 0),
          clockOutOffsetSeconds = istOffset,
          auditReason = "Future test",
          nowEpochMs = nowMs
        )
      ).isFailure
    )

    // Uncovered policy date rejected
    assertTrue(
      attendanceRepo.addPastSessionWithAudit(
        PastSessionRequest(
          workProfileId = profileId,
          shiftTemplateId = shiftId,
          clockInEpochMs = epochMs("2026-04-20", 9, 0),
          clockInOffsetSeconds = istOffset,
          clockOutEpochMs = epochMs("2026-04-20", 18, 0),
          clockOutOffsetSeconds = istOffset,
          auditReason = "Before policy",
          nowEpochMs = nowMs
        )
      ).isFailure
    )

    // Valid past session succeeds with atomic CREATE audit
    val saved = attendanceRepo.addPastSessionWithAudit(
      PastSessionRequest(
        workProfileId = profileId,
        shiftTemplateId = shiftId,
        clockInEpochMs = epochMs("2026-05-15", 9, 0),
        clockInOffsetSeconds = istOffset,
        clockOutEpochMs = epochMs("2026-05-15", 18, 0),
        clockOutOffsetSeconds = istOffset,
        auditReason = "Phone discharged before shift",
        nowEpochMs = nowMs
      )
    ).getOrThrow()

    assertEquals(510, saved.workedMinutes)
    val audits = auditRepo.observeForEntity(profileId, AuditEntityType.ATTENDANCE, saved.id).first()
    assertEquals(1, audits.size)
    assertEquals(AuditAction.CREATE, audits.first().action)
    assertEquals("Phone discharged before shift", audits.first().reason)

    // Overlapping past session rejected
    assertTrue(
      attendanceRepo.addPastSessionWithAudit(
        PastSessionRequest(
          workProfileId = profileId,
          shiftTemplateId = shiftId,
          clockInEpochMs = epochMs("2026-05-15", 17, 0),
          clockInOffsetSeconds = istOffset,
          clockOutEpochMs = epochMs("2026-05-15", 20, 0),
          clockOutOffsetSeconds = istOffset,
          auditReason = "Overlap attempt",
          nowEpochMs = nowMs
        )
      ).isFailure
    )

    // Finalized salary cycle blocks adding past session inside that cycle
    val lockedCycleId = salaryRepo.upsertDraftCycle(
      SalaryRecord(
        workProfileId = profileId,
        cycleStartDate = LocalDate.parse("2026-05-01"),
        cycleEndDate = LocalDate.parse("2026-05-10"),
        cycleDisplayLabel = "May 2026 Lock",
        cycleYearMonth = "2026-05",
        status = SalaryStatus.FINALIZED,
        finalizedAtEpochMs = nowMs,
        updatedAtEpochMs = nowMs
      )
    ).getOrThrow()
    assertTrue(lockedCycleId > 0L)

    assertTrue(
      attendanceRepo.addPastSessionWithAudit(
        PastSessionRequest(
          workProfileId = profileId,
          shiftTemplateId = shiftId,
          clockInEpochMs = epochMs("2026-05-05", 9, 0),
          clockInOffsetSeconds = istOffset,
          clockOutEpochMs = epochMs("2026-05-05", 18, 0),
          clockOutOffsetSeconds = istOffset,
          auditReason = "Inside locked cycle",
          nowEpochMs = nowMs
        )
      ).isFailure
    )
  }

  @Test
  fun `correction preserves original values in audit log enforces reason lock and supports override`() = runTest {
    val (profileId, shiftId, policyId) = seedProfileWithPolicyAndShift()

    val origIn = epochMs("2026-05-18", 9, 0)
    val origOut = epochMs("2026-05-18", 17, 30)
    attendanceRepo.clockInWithPolicy(profileId, shiftId, origIn, istOffset).getOrThrow()
    val closed = attendanceRepo.clockOutWithPolicy(profileId, origOut, istOffset).getOrThrow()
    assertEquals(480, closed.workedMinutes) // 510 raw - 30 break
    assertFalse(closed.isCorrected)

    // Blank reason fails and leaves record untouched
    val failed = attendanceRepo.correctSessionWithAudit(
      AttendanceCorrectionRequest(
        sessionId = closed.id,
        shiftTemplateId = shiftId,
        clockInEpochMs = origIn,
        clockInOffsetSeconds = istOffset,
        clockOutEpochMs = epochMs("2026-05-18", 18, 30),
        clockOutOffsetSeconds = istOffset,
        canteenUsedCount = 1,
        notes = null,
        auditReason = "  ",
        nowEpochMs = epochMs("2026-05-19", 10, 0)
      )
    )
    assertTrue(failed.isFailure)
    assertEquals(origOut, attendanceRepo.getById(closed.id)?.clockOutEpochMs)

    // Explicit audited correction with worked-minutes override
    val correctionTime = epochMs("2026-05-19", 10, 15)
    val newOut = epochMs("2026-05-18", 19, 0)
    val corrected = attendanceRepo.correctSessionWithAudit(
      AttendanceCorrectionRequest(
        sessionId = closed.id,
        shiftTemplateId = shiftId,
        clockInEpochMs = origIn,
        clockInOffsetSeconds = istOffset,
        clockOutEpochMs = newOut,
        clockOutOffsetSeconds = istOffset,
        overrideWorkedMinutes = 600, // worked through break
        overrideOvertimeMinutes = 90,
        canteenUsedCount = 1,
        notes = "Approved working lunch",
        auditReason = "Supervisor approved no-break overtime",
        nowEpochMs = correctionTime
      )
    ).getOrThrow()

    assertTrue(corrected.isCorrected)
    assertEquals(600, corrected.workedMinutes)
    assertEquals(90, corrected.overtimeMinutes)
    assertTrue(corrected.overtimeOverridden)
    assertEquals(policyId, corrected.policyVersionId)

    // Verify audit log preserves exact original values + correction time + reason
    val audits = auditRepo.observeForEntity(profileId, AuditEntityType.ATTENDANCE, closed.id).first()
    val correctEntry = audits.first { it.action == AuditAction.CORRECT }
    assertEquals(correctionTime, correctEntry.createdAtEpochMs)
    assertEquals("Supervisor approved no-break overtime", correctEntry.reason)

    val root = JSONObject(correctEntry.fieldChangesJson)
    val before = root.getJSONObject("before")
    val after = root.getJSONObject("after")
    assertEquals(origOut, before.getLong("clockOutEpochMs"))
    assertEquals(480, before.getInt("workedMinutes"))
    assertEquals(newOut, after.getLong("clockOutEpochMs"))
    assertEquals(600, after.getInt("workedMinutes"))

    // Now lock the cycle as RECONCILED -> further correction must be rejected
    salaryRepo.upsertDraftCycle(
      SalaryRecord(
        workProfileId = profileId,
        cycleStartDate = LocalDate.parse("2026-05-01"),
        cycleEndDate = LocalDate.parse("2026-05-31"),
        cycleDisplayLabel = "May 2026",
        cycleYearMonth = "2026-05",
        status = SalaryStatus.RECONCILED,
        finalizedAtEpochMs = correctionTime,
        updatedAtEpochMs = correctionTime
      )
    ).getOrThrow()

    val lockedAttempt = attendanceRepo.correctSessionWithAudit(
      AttendanceCorrectionRequest(
        sessionId = closed.id,
        shiftTemplateId = shiftId,
        clockInEpochMs = origIn,
        clockInOffsetSeconds = istOffset,
        clockOutEpochMs = epochMs("2026-05-18", 19, 30),
        clockOutOffsetSeconds = istOffset,
        canteenUsedCount = 1,
        notes = "Should fail",
        auditReason = "Trying after reconcile",
        nowEpochMs = correctionTime + 60_000L
      )
    )
    assertTrue(lockedAttempt.isFailure)
    assertEquals(newOut, attendanceRepo.getById(closed.id)?.clockOutEpochMs)
  }

  @Test
  fun `adding later policy version does not silently rewrite historical or open attendance records`() = runTest {
    val (profileId, shiftId, policyV1Id) = seedProfileWithPolicyAndShift(effectiveFrom = "2026-01-01")

    // Historical closed session on May 10 under Policy v1
    attendanceRepo.clockInWithPolicy(profileId, shiftId, epochMs("2026-05-10", 9, 0), istOffset).getOrThrow()
    val hist = attendanceRepo.clockOutWithPolicy(profileId, epochMs("2026-05-10", 18, 0), istOffset).getOrThrow()

    // Open session on May 18 under Policy v1
    val openBefore = attendanceRepo.clockInWithPolicy(profileId, shiftId, epochMs("2026-05-18", 9, 0), istOffset).getOrThrow()
    assertEquals(policyV1Id, openBefore.session.policyVersionId)

    // Add Policy v2 effective 2026-05-15 with default KEEP_EXISTING_AS_LOGGED
    val v2Outcome = profileRepo.savePolicyVersionWithSafeguards(
      candidate = PolicyVersion(
        workProfileId = profileId,
        versionNumber = 2,
        effectiveFrom = LocalDate.parse("2026-05-15"),
        defaultShiftTemplateId = shiftId,
        createdAtEpochMs = epochMs("2026-05-18", 12, 0)
      ),
      autoClosePriorOpenEnded = true,
      backdatedAction = BackdatedPolicyAction.KEEP_EXISTING_AS_LOGGED,
      auditReason = "Mid-month revision",
      nowEpochMs = epochMs("2026-05-18", 12, 0)
    ).getOrThrow()

    // Historical session still anchored to v1
    assertEquals(policyV1Id, attendanceRepo.getById(hist.id)?.policyVersionId)
    // Already-open session stays anchored to v1 when clocked out
    val closedOpen = attendanceRepo.clockOutWithPolicy(profileId, epochMs("2026-05-18", 18, 0), istOffset).getOrThrow()
    assertEquals(policyV1Id, closedOpen.policyVersionId)

    // New check-in on May 19 uses Policy v2 automatically
    val nextOpen = attendanceRepo.clockInWithPolicy(profileId, shiftId, epochMs("2026-05-19", 9, 0), istOffset).getOrThrow()
    assertEquals(v2Outcome.policyId, nextOpen.session.policyVersionId)
    assertEquals(2, nextOpen.policyVersionNumber)
  }

  @Test
  fun `open attendance session survives ViewModel recreation and app restart without loss`() = runBlocking {
    val (profileId, shiftId, _) = seedProfileWithPolicyAndShift("Restart Safe Ltd")
    val prefs = UserPreferencesDataStore(context)
    prefs.setActiveWorkProfileId(profileId)

    var fakeNow = epochMs("2026-05-18", 9, 0)
    val clock = object : ClockProvider {
      override fun nowEpochMs(): Long = fakeNow
      override fun deviceZoneId(): ZoneId = zone
    }

    // First ViewModel instance clocks in (attach collector since uiState uses WhileSubscribed)
    val vm1 = AttendanceViewModel(profileRepo, attendanceRepo, salaryRepo, auditRepo, prefs, clock)
    val collect1 = launch { vm1.uiState.collect {} }
    try {
      waitUntil { vm1.uiState.value.selectedProfile?.id == profileId }
      vm1.clockIn(shiftId)
      waitUntil { vm1.uiState.value.openSessionForSelectedProfile != null }
      val openedId = vm1.uiState.value.openSessionForSelectedProfile!!.id
      collect1.cancel()

      // Simulate process/Activity recreation with a brand-new ViewModel reading persisted Room + DataStore
      fakeNow = epochMs("2026-05-18", 18, 0)
      val vm2 = AttendanceViewModel(profileRepo, attendanceRepo, salaryRepo, auditRepo, prefs, clock)
      val collect2 = launch { vm2.uiState.collect {} }
      try {
        waitUntil { vm2.uiState.value.openSessionForSelectedProfile?.id == openedId }

        assertNotNull(vm2.uiState.value.openSessionForSelectedProfile)
        assertEquals(epochMs("2026-05-18", 9, 0), vm2.uiState.value.openSessionForSelectedProfile!!.clockInEpochMs)

        // Second ViewModel instance clocks out cleanly
        vm2.clockOut()
        waitUntil { vm2.uiState.value.openSessionForSelectedProfile == null }
        assertNull(vm2.uiState.value.openSessionForSelectedProfile)
        val closed = attendanceRepo.getById(openedId)!!
        assertEquals(AttendanceStatus.PRESENT, closed.status)
        assertEquals(510, closed.workedMinutes)
      } finally {
        collect2.cancel()
      }
    } finally {
      collect1.cancel()
    }
  }

  private suspend fun waitUntil(predicate: () -> Boolean) {
    repeat(60) {
      Shadows.shadowOf(Looper.getMainLooper()).idle()
      if (predicate()) return
      delay(25)
    }
    Shadows.shadowOf(Looper.getMainLooper()).idle()
  }
}

package com.example.data

import android.content.Context
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.time.ClockProvider
import com.example.data.local.db.WorkTrackDatabase
import com.example.data.local.prefs.UserPreferencesDataStore
import com.example.data.repository.AttendanceRepository
import com.example.data.repository.AuditRepository
import com.example.data.repository.OpenSessionResult
import com.example.data.repository.SalaryRepository
import com.example.data.repository.WorkProfileRepository
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.AuditAction
import com.example.domain.model.EpfWageBasis
import com.example.domain.model.PolicyVersion
import com.example.domain.model.SalaryRecord
import com.example.domain.model.SalaryStatus
import com.example.domain.model.ShiftTemplate
import com.example.domain.model.WorkProfile
import com.example.domain.policy.BackdatedPolicyAction
import com.example.ui.profiles.ProfilesViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.robolectric.Shadows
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase2IntegrityTest {

  private lateinit var db: WorkTrackDatabase
  private lateinit var profileRepo: WorkProfileRepository
  private lateinit var attendanceRepo: AttendanceRepository
  private lateinit var salaryRepo: SalaryRepository
  private lateinit var auditRepo: AuditRepository

  private val baseEpochMs = Instant.parse("2026-05-20T06:00:00Z").toEpochMilli()

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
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

  private fun sampleProfile(
    name: String = "Acme Logistics",
    timeZoneId: String = "Asia/Kolkata",
    joinDate: String = "2026-01-01",
    exitDate: String? = null,
    isActive: Boolean = true
  ) = WorkProfile(
    employerName = name,
    timeZoneId = timeZoneId,
    joinDate = LocalDate.parse(joinDate),
    exitDate = exitDate?.let(LocalDate::parse),
    isActive = isActive,
    createdAtEpochMs = baseEpochMs,
    updatedAtEpochMs = baseEpochMs
  )

  @Test
  fun `rejects blank duplicate invalid timezone and inverted dates leaving DB unchanged`() = runTest {
    val firstId = profileRepo.createProfileWithAudit(sampleProfile("Northwind Co"), "Initial setup").getOrThrow()

    // Blank name rejected
    assertTrue(profileRepo.createProfileWithAudit(sampleProfile("   "), "Try blank").isFailure)
    // Case-insensitive duplicate rejected
    assertTrue(profileRepo.createProfileWithAudit(sampleProfile("  northwind co  "), "Try dup").isFailure)
    // Invalid IANA timezone rejected
    assertTrue(profileRepo.createProfileWithAudit(sampleProfile("Beta", timeZoneId = "Mars/Olympus"), "Bad tz").isFailure)
    // Exit before join rejected
    assertTrue(
      profileRepo.createProfileWithAudit(
        sampleProfile("Gamma", joinDate = "2026-05-01", exitDate = "2026-04-01"),
        "Bad dates"
      ).isFailure
    )

    // Verify DB only has 1 profile and 1 audit entry (zero partial/orphan rows)
    assertEquals(1, profileRepo.observeAllProfiles().first().size)
    assertEquals(1, auditRepo.observeForProfile(firstId).first().size)
  }

  @Test
  fun `blocks archiving profile with open attendance session and preserves employment status on archive`() = runTest {
    val profileId = profileRepo.createProfileWithAudit(
      sampleProfile("Open Shift Co", isActive = true),
      "Create profile"
    ).getOrThrow()
    val policyId = profileRepo.savePolicyVersionWithSafeguards(
      candidate = PolicyVersion(
        workProfileId = profileId,
        versionNumber = 1,
        effectiveFrom = LocalDate.parse("2026-01-01"),
        createdAtEpochMs = baseEpochMs
      ),
      autoClosePriorOpenEnded = false,
      auditReason = "Initial policy",
      nowEpochMs = baseEpochMs
    ).getOrThrow().policyId

    val open = attendanceRepo.startOpenSession(
      AttendanceRecord(
        workProfileId = profileId,
        policyVersionId = policyId,
        workDate = LocalDate.parse("2026-05-20"),
        profileTimeZoneId = "Asia/Kolkata",
        status = AttendanceStatus.OPEN,
        clockInEpochMs = baseEpochMs,
        clockInOffsetSeconds = 19_800,
        createdAtEpochMs = baseEpochMs,
        updatedAtEpochMs = baseEpochMs
      )
    ) as OpenSessionResult.Created

    // Archiving while session is OPEN must fail and leave DB unchanged
    val blockedArchive = profileRepo.setProfileArchived(profileId, archived = true, reason = "Try archive", updatedAtEpochMs = baseEpochMs + 1000L)
    assertTrue(blockedArchive.isFailure)
    assertFalse(profileRepo.getProfileById(profileId)!!.isArchived)

    // Close the session, then archive succeeds while preserving isActive (employment status)
    attendanceRepo.closeSession(
      sessionId = open.sessionId,
      clockOutEpochMs = baseEpochMs + 3_600_000L,
      clockOutOffsetSeconds = 19_800,
      finalStatus = AttendanceStatus.PRESENT,
      workedMinutes = 60,
      overtimeMinutes = 0,
      updatedAtEpochMs = baseEpochMs + 3_600_000L
    ).getOrThrow()

    assertTrue(
      profileRepo.setProfileArchived(profileId, archived = true, reason = "Switched role", updatedAtEpochMs = baseEpochMs + 4_000_000L).isSuccess
    )
    val archivedProfile = profileRepo.getProfileById(profileId)!!
    assertTrue(archivedProfile.isArchived)
    assertTrue("Archiving must not mutate employment status isActive", archivedProfile.isActive)

    // Unarchive restores cleanly
    assertTrue(
      profileRepo.setProfileArchived(profileId, archived = false, reason = "Re-opened profile", updatedAtEpochMs = baseEpochMs + 5_000_000L).isSuccess
    )
    assertFalse(profileRepo.getProfileById(profileId)!!.isArchived)

    val auditActions = auditRepo.observeForProfile(profileId).first().map { it.action }
    assertTrue(auditActions.contains(AuditAction.ARCHIVE))
    assertTrue(auditActions.contains(AuditAction.RESTORE))
  }

  @Test
  fun `resolves selected profile across zero one and multiple profiles independently of employment status`() {
    assertNull(ProfilesViewModel.resolveSelectedProfile(emptyList(), null))

    val pastEmployer = sampleProfile("Past Employer", isActive = false).copy(id = 1L, isArchived = false)
    val currentEmployer = sampleProfile("Current Employer", isActive = true).copy(id = 2L, isArchived = false)
    val archivedEmployer = sampleProfile("Archived Employer", isActive = true).copy(id = 3L, isArchived = true)

    // Selected preference respected even for a Past Employer (isActive = false)
    assertEquals(1L, ProfilesViewModel.resolveSelectedProfile(listOf(pastEmployer, currentEmployer), preferredProfileId = 1L)?.id)
    // Archived preferred ID falls back to first non-archived profile
    assertEquals(1L, ProfilesViewModel.resolveSelectedProfile(listOf(pastEmployer, archivedEmployer), preferredProfileId = 3L)?.id)
    // Zero non-archived profiles returns null
    assertNull(ProfilesViewModel.resolveSelectedProfile(listOf(archivedEmployer), preferredProfileId = 3L))
  }

  @Test
  fun `manages shift template defaults overnight templates and archiving atomically`() = runTest {
    val profileId = profileRepo.createProfileWithAudit(sampleProfile("Shift Corp"), "Init").getOrThrow()

    val shift1Id = profileRepo.saveShiftTemplateWithAudit(
      ShiftTemplate(
        workProfileId = profileId,
        name = "General",
        startMinutesFromMidnight = 9 * 60,
        durationMinutes = 540,
        breakMinutes = 60,
        graceLateMinutes = 15,
        halfDayThresholdMinutes = 240,
        overtimeEnabled = true,
        overtimeThresholdMinutes = 30,
        overtimeMultiplierBps = 15_000,
        isDefault = true,
        createdAtEpochMs = baseEpochMs,
        updatedAtEpochMs = baseEpochMs
      ),
      reason = "Create default shift"
    ).getOrThrow()

    val nightShiftId = profileRepo.saveShiftTemplateWithAudit(
      ShiftTemplate(
        workProfileId = profileId,
        name = "Night",
        startMinutesFromMidnight = 22 * 60,
        durationMinutes = 510,
        breakMinutes = 30,
        graceLateMinutes = 10,
        halfDayThresholdMinutes = 240,
        overtimeEnabled = true,
        overtimeThresholdMinutes = 30,
        overtimeMultiplierBps = 20_000,
        isDefault = true,
        createdAtEpochMs = baseEpochMs + 1000L,
        updatedAtEpochMs = baseEpochMs + 1000L
      ),
      reason = "Promote Night to default"
    ).getOrThrow()

    // Duplicate active shift name rejected
    assertTrue(
      profileRepo.saveShiftTemplateWithAudit(
        ShiftTemplate(
          workProfileId = profileId,
          name = "  night  ",
          startMinutesFromMidnight = 21 * 60,
          durationMinutes = 480,
          createdAtEpochMs = baseEpochMs + 2000L,
          updatedAtEpochMs = baseEpochMs + 2000L
        ),
        reason = "Duplicate"
      ).isFailure
    )

    val shifts = profileRepo.observeAllShiftTemplates(profileId).first()
    assertFalse(shifts.first { it.id == shift1Id }.isDefault)
    assertTrue(shifts.first { it.id == nightShiftId }.isDefault)

    // Archiving default shift clears isDefault cleanly
    profileRepo.setShiftTemplateArchived(nightShiftId, archived = true, reason = "Night shift ended", updatedAtEpochMs = baseEpochMs + 3000L).getOrThrow()
    val afterArchive = profileRepo.observeAllShiftTemplates(profileId).first().first { it.id == nightShiftId }
    assertTrue(afterArchive.isArchived)
    assertFalse(afterArchive.isDefault)
  }

  @Test
  fun `auto-closes prior policy atomically and rolls back completely on failed save`() = runTest {
    val profileId = profileRepo.createProfileWithAudit(sampleProfile("Policy Corp"), "Init").getOrThrow()
    val otherProfileId = profileRepo.createProfileWithAudit(sampleProfile("Other Corp"), "Init other").getOrThrow()
    val otherShiftId = profileRepo.saveShiftTemplateWithAudit(
      ShiftTemplate(
        workProfileId = otherProfileId,
        name = "Other Shift",
        startMinutesFromMidnight = 9 * 60,
        durationMinutes = 480,
        createdAtEpochMs = baseEpochMs,
        updatedAtEpochMs = baseEpochMs
      ),
      reason = "Other profile shift"
    ).getOrThrow()

    val v1Id = profileRepo.savePolicyVersionWithSafeguards(
      candidate = PolicyVersion(
        workProfileId = profileId,
        versionNumber = 1,
        effectiveFrom = LocalDate.parse("2026-01-01"),
        effectiveTo = null,
        createdAtEpochMs = baseEpochMs
      ),
      autoClosePriorOpenEnded = false,
      auditReason = "Initial v1",
      nowEpochMs = baseEpochMs
    ).getOrThrow().policyId

    // Failed save with cross-profile defaultShiftTemplateId MUST roll back completely (v1 stays open-ended!)
    val badSave = profileRepo.savePolicyVersionWithSafeguards(
      candidate = PolicyVersion(
        workProfileId = profileId,
        versionNumber = 0,
        effectiveFrom = LocalDate.parse("2026-04-01"),
        defaultShiftTemplateId = otherShiftId,
        createdAtEpochMs = baseEpochMs + 1000L
      ),
      autoClosePriorOpenEnded = true,
      auditReason = "Invalid cross-profile shift",
      nowEpochMs = baseEpochMs + 1000L
    )
    assertTrue(badSave.isFailure)
    assertNull(profileRepo.observePolicyVersions(profileId).first().first { it.id == v1Id }.effectiveTo)

    // Failed save with blank audit reason MUST roll back completely
    val blankReason = profileRepo.savePolicyVersionWithSafeguards(
      candidate = PolicyVersion(
        workProfileId = profileId,
        versionNumber = 0,
        effectiveFrom = LocalDate.parse("2026-04-01"),
        createdAtEpochMs = baseEpochMs + 1000L
      ),
      autoClosePriorOpenEnded = true,
      auditReason = "   ",
      nowEpochMs = baseEpochMs + 1000L
    )
    assertTrue(blankReason.isFailure)
    assertEquals(1, profileRepo.observePolicyVersions(profileId).first().size)

    // Valid auto-close save succeeds atomically
    val v2Outcome = profileRepo.savePolicyVersionWithSafeguards(
      candidate = PolicyVersion(
        workProfileId = profileId,
        versionNumber = 0,
        effectiveFrom = LocalDate.parse("2026-04-01"),
        basicPaise = 3_000_000L,
        createdAtEpochMs = baseEpochMs + 2000L
      ),
      autoClosePriorOpenEnded = true,
      auditReason = "Annual increment effective April 1",
      nowEpochMs = baseEpochMs + 2000L
    ).getOrThrow()

    assertEquals(2, v2Outcome.versionNumber)
    assertEquals(v1Id, v2Outcome.autoClosedPriorPolicyId)
    val policies = profileRepo.observePolicyVersions(profileId).first()
    assertEquals(LocalDate.parse("2026-03-31"), policies.first { it.id == v1Id }.effectiveTo)
  }

  @Test
  fun `enforces backdated policy safeguards preserving timestamps and locking finalized salary snapshots`() = runTest {
    val profileId = profileRepo.createProfileWithAudit(sampleProfile("Safeguard Ltd"), "Init").getOrThrow()
    val v1Id = profileRepo.savePolicyVersionWithSafeguards(
      candidate = PolicyVersion(
        workProfileId = profileId,
        versionNumber = 1,
        effectiveFrom = LocalDate.parse("2026-01-01"),
        effectiveTo = null,
        basicPaise = 2_000_000L,
        createdAtEpochMs = baseEpochMs
      ),
      autoClosePriorOpenEnded = false,
      auditReason = "Initial v1",
      nowEpochMs = baseEpochMs
    ).getOrThrow().policyId

    // Seed FINALIZED salary cycle (Mar 26..Apr 25) and DRAFT cycle (Apr 26..May 25)
    val finalizedSnapshotJson = """{"locked":true,"netPaise":2000000}"""
    salaryRepo.upsertDraftCycle(
      SalaryRecord(
        workProfileId = profileId,
        cycleStartDate = LocalDate.parse("2026-03-26"),
        cycleEndDate = LocalDate.parse("2026-04-25"),
        cycleDisplayLabel = "Mar 26 – Apr 25",
        cycleYearMonth = "2026-04",
        policyVersionIdsUsedJson = "[$v1Id]",
        estimatedNetPaise = 2_000_000L,
        status = SalaryStatus.FINALIZED,
        breakdownSnapshotJson = finalizedSnapshotJson,
        finalizedAtEpochMs = baseEpochMs,
        updatedAtEpochMs = baseEpochMs
      )
    ).getOrThrow()

    salaryRepo.upsertDraftCycle(
      SalaryRecord(
        workProfileId = profileId,
        cycleStartDate = LocalDate.parse("2026-04-26"),
        cycleEndDate = LocalDate.parse("2026-05-25"),
        cycleDisplayLabel = "Apr 26 – May 25",
        cycleYearMonth = "2026-05",
        policyVersionIdsUsedJson = "[$v1Id]",
        estimatedNetPaise = 2_000_000L,
        status = SalaryStatus.DRAFT_ESTIMATE,
        updatedAtEpochMs = baseEpochMs
      )
    ).getOrThrow()

    // Session inside FINALIZED cycle (Apr 15) -> must stay locked
    val lockedInMs = Instant.parse("2026-04-15T03:30:00Z").toEpochMilli()
    val lockedOutMs = Instant.parse("2026-04-15T12:30:00Z").toEpochMilli()
    val lockedSessionId = (attendanceRepo.startOpenSession(
      AttendanceRecord(
        workProfileId = profileId,
        policyVersionId = v1Id,
        workDate = LocalDate.parse("2026-04-15"),
        profileTimeZoneId = "Asia/Kolkata",
        status = AttendanceStatus.OPEN,
        clockInEpochMs = lockedInMs,
        clockInOffsetSeconds = 19_800,
        createdAtEpochMs = lockedInMs,
        updatedAtEpochMs = lockedInMs
      )
    ) as OpenSessionResult.Created).sessionId
    attendanceRepo.closeSession(lockedSessionId, lockedOutMs, 19_800, AttendanceStatus.PRESENT, 540, 0, lockedOutMs).getOrThrow()

    // Unfinalized session inside DRAFT cycle (May 05) -> eligible for explicit re-link
    val draftInMs = Instant.parse("2026-05-05T03:45:00Z").toEpochMilli()
    val draftOutMs = Instant.parse("2026-05-05T13:00:00Z").toEpochMilli()
    val draftSessionId = (attendanceRepo.startOpenSession(
      AttendanceRecord(
        workProfileId = profileId,
        policyVersionId = v1Id,
        workDate = LocalDate.parse("2026-05-05"),
        profileTimeZoneId = "Asia/Kolkata",
        status = AttendanceStatus.OPEN,
        clockInEpochMs = draftInMs,
        clockInOffsetSeconds = 19_800,
        createdAtEpochMs = draftInMs,
        updatedAtEpochMs = draftInMs
      )
    ) as OpenSessionResult.Created).sessionId
    attendanceRepo.closeSession(draftSessionId, draftOutMs, 19_800, AttendanceStatus.PRESENT, 555, 15, draftOutMs).getOrThrow()

    // Backdated v2 effective 2026-04-10 with explicit RELINK_UNFINALIZED_ATTENDANCE
    val v2Outcome = profileRepo.savePolicyVersionWithSafeguards(
      candidate = PolicyVersion(
        workProfileId = profileId,
        versionNumber = 0,
        effectiveFrom = LocalDate.parse("2026-04-10"),
        basicPaise = 2_500_000L,
        createdAtEpochMs = baseEpochMs + 5000L
      ),
      autoClosePriorOpenEnded = true,
      backdatedAction = BackdatedPolicyAction.RELINK_UNFINALIZED_ATTENDANCE,
      auditReason = "Backdated increment approved by HR",
      nowEpochMs = baseEpochMs + 5000L
    ).getOrThrow()

    assertEquals(1, v2Outcome.relinkedAttendanceCount)
    assertEquals(1, v2Outcome.lockedAttendanceCount)
    assertEquals(1, v2Outcome.affectedDraftSalaryCount)
    assertEquals(1, v2Outcome.lockedFinalizedSalaryCount)

    // Locked session in FINALIZED cycle MUST still point to v1Id
    val lockedAfter = db.attendanceDao().getById(lockedSessionId)!!
    assertEquals(v1Id, lockedAfter.policyVersionId)

    // Eligible unfinalized session MUST point to v2Outcome.policyId AND preserve fixed punch timestamps!
    val draftAfter = db.attendanceDao().getById(draftSessionId)!!
    assertEquals(v2Outcome.policyId, draftAfter.policyVersionId)
    assertEquals(draftInMs, draftAfter.clockInEpochMs)
    assertEquals(draftOutMs, draftAfter.clockOutEpochMs)
    assertEquals(19_800, draftAfter.clockInOffsetSeconds)
    assertEquals("2026-05-05", draftAfter.workDate)

    // FINALIZED salary snapshot MUST be completely untouched
    val finalizedAfter = salaryRepo.getByCycleDates(
      profileId,
      LocalDate.parse("2026-03-26"),
      LocalDate.parse("2026-04-25")
    )!!
    assertEquals(SalaryStatus.FINALIZED, finalizedAfter.status)
    assertEquals(finalizedSnapshotJson, finalizedAfter.breakdownSnapshotJson)
    assertEquals("[$v1Id]", finalizedAfter.policyVersionIdsUsedJson)

    // Audit entry recorded atomically with BACKDATE_POLICY_APPLY and exact reason
    val latestAudit = auditRepo.observeForProfile(profileId).first().first()
    assertEquals(AuditAction.BACKDATE_POLICY_APPLY, latestAudit.action)
    assertEquals("Backdated increment approved by HR", latestAudit.reason)
    assertTrue(latestAudit.fieldChangesJson.contains("RELINK_UNFINALIZED_ATTENDANCE"))
  }

  @Test
  fun `backdated policy with default KEEP_EXISTING_AS_LOGGED preserves links and protects RECONCILED snapshots`() = runTest {
    val profileId = profileRepo.createProfileWithAudit(sampleProfile("Keep Default Co"), "Init").getOrThrow()
    val v1Id = profileRepo.savePolicyVersionWithSafeguards(
      candidate = PolicyVersion(
        workProfileId = profileId,
        versionNumber = 1,
        effectiveFrom = LocalDate.parse("2026-01-01"),
        effectiveTo = null,
        createdAtEpochMs = baseEpochMs
      ),
      autoClosePriorOpenEnded = false,
      auditReason = "Initial v1",
      nowEpochMs = baseEpochMs
    ).getOrThrow().policyId

    val reconciledJson = """{"reconciled":true,"actualNetPaise":2500000}"""
    salaryRepo.upsertDraftCycle(
      SalaryRecord(
        workProfileId = profileId,
        cycleStartDate = LocalDate.parse("2026-03-01"),
        cycleEndDate = LocalDate.parse("2026-03-31"),
        cycleDisplayLabel = "Mar 2026",
        cycleYearMonth = "2026-03",
        policyVersionIdsUsedJson = "[$v1Id]",
        estimatedNetPaise = 2_500_000L,
        actualCreditedPaise = 2_500_000L,
        status = SalaryStatus.RECONCILED,
        breakdownSnapshotJson = reconciledJson,
        finalizedAtEpochMs = baseEpochMs,
        updatedAtEpochMs = baseEpochMs
      )
    ).getOrThrow()

    val punchIn = Instant.parse("2026-04-15T03:30:00Z").toEpochMilli()
    val sessionId = (attendanceRepo.startOpenSession(
      AttendanceRecord(
        workProfileId = profileId,
        policyVersionId = v1Id,
        workDate = LocalDate.parse("2026-04-15"),
        profileTimeZoneId = "Asia/Kolkata",
        status = AttendanceStatus.OPEN,
        clockInEpochMs = punchIn,
        clockInOffsetSeconds = 19_800,
        createdAtEpochMs = punchIn,
        updatedAtEpochMs = punchIn
      )
    ) as OpenSessionResult.Created).sessionId

    val outcome = profileRepo.savePolicyVersionWithSafeguards(
      candidate = PolicyVersion(
        workProfileId = profileId,
        versionNumber = 0,
        effectiveFrom = LocalDate.parse("2026-03-15"),
        basicPaise = 2_800_000L,
        createdAtEpochMs = baseEpochMs + 1000L
      ),
      autoClosePriorOpenEnded = true,
      backdatedAction = BackdatedPolicyAction.KEEP_EXISTING_AS_LOGGED,
      auditReason = "Record policy change without altering past logs",
      nowEpochMs = baseEpochMs + 1000L
    ).getOrThrow()

    assertEquals(0, outcome.relinkedAttendanceCount)
    assertEquals(1, outcome.lockedFinalizedSalaryCount)
    assertEquals(v1Id, db.attendanceDao().getById(sessionId)!!.policyVersionId)

    val reconciledAfter = salaryRepo.getByCycleDates(
      profileId,
      LocalDate.parse("2026-03-01"),
      LocalDate.parse("2026-03-31")
    )!!
    assertEquals(SalaryStatus.RECONCILED, reconciledAfter.status)
    assertEquals(reconciledJson, reconciledAfter.breakdownSnapshotJson)

    val audit = auditRepo.observeForProfile(profileId).first().first()
    assertEquals(AuditAction.CREATE, audit.action)
    assertTrue(audit.fieldChangesJson.contains("KEEP_EXISTING_AS_LOGGED"))
  }

  @Test
  fun `rejects cross-profile shift edit missing shift id and invalid custom EPF wage without mutating DB`() = runTest {
    val p1 = profileRepo.createProfileWithAudit(sampleProfile("Profile One"), "Init 1").getOrThrow()
    val p2 = profileRepo.createProfileWithAudit(sampleProfile("Profile Two"), "Init 2").getOrThrow()

    val shift1Id = profileRepo.saveShiftTemplateWithAudit(
      ShiftTemplate(
        workProfileId = p1,
        name = "Morning",
        startMinutesFromMidnight = 8 * 60,
        durationMinutes = 480,
        isDefault = true,
        createdAtEpochMs = baseEpochMs,
        updatedAtEpochMs = baseEpochMs
      ),
      reason = "Create shift"
    ).getOrThrow()

    // Attempt to move shift1 into p2 must fail
    val moveAttempt = profileRepo.saveShiftTemplateWithAudit(
      ShiftTemplate(
        id = shift1Id,
        workProfileId = p2,
        name = "Morning Hijack",
        startMinutesFromMidnight = 8 * 60,
        durationMinutes = 480,
        createdAtEpochMs = baseEpochMs,
        updatedAtEpochMs = baseEpochMs + 1000L
      ),
      reason = "Invalid cross-profile move"
    )
    assertTrue(moveAttempt.isFailure)
    assertEquals("Morning", profileRepo.observeAllShiftTemplates(p1).first().single().name)
    assertTrue(profileRepo.observeAllShiftTemplates(p2).first().isEmpty())

    // Editing nonexistent shift id must fail
    val missingEdit = profileRepo.saveShiftTemplateWithAudit(
      ShiftTemplate(
        id = 9999L,
        workProfileId = p1,
        name = "Ghost",
        startMinutesFromMidnight = 8 * 60,
        durationMinutes = 480,
        createdAtEpochMs = baseEpochMs,
        updatedAtEpochMs = baseEpochMs + 1000L
      ),
      reason = "Missing ID"
    )
    assertTrue(missingEdit.isFailure)

    // Invalid custom fixed EPF wage (0 or null) must fail both preview and save
    val invalidEpfPolicy = PolicyVersion(
      workProfileId = p1,
      versionNumber = 1,
      effectiveFrom = LocalDate.parse("2026-01-01"),
      epfEnabled = true,
      epfWageBasis = EpfWageBasis.CUSTOM_FIXED_WAGE,
      epfCustomWagePaise = null,
      createdAtEpochMs = baseEpochMs
    )
    assertTrue(profileRepo.previewPolicySave(invalidEpfPolicy, false, baseEpochMs).isFailure)
    assertTrue(
      profileRepo.savePolicyVersionWithSafeguards(
        candidate = invalidEpfPolicy,
        autoClosePriorOpenEnded = false,
        auditReason = "Invalid EPF",
        nowEpochMs = baseEpochMs
      ).isFailure
    )
    assertTrue(profileRepo.observePolicyVersions(p1).first().isEmpty())
  }

  @Test
  fun `ProfilesViewModel switches selection deterministically across two one and zero non-archived profiles`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = UserPreferencesDataStore(context)
    val fixedClock = object : ClockProvider {
      override fun nowEpochMs(): Long = baseEpochMs
      override fun deviceZoneId(): ZoneId = ZoneId.of("Asia/Kolkata")
    }
    val vm = ProfilesViewModel(
      workProfileRepository = profileRepo,
      attendanceRepository = attendanceRepo,
      auditRepository = auditRepo,
      userPreferencesDataStore = prefs,
      clockProvider = fixedClock
    )

    suspend fun awaitCondition(predicate: suspend () -> Boolean) {
      repeat(40) {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        if (predicate()) return
        delay(25)
      }
      Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    val id1 = profileRepo.createProfileWithAudit(sampleProfile("Alpha Corp"), "Create 1").getOrThrow()
    val id2 = profileRepo.createProfileWithAudit(sampleProfile("Beta Corp"), "Create 2").getOrThrow()
    prefs.setActiveWorkProfileId(id1)
    assertEquals(id1, prefs.preferencesFlow.first().activeWorkProfileId)

    // Archive selected profile (Alpha) when Beta remains -> DataStore MUST switch to Beta
    val alpha = profileRepo.getProfileById(id1)!!
    vm.setProfileArchived(alpha, archived = true, reason = "Archive Alpha")
    awaitCondition { prefs.preferencesFlow.first().activeWorkProfileId == id2 }
    assertEquals(id2, prefs.preferencesFlow.first().activeWorkProfileId)

    // Attempting to select archived Alpha must be rejected and keep Beta selected
    vm.selectProfile(id1)
    awaitCondition { vm.uiState.value.errorMessage != null }
    assertEquals(id2, prefs.preferencesFlow.first().activeWorkProfileId)

    // Archive final remaining non-archived profile (Beta) -> activeWorkProfileId MUST clear to null
    val beta = profileRepo.getProfileById(id2)!!
    vm.setProfileArchived(beta, archived = true, reason = "Archive Beta")
    awaitCondition { prefs.preferencesFlow.first().activeWorkProfileId == null }
    assertNull(prefs.preferencesFlow.first().activeWorkProfileId)

    // Unarchiving Alpha when 0 profiles are active MUST auto-select Alpha
    val archivedAlpha = profileRepo.getProfileById(id1)!!
    vm.setProfileArchived(archivedAlpha, archived = false, reason = "Restore Alpha")
    awaitCondition { prefs.preferencesFlow.first().activeWorkProfileId == id1 }
    assertEquals(id1, prefs.preferencesFlow.first().activeWorkProfileId)
  }
}

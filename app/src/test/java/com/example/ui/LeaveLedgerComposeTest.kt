package com.example.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
import com.example.domain.leave.LeaveCompOffCalculator
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.AuditAction
import com.example.domain.model.AuditEntityType
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.DayFraction
import com.example.domain.model.LeaveQuotasConfig
import com.example.domain.model.LeaveRecord
import com.example.domain.model.LeaveType
import com.example.domain.model.PolicyJsonCodec
import com.example.domain.model.PolicyVersion
import com.example.domain.model.WorkProfile
import com.example.ui.attendance.AttendanceScreen
import com.example.ui.attendance.AttendanceUiState
import com.example.ui.leave.LeaveLedgerSection
import com.example.ui.leave.LeaveUiState
import com.example.ui.theme.WorkTrackTheme
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LeaveLedgerComposeTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private val activeProfile = WorkProfile(
    id = 1L,
    employerName = "Contoso Works",
    timeZoneId = "Asia/Kolkata",
    joinDate = LocalDate.parse("2025-01-01"),
    isActive = true,
    isArchived = false,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  private val archivedProfile = WorkProfile(
    id = 2L,
    employerName = "Legacy Foundry",
    timeZoneId = "Asia/Kolkata",
    joinDate = LocalDate.parse("2023-01-01"),
    isActive = false,
    isArchived = true,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  private val compOffEnabledPolicy = PolicyVersion(
    id = 100L,
    workProfileId = 1L,
    versionNumber = 2,
    effectiveFrom = LocalDate.parse("2026-01-01"),
    compOffEnabled = true,
    compOffExpiryDays = 60,
    leaveQuotasJson = PolicyJsonCodec.encodeLeaveQuotas(
      LeaveQuotasConfig(casualDays = 2, sickDays = 5, earnedDays = 10)
    ),
    createdAtEpochMs = 1L
  )

  private val compOffDisabledPolicy = compOffEnabledPolicy.copy(
    id = 101L,
    compOffEnabled = false
  )

  private val today = LocalDate.parse("2026-05-20")

  @Test
  fun `attendance screen switches between Sessions and Leave and Comp-Off`() {
    val attendanceState = AttendanceUiState(
      allProfiles = listOf(activeProfile),
      selectedProfile = activeProfile,
      displayedProfile = activeProfile,
      activePolicyTodayForSelected = compOffEnabledPolicy,
      selectedProfileToday = today
    )
    val leaveState = LeaveUiState(
      allProfiles = listOf(activeProfile),
      selectedProfile = activeProfile,
      displayedProfile = activeProfile,
      selectedYear = 2026,
      availableYears = listOf(2026),
      profileToday = today,
      annualQuotaSummary = LeaveCompOffCalculator.computeAnnualQuotaSummary(
        records = emptyList(),
        policies = listOf(compOffEnabledPolicy),
        year = 2026,
        profileToday = today
      ),
      compOffSummary = LeaveCompOffCalculator.evaluateCompOffLedger(
        records = emptyList(),
        asOfDate = today
      ),
      compOffEnabledToday = true,
      displayedPolicies = listOf(compOffEnabledPolicy)
    )

    composeTestRule.setContent {
      WorkTrackTheme {
        AttendanceScreen(
          uiState = attendanceState,
          onSelectHistoryProfile = {},
          onClockIn = {},
          onClockOut = {},
          onAddPastSession = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
          onCorrectSession = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
          onOpenAudit = {},
          onDismissAudit = {},
          onClearMessages = {},
          onOpenProfiles = {},
          leaveUiState = leaveState
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("screen_attendance").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tab_attendance_leave").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("screen_leave_ledger").assertIsDisplayed()

    composeTestRule.onNodeWithTag("tab_attendance_sessions").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("screen_attendance").assertIsDisplayed()
  }

  @Test
  fun `displays over-quota warning, comp-off summary, expiring soon, custom label, and locked cycle badge`() {
    val leaves = listOf(
      LeaveRecord(
        id = 11L,
        workProfileId = 1L,
        date = LocalDate.parse("2026-05-18"),
        leaveType = LeaveType.CASUAL,
        dayFraction = DayFraction.FULL,
        createdAtEpochMs = 11L
      ),
      LeaveRecord(
        id = 12L,
        workProfileId = 1L,
        date = LocalDate.parse("2026-05-15"),
        leaveType = LeaveType.CASUAL,
        dayFraction = DayFraction.FULL,
        createdAtEpochMs = 12L
      ),
      LeaveRecord(
        id = 13L,
        workProfileId = 1L,
        date = LocalDate.parse("2026-05-10"),
        leaveType = LeaveType.CASUAL,
        dayFraction = DayFraction.FIRST_HALF,
        createdAtEpochMs = 13L
      ),
      LeaveRecord(
        id = 14L,
        workProfileId = 1L,
        date = LocalDate.parse("2026-05-01"),
        leaveType = LeaveType.COMP_OFF_EARNED,
        dayFraction = DayFraction.FULL,
        linkedAttendanceId = 77L,
        expiresOn = LocalDate.parse("2026-05-28"),
        createdAtEpochMs = 14L
      ),
      LeaveRecord(
        id = 15L,
        workProfileId = 1L,
        date = LocalDate.parse("2026-04-20"),
        leaveType = LeaveType.CUSTOM,
        customTypeName = "Bereavement",
        dayFraction = DayFraction.SECOND_HALF,
        createdAtEpochMs = 15L
      )
    )

    val state = LeaveUiState(
      allProfiles = listOf(activeProfile, archivedProfile),
      selectedProfile = activeProfile,
      displayedProfile = activeProfile,
      selectedYear = 2026,
      availableYears = listOf(2026, 2025),
      profileToday = today,
      annualQuotaSummary = LeaveCompOffCalculator.computeAnnualQuotaSummary(
        records = leaves,
        policies = listOf(compOffEnabledPolicy),
        year = 2026,
        profileToday = today
      ),
      compOffSummary = LeaveCompOffCalculator.evaluateCompOffLedger(
        records = leaves,
        asOfDate = today
      ),
      compOffEnabledToday = true,
      displayedPolicies = listOf(compOffEnabledPolicy),
      allLeavesForDisplayedProfile = leaves,
      filteredYearLeaves = leaves,
      lockedLeaveIds = setOf(15L),
      warningMessage = "Over-quota warning: Casual Leave usage exceeded annual quota."
    )

    var selectedYearCallback: Int? = null
    var selectedProfileCallback: Long? = null

    composeTestRule.setContent {
      WorkTrackTheme {
        LeaveLedgerSection(
          uiState = state,
          onSelectProfileFilter = { selectedProfileCallback = it },
          onSelectYear = { selectedYearCallback = it },
          onAddLeave = { _, _, _, _, _, _, _, _, _ -> },
          onUpdateLeave = { _, _, _, _, _, _, _, _, _ -> },
          onRemoveLeave = { _, _, _ -> },
          onOpenAudit = {},
          onDismissAudit = {},
          onClearMessages = {},
          onOpenProfiles = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("banner_leave_warning").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chip_leave_year_2025").performClick()
    assertEquals(2025, selectedYearCallback)

    composeTestRule.onNodeWithTag("chip_leave_profile_2").performClick()
    assertEquals(2L, selectedProfileCallback)

    composeTestRule.onNodeWithTag("screen_leave_ledger").performScrollToKey("leave_quotas_card")
    composeTestRule.onNodeWithTag("badge_over_quota_CASUAL").assertIsDisplayed()

    composeTestRule.onNodeWithTag("screen_leave_ledger").performScrollToKey("comp_off_summary_card")
    composeTestRule.onNodeWithTag("banner_comp_off_expiring_soon").assertIsDisplayed()

    composeTestRule.onNodeWithTag("screen_leave_ledger").performScrollToKey("leave_15")
    composeTestRule.onNodeWithText("Bereavement").assertIsDisplayed()
    composeTestRule.onNodeWithTag("badge_leave_locked_15").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_leave_edit_15").assertIsNotEnabled()
    composeTestRule.onNodeWithTag("btn_leave_remove_15").assertIsNotEnabled()
  }

  @Test
  fun `archived profile displays read-only notice and hides add action`() {
    val archivedLeave = LeaveRecord(
      id = 21L,
      workProfileId = archivedProfile.id,
      date = LocalDate.parse("2025-03-10"),
      leaveType = LeaveType.SICK,
      dayFraction = DayFraction.FULL,
      createdAtEpochMs = 21L
    )
    val state = LeaveUiState(
      allProfiles = listOf(activeProfile, archivedProfile),
      selectedProfile = activeProfile,
      displayedProfile = archivedProfile,
      isFilteredToOtherProfile = true,
      selectedYear = 2025,
      availableYears = listOf(2026, 2025),
      profileToday = today,
      annualQuotaSummary = LeaveCompOffCalculator.computeAnnualQuotaSummary(
        records = listOf(archivedLeave),
        policies = emptyList(),
        year = 2025,
        profileToday = today
      ),
      compOffSummary = LeaveCompOffCalculator.evaluateCompOffLedger(
        records = listOf(archivedLeave),
        asOfDate = today
      ),
      filteredYearLeaves = listOf(archivedLeave)
    )

    composeTestRule.setContent {
      WorkTrackTheme {
        LeaveLedgerSection(
          uiState = state,
          onSelectProfileFilter = {},
          onSelectYear = {},
          onAddLeave = { _, _, _, _, _, _, _, _, _ -> },
          onUpdateLeave = { _, _, _, _, _, _, _, _, _ -> },
          onRemoveLeave = { _, _, _ -> },
          onOpenAudit = {},
          onDismissAudit = {},
          onClearMessages = {},
          onOpenProfiles = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("banner_leave_archived_readonly").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_add_leave").assertDoesNotExist()
    composeTestRule.onNodeWithTag("screen_leave_ledger").performScrollToKey("leave_21")
    composeTestRule.onNodeWithTag("btn_leave_edit_21").assertIsNotEnabled()
    composeTestRule.onNodeWithTag("btn_leave_remove_21").assertIsNotEnabled()
  }

  @Test
  fun `add leave and remove leave dialogs validate custom label and mandatory audit reasons inline`() {
    val existingLeave = LeaveRecord(
      id = 31L,
      workProfileId = 1L,
      date = LocalDate.parse("2026-05-12"),
      leaveType = LeaveType.CASUAL,
      dayFraction = DayFraction.FULL,
      createdAtEpochMs = 31L
    )
    val auditEntry = AuditLogEntry(
      id = 90L,
      workProfileId = 1L,
      entityType = AuditEntityType.LEAVE,
      entityId = 31L,
      action = AuditAction.CREATE,
      fieldChangesJson = """{"source":"LEAVE_ENTRY"}""",
      reason = "Logged casual leave",
      createdAtEpochMs = Instant.parse("2026-05-12T05:00:00Z").toEpochMilli()
    )

    var removedReasonCaptured: String? = null
    val state = LeaveUiState(
      allProfiles = listOf(activeProfile),
      selectedProfile = activeProfile,
      displayedProfile = activeProfile,
      selectedYear = 2026,
      availableYears = listOf(2026),
      profileToday = today,
      annualQuotaSummary = LeaveCompOffCalculator.computeAnnualQuotaSummary(
        records = listOf(existingLeave),
        policies = listOf(compOffEnabledPolicy),
        year = 2026,
        profileToday = today
      ),
      compOffSummary = LeaveCompOffCalculator.evaluateCompOffLedger(
        records = listOf(existingLeave),
        asOfDate = today
      ),
      compOffEnabledToday = true,
      displayedPolicies = listOf(compOffEnabledPolicy),
      filteredYearLeaves = listOf(existingLeave),
      inspectedAuditLeave = null,
      inspectedAuditEntries = listOf(auditEntry)
    )

    composeTestRule.setContent {
      WorkTrackTheme {
        LeaveLedgerSection(
          uiState = state,
          onSelectProfileFilter = {},
          onSelectYear = {},
          onAddLeave = { _, _, _, _, _, _, _, _, _ -> },
          onUpdateLeave = { _, _, _, _, _, _, _, _, _ -> },
          onRemoveLeave = { _, reason, onRemoved ->
            removedReasonCaptured = reason
            onRemoved()
          },
          onOpenAudit = {},
          onDismissAudit = {},
          onClearMessages = {},
          onOpenProfiles = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    // Open Add dialog, choose CUSTOM with blank label -> inline validation error.
    composeTestRule.onNodeWithTag("screen_leave_ledger").performScrollToKey("leave_add_action")
    composeTestRule.onNodeWithTag("btn_add_leave").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("chip_leave_type_CUSTOM").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("btn_save_leave_entry").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("text_leave_editor_error").performScrollTo().assertIsDisplayed()

    // Choose manual COMP_OFF_EARNED without audit reason -> inline validation error.
    composeTestRule.onNodeWithTag("chip_leave_type_COMP_OFF_EARNED").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("btn_save_leave_entry").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("text_leave_editor_error").performScrollTo().assertIsDisplayed()

    // Dismiss Add dialog and test Remove dialog mandatory audit reason.
    composeTestRule.onNodeWithText("Cancel").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("screen_leave_ledger").performScrollToKey("leave_31")
    composeTestRule.onNodeWithTag("btn_leave_remove_31").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("btn_confirm_remove_leave").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("text_remove_leave_error").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("input_remove_leave_reason").performTextInput("Canceled plan")
    composeTestRule.onNodeWithTag("btn_confirm_remove_leave").performClick()
    composeTestRule.waitForIdle()
    assertEquals("Canceled plan", removedReasonCaptured)
  }

  @Test
  fun `eligible work on off day session requires confirmation before crediting comp-off and hides action once credited`() {
    val uncreditedOffDay = AttendanceRecord(
      id = 51L,
      workProfileId = 1L,
      policyVersionId = 100L,
      workDate = LocalDate.parse("2026-05-17"),
      sessionSequence = 1,
      profileTimeZoneId = "Asia/Kolkata",
      status = AttendanceStatus.WORK_ON_OFF_DAY,
      clockInEpochMs = Instant.parse("2026-05-17T03:30:00Z").toEpochMilli(),
      clockInOffsetSeconds = 19_800,
      clockOutEpochMs = Instant.parse("2026-05-17T12:30:00Z").toEpochMilli(),
      clockOutOffsetSeconds = 19_800,
      workedMinutes = 510,
      createdAtEpochMs = 1L,
      updatedAtEpochMs = 1L
    )
    val alreadyCreditedOffDay = uncreditedOffDay.copy(
      id = 52L,
      workDate = LocalDate.parse("2026-05-10")
    )

    val attendanceState = AttendanceUiState(
      allProfiles = listOf(activeProfile),
      selectedProfile = activeProfile,
      displayedProfile = activeProfile,
      activePolicyTodayForSelected = compOffEnabledPolicy,
      displayedSessions = listOf(uncreditedOffDay, alreadyCreditedOffDay),
      policyVersionNumberById = mapOf(100L to 2),
      selectedProfileToday = today
    )
    val leaveState = LeaveUiState(
      allProfiles = listOf(activeProfile),
      selectedProfile = activeProfile,
      displayedProfile = activeProfile,
      selectedYear = 2026,
      availableYears = listOf(2026),
      profileToday = today,
      displayedPolicies = listOf(compOffEnabledPolicy),
      creditedAttendanceIds = setOf(52L),
      compOffEnabledToday = true
    )

    var confirmedAttendanceId: Long? = null
    var confirmedFraction: DayFraction? = null

    composeTestRule.setContent {
      WorkTrackTheme {
        AttendanceScreen(
          uiState = attendanceState,
          onSelectHistoryProfile = {},
          onClockIn = {},
          onClockOut = {},
          onAddPastSession = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
          onCorrectSession = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
          onOpenAudit = {},
          onDismissAudit = {},
          onClearMessages = {},
          onOpenProfiles = {},
          leaveUiState = leaveState,
          onEarnCompOffFromAttendance = { _, attendanceId, fraction, _, _, _, onSaved ->
            confirmedAttendanceId = attendanceId
            confirmedFraction = fraction
            onSaved()
          }
        )
      }
    }
    composeTestRule.waitForIdle()

    // Already-credited session hides Credit Comp-Off button and shows Comp-Off Credited pill.
    composeTestRule.onNodeWithTag("screen_attendance").performScrollToKey(52L)
    composeTestRule.onNodeWithTag("badge_session_comp_off_credited_52").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_session_credit_comp_off_52").assertDoesNotExist()

    // Eligible uncredited session opens explicit confirmation dialog before crediting.
    composeTestRule.onNodeWithTag("screen_attendance").performScrollToKey(51L)
    composeTestRule.onNodeWithTag("btn_session_credit_comp_off_51").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    // Callback must NOT fire until user confirms in dialog.
    assertTrue(confirmedAttendanceId == null)
    composeTestRule.onNodeWithTag("card_credit_comp_off_summary").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chip_credit_fraction_FIRST_HALF").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("btn_confirm_credit_comp_off").performClick()
    composeTestRule.waitForIdle()

    assertEquals(51L, confirmedAttendanceId)
    assertEquals(DayFraction.FIRST_HALF, confirmedFraction)
  }

  @Test
  fun `work on off day session hides credit comp-off action when policy disables comp-off`() {
    val offDaySession = AttendanceRecord(
      id = 61L,
      workProfileId = 1L,
      policyVersionId = 101L,
      workDate = LocalDate.parse("2026-05-17"),
      sessionSequence = 1,
      profileTimeZoneId = "Asia/Kolkata",
      status = AttendanceStatus.WORK_ON_OFF_DAY,
      clockInEpochMs = Instant.parse("2026-05-17T03:30:00Z").toEpochMilli(),
      clockInOffsetSeconds = 19_800,
      clockOutEpochMs = Instant.parse("2026-05-17T12:30:00Z").toEpochMilli(),
      clockOutOffsetSeconds = 19_800,
      workedMinutes = 510,
      createdAtEpochMs = 1L,
      updatedAtEpochMs = 1L
    )

    val attendanceState = AttendanceUiState(
      allProfiles = listOf(activeProfile),
      selectedProfile = activeProfile,
      displayedProfile = activeProfile,
      activePolicyTodayForSelected = compOffDisabledPolicy,
      displayedSessions = listOf(offDaySession),
      policyVersionNumberById = mapOf(101L to 2),
      selectedProfileToday = today
    )
    val leaveState = LeaveUiState(
      allProfiles = listOf(activeProfile),
      selectedProfile = activeProfile,
      displayedProfile = activeProfile,
      selectedYear = 2026,
      availableYears = listOf(2026),
      profileToday = today,
      displayedPolicies = listOf(compOffDisabledPolicy),
      compOffEnabledToday = false
    )

    composeTestRule.setContent {
      WorkTrackTheme {
        AttendanceScreen(
          uiState = attendanceState,
          onSelectHistoryProfile = {},
          onClockIn = {},
          onClockOut = {},
          onAddPastSession = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
          onCorrectSession = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
          onOpenAudit = {},
          onDismissAudit = {},
          onClearMessages = {},
          onOpenProfiles = {},
          leaveUiState = leaveState
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("screen_attendance").performScrollToKey(61L)
    composeTestRule.onNodeWithTag("btn_session_credit_comp_off_61").assertDoesNotExist()
  }
}

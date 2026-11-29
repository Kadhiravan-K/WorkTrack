package com.example.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.PolicyVersion
import com.example.domain.model.ShiftTemplate
import com.example.domain.model.WorkProfile
import com.example.ui.attendance.AttendanceScreen
import com.example.ui.attendance.AttendanceUiState
import com.example.ui.theme.WorkTrackTheme
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AttendanceScreenComposeTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private val sampleProfile = WorkProfile(
    id = 1L,
    employerName = "Fabrikam Plant",
    timeZoneId = "Asia/Kolkata",
    joinDate = LocalDate.parse("2026-01-01"),
    isActive = true,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  private val sampleShift = ShiftTemplate(
    id = 10L,
    workProfileId = 1L,
    name = "Day Shift",
    startMinutesFromMidnight = 9 * 60,
    durationMinutes = 9 * 60,
    breakMinutes = 30,
    isDefault = true,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  private val samplePolicy = PolicyVersion(
    id = 100L,
    workProfileId = 1L,
    versionNumber = 1,
    effectiveFrom = LocalDate.parse("2026-01-01"),
    defaultShiftTemplateId = 10L,
    createdAtEpochMs = 1L
  )

  @Test
  fun `displays clock in action and non-blocking other profile open warning`() {
    var clockInTapped = false
    val state = AttendanceUiState(
      allProfiles = listOf(sampleProfile),
      selectedProfile = sampleProfile,
      displayedProfile = sampleProfile,
      otherOpenProfileNames = listOf("Side Consulting"),
      activeShiftsForSelected = listOf(sampleShift),
      activePolicyTodayForSelected = samplePolicy,
      selectedProfileToday = LocalDate.parse("2026-05-20")
    )

    composeTestRule.setContent {
      WorkTrackTheme {
        AttendanceScreen(
          uiState = state,
          onSelectHistoryProfile = {},
          onClockIn = { clockInTapped = true },
          onClockOut = {},
          onAddPastSession = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
          onCorrectSession = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
          onOpenAudit = {},
          onDismissAudit = {},
          onClearMessages = {},
          onOpenProfiles = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("banner_other_profile_open").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_clock_in").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertTrue(clockInTapped)
  }

  @Test
  fun `correction dialog displays original values and blocks blank audit reason`() {
    val session = AttendanceRecord(
      id = 42L,
      workProfileId = 1L,
      shiftTemplateId = 10L,
      policyVersionId = 100L,
      workDate = LocalDate.parse("2026-05-18"),
      sessionSequence = 1,
      profileTimeZoneId = "Asia/Kolkata",
      status = AttendanceStatus.PRESENT,
      clockInEpochMs = Instant.parse("2026-05-18T03:30:00Z").toEpochMilli(),
      clockInOffsetSeconds = 19_800,
      clockOutEpochMs = Instant.parse("2026-05-18T12:30:00Z").toEpochMilli(),
      clockOutOffsetSeconds = 19_800,
      workedMinutes = 510,
      createdAtEpochMs = 1L,
      updatedAtEpochMs = 1L
    )
    val state = AttendanceUiState(
      allProfiles = listOf(sampleProfile),
      selectedProfile = sampleProfile,
      displayedProfile = sampleProfile,
      activeShiftsForSelected = listOf(sampleShift),
      activePolicyTodayForSelected = samplePolicy,
      displayedShifts = listOf(sampleShift),
      displayedSessions = listOf(session),
      shiftNameById = mapOf(10L to "Day Shift"),
      policyVersionNumberById = mapOf(100L to 1),
      selectedProfileToday = LocalDate.parse("2026-05-20")
    )

    composeTestRule.setContent {
      WorkTrackTheme {
        AttendanceScreen(
          uiState = state,
          onSelectHistoryProfile = {},
          onClockIn = {},
          onClockOut = {},
          onAddPastSession = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
          onCorrectSession = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
          onOpenAudit = {},
          onDismissAudit = {},
          onClearMessages = {},
          onOpenProfiles = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("screen_attendance").performScrollToKey(42L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("btn_session_correct_42").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("banner_original_attendance_values").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_save_attendance_correction").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("text_correct_validation_error").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `add past session dialog validates mandatory audit reason inline`() {
    val state = AttendanceUiState(
      allProfiles = listOf(sampleProfile),
      selectedProfile = sampleProfile,
      displayedProfile = sampleProfile,
      activeShiftsForSelected = listOf(sampleShift),
      activePolicyTodayForSelected = samplePolicy,
      selectedProfileToday = LocalDate.parse("2026-05-20")
    )

    composeTestRule.setContent {
      WorkTrackTheme {
        AttendanceScreen(
          uiState = state,
          onSelectHistoryProfile = {},
          onClockIn = {},
          onClockOut = {},
          onAddPastSession = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
          onCorrectSession = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
          onOpenAudit = {},
          onDismissAudit = {},
          onClearMessages = {},
          onOpenProfiles = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("screen_attendance").performScrollToKey("secondary_add_past_action")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("btn_open_add_past_session").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("btn_save_past_session").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("text_past_validation_error").performScrollTo().assertIsDisplayed()
  }
}

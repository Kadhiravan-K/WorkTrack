package com.example.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.repository.PolicySavePreview
import com.example.domain.model.PolicyVersion
import com.example.domain.model.WorkProfile
import com.example.domain.policy.BackdatedPolicyAction
import com.example.domain.policy.BackdatedPolicyImpact
import com.example.domain.policy.DateRangeGap
import com.example.domain.policy.PolicyValidationResult
import com.example.ui.profiles.PendingPolicyConfirmation
import com.example.ui.profiles.PolicySaveConfirmationDialog
import com.example.ui.profiles.ProfilesScreen
import com.example.ui.profiles.ProfilesUiState
import com.example.ui.theme.WorkTrackTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProfilesScreenComposeTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `displays coverage gap banner and opens new work profile dialog validating blank input`() {
    val profile = WorkProfile(
      id = 1L,
      employerName = "Contoso Manufacturing",
      timeZoneId = "Asia/Kolkata",
      joinDate = LocalDate.parse("2026-01-01"),
      isActive = true,
      createdAtEpochMs = 1L,
      updatedAtEpochMs = 1L
    )
    val state = ProfilesUiState(
      allProfiles = listOf(profile),
      selectedProfile = profile,
      coverageGaps = listOf(DateRangeGap(LocalDate.parse("2026-01-01"), LocalDate.parse("2026-01-31"))),
      deviceZoneId = "Asia/Kolkata"
    )

    composeTestRule.setContent {
      WorkTrackTheme {
        ProfilesScreen(
          uiState = state,
          onSelectProfile = {},
          onSaveProfile = { _, _, _ -> },
          onSetProfileArchived = { _, _, _ -> },
          onToggleShowArchivedProfiles = {},
          onSaveShiftTemplate = { _, _, _ -> },
          onSetShiftTemplateArchived = { _, _, _ -> },
          onToggleShowArchivedShifts = {},
          onRequestPolicyPreview = { _, _, _ -> },
          onConfirmPolicySave = { _, _, _ -> },
          onDismissPolicyConfirmation = {},
          onThemeModeSelected = {},
          onUse24HourClockChanged = {},
          onClearMessages = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("policy_coverage_gap_banner").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_add_work_profile").performClick()
    composeTestRule.waitForIdle()

    // Submitting blank employer name displays inline error
    composeTestRule.onNodeWithTag("btn_save_work_profile").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("profile_editor_error").assertIsDisplayed()
  }

  @Test
  fun `backdated policy confirmation dialog defaults to KEEP_EXISTING_AS_LOGGED`() {
    var confirmedAction: BackdatedPolicyAction? = null
    val pending = PendingPolicyConfirmation(
      candidate = PolicyVersion(
        workProfileId = 1L,
        versionNumber = 2,
        effectiveFrom = LocalDate.parse("2026-04-10"),
        createdAtEpochMs = 1L
      ),
      autoClosePriorOpenEnded = true,
      preview = PolicySavePreview(
        validationResult = PolicyValidationResult.Valid,
        autoClosePreview = null,
        coverageGapsAfterSave = emptyList(),
        isBackdated = true,
        profileToday = LocalDate.parse("2026-05-20"),
        impact = BackdatedPolicyImpact(
          affectedUnfinalizedAttendanceIds = listOf(10L, 11L),
          lockedAttendanceIds = listOf(12L),
          overnightBoundaryAttendanceIds = emptyList(),
          affectedDraftSalaryIds = listOf(20L),
          lockedFinalizedSalaryIds = listOf(21L)
        )
      ),
      initialReason = "Retroactive allowance change"
    )

    composeTestRule.setContent {
      WorkTrackTheme {
        PolicySaveConfirmationDialog(
          pending = pending,
          onDismiss = {},
          onConfirm = { action, _ -> confirmedAction = action }
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("policy_backdate_impact").assertIsDisplayed()
    composeTestRule.onNodeWithTag("radio_keep_existing").assertIsSelected()
    composeTestRule.onNodeWithTag("btn_confirm_policy_save").performClick()
    composeTestRule.waitForIdle()

    assertEquals(BackdatedPolicyAction.KEEP_EXISTING_AS_LOGGED, confirmedAction)
  }

  @Test
  fun `policy confirmation dialog blocks saving when overlap is detected`() {
    val pending = PendingPolicyConfirmation(
      candidate = PolicyVersion(
        workProfileId = 1L,
        versionNumber = 2,
        effectiveFrom = LocalDate.parse("2026-03-31"),
        createdAtEpochMs = 1L
      ),
      autoClosePriorOpenEnded = false,
      preview = PolicySavePreview(
        validationResult = PolicyValidationResult.OverlapDetected(
          conflictingVersionNumber = 1,
          conflictingStart = LocalDate.parse("2026-01-01"),
          conflictingEnd = LocalDate.parse("2026-03-31")
        ),
        autoClosePreview = null,
        coverageGapsAfterSave = emptyList(),
        isBackdated = false,
        profileToday = LocalDate.parse("2026-05-20"),
        impact = BackdatedPolicyImpact(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
      ),
      initialReason = "Overlap test"
    )

    composeTestRule.setContent {
      WorkTrackTheme {
        PolicySaveConfirmationDialog(
          pending = pending,
          onDismiss = {},
          onConfirm = { _, _ -> }
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("policy_overlap_error").assertIsDisplayed()
    composeTestRule.onNodeWithText("Confirm & Save").assertDoesNotExist()
  }
}

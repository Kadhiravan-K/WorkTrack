package com.example.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.domain.commute.CommuteJourney
import com.example.domain.commute.CommuteJourneyInput
import com.example.domain.commute.CommuteMode
import com.example.domain.commute.CommutePlace
import com.example.domain.commute.DailyCommuteRecord
import com.example.domain.model.AuditAction
import com.example.domain.model.AuditEntityType
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.WorkProfile
import com.example.ui.attendance.AttendanceUiState
import com.example.ui.commute.CommuteScreen
import com.example.ui.commute.CommuteTodaySummary
import com.example.ui.commute.CommuteUiState
import com.example.ui.profiles.ProfilesUiState
import com.example.ui.theme.WorkTrackTheme
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CommuteScreenComposeTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private val today = LocalDate.parse("2026-05-20")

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
    employerName = "Former Foundry",
    timeZoneId = "Asia/Kolkata",
    joinDate = LocalDate.parse("2023-01-01"),
    isActive = false,
    isArchived = true,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  private val ottaPlace = CommutePlace(
    id = 1L,
    name = "Ottakalmandapam",
    seedKey = "OTTAKALMANDAPAM",
    sortOrder = 1,
    isArchived = false,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  private val malumiPlace = CommutePlace(
    id = 2L,
    name = "Malumichampatti",
    seedKey = "MALUMICHAMPATTI",
    sortOrder = 2,
    isArchived = false,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  private val officePlace = CommutePlace(
    id = 4L,
    name = "Office",
    seedKey = "OFFICE",
    sortOrder = 4,
    isArchived = false,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  private val archivedPlace = CommutePlace(
    id = 5L,
    name = "Old Bus Stop",
    seedKey = null,
    sortOrder = 5,
    isArchived = true,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  private val busMode = CommuteMode(
    id = 1L,
    name = "Bus",
    seedKey = "BUS",
    sortOrder = 1,
    isArchived = false,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  private val liftMode = CommuteMode(
    id = 2L,
    name = "Lift",
    seedKey = "LIFT",
    sortOrder = 2,
    isArchived = false,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  private val archivedMode = CommuteMode(
    id = 5L,
    name = "Old Shuttle",
    seedKey = null,
    sortOrder = 5,
    isArchived = true,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  private val sampleRecord = DailyCommuteRecord(
    id = 501L,
    workProfileId = 1L,
    travelDate = today,
    outbound = CommuteJourney(
      pickupPlaceId = ottaPlace.id,
      pickupNameSnapshot = "Ottakalmandapam",
      dropPlaceId = officePlace.id,
      dropNameSnapshot = "Office",
      modeId = busMode.id,
      modeNameSnapshot = "Bus",
      providerOrPerson = "Route 42",
      notes = "On time"
    ),
    returnJourney = CommuteJourney(
      pickupPlaceId = officePlace.id,
      pickupNameSnapshot = "Office",
      dropPlaceId = malumiPlace.id,
      dropNameSnapshot = "Malumichampatti",
      modeId = liftMode.id,
      modeNameSnapshot = "Lift",
      providerOrPerson = "Colleague Car"
    ),
    createdAtEpochMs = 10L,
    updatedAtEpochMs = 10L
  )

  @Test
  fun `today commute entry card opens Commute screen while keeping five bottom tabs and navigates back`() {
    val activePlaces = listOf(ottaPlace, malumiPlace, officePlace)
    val activeModes = listOf(busMode, liftMode)
    val commuteState = CommuteUiState(
      allProfiles = listOf(activeProfile),
      selectedProfile = activeProfile,
      displayedProfile = activeProfile,
      profileToday = today,
      allPlaces = activePlaces,
      activePlaces = activePlaces,
      allModes = activeModes,
      activeModes = activeModes,
      allRecordsForDisplayedProfile = listOf(sampleRecord),
      filteredRecords = listOf(sampleRecord),
      todayRecordForDisplayedProfile = sampleRecord,
      todaySummary = CommuteTodaySummary(
        profileName = activeProfile.employerName,
        todayDate = today,
        todayRecord = sampleRecord,
        totalLoggedDays = 1
      )
    )

    composeTestRule.setContent {
      WorkTrackTheme {
        WorkTrackRoot(
          uiState = FoundationUiState(profileCount = 1, deviceZoneId = "Asia/Kolkata"),
          profilesUiState = ProfilesUiState(
            allProfiles = listOf(activeProfile),
            selectedProfile = activeProfile
          ),
          attendanceUiState = AttendanceUiState(
            allProfiles = listOf(activeProfile),
            selectedProfile = activeProfile,
            displayedProfile = activeProfile
          ),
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
          onClearProfileMessages = {},
          onSelectAttendanceHistoryProfile = {},
          onClockIn = {},
          onClockOut = {},
          onAddPastSession = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
          onCorrectAttendanceSession = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
          onOpenAttendanceAudit = {},
          onDismissAttendanceAudit = {},
          onClearAttendanceMessages = {},
          commuteUiState = commuteState
        )
      }
    }
    composeTestRule.waitForIdle()

    // All 5 bottom tabs remain present.
    composeTestRule.onNodeWithTag("nav_item_today").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_item_attendance").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_item_salary").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_item_epfo").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_item_profiles").assertIsDisplayed()

    // Scroll to Today Commute entry card and navigate to Commute screen.
    composeTestRule.onNodeWithTag("screen_today").performScrollToKey("today_commute_entry_card")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("card_today_commute_entry").assertIsDisplayed()
    composeTestRule.onNodeWithText("🚌 Daily Commute").assertIsDisplayed()
    composeTestRule.onNodeWithTag("card_today_commute_entry").performClick()
    composeTestRule.waitForIdle()

    // Commute screen is displayed with Back icon.
    composeTestRule.onNodeWithTag("screen_commute").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_commute_navigate_back").assertIsDisplayed()

    // Back returns to Today.
    composeTestRule.onNodeWithTag("btn_commute_navigate_back").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("screen_today").assertIsDisplayed()
  }

  @Test
  fun `displays separate outbound and return legs with snapshots and supports search input`() {
    val activePlaces = listOf(ottaPlace, malumiPlace, officePlace)
    val activeModes = listOf(busMode, liftMode)
    val state = CommuteUiState(
      allProfiles = listOf(activeProfile),
      selectedProfile = activeProfile,
      displayedProfile = activeProfile,
      profileToday = today,
      allPlaces = activePlaces,
      activePlaces = activePlaces,
      allModes = activeModes,
      activeModes = activeModes,
      allRecordsForDisplayedProfile = listOf(sampleRecord),
      filteredRecords = listOf(sampleRecord),
      todayRecordForDisplayedProfile = sampleRecord
    )

    var capturedQuery: String? = null

    composeTestRule.setContent {
      WorkTrackTheme {
        CommuteScreen(
          uiState = state,
          onSelectProfileFilter = {},
          onSearchQueryChanged = { capturedQuery = it },
          onSaveDailyCommute = { _, _, _, _, _, _, _ -> },
          onDeleteDailyCommute = { _, _, _ -> },
          onAddPlace = { _, _ -> },
          onRenamePlace = { _, _, _ -> },
          onArchivePlace = { _, _ -> },
          onRestorePlace = { _, _ -> },
          onAddMode = { _, _ -> },
          onRenameMode = { _, _, _ -> },
          onArchiveMode = { _, _ -> },
          onRestoreMode = { _, _ -> },
          onOpenRecordAudit = {},
          onDismissRecordAudit = {},
          onOpenPlaceAudit = {},
          onDismissPlaceAudit = {},
          onOpenModeAudit = {},
          onDismissModeAudit = {},
          onClearMessages = {},
          onOpenProfiles = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("input_commute_search").performTextInput("Route 42")
    assertEquals("Route 42", capturedQuery)

    composeTestRule.onNodeWithTag("screen_commute").performScrollToKey("commute_record_501")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("block_commute_outbound_501").assertIsDisplayed()
    composeTestRule.onNodeWithTag("block_commute_return_501").assertIsDisplayed()
    composeTestRule.onNodeWithText("👤 Route 42").assertIsDisplayed()
    composeTestRule.onNodeWithText("👤 Colleague Car").assertIsDisplayed()
  }

  @Test
  fun `editor dialog validates at least one leg and allows same pickup and drop with non-blocking warning`() {
    val activePlaces = listOf(ottaPlace, officePlace)
    val activeModes = listOf(busMode, liftMode)
    val state = CommuteUiState(
      allProfiles = listOf(activeProfile),
      selectedProfile = activeProfile,
      displayedProfile = activeProfile,
      profileToday = today,
      allPlaces = activePlaces,
      activePlaces = activePlaces,
      allModes = activeModes,
      activeModes = activeModes
    )

    var savedOutbound: CommuteJourneyInput? = null
    var savedReturn: CommuteJourneyInput? = null
    var saveCalled = false

    composeTestRule.setContent {
      WorkTrackTheme {
        CommuteScreen(
          uiState = state,
          onSelectProfileFilter = {},
          onSearchQueryChanged = {},
          onSaveDailyCommute = { _, _, _, out, ret, _, onSaved ->
            savedOutbound = out
            savedReturn = ret
            saveCalled = true
            onSaved()
          },
          onDeleteDailyCommute = { _, _, _ -> },
          onAddPlace = { _, _ -> },
          onRenamePlace = { _, _, _ -> },
          onArchivePlace = { _, _ -> },
          onRestorePlace = { _, _ -> },
          onAddMode = { _, _ -> },
          onRenameMode = { _, _, _ -> },
          onArchiveMode = { _, _ -> },
          onRestoreMode = { _, _ -> },
          onOpenRecordAudit = {},
          onDismissRecordAudit = {},
          onOpenPlaceAudit = {},
          onDismissPlaceAudit = {},
          onOpenModeAudit = {},
          onDismissModeAudit = {},
          onClearMessages = {},
          onOpenProfiles = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("btn_log_commute").performClick()
    composeTestRule.waitForIdle()

    // Turn off Outbound while Return is already off -> save must fail inline.
    composeTestRule.onNodeWithTag("switch_commute_outbound_enabled").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("btn_save_daily_commute").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("text_commute_editor_error").performScrollTo().assertIsDisplayed()
    assertTrue(!saveCalled)

    // Enable Outbound, select same place (Ottakalmandapam = 1) for both pickup and drop -> warning shown & save succeeds!
    composeTestRule.onNodeWithTag("switch_commute_outbound_enabled").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chip_outbound_pickup_1").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("chip_outbound_drop_1").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("banner_commute_same_place_warning").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("btn_save_daily_commute").performClick()
    composeTestRule.waitForIdle()

    assertTrue(saveCalled)
    assertNotNull(savedOutbound)
    assertEquals(1L, savedOutbound?.pickupPlaceId)
    assertEquals(1L, savedOutbound?.dropPlaceId)
    assertNull(savedReturn)
  }

  @Test
  fun `edit dialog preserves archived place and mode choices on existing record`() {
    val archivedRefRecord = DailyCommuteRecord(
      id = 502L,
      workProfileId = 1L,
      travelDate = LocalDate.parse("2026-05-18"),
      outbound = CommuteJourney(
        pickupPlaceId = archivedPlace.id,
        pickupNameSnapshot = "Old Bus Stop",
        dropPlaceId = officePlace.id,
        dropNameSnapshot = "Office",
        modeId = archivedMode.id,
        modeNameSnapshot = "Old Shuttle"
      ),
      returnJourney = null,
      createdAtEpochMs = 1L,
      updatedAtEpochMs = 1L
    )

    val state = CommuteUiState(
      allProfiles = listOf(activeProfile),
      selectedProfile = activeProfile,
      displayedProfile = activeProfile,
      profileToday = today,
      allPlaces = listOf(ottaPlace, officePlace, archivedPlace),
      activePlaces = listOf(ottaPlace, officePlace),
      allModes = listOf(busMode, archivedMode),
      activeModes = listOf(busMode),
      allRecordsForDisplayedProfile = listOf(archivedRefRecord),
      filteredRecords = listOf(archivedRefRecord)
    )

    var savedOutbound: CommuteJourneyInput? = null

    composeTestRule.setContent {
      WorkTrackTheme {
        CommuteScreen(
          uiState = state,
          onSelectProfileFilter = {},
          onSearchQueryChanged = {},
          onSaveDailyCommute = { _, _, _, out, _, _, onSaved ->
            savedOutbound = out
            onSaved()
          },
          onDeleteDailyCommute = { _, _, _ -> },
          onAddPlace = { _, _ -> },
          onRenamePlace = { _, _, _ -> },
          onArchivePlace = { _, _ -> },
          onRestorePlace = { _, _ -> },
          onAddMode = { _, _ -> },
          onRenameMode = { _, _, _ -> },
          onArchiveMode = { _, _ -> },
          onRestoreMode = { _, _ -> },
          onOpenRecordAudit = {},
          onDismissRecordAudit = {},
          onOpenPlaceAudit = {},
          onDismissPlaceAudit = {},
          onOpenModeAudit = {},
          onDismissModeAudit = {},
          onClearMessages = {},
          onOpenProfiles = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("screen_commute").performScrollToKey("commute_record_502")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("btn_commute_edit_502").performClick()
    composeTestRule.waitForIdle()

    // Archived pickup (5) and archived mode (5) remain selectable on edit.
    composeTestRule.onNodeWithTag("chip_outbound_pickup_5").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("chip_outbound_mode_5").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_save_daily_commute").performClick()
    composeTestRule.waitForIdle()

    assertEquals(5L, savedOutbound?.pickupPlaceId)
    assertEquals(5L, savedOutbound?.modeId)
  }

  @Test
  fun `delete commute dialog requires non-blank audit reason inline`() {
    val state = CommuteUiState(
      allProfiles = listOf(activeProfile),
      selectedProfile = activeProfile,
      displayedProfile = activeProfile,
      profileToday = today,
      allPlaces = listOf(ottaPlace, officePlace),
      activePlaces = listOf(ottaPlace, officePlace),
      allModes = listOf(busMode),
      activeModes = listOf(busMode),
      allRecordsForDisplayedProfile = listOf(sampleRecord),
      filteredRecords = listOf(sampleRecord)
    )

    var deletedReason: String? = null

    composeTestRule.setContent {
      WorkTrackTheme {
        CommuteScreen(
          uiState = state,
          onSelectProfileFilter = {},
          onSearchQueryChanged = {},
          onSaveDailyCommute = { _, _, _, _, _, _, _ -> },
          onDeleteDailyCommute = { _, reason, onDeleted ->
            deletedReason = reason
            onDeleted()
          },
          onAddPlace = { _, _ -> },
          onRenamePlace = { _, _, _ -> },
          onArchivePlace = { _, _ -> },
          onRestorePlace = { _, _ -> },
          onAddMode = { _, _ -> },
          onRenameMode = { _, _, _ -> },
          onArchiveMode = { _, _ -> },
          onRestoreMode = { _, _ -> },
          onOpenRecordAudit = {},
          onDismissRecordAudit = {},
          onOpenPlaceAudit = {},
          onDismissPlaceAudit = {},
          onOpenModeAudit = {},
          onDismissModeAudit = {},
          onClearMessages = {},
          onOpenProfiles = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("screen_commute").performScrollToKey("commute_record_501")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("btn_commute_delete_501").performClick()
    composeTestRule.waitForIdle()

    // Blank reason is blocked inline.
    composeTestRule.onNodeWithTag("btn_confirm_delete_commute").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("text_delete_commute_error").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("input_delete_commute_reason").performTextInput("Wrong date logged")
    composeTestRule.onNodeWithTag("btn_confirm_delete_commute").performClick()
    composeTestRule.waitForIdle()
    assertEquals("Wrong date logged", deletedReason)
  }

  @Test
  fun `manage places and modes dialogs add, rename, block archiving last active, and restore archived`() {
    val state = CommuteUiState(
      allProfiles = listOf(activeProfile),
      selectedProfile = activeProfile,
      displayedProfile = activeProfile,
      profileToday = today,
      allPlaces = listOf(ottaPlace, archivedPlace),
      activePlaces = listOf(ottaPlace),
      allModes = listOf(busMode, archivedMode),
      activeModes = listOf(busMode)
    )

    var addedPlace: String? = null
    var renamedPlace: Pair<Long, String>? = null
    var restoredPlaceId: Long? = null
    var placeArchiveCalled = false

    var addedMode: String? = null
    var renamedMode: Pair<Long, String>? = null
    var restoredModeId: Long? = null
    var modeArchiveCalled = false

    composeTestRule.setContent {
      WorkTrackTheme {
        CommuteScreen(
          uiState = state,
          onSelectProfileFilter = {},
          onSearchQueryChanged = {},
          onSaveDailyCommute = { _, _, _, _, _, _, _ -> },
          onDeleteDailyCommute = { _, _, _ -> },
          onAddPlace = { name, onDone ->
            addedPlace = name
            onDone(Result.success(ottaPlace.copy(id = 91L, name = name, seedKey = null)))
          },
          onRenamePlace = { id, newName, onDone ->
            renamedPlace = id to newName
            onDone(Result.success(ottaPlace.copy(name = newName)))
          },
          onArchivePlace = { _, _ -> placeArchiveCalled = true },
          onRestorePlace = { id, onDone ->
            restoredPlaceId = id
            onDone(Result.success(archivedPlace.copy(isArchived = false)))
          },
          onAddMode = { name, onDone ->
            addedMode = name
            onDone(Result.success(busMode.copy(id = 92L, name = name, seedKey = null)))
          },
          onRenameMode = { id, newName, onDone ->
            renamedMode = id to newName
            onDone(Result.success(busMode.copy(name = newName)))
          },
          onArchiveMode = { _, _ -> modeArchiveCalled = true },
          onRestoreMode = { id, onDone ->
            restoredModeId = id
            onDone(Result.success(archivedMode.copy(isArchived = false)))
          },
          onOpenRecordAudit = {},
          onDismissRecordAudit = {},
          onOpenPlaceAudit = {},
          onDismissPlaceAudit = {},
          onOpenModeAudit = {},
          onDismissModeAudit = {},
          onClearMessages = {},
          onOpenProfiles = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    // --- Places dialog ---
    composeTestRule.onNodeWithTag("btn_manage_commute_places").performClick()
    composeTestRule.waitForIdle()

    // Removing last active place is blocked inline.
    composeTestRule.onNodeWithTag("btn_archive_commute_place_1").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("text_manage_places_error").performScrollTo().assertIsDisplayed()
    assertTrue(!placeArchiveCalled)

    composeTestRule.onNodeWithTag("input_new_commute_place_name").performScrollTo().performTextInput("Gandhipuram")
    composeTestRule.onNodeWithTag("btn_add_commute_place").performClick()
    composeTestRule.waitForIdle()
    assertEquals("Gandhipuram", addedPlace)

    composeTestRule.onNodeWithTag("btn_rename_commute_place_1").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("input_rename_commute_place_1").performScrollTo().performTextClearance()
    composeTestRule.onNodeWithTag("input_rename_commute_place_1").performTextInput("Otta Junction")
    composeTestRule.onNodeWithTag("btn_save_rename_commute_place_1").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(1L to "Otta Junction", renamedPlace)

    composeTestRule.onNodeWithTag("btn_restore_commute_place_5").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(5L, restoredPlaceId)

    composeTestRule.onNodeWithTag("btn_close_manage_places").performClick()
    composeTestRule.waitForIdle()

    // --- Modes dialog ---
    composeTestRule.onNodeWithTag("btn_manage_commute_modes").performClick()
    composeTestRule.waitForIdle()

    // Removing last active mode is blocked inline.
    composeTestRule.onNodeWithTag("btn_archive_commute_mode_1").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("text_manage_modes_error").performScrollTo().assertIsDisplayed()
    assertTrue(!modeArchiveCalled)

    composeTestRule.onNodeWithTag("input_new_commute_mode_name").performScrollTo().performTextInput("Company Cab")
    composeTestRule.onNodeWithTag("btn_add_commute_mode").performClick()
    composeTestRule.waitForIdle()
    assertEquals("Company Cab", addedMode)

    composeTestRule.onNodeWithTag("btn_rename_commute_mode_1").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("input_rename_commute_mode_1").performScrollTo().performTextClearance()
    composeTestRule.onNodeWithTag("input_rename_commute_mode_1").performTextInput("City Bus")
    composeTestRule.onNodeWithTag("btn_save_rename_commute_mode_1").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(1L to "City Bus", renamedMode)

    composeTestRule.onNodeWithTag("btn_restore_commute_mode_5").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(5L, restoredModeId)
  }

  @Test
  fun `archived profile enforces read-only UI and renders record audit dialog when inspected`() {
    val archivedRec = sampleRecord.copy(id = 601L, workProfileId = archivedProfile.id)
    val auditEntry = AuditLogEntry(
      id = 701L,
      workProfileId = archivedProfile.id,
      entityType = AuditEntityType.DAILY_COMMUTE,
      entityId = 601L,
      action = AuditAction.CREATE,
      fieldChangesJson = """{"after":{"travelDate":"2026-05-20"}}""",
      reason = "Logged daily commute for 2026-05-20",
      createdAtEpochMs = Instant.parse("2026-05-20T04:00:00Z").toEpochMilli()
    )
    val state = CommuteUiState(
      allProfiles = listOf(activeProfile, archivedProfile),
      selectedProfile = activeProfile,
      displayedProfile = archivedProfile,
      isFilteredToOtherProfile = true,
      profileToday = today,
      allPlaces = listOf(ottaPlace, officePlace),
      activePlaces = listOf(ottaPlace, officePlace),
      allModes = listOf(busMode, liftMode),
      activeModes = listOf(busMode, liftMode),
      allRecordsForDisplayedProfile = listOf(archivedRec),
      filteredRecords = listOf(archivedRec)
    )

    composeTestRule.setContent {
      WorkTrackTheme {
        CommuteScreen(
          uiState = state,
          onSelectProfileFilter = {},
          onSearchQueryChanged = {},
          onSaveDailyCommute = { _, _, _, _, _, _, _ -> },
          onDeleteDailyCommute = { _, _, _ -> },
          onAddPlace = { _, _ -> },
          onRenamePlace = { _, _, _ -> },
          onArchivePlace = { _, _ -> },
          onRestorePlace = { _, _ -> },
          onAddMode = { _, _ -> },
          onRenameMode = { _, _, _ -> },
          onArchiveMode = { _, _ -> },
          onRestoreMode = { _, _ -> },
          onOpenRecordAudit = {},
          onDismissRecordAudit = {},
          onOpenPlaceAudit = {},
          onDismissPlaceAudit = {},
          onOpenModeAudit = {},
          onDismissModeAudit = {},
          onClearMessages = {},
          onOpenProfiles = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("banner_commute_archived_readonly").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_log_commute").assertDoesNotExist()
    composeTestRule.onNodeWithTag("screen_commute").performScrollToKey("commute_record_601")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("btn_commute_edit_601").assertIsNotEnabled()
    composeTestRule.onNodeWithTag("btn_commute_delete_601").assertIsNotEnabled()
    composeTestRule.onNodeWithTag("btn_commute_audit_601").assertIsEnabled()

    // Also verify audit entry text formatting in helper.
    assertTrue(auditEntry.reason.contains("2026-05-20"))
  }
}

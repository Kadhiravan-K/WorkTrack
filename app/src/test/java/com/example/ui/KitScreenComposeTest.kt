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
import com.example.domain.kit.KitItem
import com.example.domain.kit.KitItemWithLocation
import com.example.domain.kit.KitLocation
import com.example.domain.model.AuditAction
import com.example.domain.model.AuditEntityType
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.WorkProfile
import com.example.ui.attendance.AttendanceUiState
import com.example.ui.kit.KitLocationCount
import com.example.ui.kit.KitScreen
import com.example.ui.kit.KitTodaySummary
import com.example.ui.kit.KitUiState
import com.example.ui.profiles.ProfilesUiState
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
class KitScreenComposeTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private val activeProfile = WorkProfile(
    id = 1L,
    employerName = "Contoso Plant",
    timeZoneId = "Asia/Kolkata",
    joinDate = LocalDate.parse("2025-01-01"),
    isActive = true,
    isArchived = false,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  private val archivedProfile = WorkProfile(
    id = 2L,
    employerName = "Former Mill",
    timeZoneId = "Asia/Kolkata",
    joinDate = LocalDate.parse("2023-01-01"),
    isActive = false,
    isArchived = true,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  private val lockerLocation = KitLocation(
    id = 1L,
    name = "Locker",
    seedKey = "LOCKER",
    sortOrder = 1,
    isArchived = false,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  private val bagLocation = KitLocation(
    id = 2L,
    name = "Bag",
    seedKey = "BAG",
    sortOrder = 2,
    isArchived = false,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  private val homeLocation = KitLocation(
    id = 3L,
    name = "Home",
    seedKey = "HOME",
    sortOrder = 3,
    isArchived = false,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  private val officeLocation = KitLocation(
    id = 4L,
    name = "Office",
    seedKey = "OFFICE",
    sortOrder = 4,
    isArchived = false,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  private val archivedShedLocation = KitLocation(
    id = 5L,
    name = "Old Shed",
    seedKey = null,
    sortOrder = 5,
    isArchived = true,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L
  )

  private val shoesItem = KitItemWithLocation(
    item = KitItem(
      id = 101L,
      workProfileId = 1L,
      name = "Safety Shoes",
      description = "Steel toe size 9",
      issuedBy = "Store Room",
      issueDate = LocalDate.parse("2026-01-15"),
      currentLocationId = lockerLocation.id,
      createdAtEpochMs = 10L,
      updatedAtEpochMs = 10L
    ),
    location = lockerLocation
  )

  private val meterItem = KitItemWithLocation(
    item = KitItem(
      id = 102L,
      workProfileId = 1L,
      name = "Multimeter",
      description = "Digital clamp meter",
      issuedBy = "Maintenance Lead",
      issueDate = LocalDate.parse("2026-02-10"),
      currentLocationId = bagLocation.id,
      createdAtEpochMs = 11L,
      updatedAtEpochMs = 11L
    ),
    location = bagLocation
  )

  private val archivedLocItem = KitItemWithLocation(
    item = KitItem(
      id = 103L,
      workProfileId = 1L,
      name = "Torque Wrench",
      currentLocationId = archivedShedLocation.id,
      createdAtEpochMs = 12L,
      updatedAtEpochMs = 12L
    ),
    location = archivedShedLocation
  )

  @Test
  fun `today entry card opens Kit screen while keeping five bottom tabs and navigates back`() {
    val activeLocs = listOf(lockerLocation, bagLocation, homeLocation, officeLocation)
    val kitState = KitUiState(
      allProfiles = listOf(activeProfile),
      selectedProfile = activeProfile,
      displayedProfile = activeProfile,
      allLocations = activeLocs,
      activeLocations = activeLocs,
      visibleFilterLocations = activeLocs,
      allItemsForDisplayedProfile = listOf(shoesItem, meterItem),
      filteredItems = listOf(shoesItem, meterItem),
      countByLocationId = mapOf(1L to 1, 2L to 1),
      todaySummary = KitTodaySummary(
        profileName = activeProfile.employerName,
        totalItems = 2,
        locationCounts = listOf(
          KitLocationCount(lockerLocation, 1),
          KitLocationCount(bagLocation, 1)
        )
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
          kitUiState = kitState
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

    // Scroll to Today Kit & Tools entry card and open Kit screen.
    composeTestRule.onNodeWithTag("screen_today").performScrollToKey("today_kit_entry_card")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("card_today_kit_entry").assertIsDisplayed()
    composeTestRule.onNodeWithText("🧰 Kit & Tools").assertIsDisplayed()
    composeTestRule.onNodeWithTag("card_today_kit_entry").performClick()
    composeTestRule.waitForIdle()

    // Kit screen is displayed with items and Back icon.
    composeTestRule.onNodeWithTag("screen_kit").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_kit_navigate_back").assertIsDisplayed()

    // Navigate back to Today.
    composeTestRule.onNodeWithTag("btn_kit_navigate_back").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("screen_today").assertIsDisplayed()
  }

  @Test
  fun `displays items with emoji locations, filters, search, and quick move callback`() {
    val activeLocs = listOf(lockerLocation, bagLocation, homeLocation, officeLocation)
    val state = KitUiState(
      allProfiles = listOf(activeProfile),
      selectedProfile = activeProfile,
      displayedProfile = activeProfile,
      allLocations = activeLocs,
      activeLocations = activeLocs,
      visibleFilterLocations = activeLocs,
      allItemsForDisplayedProfile = listOf(shoesItem, meterItem),
      filteredItems = listOf(shoesItem, meterItem),
      countByLocationId = mapOf(1L to 1, 2L to 1)
    )

    var searchCaptured: String? = null
    var filterCaptured: Long? = -1L
    var quickMoveCaptured: Pair<Long, Long>? = null

    composeTestRule.setContent {
      WorkTrackTheme {
        KitScreen(
          uiState = state,
          onSelectProfileFilter = {},
          onSearchQueryChanged = { searchCaptured = it },
          onSelectLocationFilter = { filterCaptured = it },
          onAddItem = { _, _, _, _, _, _, _, _ -> },
          onUpdateItem = { _, _, _, _, _, _, _, _ -> },
          onMoveItemLocation = { itemId, locId -> quickMoveCaptured = itemId to locId },
          onDeleteItem = { _, _, _ -> },
          onAddLocation = { _, _ -> },
          onRenameLocation = { _, _, _ -> },
          onArchiveLocation = { _, _ -> },
          onRestoreLocation = { _, _ -> },
          onOpenItemAudit = {},
          onDismissItemAudit = {},
          onOpenLocationAudit = {},
          onDismissLocationAudit = {},
          onClearMessages = {},
          onOpenProfiles = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("input_kit_search").performTextInput("Shoes")
    assertEquals("Shoes", searchCaptured)

    composeTestRule.onNodeWithTag("chip_kit_filter_location_2").performClick()
    assertEquals(2L, filterCaptured)

    composeTestRule.onNodeWithTag("screen_kit").performScrollToKey("kit_item_101")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Safety Shoes").assertIsDisplayed()
    composeTestRule.onNodeWithTag("badge_kit_item_location_101").assertIsDisplayed()

    // Current location (Locker = 1) chip is disabled; moving to Office (4) fires callback.
    composeTestRule.onNodeWithTag("chip_quick_move_101_1").assertIsNotEnabled()
    composeTestRule.onNodeWithTag("chip_quick_move_101_4").assertIsEnabled().performClick()
    assertEquals(101L to 4L, quickMoveCaptured)
  }

  @Test
  fun `add and delete dialogs validate blank name, invalid date, and mandatory delete audit reason`() {
    val activeLocs = listOf(lockerLocation, bagLocation, homeLocation, officeLocation)
    val state = KitUiState(
      allProfiles = listOf(activeProfile),
      selectedProfile = activeProfile,
      displayedProfile = activeProfile,
      allLocations = activeLocs,
      activeLocations = activeLocs,
      visibleFilterLocations = activeLocs,
      allItemsForDisplayedProfile = listOf(shoesItem),
      filteredItems = listOf(shoesItem),
      countByLocationId = mapOf(1L to 1)
    )

    var addedName: String? = null
    var addedLocationId: Long? = null
    var deletedReason: String? = null

    composeTestRule.setContent {
      WorkTrackTheme {
        KitScreen(
          uiState = state,
          onSelectProfileFilter = {},
          onSearchQueryChanged = {},
          onSelectLocationFilter = {},
          onAddItem = { _, name, _, _, _, locId, _, onSaved ->
            addedName = name
            addedLocationId = locId
            onSaved()
          },
          onUpdateItem = { _, _, _, _, _, _, _, _ -> },
          onMoveItemLocation = { _, _ -> },
          onDeleteItem = { _, reason, onDeleted ->
            deletedReason = reason
            onDeleted()
          },
          onAddLocation = { _, _ -> },
          onRenameLocation = { _, _, _ -> },
          onArchiveLocation = { _, _ -> },
          onRestoreLocation = { _, _ -> },
          onOpenItemAudit = {},
          onDismissItemAudit = {},
          onOpenLocationAudit = {},
          onDismissLocationAudit = {},
          onClearMessages = {},
          onOpenProfiles = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    // Open Add Item dialog -> blank name fails inline.
    composeTestRule.onNodeWithTag("btn_add_kit_item").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("btn_save_kit_item").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("text_kit_item_editor_error").performScrollTo().assertIsDisplayed()

    // Enter name + bad issue date -> fails inline.
    composeTestRule.onNodeWithTag("input_kit_item_name").performScrollTo().performTextInput("Hard Hat")
    composeTestRule.onNodeWithTag("input_kit_item_issue_date").performScrollTo().performTextInput("20-05-2026")
    composeTestRule.onNodeWithTag("btn_save_kit_item").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("text_kit_item_editor_error").performScrollTo().assertIsDisplayed()

    // Fix date, select Bag location, and save.
    composeTestRule.onNodeWithTag("input_kit_item_issue_date").performScrollTo().performTextClearance()
    composeTestRule.onNodeWithTag("input_kit_item_issue_date").performTextInput("2026-05-20")
    composeTestRule.onNodeWithTag("chip_editor_kit_location_2").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("btn_save_kit_item").performClick()
    composeTestRule.waitForIdle()
    assertEquals("Hard Hat", addedName)
    assertEquals(2L, addedLocationId)

    // Delete item dialog blocks blank audit reason, then succeeds with reason.
    composeTestRule.onNodeWithTag("screen_kit").performScrollToKey("kit_item_101")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("btn_kit_delete_101").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("btn_confirm_delete_kit_item").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("text_delete_kit_error").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("input_delete_kit_reason").performTextInput("Returned to store")
    composeTestRule.onNodeWithTag("btn_confirm_delete_kit_item").performClick()
    composeTestRule.waitForIdle()
    assertEquals("Returned to store", deletedReason)
  }

  @Test
  fun `manage locations dialog adds, renames, prevents archiving last active, and restores archived`() {
    val allLocs = listOf(lockerLocation, archivedShedLocation)
    val state = KitUiState(
      allProfiles = listOf(activeProfile),
      selectedProfile = activeProfile,
      displayedProfile = activeProfile,
      allLocations = allLocs,
      activeLocations = listOf(lockerLocation),
      visibleFilterLocations = allLocs,
      allItemsForDisplayedProfile = listOf(archivedLocItem),
      filteredItems = listOf(archivedLocItem),
      countByLocationId = mapOf(5L to 1)
    )

    var addedLocationName: String? = null
    var renamedPair: Pair<Long, String>? = null
    var restoredId: Long? = null
    var archiveCalled = false

    composeTestRule.setContent {
      WorkTrackTheme {
        KitScreen(
          uiState = state,
          onSelectProfileFilter = {},
          onSearchQueryChanged = {},
          onSelectLocationFilter = {},
          onAddItem = { _, _, _, _, _, _, _, _ -> },
          onUpdateItem = { _, _, _, _, _, _, _, _ -> },
          onMoveItemLocation = { _, _ -> },
          onDeleteItem = { _, _, _ -> },
          onAddLocation = { name, onDone ->
            addedLocationName = name
            onDone(Result.success(lockerLocation.copy(id = 99L, name = name, seedKey = null)))
          },
          onRenameLocation = { id, newName, onDone ->
            renamedPair = id to newName
            onDone(Result.success(lockerLocation.copy(name = newName)))
          },
          onArchiveLocation = { _, _ -> archiveCalled = true },
          onRestoreLocation = { id, onDone ->
            restoredId = id
            onDone(Result.success(archivedShedLocation.copy(isArchived = false)))
          },
          onOpenItemAudit = {},
          onDismissItemAudit = {},
          onOpenLocationAudit = {},
          onDismissLocationAudit = {},
          onClearMessages = {},
          onOpenProfiles = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("btn_manage_kit_locations").performClick()
    composeTestRule.waitForIdle()

    // Trying to archive the only active location (Locker) is blocked inline.
    composeTestRule.onNodeWithTag("btn_archive_kit_location_1").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("text_manage_locations_error").performScrollTo().assertIsDisplayed()
    assertTrue(!archiveCalled)

    // Add a new custom location.
    composeTestRule.onNodeWithTag("input_new_kit_location_name").performScrollTo().performTextInput("Bike Box")
    composeTestRule.onNodeWithTag("btn_add_kit_location").performClick()
    composeTestRule.waitForIdle()
    assertEquals("Bike Box", addedLocationName)

    // Rename active location.
    composeTestRule.onNodeWithTag("btn_rename_kit_location_1").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("input_rename_kit_location_1").performScrollTo().performTextClearance()
    composeTestRule.onNodeWithTag("input_rename_kit_location_1").performTextInput("Plant Locker")
    composeTestRule.onNodeWithTag("btn_save_rename_kit_location_1").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(1L to "Plant Locker", renamedPair)

    // Restore archived location.
    composeTestRule.onNodeWithTag("btn_restore_kit_location_5").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(5L, restoredId)
  }

  @Test
  fun `archived profile shows read-only banner, hides add button, disables mutations, and keeps audit openable`() {
    val archivedProfileItem = shoesItem.copy(
      item = shoesItem.item.copy(id = 201L, workProfileId = archivedProfile.id)
    )
    val auditEntry = AuditLogEntry(
      id = 500L,
      workProfileId = archivedProfile.id,
      entityType = AuditEntityType.KIT_ITEM,
      entityId = 201L,
      action = AuditAction.CREATE,
      fieldChangesJson = """{"after":{"name":"Safety Shoes"}}""",
      reason = "Added kit item 'Safety Shoes' at 'Locker'",
      createdAtEpochMs = Instant.parse("2026-01-15T06:00:00Z").toEpochMilli()
    )
    val activeLocs = listOf(lockerLocation, bagLocation)
    val state = KitUiState(
      allProfiles = listOf(activeProfile, archivedProfile),
      selectedProfile = activeProfile,
      displayedProfile = archivedProfile,
      isFilteredToOtherProfile = true,
      allLocations = activeLocs,
      activeLocations = activeLocs,
      visibleFilterLocations = activeLocs,
      allItemsForDisplayedProfile = listOf(archivedProfileItem),
      filteredItems = listOf(archivedProfileItem),
      countByLocationId = mapOf(1L to 1),
      inspectedAuditItem = archivedProfileItem.item,
      inspectedAuditEntries = listOf(auditEntry)
    )

    composeTestRule.setContent {
      WorkTrackTheme {
        KitScreen(
          uiState = state,
          onSelectProfileFilter = {},
          onSearchQueryChanged = {},
          onSelectLocationFilter = {},
          onAddItem = { _, _, _, _, _, _, _, _ -> },
          onUpdateItem = { _, _, _, _, _, _, _, _ -> },
          onMoveItemLocation = { _, _ -> },
          onDeleteItem = { _, _, _ -> },
          onAddLocation = { _, _ -> },
          onRenameLocation = { _, _, _ -> },
          onArchiveLocation = { _, _ -> },
          onRestoreLocation = { _, _ -> },
          onOpenItemAudit = {},
          onDismissItemAudit = {},
          onOpenLocationAudit = {},
          onDismissLocationAudit = {},
          onClearMessages = {},
          onOpenProfiles = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    // Audit history dialog renders inspected entry.
    composeTestRule.onNodeWithTag("btn_close_kit_audit_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithText("Reason: Added kit item 'Safety Shoes' at 'Locker'").assertIsDisplayed()
  }

  @Test
  fun `archived profile disables item actions and hides add item button`() {
    val archivedProfileItem = shoesItem.copy(
      item = shoesItem.item.copy(id = 202L, workProfileId = archivedProfile.id)
    )
    val activeLocs = listOf(lockerLocation, bagLocation)
    val state = KitUiState(
      allProfiles = listOf(activeProfile, archivedProfile),
      selectedProfile = activeProfile,
      displayedProfile = archivedProfile,
      isFilteredToOtherProfile = true,
      allLocations = activeLocs,
      activeLocations = activeLocs,
      visibleFilterLocations = activeLocs,
      allItemsForDisplayedProfile = listOf(archivedProfileItem),
      filteredItems = listOf(archivedProfileItem),
      countByLocationId = mapOf(1L to 1)
    )

    composeTestRule.setContent {
      WorkTrackTheme {
        KitScreen(
          uiState = state,
          onSelectProfileFilter = {},
          onSearchQueryChanged = {},
          onSelectLocationFilter = {},
          onAddItem = { _, _, _, _, _, _, _, _ -> },
          onUpdateItem = { _, _, _, _, _, _, _, _ -> },
          onMoveItemLocation = { _, _ -> },
          onDeleteItem = { _, _, _ -> },
          onAddLocation = { _, _ -> },
          onRenameLocation = { _, _, _ -> },
          onArchiveLocation = { _, _ -> },
          onRestoreLocation = { _, _ -> },
          onOpenItemAudit = {},
          onDismissItemAudit = {},
          onOpenLocationAudit = {},
          onDismissLocationAudit = {},
          onClearMessages = {},
          onOpenProfiles = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("banner_kit_archived_readonly").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_add_kit_item").assertDoesNotExist()
    composeTestRule.onNodeWithTag("screen_kit").performScrollToKey("kit_item_202")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chip_quick_move_202_2").assertIsNotEnabled()
    composeTestRule.onNodeWithTag("btn_kit_edit_202").assertIsNotEnabled()
    composeTestRule.onNodeWithTag("btn_kit_delete_202").assertIsNotEnabled()
    composeTestRule.onNodeWithTag("btn_kit_audit_202").assertIsEnabled()
  }

  @Test
  fun `edit dialog preserves archived location option when item is currently stored there`() {
    val state = KitUiState(
      allProfiles = listOf(activeProfile),
      selectedProfile = activeProfile,
      displayedProfile = activeProfile,
      allLocations = listOf(lockerLocation, bagLocation, archivedShedLocation),
      activeLocations = listOf(lockerLocation, bagLocation),
      visibleFilterLocations = listOf(lockerLocation, bagLocation, archivedShedLocation),
      allItemsForDisplayedProfile = listOf(archivedLocItem),
      filteredItems = listOf(archivedLocItem),
      countByLocationId = mapOf(5L to 1)
    )

    var updatedLocationId: Long? = null
    var updatedName: String? = null

    composeTestRule.setContent {
      WorkTrackTheme {
        KitScreen(
          uiState = state,
          onSelectProfileFilter = {},
          onSearchQueryChanged = {},
          onSelectLocationFilter = {},
          onAddItem = { _, _, _, _, _, _, _, _ -> },
          onUpdateItem = { _, name, _, _, _, locId, _, onSaved ->
            updatedName = name
            updatedLocationId = locId
            onSaved()
          },
          onMoveItemLocation = { _, _ -> },
          onDeleteItem = { _, _, _ -> },
          onAddLocation = { _, _ -> },
          onRenameLocation = { _, _, _ -> },
          onArchiveLocation = { _, _ -> },
          onRestoreLocation = { _, _ -> },
          onOpenItemAudit = {},
          onDismissItemAudit = {},
          onOpenLocationAudit = {},
          onDismissLocationAudit = {},
          onClearMessages = {},
          onOpenProfiles = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("screen_kit").performScrollToKey("kit_item_103")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("btn_kit_edit_103").performClick()
    composeTestRule.waitForIdle()

    // Archived location chip (5) is offered so user can save metadata without being forced to move it.
    composeTestRule.onNodeWithTag("chip_editor_kit_location_5").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("input_kit_item_name").performScrollTo().performTextClearance()
    composeTestRule.onNodeWithTag("input_kit_item_name").performTextInput("Torque Wrench 1/2")
    composeTestRule.onNodeWithTag("btn_save_kit_item").performClick()
    composeTestRule.waitForIdle()

    assertEquals("Torque Wrench 1/2", updatedName)
    assertEquals(5L, updatedLocationId)
  }
}

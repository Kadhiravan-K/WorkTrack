package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.FoundationViewModel
import com.example.ui.WorkTrackRoot
import com.example.ui.attendance.AttendanceViewModel
import com.example.ui.commute.CommuteViewModel
import com.example.ui.kit.KitViewModel
import com.example.ui.leave.LeaveViewModel
import com.example.ui.profiles.ProfilesViewModel
import com.example.ui.theme.WorkTrackTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val container = (application as WorkTrackApp).container

    setContent {
      val foundationViewModel: FoundationViewModel = viewModel(
        factory = FoundationViewModel.Factory(container)
      )
      val profilesViewModel: ProfilesViewModel = viewModel(
        factory = ProfilesViewModel.Factory(container)
      )
      val attendanceViewModel: AttendanceViewModel = viewModel(
        factory = AttendanceViewModel.Factory(container)
      )
      val leaveViewModel: LeaveViewModel = viewModel(
        factory = LeaveViewModel.Factory(container)
      )
      val kitViewModel: KitViewModel = viewModel(
        factory = KitViewModel.Factory(container)
      )
      val commuteViewModel: CommuteViewModel = viewModel(
        factory = CommuteViewModel.Factory(container)
      )
      val uiState by foundationViewModel.uiState.collectAsStateWithLifecycle()
      val profilesUiState by profilesViewModel.uiState.collectAsStateWithLifecycle()
      val attendanceUiState by attendanceViewModel.uiState.collectAsStateWithLifecycle()
      val leaveUiState by leaveViewModel.uiState.collectAsStateWithLifecycle()
      val kitUiState by kitViewModel.uiState.collectAsStateWithLifecycle()
      val commuteUiState by commuteViewModel.uiState.collectAsStateWithLifecycle()

      WorkTrackTheme(themeMode = uiState.preferences.themeMode) {
        WorkTrackRoot(
          uiState = uiState,
          profilesUiState = profilesUiState,
          attendanceUiState = attendanceUiState,
          onSelectProfile = profilesViewModel::selectProfile,
          onSaveProfile = profilesViewModel::saveWorkProfile,
          onSetProfileArchived = profilesViewModel::setProfileArchived,
          onToggleShowArchivedProfiles = profilesViewModel::setShowArchivedProfiles,
          onSaveShiftTemplate = profilesViewModel::saveShiftTemplate,
          onSetShiftTemplateArchived = profilesViewModel::setShiftTemplateArchived,
          onToggleShowArchivedShifts = profilesViewModel::setShowArchivedShifts,
          onRequestPolicyPreview = { candidate, autoClose, reason ->
            profilesViewModel.requestPolicyPreview(candidate, autoClose, reason)
          },
          onConfirmPolicySave = { action, reason, onSaved ->
            profilesViewModel.confirmPolicySave(action, reason) { onSaved() }
          },
          onDismissPolicyConfirmation = profilesViewModel::dismissPendingPolicyConfirmation,
          onThemeModeSelected = foundationViewModel::setThemeMode,
          onUse24HourClockChanged = foundationViewModel::setUse24HourClock,
          onClearProfileMessages = profilesViewModel::clearMessages,
          onSelectAttendanceHistoryProfile = { profileId ->
            attendanceViewModel.setHistoryFilterProfile(profileId)
            leaveViewModel.setFilterProfile(profileId)
          },
          onClockIn = { shiftId -> attendanceViewModel.clockIn(shiftId) },
          onClockOut = { attendanceViewModel.clockOut() },
          onAddPastSession = { profileId, shiftId, inMs, inOff, outMs, outOff, workedOv, otOv, canteen, notes, reason, onSaved ->
            attendanceViewModel.addPastSession(
              workProfileId = profileId,
              shiftTemplateId = shiftId,
              clockInEpochMs = inMs,
              clockInOffsetSeconds = inOff,
              clockOutEpochMs = outMs,
              clockOutOffsetSeconds = outOff,
              overrideWorkedMinutes = workedOv,
              overrideOvertimeMinutes = otOv,
              overrideStatus = null,
              canteenUsedCount = canteen,
              notes = notes,
              auditReason = reason,
              onSaved = onSaved
            )
          },
          onCorrectAttendanceSession = { sessionId, shiftId, inMs, inOff, outMs, outOff, workedOv, otOv, statusOv, canteen, notes, reason, onSaved ->
            attendanceViewModel.correctSession(
              sessionId = sessionId,
              shiftTemplateId = shiftId,
              clockInEpochMs = inMs,
              clockInOffsetSeconds = inOff,
              clockOutEpochMs = outMs,
              clockOutOffsetSeconds = outOff,
              overrideWorkedMinutes = workedOv,
              overrideOvertimeMinutes = otOv,
              overrideStatus = statusOv,
              canteenUsedCount = canteen,
              notes = notes,
              auditReason = reason,
              onSaved = onSaved
            )
          },
          onOpenAttendanceAudit = attendanceViewModel::openAuditForSession,
          onDismissAttendanceAudit = attendanceViewModel::dismissAuditDialog,
          onClearAttendanceMessages = attendanceViewModel::clearMessages,
          leaveUiState = leaveUiState,
          onSelectLeaveYear = leaveViewModel::setSelectedYear,
          onAddLeave = leaveViewModel::addLeave,
          onEarnCompOffFromAttendance = leaveViewModel::earnCompOffFromAttendance,
          onUpdateLeave = leaveViewModel::updateLeave,
          onRemoveLeave = leaveViewModel::removeLeave,
          onOpenLeaveAudit = leaveViewModel::openAuditForLeave,
          onDismissLeaveAudit = leaveViewModel::dismissAuditDialog,
          onClearLeaveMessages = leaveViewModel::clearMessages,
          kitUiState = kitUiState,
          onSelectKitProfileFilter = kitViewModel::setFilterProfile,
          onKitSearchQueryChanged = kitViewModel::setSearchQuery,
          onSelectKitLocationFilter = kitViewModel::setLocationFilter,
          onAddKitItem = kitViewModel::addItem,
          onUpdateKitItem = kitViewModel::updateItem,
          onMoveKitItemLocation = kitViewModel::moveItemLocation,
          onDeleteKitItem = kitViewModel::deleteItem,
          onAddKitLocation = kitViewModel::addLocation,
          onRenameKitLocation = kitViewModel::renameLocation,
          onArchiveKitLocation = kitViewModel::archiveLocation,
          onRestoreKitLocation = kitViewModel::restoreLocation,
          onOpenKitItemAudit = kitViewModel::openAuditForItem,
          onDismissKitItemAudit = kitViewModel::dismissItemAuditDialog,
          onOpenKitLocationAudit = kitViewModel::openAuditForLocation,
          onDismissKitLocationAudit = kitViewModel::dismissLocationAuditDialog,
          onClearKitMessages = kitViewModel::clearMessages,
          commuteUiState = commuteUiState,
          onSelectCommuteProfileFilter = commuteViewModel::setFilterProfile,
          onCommuteSearchQueryChanged = commuteViewModel::setSearchQuery,
          onSaveDailyCommute = commuteViewModel::saveDailyCommute,
          onDeleteDailyCommute = commuteViewModel::deleteDailyCommute,
          onAddCommutePlace = commuteViewModel::addPlace,
          onRenameCommutePlace = commuteViewModel::renamePlace,
          onArchiveCommutePlace = commuteViewModel::archivePlace,
          onRestoreCommutePlace = commuteViewModel::restorePlace,
          onAddCommuteMode = commuteViewModel::addMode,
          onRenameCommuteMode = commuteViewModel::renameMode,
          onArchiveCommuteMode = commuteViewModel::archiveMode,
          onRestoreCommuteMode = commuteViewModel::restoreMode,
          onOpenCommuteRecordAudit = commuteViewModel::openAuditForRecord,
          onDismissCommuteRecordAudit = commuteViewModel::dismissRecordAuditDialog,
          onOpenCommutePlaceAudit = commuteViewModel::openAuditForPlace,
          onDismissCommutePlaceAudit = commuteViewModel::dismissPlaceAuditDialog,
          onOpenCommuteModeAudit = commuteViewModel::openAuditForMode,
          onDismissCommuteModeAudit = commuteViewModel::dismissModeAuditDialog,
          onClearCommuteMessages = commuteViewModel::clearMessages
        )
      }
    }
  }
}

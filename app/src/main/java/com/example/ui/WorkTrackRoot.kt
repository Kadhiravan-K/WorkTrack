package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.domain.commute.CommuteJourneyInput
import com.example.domain.commute.CommuteMode
import com.example.domain.commute.CommutePlace
import com.example.domain.commute.DailyCommuteRecord
import com.example.domain.kit.KitItem
import com.example.domain.kit.KitLocation
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.DayFraction
import com.example.domain.model.LeaveRecord
import com.example.domain.model.LeaveType
import com.example.domain.model.PolicyVersion
import com.example.domain.model.ShiftTemplate
import com.example.domain.model.ThemeMode
import com.example.domain.model.WorkProfile
import com.example.domain.policy.BackdatedPolicyAction
import com.example.ui.attendance.AttendanceScreen
import com.example.ui.attendance.AttendanceUiState
import com.example.ui.commute.CommuteScreen
import com.example.ui.commute.CommuteUiState
import com.example.ui.kit.KitScreen
import com.example.ui.kit.KitUiState
import com.example.ui.leave.LeaveUiState
import com.example.ui.navigation.ROUTE_COMMUTE
import com.example.ui.navigation.ROUTE_KIT
import com.example.ui.navigation.WorkTrackDestination
import com.example.ui.profiles.ProfilesScreen
import com.example.ui.profiles.ProfilesUiState
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkTrackRoot(
  uiState: FoundationUiState,
  profilesUiState: ProfilesUiState,
  attendanceUiState: AttendanceUiState,
  onSelectProfile: (Long) -> Unit,
  onSaveProfile: (WorkProfile, String, () -> Unit) -> Unit,
  onSetProfileArchived: (WorkProfile, Boolean, String) -> Unit,
  onToggleShowArchivedProfiles: (Boolean) -> Unit,
  onSaveShiftTemplate: (ShiftTemplate, String, () -> Unit) -> Unit,
  onSetShiftTemplateArchived: (ShiftTemplate, Boolean, String) -> Unit,
  onToggleShowArchivedShifts: (Boolean) -> Unit,
  onRequestPolicyPreview: (PolicyVersion, Boolean, String) -> Unit,
  onConfirmPolicySave: (BackdatedPolicyAction, String, () -> Unit) -> Unit,
  onDismissPolicyConfirmation: () -> Unit,
  onThemeModeSelected: (ThemeMode) -> Unit,
  onUse24HourClockChanged: (Boolean) -> Unit,
  onClearProfileMessages: () -> Unit,
  onSelectAttendanceHistoryProfile: (Long?) -> Unit,
  onClockIn: (Long?) -> Unit,
  onClockOut: () -> Unit,
  onAddPastSession: (
    Long, Long?, Long, Int, Long, Int, Int?, Int?, Int?, String?, String, () -> Unit
  ) -> Unit,
  onCorrectAttendanceSession: (
    Long, Long?, Long, Int, Long?, Int?, Int?, Int?, AttendanceStatus?, Int, String?, String, () -> Unit
  ) -> Unit,
  onOpenAttendanceAudit: (AttendanceRecord) -> Unit,
  onDismissAttendanceAudit: () -> Unit,
  onClearAttendanceMessages: () -> Unit,
  leaveUiState: LeaveUiState = LeaveUiState(),
  onSelectLeaveYear: (Int) -> Unit = {},
  onAddLeave: (
    Long, LocalDate, LeaveType, String?, DayFraction, LocalDate?, String?, String?, () -> Unit
  ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
  onEarnCompOffFromAttendance: (
    Long, Long, DayFraction, LocalDate?, String?, String?, () -> Unit
  ) -> Unit = { _, _, _, _, _, _, _ -> },
  onUpdateLeave: (
    Long, LocalDate, LeaveType, String?, DayFraction, LocalDate?, String?, String, () -> Unit
  ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
  onRemoveLeave: (Long, String, () -> Unit) -> Unit = { _, _, _ -> },
  onOpenLeaveAudit: (LeaveRecord) -> Unit = {},
  onDismissLeaveAudit: () -> Unit = {},
  onClearLeaveMessages: () -> Unit = {},
  kitUiState: KitUiState = KitUiState(),
  onSelectKitProfileFilter: (Long?) -> Unit = {},
  onKitSearchQueryChanged: (String) -> Unit = {},
  onSelectKitLocationFilter: (Long?) -> Unit = {},
  onAddKitItem: (Long, String, String?, String?, LocalDate?, Long, String?, () -> Unit) -> Unit = { _, _, _, _, _, _, _, _ -> },
  onUpdateKitItem: (Long, String, String?, String?, LocalDate?, Long, String?, () -> Unit) -> Unit = { _, _, _, _, _, _, _, _ -> },
  onMoveKitItemLocation: (Long, Long) -> Unit = { _, _ -> },
  onDeleteKitItem: (Long, String, () -> Unit) -> Unit = { _, _, _ -> },
  onAddKitLocation: (String, (Result<KitLocation>) -> Unit) -> Unit = { _, _ -> },
  onRenameKitLocation: (Long, String, (Result<KitLocation>) -> Unit) -> Unit = { _, _, _ -> },
  onArchiveKitLocation: (Long, (Result<KitLocation>) -> Unit) -> Unit = { _, _ -> },
  onRestoreKitLocation: (Long, (Result<KitLocation>) -> Unit) -> Unit = { _, _ -> },
  onOpenKitItemAudit: (KitItem) -> Unit = {},
  onDismissKitItemAudit: () -> Unit = {},
  onOpenKitLocationAudit: (KitLocation) -> Unit = {},
  onDismissKitLocationAudit: () -> Unit = {},
  onClearKitMessages: () -> Unit = {},
  commuteUiState: CommuteUiState = CommuteUiState(),
  onSelectCommuteProfileFilter: (Long?) -> Unit = {},
  onCommuteSearchQueryChanged: (String) -> Unit = {},
  onSaveDailyCommute: (Long?, Long, LocalDate, CommuteJourneyInput?, CommuteJourneyInput?, String?, () -> Unit) -> Unit = { _, _, _, _, _, _, _ -> },
  onDeleteDailyCommute: (Long, String, () -> Unit) -> Unit = { _, _, _ -> },
  onAddCommutePlace: (String, (Result<CommutePlace>) -> Unit) -> Unit = { _, _ -> },
  onRenameCommutePlace: (Long, String, (Result<CommutePlace>) -> Unit) -> Unit = { _, _, _ -> },
  onArchiveCommutePlace: (Long, (Result<CommutePlace>) -> Unit) -> Unit = { _, _ -> },
  onRestoreCommutePlace: (Long, (Result<CommutePlace>) -> Unit) -> Unit = { _, _ -> },
  onAddCommuteMode: (String, (Result<CommuteMode>) -> Unit) -> Unit = { _, _ -> },
  onRenameCommuteMode: (Long, String, (Result<CommuteMode>) -> Unit) -> Unit = { _, _, _ -> },
  onArchiveCommuteMode: (Long, (Result<CommuteMode>) -> Unit) -> Unit = { _, _ -> },
  onRestoreCommuteMode: (Long, (Result<CommuteMode>) -> Unit) -> Unit = { _, _ -> },
  onOpenCommuteRecordAudit: (DailyCommuteRecord) -> Unit = {},
  onDismissCommuteRecordAudit: () -> Unit = {},
  onOpenCommutePlaceAudit: (CommutePlace) -> Unit = {},
  onDismissCommutePlaceAudit: () -> Unit = {},
  onOpenCommuteModeAudit: (CommuteMode) -> Unit = {},
  onDismissCommuteModeAudit: () -> Unit = {},
  onClearCommuteMessages: () -> Unit = {}
) {
  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = navBackStackEntry?.destination
  val isKitRoute = currentDestination?.route == ROUTE_KIT
  val isCommuteRoute = currentDestination?.route == ROUTE_COMMUTE
  val isTodaySubRoute = isKitRoute || isCommuteRoute

  val navigateTo: (WorkTrackDestination) -> Unit = { destination ->
    navController.navigate(destination.route) {
      popUpTo(navController.graph.findStartDestination().id) {
        saveState = true
      }
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavRail = maxWidth >= 600.dp

    Row(modifier = Modifier.fillMaxSize()) {
      if (useNavRail) {
        NavigationRail(
          containerColor = MaterialTheme.colorScheme.surfaceContainer,
          modifier = Modifier.fillMaxHeight()
        ) {
          Spacer(modifier = Modifier.height(12.dp))
          WorkTrackDestination.entries.forEach { dest ->
            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true ||
              (dest == WorkTrackDestination.TODAY && isTodaySubRoute)
            NavigationRailItem(
              selected = selected,
              onClick = { navigateTo(dest) },
              icon = {
                Icon(
                  imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                  contentDescription = stringResource(dest.labelRes)
                )
              },
              label = { Text(text = stringResource(dest.labelRes), maxLines = 1, overflow = TextOverflow.Ellipsis) },
              modifier = Modifier.testTag(dest.testTag)
            )
          }
        }
      }

      Scaffold(
        modifier = Modifier.weight(1f),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
          TopAppBar(
            navigationIcon = {
              if (isTodaySubRoute) {
                IconButton(
                  onClick = { navController.popBackStack() },
                  modifier = Modifier.testTag(
                    if (isKitRoute) "btn_kit_navigate_back" else "btn_commute_navigate_back"
                  )
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(
                      if (isKitRoute) R.string.kit_back_content_description else R.string.commute_back_content_description
                    )
                  )
                }
              }
            },
            title = {
              Column {
                Text(
                  text = when {
                    isKitRoute -> stringResource(R.string.kit_today_card_title)
                    isCommuteRoute -> stringResource(R.string.commute_today_card_title)
                    else -> stringResource(R.string.app_name)
                  },
                  style = MaterialTheme.typography.titleLarge
                )
                Text(
                  text = profilesUiState.selectedProfile?.let {
                    "${it.employerName} • ${it.timeZoneId}"
                  } ?: stringResource(R.string.app_tagline),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            },
            actions = {
              Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                  .padding(end = 12.dp)
                  .testTag("offline_status_badge")
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                  Icon(
                    imageVector = Icons.Outlined.CloudOff,
                    contentDescription = stringResource(R.string.badge_offline_only),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(16.dp)
                  )
                  Text(
                    text = stringResource(R.string.badge_offline_only),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                  )
                }
              }
            },
            colors = TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.surface
            )
          )
        },
        bottomBar = {
          if (!useNavRail) {
            NavigationBar(
              containerColor = MaterialTheme.colorScheme.surfaceContainer
            ) {
              WorkTrackDestination.entries.forEach { dest ->
                val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true ||
                  (dest == WorkTrackDestination.TODAY && isTodaySubRoute)
                NavigationBarItem(
                  selected = selected,
                  onClick = { navigateTo(dest) },
                  icon = {
                    Icon(
                      imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                      contentDescription = stringResource(dest.labelRes)
                    )
                  },
                  label = {
                    Text(
                      text = stringResource(dest.labelRes),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  },
                  modifier = Modifier.testTag(dest.testTag)
                )
              }
            }
          }
        }
      ) { innerPadding ->
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding),
          contentAlignment = Alignment.TopCenter
        ) {
          NavHost(
            navController = navController,
            startDestination = WorkTrackDestination.TODAY.route,
            modifier = Modifier
              .fillMaxSize()
              .widthIn(max = 680.dp)
          ) {
            composable(WorkTrackDestination.TODAY.route) {
              TodayOverviewScreen(
                uiState = uiState,
                profilesUiState = profilesUiState,
                attendanceUiState = attendanceUiState,
                onClockIn = onClockIn,
                onClockOut = onClockOut,
                onOpenAttendance = { navigateTo(WorkTrackDestination.ATTENDANCE) },
                onOpenProfiles = { navigateTo(WorkTrackDestination.PROFILES) },
                kitSummary = kitUiState.todaySummary,
                onOpenKit = {
                  navController.navigate(ROUTE_KIT) {
                    launchSingleTop = true
                  }
                },
                commuteSummary = commuteUiState.todaySummary,
                onOpenCommute = {
                  navController.navigate(ROUTE_COMMUTE) {
                    launchSingleTop = true
                  }
                }
              )
            }
            composable(ROUTE_KIT) {
              KitScreen(
                uiState = kitUiState,
                onSelectProfileFilter = onSelectKitProfileFilter,
                onSearchQueryChanged = onKitSearchQueryChanged,
                onSelectLocationFilter = onSelectKitLocationFilter,
                onAddItem = onAddKitItem,
                onUpdateItem = onUpdateKitItem,
                onMoveItemLocation = onMoveKitItemLocation,
                onDeleteItem = onDeleteKitItem,
                onAddLocation = onAddKitLocation,
                onRenameLocation = onRenameKitLocation,
                onArchiveLocation = onArchiveKitLocation,
                onRestoreLocation = onRestoreKitLocation,
                onOpenItemAudit = onOpenKitItemAudit,
                onDismissItemAudit = onDismissKitItemAudit,
                onOpenLocationAudit = onOpenKitLocationAudit,
                onDismissLocationAudit = onDismissKitLocationAudit,
                onClearMessages = onClearKitMessages,
                onOpenProfiles = { navigateTo(WorkTrackDestination.PROFILES) }
              )
            }
            composable(ROUTE_COMMUTE) {
              CommuteScreen(
                uiState = commuteUiState,
                onSelectProfileFilter = onSelectCommuteProfileFilter,
                onSearchQueryChanged = onCommuteSearchQueryChanged,
                onSaveDailyCommute = onSaveDailyCommute,
                onDeleteDailyCommute = onDeleteDailyCommute,
                onAddPlace = onAddCommutePlace,
                onRenamePlace = onRenameCommutePlace,
                onArchivePlace = onArchiveCommutePlace,
                onRestorePlace = onRestoreCommutePlace,
                onAddMode = onAddCommuteMode,
                onRenameMode = onRenameCommuteMode,
                onArchiveMode = onArchiveCommuteMode,
                onRestoreMode = onRestoreCommuteMode,
                onOpenRecordAudit = onOpenCommuteRecordAudit,
                onDismissRecordAudit = onDismissCommuteRecordAudit,
                onOpenPlaceAudit = onOpenCommutePlaceAudit,
                onDismissPlaceAudit = onDismissCommutePlaceAudit,
                onOpenModeAudit = onOpenCommuteModeAudit,
                onDismissModeAudit = onDismissCommuteModeAudit,
                onClearMessages = onClearCommuteMessages,
                onOpenProfiles = { navigateTo(WorkTrackDestination.PROFILES) }
              )
            }
            composable(WorkTrackDestination.ATTENDANCE.route) {
              AttendanceScreen(
                uiState = attendanceUiState,
                onSelectHistoryProfile = onSelectAttendanceHistoryProfile,
                onClockIn = onClockIn,
                onClockOut = onClockOut,
                onAddPastSession = onAddPastSession,
                onCorrectSession = onCorrectAttendanceSession,
                onOpenAudit = onOpenAttendanceAudit,
                onDismissAudit = onDismissAttendanceAudit,
                onClearMessages = onClearAttendanceMessages,
                onOpenProfiles = { navigateTo(WorkTrackDestination.PROFILES) },
                leaveUiState = leaveUiState,
                onSelectLeaveYear = onSelectLeaveYear,
                onAddLeave = onAddLeave,
                onEarnCompOffFromAttendance = onEarnCompOffFromAttendance,
                onUpdateLeave = onUpdateLeave,
                onRemoveLeave = onRemoveLeave,
                onOpenLeaveAudit = onOpenLeaveAudit,
                onDismissLeaveAudit = onDismissLeaveAudit,
                onClearLeaveMessages = onClearLeaveMessages
              )
            }
            composable(WorkTrackDestination.SALARY.route) {
              PhaseReadinessScreen(
                icon = WorkTrackDestination.SALARY.selectedIcon,
                title = stringResource(R.string.section_salary_title),
                description = stringResource(R.string.section_salary_body),
                phaseTag = "Phase 5 • Salary Cycles & Reconciliation",
                screenTestTag = "screen_salary"
              )
            }
            composable(WorkTrackDestination.EPFO.route) {
              PhaseReadinessScreen(
                icon = WorkTrackDestination.EPFO.selectedIcon,
                title = stringResource(R.string.section_epfo_title),
                description = stringResource(R.string.section_epfo_body),
                phaseTag = "Phase 6 • EPFO Passbook Tracker",
                screenTestTag = "screen_epfo"
              )
            }
            composable(WorkTrackDestination.PROFILES.route) {
              ProfilesScreen(
                uiState = profilesUiState,
                onSelectProfile = onSelectProfile,
                onSaveProfile = onSaveProfile,
                onSetProfileArchived = onSetProfileArchived,
                onToggleShowArchivedProfiles = onToggleShowArchivedProfiles,
                onSaveShiftTemplate = onSaveShiftTemplate,
                onSetShiftTemplateArchived = onSetShiftTemplateArchived,
                onToggleShowArchivedShifts = onToggleShowArchivedShifts,
                onRequestPolicyPreview = onRequestPolicyPreview,
                onConfirmPolicySave = onConfirmPolicySave,
                onDismissPolicyConfirmation = onDismissPolicyConfirmation,
                onThemeModeSelected = onThemeModeSelected,
                onUse24HourClockChanged = onUse24HourClockChanged,
                onClearMessages = onClearProfileMessages
              )
            }
          }
        }
      }
    }
  }
}

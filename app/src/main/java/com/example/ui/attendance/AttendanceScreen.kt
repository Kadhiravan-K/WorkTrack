package com.example.ui.attendance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.DayFraction
import com.example.domain.model.LeaveRecord
import com.example.domain.model.LeaveType
import com.example.domain.policy.PolicyValidator
import com.example.ui.leave.CreditCompOffConfirmDialog
import com.example.ui.leave.LeaveLedgerSection
import com.example.ui.leave.LeaveUiState
import java.time.LocalDate

enum class AttendanceTabSection {
  SESSIONS,
  LEAVE_AND_COMP_OFF
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AttendanceScreen(
  uiState: AttendanceUiState,
  onSelectHistoryProfile: (Long?) -> Unit,
  onClockIn: (Long?) -> Unit,
  onClockOut: () -> Unit,
  onAddPastSession: (
    workProfileId: Long,
    shiftTemplateId: Long?,
    clockInEpochMs: Long,
    clockInOffsetSeconds: Int,
    clockOutEpochMs: Long,
    clockOutOffsetSeconds: Int,
    overrideWorkedMinutes: Int?,
    overrideOvertimeMinutes: Int?,
    canteenUsedCount: Int?,
    notes: String?,
    auditReason: String,
    onSaved: () -> Unit
  ) -> Unit,
  onCorrectSession: (
    sessionId: Long,
    shiftTemplateId: Long?,
    clockInEpochMs: Long,
    clockInOffsetSeconds: Int,
    clockOutEpochMs: Long?,
    clockOutOffsetSeconds: Int?,
    overrideWorkedMinutes: Int?,
    overrideOvertimeMinutes: Int?,
    overrideStatus: AttendanceStatus?,
    canteenUsedCount: Int,
    notes: String?,
    auditReason: String,
    onSaved: () -> Unit
  ) -> Unit,
  onOpenAudit: (AttendanceRecord) -> Unit,
  onDismissAudit: () -> Unit,
  onClearMessages: () -> Unit,
  onOpenProfiles: () -> Unit,
  leaveUiState: LeaveUiState? = null,
  onSelectLeaveYear: (Int) -> Unit = {},
  onAddLeave: (
    workProfileId: Long,
    date: LocalDate,
    leaveType: LeaveType,
    customTypeName: String?,
    dayFraction: DayFraction,
    expiresOnOverride: LocalDate?,
    reason: String?,
    auditReason: String?,
    onSaved: () -> Unit
  ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
  onEarnCompOffFromAttendance: (
    workProfileId: Long,
    attendanceId: Long,
    dayFraction: DayFraction,
    expiresOnOverride: LocalDate?,
    reason: String?,
    auditReason: String?,
    onSaved: () -> Unit
  ) -> Unit = { _, _, _, _, _, _, _ -> },
  onUpdateLeave: (
    leaveId: Long,
    date: LocalDate,
    leaveType: LeaveType,
    customTypeName: String?,
    dayFraction: DayFraction,
    expiresOnOverride: LocalDate?,
    reason: String?,
    auditReason: String,
    onSaved: () -> Unit
  ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
  onRemoveLeave: (
    leaveId: Long,
    auditReason: String,
    onRemoved: () -> Unit
  ) -> Unit = { _, _, _ -> },
  onOpenLeaveAudit: (LeaveRecord) -> Unit = {},
  onDismissLeaveAudit: () -> Unit = {},
  onClearLeaveMessages: () -> Unit = {}
) {
  var activeSection by rememberSaveable { mutableStateOf(AttendanceTabSection.SESSIONS) }
  var editingSession by remember { mutableStateOf<AttendanceRecord?>(null) }
  var showAddPastDialog by remember { mutableStateOf(false) }
  var creditTargetSession by remember { mutableStateOf<AttendanceRecord?>(null) }

  Column(modifier = Modifier.fillMaxSize()) {
    if (leaveUiState != null) {
      SingleChoiceSegmentedButtonRow(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 10.dp)
          .testTag("switch_attendance_section")
      ) {
        SegmentedButton(
          selected = activeSection == AttendanceTabSection.SESSIONS,
          onClick = { activeSection = AttendanceTabSection.SESSIONS },
          shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("tab_attendance_sessions")
        ) {
          Text(stringResource(R.string.tab_attendance_sessions))
        }
        SegmentedButton(
          selected = activeSection == AttendanceTabSection.LEAVE_AND_COMP_OFF,
          onClick = { activeSection = AttendanceTabSection.LEAVE_AND_COMP_OFF },
          shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("tab_attendance_leave")
        ) {
          Text(stringResource(R.string.tab_attendance_leave))
        }
      }
    }

    if (activeSection == AttendanceTabSection.LEAVE_AND_COMP_OFF && leaveUiState != null) {
      LeaveLedgerSection(
        uiState = leaveUiState,
        onSelectProfileFilter = onSelectHistoryProfile,
        onSelectYear = onSelectLeaveYear,
        onAddLeave = onAddLeave,
        onUpdateLeave = onUpdateLeave,
        onRemoveLeave = onRemoveLeave,
        onOpenAudit = onOpenLeaveAudit,
        onDismissAudit = onDismissLeaveAudit,
        onClearMessages = onClearLeaveMessages,
        onOpenProfiles = onOpenProfiles,
        modifier = Modifier.weight(1f)
      )
    } else {
      LazyColumn(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .testTag("screen_attendance"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
      ) {
        uiState.feedbackMessage?.let { msg ->
          item(key = "attendance_feedback") {
            StatusMessageBanner(
              message = msg,
              isError = false,
              onDismiss = onClearMessages,
              tag = "banner_attendance_feedback"
            )
          }
        }

        uiState.errorMessage?.let { err ->
          item(key = "attendance_error") {
            StatusMessageBanner(
              message = err,
              isError = true,
              onDismiss = onClearMessages,
              tag = "banner_attendance_error"
            )
          }
        }

        leaveUiState?.feedbackMessage?.let { msg ->
          item(key = "session_comp_off_feedback") {
            StatusMessageBanner(
              message = msg,
              isError = false,
              onDismiss = onClearLeaveMessages,
              tag = "banner_session_comp_off_feedback"
            )
          }
        }

        leaveUiState?.errorMessage?.let { err ->
          item(key = "session_comp_off_error") {
            StatusMessageBanner(
              message = err,
              isError = true,
              onDismiss = onClearLeaveMessages,
              tag = "banner_session_comp_off_error"
            )
          }
        }

        item(key = "quick_attendance_action") {
          QuickAttendanceActionCard(
            selectedProfile = uiState.selectedProfile,
            openSession = uiState.openSessionForSelectedProfile,
            otherOpenProfileNames = uiState.otherOpenProfileNames,
            activeShifts = uiState.activeShiftsForSelected,
            activePolicyToday = uiState.activePolicyTodayForSelected,
            use24HourClock = uiState.preferences.use24HourClock,
            onClockIn = onClockIn,
            onClockOut = onClockOut,
            onOpenProfiles = onOpenProfiles
          )
        }

        if (uiState.selectedProfile != null) {
          item(key = "secondary_add_past_action") {
            OutlinedButton(
              onClick = { showAddPastDialog = true },
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("btn_open_add_past_session")
            ) {
              Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = "Add Past Session",
                modifier = Modifier.size(18.dp)
              )
              Text(
                text = "Add Past Session (Audit Required)",
                modifier = Modifier.padding(start = 6.dp)
              )
            }
          }
        }

        if (uiState.allProfiles.isNotEmpty()) {
          item(key = "history_profile_filter") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                text = "Attendance History Filter",
                style = MaterialTheme.typography.titleMedium
              )
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                uiState.allProfiles.forEach { profile ->
                  val isDisplayed = uiState.displayedProfile?.id == profile.id
                  val label = buildString {
                    append(profile.employerName)
                    if (profile.isArchived) append(" (Archived)")
                  }
                  FilterChip(
                    selected = isDisplayed,
                    onClick = {
                      val targetFilter = if (profile.id == uiState.selectedProfile?.id) null else profile.id
                      onSelectHistoryProfile(targetFilter)
                    },
                    label = { Text(label) },
                    modifier = Modifier.testTag("chip_history_profile_${profile.id}")
                  )
                }
              }
              if (uiState.isHistoryFilteredToOtherProfile && uiState.displayedProfile != null) {
                Text(
                  text = "Viewing history for '${uiState.displayedProfile.employerName}'. Live Clock In/Out still applies to '${uiState.selectedProfile?.employerName ?: "none"}'.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
          }
        }

        item(key = "history_heading") {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = "Recorded Sessions (${uiState.displayedSessions.size})",
              style = MaterialTheme.typography.titleSmall
            )
            Text(
              text = "Newest first",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }

        if (uiState.displayedSessions.isEmpty()) {
          item(key = "empty_history") {
            Card(
              colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer
              ),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("card_attendance_empty")
            ) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Text(
                  text = "No attendance sessions recorded yet",
                  style = MaterialTheme.typography.titleSmall
                )
                Text(
                  text = "Tap Clock In Now to record a live fixed timestamp, or use Add Past Session to enter a missed shift with an audit reason.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
          }
        } else {
          items(
            items = uiState.displayedSessions,
            key = { it.id }
          ) { session ->
            val isCredited = leaveUiState != null && session.id in leaveUiState.creditedAttendanceIds
            val policyForDate = leaveUiState?.let {
              PolicyValidator.resolveForDate(it.displayedPolicies, session.workDate)
            }
            val displayedArchived = uiState.displayedProfile?.isArchived == true
            val canCreditCompOff = leaveUiState != null &&
              !displayedArchived &&
              session.status == AttendanceStatus.WORK_ON_OFF_DAY &&
              policyForDate?.compOffEnabled == true

            AttendanceSessionCard(
              session = session,
              shiftName = session.shiftTemplateId?.let { uiState.shiftNameById[it] },
              policyVersionNumber = uiState.policyVersionNumberById[session.policyVersionId],
              isLockedBySalaryCycle = session.id in uiState.lockedSessionIds,
              use24HourClock = uiState.preferences.use24HourClock,
              onCorrect = { editingSession = session },
              onViewAudit = { onOpenAudit(session) },
              canCreditCompOff = canCreditCompOff,
              isCompOffCredited = isCredited,
              onRequestCreditCompOff = if (canCreditCompOff && !isCredited) {
                { creditTargetSession = session }
              } else {
                null
              }
            )
          }
        }
      }
    }
  }

  editingSession?.let { target ->
    AttendanceCorrectionDialog(
      session = target,
      shifts = uiState.displayedShifts,
      use24HourClock = uiState.preferences.use24HourClock,
      onDismiss = { editingSession = null },
      onSave = { shiftId, inMs, inOffset, outMs, outOffset, workedOv, otOv, statusOv, canteen, notes, reason ->
        onCorrectSession(
          target.id,
          shiftId,
          inMs,
          inOffset,
          outMs,
          outOffset,
          workedOv,
          otOv,
          statusOv,
          canteen,
          notes,
          reason
        ) {
          editingSession = null
        }
      }
    )
  }

  val selectedForPast = uiState.selectedProfile
  if (showAddPastDialog && selectedForPast != null) {
    AddPastSessionDialog(
      profile = selectedForPast,
      profileToday = uiState.selectedProfileToday,
      activeShifts = uiState.activeShiftsForSelected,
      onDismiss = { showAddPastDialog = false },
      onSave = { shiftId, inMs, inOffset, outMs, outOffset, workedOv, otOv, canteen, notes, reason ->
        onAddPastSession(
          selectedForPast.id,
          shiftId,
          inMs,
          inOffset,
          outMs,
          outOffset,
          workedOv,
          otOv,
          canteen,
          notes,
          reason
        ) {
          showAddPastDialog = false
        }
      }
    )
  }

  creditTargetSession?.let { target ->
    val policy = leaveUiState?.let {
      PolicyValidator.resolveForDate(it.displayedPolicies, target.workDate)
    }
    CreditCompOffConfirmDialog(
      session = target,
      policy = policy,
      onDismiss = { creditTargetSession = null },
      onConfirmCredit = { dayFraction, expiresOnOverride, reason ->
        onEarnCompOffFromAttendance(
          target.workProfileId,
          target.id,
          dayFraction,
          expiresOnOverride,
          reason,
          null
        ) {
          creditTargetSession = null
        }
      }
    )
  }

  uiState.inspectedAuditSession?.let { auditedSession ->
    AttendanceAuditHistoryDialog(
      session = auditedSession,
      entries = uiState.inspectedAuditEntries,
      use24HourClock = uiState.preferences.use24HourClock,
      onDismiss = onDismissAudit
    )
  }
}

@Composable
private fun StatusMessageBanner(
  message: String,
  isError: Boolean,
  onDismiss: () -> Unit,
  tag: String
) {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = if (isError) {
      MaterialTheme.colorScheme.errorContainer
    } else {
      MaterialTheme.colorScheme.secondaryContainer
    },
    modifier = Modifier
      .fillMaxWidth()
      .testTag(tag)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = if (isError) {
          MaterialTheme.colorScheme.onErrorContainer
        } else {
          MaterialTheme.colorScheme.onSecondaryContainer
        },
        modifier = Modifier.weight(1f)
      )
      IconButton(onClick = onDismiss) {
        Icon(
          imageVector = Icons.Outlined.Close,
          contentDescription = "Dismiss message",
          tint = if (isError) {
            MaterialTheme.colorScheme.onErrorContainer
          } else {
            MaterialTheme.colorScheme.onSecondaryContainer
          }
        )
      }
    }
  }
}

package com.example.ui.attendance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddTask
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.time.DateTimeUtils
import com.example.domain.attendance.AttendanceEvaluator
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.PolicyVersion
import com.example.domain.model.ShiftTemplate
import com.example.domain.model.WorkProfile
import com.example.ui.theme.MonoFontFamily
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

internal fun formatAttendanceTime(
  epochMs: Long,
  timeZoneId: String,
  use24HourClock: Boolean
): String {
  val zone = DateTimeUtils.parseZoneIdOrDefault(timeZoneId, ZoneId.systemDefault())
  val pattern = if (use24HourClock) "HH:mm" else "hh:mm a"
  val formatter = DateTimeFormatter.ofPattern(pattern, Locale.US)
  return Instant.ofEpochMilli(epochMs).atZone(zone).format(formatter)
}

internal fun formatAttendanceDateTime(
  epochMs: Long,
  timeZoneId: String,
  use24HourClock: Boolean
): String {
  val zone = DateTimeUtils.parseZoneIdOrDefault(timeZoneId, ZoneId.systemDefault())
  val pattern = if (use24HourClock) "yyyy-MM-dd HH:mm" else "yyyy-MM-dd hh:mm a"
  val formatter = DateTimeFormatter.ofPattern(pattern, Locale.US)
  return Instant.ofEpochMilli(epochMs).atZone(zone).format(formatter)
}

internal fun formatStatusLabel(status: AttendanceStatus): String =
  when (status) {
    AttendanceStatus.OPEN -> "Open"
    AttendanceStatus.PRESENT -> "Present"
    AttendanceStatus.HALF_DAY -> "Half Day"
    AttendanceStatus.ABSENT -> "Absent"
    AttendanceStatus.WEEKLY_OFF -> "Weekly Off"
    AttendanceStatus.HOLIDAY -> "Holiday"
    AttendanceStatus.WORK_ON_OFF_DAY -> "Work on Off Day"
    AttendanceStatus.ON_LEAVE -> "On Leave"
  }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickAttendanceActionCard(
  selectedProfile: WorkProfile?,
  openSession: AttendanceRecord?,
  otherOpenProfileNames: List<String>,
  activeShifts: List<ShiftTemplate>,
  activePolicyToday: PolicyVersion?,
  use24HourClock: Boolean,
  onClockIn: (Long?) -> Unit,
  onClockOut: () -> Unit,
  onOpenProfiles: () -> Unit,
  modifier: Modifier = Modifier
) {
  val defaultShiftId = remember(selectedProfile?.id, activeShifts, activePolicyToday?.id) {
    activePolicyToday?.defaultShiftTemplateId
      ?.takeIf { id -> activeShifts.any { it.id == id } }
      ?: activeShifts.firstOrNull { it.isDefault }?.id
      ?: activeShifts.firstOrNull()?.id
  }
  var chosenShiftId by remember(selectedProfile?.id, defaultShiftId) {
    mutableStateOf(defaultShiftId)
  }

  var liveNowMs by remember(openSession?.id) { mutableLongStateOf(System.currentTimeMillis()) }
  LaunchedEffect(openSession?.id) {
    if (openSession != null) {
      while (true) {
        liveNowMs = System.currentTimeMillis()
        delay(30_000L)
      }
    }
  }

  Card(
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainer
    ),
    border = BorderStroke(
      width = 1.dp,
      color = if (openSession != null) {
        MaterialTheme.colorScheme.primary
      } else {
        MaterialTheme.colorScheme.outlineVariant
      }
    ),
    modifier = modifier
      .fillMaxWidth()
      .testTag("card_quick_attendance")
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      if (selectedProfile == null) {
        Text(
          text = "Live Clock In / Clock Out",
          style = MaterialTheme.typography.titleMedium
        )
        Text(
          text = "Create or restore a Work Profile before recording attendance.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(
          onClick = onOpenProfiles,
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("btn_attendance_setup_profile")
        ) {
          Text("Open Work Profiles")
        }
        return@Column
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = selectedProfile.employerName,
            style = MaterialTheme.typography.titleMedium
          )
          Text(
            text = if (openSession != null) {
              "Session open • Anchored ${openSession.workDate}"
            } else if (activePolicyToday != null) {
              "Active Policy v${activePolicyToday.versionNumber} • ${selectedProfile.timeZoneId}"
            } else {
              "No active policy covers today (${selectedProfile.timeZoneId})"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        Surface(
          shape = MaterialTheme.shapes.small,
          color = if (openSession != null) {
            MaterialTheme.colorScheme.primaryContainer
          } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
          }
        ) {
          Text(
            text = if (openSession != null) "CLOCKED IN" else "READY",
            style = MaterialTheme.typography.labelMedium,
            color = if (openSession != null) {
              MaterialTheme.colorScheme.onPrimaryContainer
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
          )
        }
      }

      if (otherOpenProfileNames.isNotEmpty()) {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.tertiaryContainer,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("banner_other_profile_open")
        ) {
          Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(
              imageVector = Icons.Outlined.WarningAmber,
              contentDescription = "Other profile has open session",
              tint = MaterialTheme.colorScheme.onTertiaryContainer,
              modifier = Modifier.size(18.dp)
            )
            Text(
              text = "Open session also running in: ${otherOpenProfileNames.joinToString(", ")}.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onTertiaryContainer
            )
          }
        }
      }

      if (openSession != null) {
        val clockInMs = openSession.clockInEpochMs
        val elapsedMinutes = if (clockInMs != null) {
          ((liveNowMs - clockInMs).coerceAtLeast(0L) / 60_000L).toInt()
        } else {
          0
        }
        val activeShiftName = openSession.shiftTemplateId?.let { sid ->
          activeShifts.firstOrNull { it.id == sid }?.name
        }
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Text(
              text = clockInMs?.let {
                "Checked in at ${formatAttendanceDateTime(it, openSession.profileTimeZoneId, use24HourClock)}"
              } ?: "Checked in",
              style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.testTag("text_open_session_checkin")
            )
            Text(
              text = buildString {
                append("Elapsed: ${AttendanceEvaluator.formatMinutesSummary(elapsedMinutes)}")
                if (activeShiftName != null) append(" • Shift: $activeShiftName")
                append(" • Session #${openSession.sessionSequence}")
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }

        Button(
          onClick = onClockOut,
          colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError
          ),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("btn_clock_out")
        ) {
          Icon(
            imageVector = Icons.Outlined.Stop,
            contentDescription = "Clock Out",
            modifier = Modifier.size(18.dp)
          )
          Text(
            text = "Clock Out Now",
            modifier = Modifier.padding(start = 8.dp)
          )
        }
      } else {
        if (activePolicyToday == null) {
          Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("banner_missing_policy_today")
          ) {
            Text(
              text = "No effective-dated policy covers today. Add or extend a Policy Version in Profiles before clocking in.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(10.dp)
            )
          }
        }

        if (activeShifts.isNotEmpty()) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = "Shift Template",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              activeShifts.forEach { shift ->
                FilterChip(
                  selected = chosenShiftId == shift.id,
                  onClick = { chosenShiftId = shift.id },
                  label = { Text(shift.name) },
                  modifier = Modifier.testTag("chip_quick_shift_${shift.id}")
                )
              }
              FilterChip(
                selected = chosenShiftId == null,
                onClick = { chosenShiftId = null },
                label = { Text("Unassigned") },
                modifier = Modifier.testTag("chip_quick_shift_none")
              )
            }
          }
        }

        Button(
          onClick = { onClockIn(chosenShiftId) },
          enabled = activePolicyToday != null,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("btn_clock_in")
        ) {
          Icon(
            imageVector = Icons.Outlined.PlayArrow,
            contentDescription = "Clock In",
            modifier = Modifier.size(18.dp)
          )
          Text(
            text = "Clock In Now",
            modifier = Modifier.padding(start = 8.dp)
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AttendanceSessionCard(
  session: AttendanceRecord,
  shiftName: String?,
  policyVersionNumber: Int?,
  isLockedBySalaryCycle: Boolean,
  use24HourClock: Boolean,
  onCorrect: () -> Unit,
  onViewAudit: () -> Unit,
  canCreditCompOff: Boolean = false,
  isCompOffCredited: Boolean = false,
  onRequestCreditCompOff: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  Card(
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainer
    ),
    border = BorderStroke(
      1.dp,
      if (session.status == AttendanceStatus.OPEN) {
        MaterialTheme.colorScheme.primary
      } else {
        MaterialTheme.colorScheme.outlineVariant
      }
    ),
    modifier = modifier
      .fillMaxWidth()
      .testTag("card_attendance_session_${session.id}")
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${session.workDate} • Shift #${session.sessionSequence}",
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily)
          )
          Text(
            text = buildString {
              append(shiftName ?: "No shift template")
              if (policyVersionNumber != null) append(" • Policy v$policyVersionNumber")
              append(" • ${session.profileTimeZoneId}")
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        Surface(
          shape = MaterialTheme.shapes.small,
          color = when (session.status) {
            AttendanceStatus.OPEN -> MaterialTheme.colorScheme.primaryContainer
            AttendanceStatus.HALF_DAY, AttendanceStatus.WORK_ON_OFF_DAY -> MaterialTheme.colorScheme.tertiaryContainer
            AttendanceStatus.ABSENT -> MaterialTheme.colorScheme.errorContainer
            else -> MaterialTheme.colorScheme.secondaryContainer
          }
        ) {
          Text(
            text = formatStatusLabel(session.status),
            style = MaterialTheme.typography.labelMedium,
            color = when (session.status) {
              AttendanceStatus.OPEN -> MaterialTheme.colorScheme.onPrimaryContainer
              AttendanceStatus.HALF_DAY, AttendanceStatus.WORK_ON_OFF_DAY -> MaterialTheme.colorScheme.onTertiaryContainer
              AttendanceStatus.ABSENT -> MaterialTheme.colorScheme.onErrorContainer
              else -> MaterialTheme.colorScheme.onSecondaryContainer
            },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }

      val inText = session.clockInEpochMs?.let {
        formatAttendanceTime(it, session.profileTimeZoneId, use24HourClock)
      } ?: "—"
      val outText = session.clockOutEpochMs?.let { outMs ->
        val outDate = DateTimeUtils.workDateForInstant(outMs, session.profileTimeZoneId)
        val timePart = formatAttendanceTime(outMs, session.profileTimeZoneId, use24HourClock)
        if (outDate != session.workDate) "$timePart ($outDate)" else timePart
      } ?: "Open"

      Text(
        text = "$inText → $outText",
        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily)
      )

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        session.workedMinutes?.let { worked ->
          SessionInfoPill(label = "Worked ${AttendanceEvaluator.formatMinutesSummary(worked)}")
        }
        if (session.overtimeMinutes > 0) {
          val otSuffix = if (session.overtimeOverridden) " (override)" else ""
          SessionInfoPill(
            label = "OT ${AttendanceEvaluator.formatMinutesSummary(session.overtimeMinutes)}$otSuffix"
          )
        }
        if (session.isLate) {
          SessionInfoPill(label = "Late", highlightError = true)
        }
        if (session.isCorrected) {
          SessionInfoPill(label = "Corrected")
        }
        if (isLockedBySalaryCycle) {
          SessionInfoPill(label = "Locked Cycle", highlightError = true)
        }
        if (isCompOffCredited) {
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.testTag("badge_session_comp_off_credited_${session.id}")
          ) {
            Text(
              text = "Comp-Off Credited",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
          }
        }
      }

      session.notes?.let { note ->
        Text(
          text = note,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalArrangement = Arrangement.Center
      ) {
        if (canCreditCompOff && !isCompOffCredited && !isLockedBySalaryCycle && onRequestCreditCompOff != null) {
          TextButton(
            onClick = onRequestCreditCompOff,
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("btn_session_credit_comp_off_${session.id}")
          ) {
            Icon(
              imageVector = Icons.Outlined.AddTask,
              contentDescription = "Credit comp-off from off-day session",
              modifier = Modifier.size(16.dp)
            )
            Text("Credit Comp-Off", modifier = Modifier.padding(start = 4.dp))
          }
        }
        TextButton(
          onClick = onViewAudit,
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("btn_session_audit_${session.id}")
        ) {
          Icon(
            imageVector = Icons.Outlined.History,
            contentDescription = "View audit trail",
            modifier = Modifier.size(16.dp)
          )
          Text("Audit", modifier = Modifier.padding(start = 4.dp))
        }
        TextButton(
          onClick = onCorrect,
          enabled = !isLockedBySalaryCycle,
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("btn_session_correct_${session.id}")
        ) {
          Icon(
            imageVector = if (isLockedBySalaryCycle) Icons.Outlined.Lock else Icons.Outlined.Edit,
            contentDescription = if (isLockedBySalaryCycle) "Locked by salary cycle" else "Correct session",
            modifier = Modifier.size(16.dp)
          )
          Text(
            text = if (isLockedBySalaryCycle) "Locked" else "Correct",
            modifier = Modifier.padding(start = 4.dp)
          )
        }
      }
    }
  }
}

@Composable
private fun SessionInfoPill(
  label: String,
  highlightError: Boolean = false
) {
  Surface(
    shape = MaterialTheme.shapes.small,
    color = if (highlightError) {
      MaterialTheme.colorScheme.errorContainer
    } else {
      MaterialTheme.colorScheme.surfaceContainerHigh
    }
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = if (highlightError) {
        MaterialTheme.colorScheme.onErrorContainer
      } else {
        MaterialTheme.colorScheme.onSurfaceVariant
      },
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
    )
  }
}

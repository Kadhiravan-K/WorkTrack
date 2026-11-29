package com.example.ui.attendance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.time.DateTimeUtils
import com.example.domain.attendance.AttendanceEvaluator
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.ShiftTemplate
import com.example.ui.theme.MonoFontFamily
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val inputTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

internal fun parseProfileDateTimeEpoch(
  dateText: String,
  timeText: String,
  zoneId: ZoneId
): Pair<Long, Int>? {
  val date = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull() ?: return null
  val time = runCatching { LocalTime.parse(timeText.trim(), inputTimeFormatter) }.getOrNull()
    ?: return null
  val zoned = ZonedDateTime.of(date, time, zoneId)
  val instant = zoned.toInstant()
  return instant.toEpochMilli() to zoned.offset.totalSeconds
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AttendanceCorrectionDialog(
  session: AttendanceRecord,
  shifts: List<ShiftTemplate>,
  use24HourClock: Boolean,
  onDismiss: () -> Unit,
  onSave: (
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
    auditReason: String
  ) -> Unit
) {
  val zone = remember(session.profileTimeZoneId) {
    DateTimeUtils.parseZoneIdOrDefault(session.profileTimeZoneId, ZoneId.systemDefault())
  }
  val initialInZoned = remember(session.id) {
    val epoch = session.clockInEpochMs ?: session.createdAtEpochMs
    Instant.ofEpochMilli(epoch).atZone(zone)
  }
  val initialOutZoned = remember(session.id) {
    session.clockOutEpochMs?.let { Instant.ofEpochMilli(it).atZone(zone) }
  }

  var inDateText by remember(session.id) { mutableStateOf(initialInZoned.toLocalDate().toString()) }
  var inTimeText by remember(session.id) { mutableStateOf(initialInZoned.toLocalTime().format(inputTimeFormatter)) }
  var hasClockOut by remember(session.id) { mutableStateOf(initialOutZoned != null) }
  var outDateText by remember(session.id) {
    mutableStateOf((initialOutZoned?.toLocalDate() ?: initialInZoned.toLocalDate()).toString())
  }
  var outTimeText by remember(session.id) {
    mutableStateOf((initialOutZoned?.toLocalTime() ?: LocalTime.of(18, 0)).format(inputTimeFormatter))
  }
  var selectedShiftId by remember(session.id) { mutableStateOf(session.shiftTemplateId) }
  var statusOverride by remember(session.id) { mutableStateOf<AttendanceStatus?>(null) }
  var workedOverrideText by remember(session.id) { mutableStateOf("") }
  var overtimeOverrideText by remember(session.id) { mutableStateOf("") }
  var canteenText by remember(session.id) { mutableStateOf(session.canteenUsedCount.toString()) }
  var notesText by remember(session.id) { mutableStateOf(session.notes.orEmpty()) }
  var auditReason by remember(session.id) { mutableStateOf("") }
  var localError by remember(session.id) { mutableStateOf<String?>(null) }

  val selectableShifts = remember(shifts, session.shiftTemplateId) {
    shifts.filter { !it.isArchived || it.id == session.shiftTemplateId }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Correct Attendance Session") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("banner_original_attendance_values")
        ) {
          Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            Text(
              text = "Original Recorded Values (preserved in audit log)",
              style = MaterialTheme.typography.labelMedium
            )
            val origIn = session.clockInEpochMs?.let {
              formatAttendanceDateTime(it, session.profileTimeZoneId, use24HourClock)
            } ?: "None"
            val origOut = session.clockOutEpochMs?.let {
              formatAttendanceDateTime(it, session.profileTimeZoneId, use24HourClock)
            } ?: "Open"
            Text(
              text = "In: $origIn • Out: $origOut",
              style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily)
            )
            Text(
              text = "Status: ${formatStatusLabel(session.status)} • Worked: ${
                session.workedMinutes?.let { AttendanceEvaluator.formatMinutesSummary(it) } ?: "—"
              } • OT: ${AttendanceEvaluator.formatMinutesSummary(session.overtimeMinutes)}",
              style = MaterialTheme.typography.bodySmall
            )
          }
        }

        Text(
          text = "Timezone: ${session.profileTimeZoneId} (enter 24h HH:mm)",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = inDateText,
            onValueChange = { inDateText = it; localError = null },
            label = { Text("Clock-In Date") },
            placeholder = { Text("YYYY-MM-DD") },
            singleLine = true,
            modifier = Modifier
              .weight(1.2f)
              .testTag("input_correct_in_date")
          )
          OutlinedTextField(
            value = inTimeText,
            onValueChange = { inTimeText = it; localError = null },
            label = { Text("In (HH:mm)") },
            placeholder = { Text("09:00") },
            singleLine = true,
            modifier = Modifier
              .weight(1f)
              .testTag("input_correct_in_time")
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth()
        ) {
          Checkbox(
            checked = hasClockOut,
            onCheckedChange = { hasClockOut = it; localError = null },
            modifier = Modifier.testTag("checkbox_correct_has_clock_out")
          )
          Text(
            text = "Include Clock-Out (uncheck to keep OPEN)",
            style = MaterialTheme.typography.bodySmall
          )
        }

        if (hasClockOut) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = outDateText,
              onValueChange = { outDateText = it; localError = null },
              label = { Text("Clock-Out Date") },
              placeholder = { Text("YYYY-MM-DD") },
              singleLine = true,
              modifier = Modifier
                .weight(1.2f)
                .testTag("input_correct_out_date")
            )
            OutlinedTextField(
              value = outTimeText,
              onValueChange = { outTimeText = it; localError = null },
              label = { Text("Out (HH:mm)") },
              placeholder = { Text("18:00") },
              singleLine = true,
              modifier = Modifier
                .weight(1f)
                .testTag("input_correct_out_time")
            )
          }
        }

        if (selectableShifts.isNotEmpty()) {
          Text("Shift Template", style = MaterialTheme.typography.labelMedium)
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            selectableShifts.forEach { shift ->
              FilterChip(
                selected = selectedShiftId == shift.id,
                onClick = { selectedShiftId = shift.id },
                label = { Text(if (shift.isArchived) "${shift.name} (Archived)" else shift.name) }
              )
            }
            FilterChip(
              selected = selectedShiftId == null,
              onClick = { selectedShiftId = null },
              label = { Text("None") }
            )
          }
        }

        if (hasClockOut) {
          Text("Status Override (blank = policy auto)", style = MaterialTheme.typography.labelMedium)
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            FilterChip(
              selected = statusOverride == null,
              onClick = { statusOverride = null },
              label = { Text("Auto") }
            )
            listOf(
              AttendanceStatus.PRESENT,
              AttendanceStatus.HALF_DAY,
              AttendanceStatus.WORK_ON_OFF_DAY,
              AttendanceStatus.ABSENT
            ).forEach { st ->
              FilterChip(
                selected = statusOverride == st,
                onClick = { statusOverride = st },
                label = { Text(formatStatusLabel(st)) }
              )
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = workedOverrideText,
              onValueChange = { workedOverrideText = it; localError = null },
              label = { Text("Worked mins override") },
              placeholder = { Text("Auto") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier
                .weight(1f)
                .testTag("input_correct_worked_override")
            )
            OutlinedTextField(
              value = overtimeOverrideText,
              onValueChange = { overtimeOverrideText = it; localError = null },
              label = { Text("OT mins override") },
              placeholder = { Text("Auto") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier
                .weight(1f)
                .testTag("input_correct_ot_override")
            )
          }
        }

        OutlinedTextField(
          value = canteenText,
          onValueChange = { canteenText = it; localError = null },
          label = { Text("Canteen Count") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = notesText,
          onValueChange = { notesText = it },
          label = { Text("Session Notes (optional)") },
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = auditReason,
          onValueChange = { auditReason = it; localError = null },
          label = { Text("Correction Reason (required for audit)*") },
          placeholder = { Text("e.g., Forgot to tap Clock Out at gate") },
          isError = localError != null && auditReason.isBlank(),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_correct_audit_reason")
        )

        localError?.let { err ->
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("text_correct_validation_error")
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val reasonTrimmed = auditReason.trim()
          if (reasonTrimmed.isEmpty()) {
            localError = "Correction reason is required for the audit trail."
            return@TextButton
          }
          val parsedIn = parseProfileDateTimeEpoch(inDateText, inTimeText, zone)
          if (parsedIn == null) {
            localError = "Enter valid Clock-In date (YYYY-MM-DD) and time (HH:mm)."
            return@TextButton
          }
          val parsedOut = if (hasClockOut) {
            parseProfileDateTimeEpoch(outDateText, outTimeText, zone) ?: run {
              localError = "Enter valid Clock-Out date (YYYY-MM-DD) and time (HH:mm)."
              return@TextButton
            }
          } else {
            null
          }
          if (parsedOut != null && parsedOut.first < parsedIn.first) {
            localError = "Clock-Out cannot be earlier than Clock-In."
            return@TextButton
          }
          val workedOverride = workedOverrideText.trim().takeIf { it.isNotEmpty() }?.let { txt ->
            txt.toIntOrNull()?.takeIf { it >= 0 } ?: run {
              localError = "Worked minutes override must be a non-negative integer."
              return@TextButton
            }
          }
          val overtimeOverride = overtimeOverrideText.trim().takeIf { it.isNotEmpty() }?.let { txt ->
            txt.toIntOrNull()?.takeIf { it >= 0 } ?: run {
              localError = "Overtime minutes override must be a non-negative integer."
              return@TextButton
            }
          }
          val canteenCount = canteenText.trim().toIntOrNull()?.takeIf { it >= 0 } ?: run {
            localError = "Canteen count must be 0 or greater."
            return@TextButton
          }
          onSave(
            selectedShiftId,
            parsedIn.first,
            parsedIn.second,
            parsedOut?.first,
            parsedOut?.second,
            workedOverride,
            overtimeOverride,
            statusOverride,
            canteenCount,
            notesText.trim().ifEmpty { null },
            reasonTrimmed
          )
        },
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("btn_save_attendance_correction")
      ) {
        Text("Save Correction")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp)
      ) {
        Text("Cancel")
      }
    }
  )
}

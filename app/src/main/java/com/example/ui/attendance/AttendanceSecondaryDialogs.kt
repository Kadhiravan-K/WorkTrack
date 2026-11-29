package com.example.ui.attendance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.time.DateTimeUtils
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.ShiftTemplate
import com.example.domain.model.WorkProfile
import com.example.ui.theme.MonoFontFamily
import java.time.LocalDate
import java.time.ZoneId
import org.json.JSONObject

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddPastSessionDialog(
  profile: WorkProfile,
  profileToday: LocalDate,
  activeShifts: List<ShiftTemplate>,
  onDismiss: () -> Unit,
  onSave: (
    shiftTemplateId: Long?,
    clockInEpochMs: Long,
    clockInOffsetSeconds: Int,
    clockOutEpochMs: Long,
    clockOutOffsetSeconds: Int,
    overrideWorkedMinutes: Int?,
    overrideOvertimeMinutes: Int?,
    canteenUsedCount: Int?,
    notes: String?,
    auditReason: String
  ) -> Unit
) {
  val zone = remember(profile.timeZoneId) {
    DateTimeUtils.parseZoneIdOrDefault(profile.timeZoneId, ZoneId.systemDefault())
  }
  val defaultDate = remember(profileToday) { profileToday.minusDays(1).toString() }
  val defaultShift = remember(activeShifts) {
    activeShifts.firstOrNull { it.isDefault } ?: activeShifts.firstOrNull()
  }

  var inDateText by remember { mutableStateOf(defaultDate) }
  var inTimeText by remember { mutableStateOf("09:00") }
  var outDateText by remember { mutableStateOf(defaultDate) }
  var outTimeText by remember { mutableStateOf("18:00") }
  var selectedShiftId by remember { mutableStateOf(defaultShift?.id) }
  var workedOverrideText by remember { mutableStateOf("") }
  var overtimeOverrideText by remember { mutableStateOf("") }
  var canteenText by remember { mutableStateOf("") }
  var notesText by remember { mutableStateOf("") }
  var auditReason by remember { mutableStateOf("") }
  var localError by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add Past Attendance Session") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(
          text = "${profile.employerName} • ${profile.timeZoneId} (24h HH:mm). Evaluated using the effective-dated policy on the Clock-In date.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = inDateText,
            onValueChange = { inDateText = it; localError = null },
            label = { Text("Clock-In Date") },
            singleLine = true,
            modifier = Modifier
              .weight(1.2f)
              .testTag("input_past_in_date")
          )
          OutlinedTextField(
            value = inTimeText,
            onValueChange = { inTimeText = it; localError = null },
            label = { Text("In (HH:mm)") },
            singleLine = true,
            modifier = Modifier
              .weight(1f)
              .testTag("input_past_in_time")
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = outDateText,
            onValueChange = { outDateText = it; localError = null },
            label = { Text("Clock-Out Date") },
            singleLine = true,
            modifier = Modifier
              .weight(1.2f)
              .testTag("input_past_out_date")
          )
          OutlinedTextField(
            value = outTimeText,
            onValueChange = { outTimeText = it; localError = null },
            label = { Text("Out (HH:mm)") },
            singleLine = true,
            modifier = Modifier
              .weight(1f)
              .testTag("input_past_out_time")
          )
        }

        if (activeShifts.isNotEmpty()) {
          Text("Shift Template", style = MaterialTheme.typography.labelMedium)
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            activeShifts.forEach { shift ->
              FilterChip(
                selected = selectedShiftId == shift.id,
                onClick = { selectedShiftId = shift.id },
                label = { Text(shift.name) }
              )
            }
            FilterChip(
              selected = selectedShiftId == null,
              onClick = { selectedShiftId = null },
              label = { Text("None") }
            )
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = workedOverrideText,
            onValueChange = { workedOverrideText = it; localError = null },
            label = { Text("Worked override") },
            placeholder = { Text("Auto") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = overtimeOverrideText,
            onValueChange = { overtimeOverrideText = it; localError = null },
            label = { Text("OT override") },
            placeholder = { Text("Auto") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }

        OutlinedTextField(
          value = canteenText,
          onValueChange = { canteenText = it; localError = null },
          label = { Text("Canteen Count (blank = policy default)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = notesText,
          onValueChange = { notesText = it },
          label = { Text("Notes (optional)") },
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = auditReason,
          onValueChange = { auditReason = it; localError = null },
          label = { Text("Audit Reason (required)*") },
          placeholder = { Text("e.g., Phone battery died during shift") },
          isError = localError != null && auditReason.isBlank(),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_past_audit_reason")
        )

        localError?.let { err ->
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("text_past_validation_error")
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val reasonTrimmed = auditReason.trim()
          if (reasonTrimmed.isEmpty()) {
            localError = "An audit reason is required when adding a past session."
            return@TextButton
          }
          val parsedIn = parseProfileDateTimeEpoch(inDateText, inTimeText, zone)
          val parsedOut = parseProfileDateTimeEpoch(outDateText, outTimeText, zone)
          if (parsedIn == null || parsedOut == null) {
            localError = "Enter valid YYYY-MM-DD dates and HH:mm times."
            return@TextButton
          }
          if (parsedOut.first < parsedIn.first) {
            localError = "Clock-Out cannot be earlier than Clock-In."
            return@TextButton
          }
          val workedOverride = workedOverrideText.trim().takeIf { it.isNotEmpty() }?.let { txt ->
            txt.toIntOrNull()?.takeIf { it >= 0 } ?: run {
              localError = "Worked override must be a non-negative integer."
              return@TextButton
            }
          }
          val overtimeOverride = overtimeOverrideText.trim().takeIf { it.isNotEmpty() }?.let { txt ->
            txt.toIntOrNull()?.takeIf { it >= 0 } ?: run {
              localError = "Overtime override must be a non-negative integer."
              return@TextButton
            }
          }
          val canteenCount = canteenText.trim().takeIf { it.isNotEmpty() }?.let { txt ->
            txt.toIntOrNull()?.takeIf { it >= 0 } ?: run {
              localError = "Canteen count must be 0 or greater."
              return@TextButton
            }
          }
          onSave(
            selectedShiftId,
            parsedIn.first,
            parsedIn.second,
            parsedOut.first,
            parsedOut.second,
            workedOverride,
            overtimeOverride,
            canteenCount,
            notesText.trim().ifEmpty { null },
            reasonTrimmed
          )
        },
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("btn_save_past_session")
      ) {
        Text("Add Past Session")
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

@Composable
fun AttendanceAuditHistoryDialog(
  session: AttendanceRecord,
  entries: List<AuditLogEntry>,
  use24HourClock: Boolean,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Audit Trail • ${session.workDate}") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        if (entries.isEmpty()) {
          Text(
            text = "No audit log entries recorded for this session.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        } else {
          entries.forEachIndexed { idx, entry ->
            if (idx > 0) HorizontalDivider()
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Text(
                  text = entry.action.name,
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.primary
                )
                Text(
                  text = formatAttendanceDateTime(
                    entry.createdAtEpochMs,
                    session.profileTimeZoneId,
                    use24HourClock
                  ),
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
              Text(
                text = "Reason: ${entry.reason}",
                style = MaterialTheme.typography.bodySmall
              )
              val summary = summarizeAuditJson(entry.fieldChangesJson)
              if (summary.isNotEmpty()) {
                Text(
                  text = summary,
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("btn_close_audit_dialog")
      ) {
        Text("Close")
      }
    }
  )
}

private fun summarizeAuditJson(jsonText: String): String {
  return runCatching {
    val root = JSONObject(jsonText)
    val before = root.optJSONObject("before")
    val after = root.optJSONObject("after")
    if (before != null && after != null) {
      val keys = linkedSetOf<String>()
      before.keys().forEach { keys.add(it) }
      after.keys().forEach { keys.add(it) }
      val diffs = keys.mapNotNull { key ->
        val b = if (before.isNull(key)) "null" else before.opt(key)?.toString() ?: "null"
        val a = if (after.isNull(key)) "null" else after.opt(key)?.toString() ?: "null"
        if (b != a) "$key: $b → $a" else null
      }
      if (diffs.isEmpty()) "No field values changed." else diffs.joinToString("\n")
    } else {
      val source = root.optString("source", "")
      if (source.isNotEmpty()) "Source: $source" else jsonText
    }
  }.getOrDefault(jsonText)
}

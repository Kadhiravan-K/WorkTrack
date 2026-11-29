package com.example.ui.leave

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.time.DateTimeUtils
import com.example.domain.attendance.AttendanceEvaluator
import com.example.domain.leave.LeaveCompOffCalculator
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.DayFraction
import com.example.domain.model.LeaveRecord
import com.example.domain.model.LeaveType
import com.example.domain.model.PolicyVersion
import com.example.domain.policy.PolicyValidator
import com.example.ui.theme.MonoFontFamily
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONObject

internal fun formatLeaveTypeLabel(type: LeaveType, customTypeName: String? = null): String =
  when (type) {
    LeaveType.CASUAL -> "Casual Leave"
    LeaveType.SICK -> "Sick Leave"
    LeaveType.EARNED -> "Earned Leave"
    LeaveType.COMP_OFF_EARNED -> "Comp-Off Earned"
    LeaveType.COMP_OFF_USED -> "Comp-Off Used"
    LeaveType.UNPAID_LOP -> "Unpaid / LOP"
    LeaveType.PUBLIC_HOLIDAY -> "Public Holiday"
    LeaveType.CUSTOM -> customTypeName?.trim()?.takeIf { it.isNotEmpty() } ?: "Custom Leave"
  }

internal fun formatDayFractionLabel(fraction: DayFraction): String =
  when (fraction) {
    DayFraction.FULL -> "Full Day (1)"
    DayFraction.FIRST_HALF -> "1st Half (0.5)"
    DayFraction.SECOND_HALF -> "2nd Half (0.5)"
  }

internal fun formatLeaveAuditTimestamp(
  epochMs: Long,
  timeZoneId: String,
  use24HourClock: Boolean
): String {
  val zone = DateTimeUtils.parseZoneIdOrDefault(timeZoneId, ZoneId.systemDefault())
  val pattern = if (use24HourClock) "yyyy-MM-dd HH:mm" else "yyyy-MM-dd hh:mm a"
  val formatter = DateTimeFormatter.ofPattern(pattern, Locale.US)
  return Instant.ofEpochMilli(epochMs).atZone(zone).format(formatter)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LeaveEditorDialog(
  existing: LeaveRecord?,
  profileName: String,
  defaultDate: LocalDate,
  policies: List<PolicyVersion>,
  onDismiss: () -> Unit,
  onSave: (
    date: LocalDate,
    leaveType: LeaveType,
    customTypeName: String?,
    dayFraction: DayFraction,
    expiresOnOverride: LocalDate?,
    reason: String?,
    auditReason: String?
  ) -> Unit
) {
  val isEdit = existing != null
  var selectedType by remember(existing?.id) { mutableStateOf(existing?.leaveType ?: LeaveType.CASUAL) }
  var selectedFraction by remember(existing?.id) { mutableStateOf(existing?.dayFraction ?: DayFraction.FULL) }
  var dateText by remember(existing?.id) { mutableStateOf((existing?.date ?: defaultDate).toString()) }
  var customLabelText by remember(existing?.id) { mutableStateOf(existing?.customTypeName.orEmpty()) }
  var expiresOnText by remember(existing?.id) { mutableStateOf(existing?.expiresOn?.toString().orEmpty()) }
  var reasonText by remember(existing?.id) { mutableStateOf(existing?.reason.orEmpty()) }
  var auditReasonText by remember(existing?.id) { mutableStateOf("") }
  var localError by remember(existing?.id) { mutableStateOf<String?>(null) }

  val parsedDate = remember(dateText) {
    runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
  }
  val resolvedPolicy = remember(parsedDate, policies) {
    parsedDate?.let { PolicyValidator.resolveForDate(policies, it) }
  }
  val defaultExpiryPreview = remember(parsedDate, resolvedPolicy) {
    if (parsedDate != null && resolvedPolicy != null) {
      LeaveCompOffCalculator.defaultCompOffExpiryDate(parsedDate, resolvedPolicy)
    } else {
      null
    }
  }
  val requiresAuditReason = isEdit || selectedType == LeaveType.COMP_OFF_EARNED

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(if (isEdit) "Edit Leave / Comp-Off" else "Add Leave / Comp-Off")
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(
          text = "Profile: $profileName",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text("Entry Type", style = MaterialTheme.typography.labelMedium)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          LeaveType.entries.forEach { type ->
            FilterChip(
              selected = selectedType == type,
              onClick = {
                selectedType = type
                localError = null
              },
              label = { Text(formatLeaveTypeLabel(type)) },
              modifier = Modifier.testTag("chip_leave_type_${type.name}")
            )
          }
        }

        if (selectedType == LeaveType.CUSTOM) {
          OutlinedTextField(
            value = customLabelText,
            onValueChange = { customLabelText = it; localError = null },
            label = { Text("Custom Leave Label*") },
            placeholder = { Text("e.g., Bereavement, Paternity") },
            singleLine = true,
            isError = localError != null && customLabelText.isBlank(),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("input_leave_custom_name")
          )
        }

        Text("Day Fraction", style = MaterialTheme.typography.labelMedium)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          DayFraction.entries.forEach { fraction ->
            FilterChip(
              selected = selectedFraction == fraction,
              onClick = { selectedFraction = fraction; localError = null },
              label = { Text(formatDayFractionLabel(fraction)) },
              modifier = Modifier.testTag("chip_leave_fraction_${fraction.name}")
            )
          }
        }

        OutlinedTextField(
          value = dateText,
          onValueChange = { dateText = it; localError = null },
          label = { Text("Date (YYYY-MM-DD)*") },
          placeholder = { Text("2026-05-20") },
          singleLine = true,
          isError = localError != null && parsedDate == null,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_leave_date")
        )

        if (selectedType == LeaveType.COMP_OFF_EARNED) {
          val expiryHint = defaultExpiryPreview?.let { "Blank uses policy default: $it" }
            ?: "Blank uses policy default (or no expiry)"
          OutlinedTextField(
            value = expiresOnText,
            onValueChange = { expiresOnText = it; localError = null },
            label = { Text("Expiry Date Override (optional)") },
            placeholder = { Text("YYYY-MM-DD") },
            supportingText = { Text(expiryHint) },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("input_leave_expires_on")
          )
        }

        OutlinedTextField(
          value = reasonText,
          onValueChange = { reasonText = it },
          label = { Text("Note / Reason (optional)") },
          placeholder = { Text("e.g., Family event or off-day support") },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_leave_reason")
        )

        OutlinedTextField(
          value = auditReasonText,
          onValueChange = { auditReasonText = it; localError = null },
          label = {
            Text(
              if (requiresAuditReason) {
                "Audit Reason (required)*"
              } else {
                "Audit Reason (optional)"
              }
            )
          },
          placeholder = {
            Text(
              if (selectedType == LeaveType.COMP_OFF_EARNED && !isEdit) {
                "Why this manual comp-off credit is added"
              } else {
                "Why this entry is being edited"
              }
            )
          },
          isError = localError != null && requiresAuditReason && auditReasonText.isBlank(),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_leave_audit_reason")
        )

        localError?.let { err ->
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("text_leave_editor_error")
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val validDate = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
          if (validDate == null) {
            localError = "Enter a valid ISO date (YYYY-MM-DD)."
            return@TextButton
          }
          if (selectedType == LeaveType.CUSTOM && customLabelText.isBlank()) {
            localError = "Custom leave requires a non-blank label."
            return@TextButton
          }
          val parsedExpiry = if (selectedType == LeaveType.COMP_OFF_EARNED && expiresOnText.isNotBlank()) {
            val exp = runCatching { LocalDate.parse(expiresOnText.trim()) }.getOrNull()
            if (exp == null) {
              localError = "Enter a valid expiry date (YYYY-MM-DD) or leave blank."
              return@TextButton
            }
            if (exp.isBefore(validDate)) {
              localError = "Expiry date cannot be earlier than the earned date."
              return@TextButton
            }
            exp
          } else {
            null
          }
          val trimmedAudit = auditReasonText.trim()
          if (requiresAuditReason && trimmedAudit.isEmpty()) {
            localError = if (isEdit) {
              "Audit reason is required when editing a leave entry."
            } else {
              "Audit reason is required for a manual comp-off credit."
            }
            return@TextButton
          }
          onSave(
            validDate,
            selectedType,
            customLabelText.trim().ifEmpty { null },
            selectedFraction,
            parsedExpiry,
            reasonText.trim().ifEmpty { null },
            trimmedAudit.ifEmpty { null }
          )
        },
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("btn_save_leave_entry")
      ) {
        Text(if (isEdit) "Save Changes" else "Save Entry")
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
fun RemoveLeaveDialog(
  record: LeaveRecord,
  onDismiss: () -> Unit,
  onConfirmRemove: (auditReason: String) -> Unit
) {
  var auditReason by remember(record.id) { mutableStateOf("") }
  var localError by remember(record.id) { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Remove Leave Entry") },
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
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            Text(
              text = "${record.date} • ${formatLeaveTypeLabel(record.leaveType, record.customTypeName)}",
              style = MaterialTheme.typography.titleSmall
            )
            Text(
              text = formatDayFractionLabel(record.dayFraction),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }

        Text(
          text = "A complete snapshot of this entry will be preserved in the audit log before removal.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
          value = auditReason,
          onValueChange = { auditReason = it; localError = null },
          label = { Text("Removal Reason (required for audit)*") },
          placeholder = { Text("e.g., Duplicate entry or canceled leave") },
          isError = localError != null && auditReason.isBlank(),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_remove_leave_reason")
        )

        localError?.let { err ->
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("text_remove_leave_error")
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val trimmed = auditReason.trim()
          if (trimmed.isEmpty()) {
            localError = "A non-blank audit reason is required to remove this entry."
            return@TextButton
          }
          onConfirmRemove(trimmed)
        },
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("btn_confirm_remove_leave")
      ) {
        Text("Remove Entry", color = MaterialTheme.colorScheme.error)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreditCompOffConfirmDialog(
  session: AttendanceRecord,
  policy: PolicyVersion?,
  onDismiss: () -> Unit,
  onConfirmCredit: (
    dayFraction: DayFraction,
    expiresOnOverride: LocalDate?,
    reason: String?
  ) -> Unit
) {
  var selectedFraction by remember(session.id) { mutableStateOf(DayFraction.FULL) }
  var expiresOnText by remember(session.id) { mutableStateOf("") }
  var reasonText by remember(session.id) { mutableStateOf("") }
  var localError by remember(session.id) { mutableStateOf<String?>(null) }

  val defaultExpiry = remember(session.workDate, policy) {
    policy?.let { LeaveCompOffCalculator.defaultCompOffExpiryDate(session.workDate, it) }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Credit Comp-Off") },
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
            .testTag("card_credit_comp_off_summary")
        ) {
          Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            Text(
              text = "${session.workDate} • Shift #${session.sessionSequence}",
              style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily)
            )
            Text(
              text = buildString {
                append("Work on Off Day")
                session.workedMinutes?.let {
                  append(" • Worked ${AttendanceEvaluator.formatMinutesSummary(it)}")
                }
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
              text = defaultExpiry?.let { "Default expiry: $it" } ?: "Default expiry: No expiry",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }

        Text("Credit Amount", style = MaterialTheme.typography.labelMedium)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          DayFraction.entries.forEach { fraction ->
            FilterChip(
              selected = selectedFraction == fraction,
              onClick = { selectedFraction = fraction; localError = null },
              label = { Text(formatDayFractionLabel(fraction)) },
              modifier = Modifier.testTag("chip_credit_fraction_${fraction.name}")
            )
          }
        }

        OutlinedTextField(
          value = expiresOnText,
          onValueChange = { expiresOnText = it; localError = null },
          label = { Text("Expiry Override (optional)") },
          placeholder = { Text("YYYY-MM-DD") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_credit_expires_on")
        )

        OutlinedTextField(
          value = reasonText,
          onValueChange = { reasonText = it },
          label = { Text("Note (optional)") },
          placeholder = { Text("e.g., Sunday maintenance support") },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_credit_reason")
        )

        localError?.let { err ->
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("text_credit_comp_off_error")
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val parsedExpiry = if (expiresOnText.isNotBlank()) {
            val exp = runCatching { LocalDate.parse(expiresOnText.trim()) }.getOrNull()
            if (exp == null) {
              localError = "Enter a valid expiry date (YYYY-MM-DD) or leave blank."
              return@TextButton
            }
            if (exp.isBefore(session.workDate)) {
              localError = "Expiry date cannot be earlier than ${session.workDate}."
              return@TextButton
            }
            exp
          } else {
            null
          }
          onConfirmCredit(
            selectedFraction,
            parsedExpiry,
            reasonText.trim().ifEmpty { null }
          )
        },
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("btn_confirm_credit_comp_off")
      ) {
        Text("Confirm Credit")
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
fun LeaveAuditHistoryDialog(
  record: LeaveRecord,
  profileTimeZoneId: String,
  entries: List<AuditLogEntry>,
  use24HourClock: Boolean,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text("Leave Audit • ${record.date}")
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        if (entries.isEmpty()) {
          Text(
            text = "No audit log entries recorded for this leave entry.",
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
                  text = formatLeaveAuditTimestamp(
                    epochMs = entry.createdAtEpochMs,
                    timeZoneId = profileTimeZoneId,
                    use24HourClock = use24HourClock
                  ),
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
              Text(
                text = "Reason: ${entry.reason}",
                style = MaterialTheme.typography.bodySmall
              )
              val summary = summarizeLeaveAuditJson(entry.fieldChangesJson)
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
          .testTag("btn_close_leave_audit_dialog")
      ) {
        Text("Close")
      }
    }
  )
}

private fun summarizeLeaveAuditJson(jsonText: String): String {
  return runCatching {
    val root = JSONObject(jsonText)
    val before = root.optJSONObject("before")
    val after = root.optJSONObject("after")
    val removed = root.optBoolean("removed", false)
    when {
      removed && before != null -> {
        "Removed snapshot: ${before.optString("leaveType")} (${before.optString("dayFraction")}) on ${before.optString("date")}"
      }
      before != null && after != null -> {
        val keys = linkedSetOf<String>()
        before.keys().forEach { keys.add(it) }
        after.keys().forEach { keys.add(it) }
        val diffs = keys.mapNotNull { key ->
          val b = if (before.isNull(key)) "null" else before.opt(key)?.toString() ?: "null"
          val a = if (after.isNull(key)) "null" else after.opt(key)?.toString() ?: "null"
          if (b != a) "$key: $b → $a" else null
        }
        if (diffs.isEmpty()) "No field values changed." else diffs.joinToString("\n")
      }
      else -> {
        val source = root.optString("source", "")
        if (source.isNotEmpty()) "Source: $source" else jsonText
      }
    }
  }.getOrDefault(jsonText)
}

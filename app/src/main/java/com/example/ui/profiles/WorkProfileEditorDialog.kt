package com.example.ui.profiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.example.core.time.DateTimeUtils
import com.example.domain.model.WorkProfile
import java.time.LocalDate

private val CommonTimeZones = listOf(
  "Asia/Kolkata",
  "UTC",
  "Asia/Dubai",
  "Asia/Singapore",
  "Europe/London",
  "America/New_York"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkProfileEditorDialog(
  existingProfile: WorkProfile?,
  defaultTimeZoneId: String,
  defaultJoinDate: LocalDate,
  onDismiss: () -> Unit,
  onSave: (WorkProfile, String) -> Unit
) {
  val isEditing = existingProfile != null
  var employerName by remember(existingProfile) { mutableStateOf(existingProfile?.employerName.orEmpty()) }
  var roleTitle by remember(existingProfile) { mutableStateOf(existingProfile?.roleTitle.orEmpty()) }
  var currencyCode by remember(existingProfile) { mutableStateOf(existingProfile?.currencyCode ?: "INR") }
  var timeZoneId by remember(existingProfile) {
    mutableStateOf(existingProfile?.timeZoneId ?: defaultTimeZoneId.ifBlank { "Asia/Kolkata" })
  }
  var joinDateText by remember(existingProfile, defaultJoinDate) {
    mutableStateOf(
      existingProfile?.joinDate?.let(DateTimeUtils::formatIsoDate)
        ?: DateTimeUtils.formatIsoDate(defaultJoinDate)
    )
  }
  var exitDateText by remember(existingProfile) {
    mutableStateOf(existingProfile?.exitDate?.let(DateTimeUtils::formatIsoDate).orEmpty())
  }
  var isCurrentlyEmployed by remember(existingProfile) {
    mutableStateOf(existingProfile?.isActive ?: true)
  }
  var notes by remember(existingProfile) { mutableStateOf(existingProfile?.notes.orEmpty()) }
  var editReason by remember(existingProfile) {
    mutableStateOf(if (isEditing) "" else "Initial work profile setup")
  }
  var validationError by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = if (isEditing) "Edit Work Profile" else "New Work Profile",
        style = MaterialTheme.typography.titleLarge
      )
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 460.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        if (validationError != null) {
          Text(
            text = validationError!!,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("profile_editor_error")
          )
        }

        OutlinedTextField(
          value = employerName,
          onValueChange = { employerName = it; validationError = null },
          label = { Text("Employer Name *") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_employer_name")
        )

        OutlinedTextField(
          value = roleTitle,
          onValueChange = { roleTitle = it },
          label = { Text("Role / Department (Optional)") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_role_title")
        )

        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          OutlinedTextField(
            value = joinDateText,
            onValueChange = { joinDateText = it; validationError = null },
            label = { Text("Join Date *") },
            placeholder = { Text("YYYY-MM-DD") },
            singleLine = true,
            modifier = Modifier
              .weight(1f)
              .testTag("input_join_date")
          )
          OutlinedTextField(
            value = exitDateText,
            onValueChange = { exitDateText = it; validationError = null },
            label = { Text("Exit Date") },
            placeholder = { Text("Optional") },
            singleLine = true,
            modifier = Modifier
              .weight(1f)
              .testTag("input_exit_date")
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Currently employed here",
              style = MaterialTheme.typography.bodyMedium
            )
            Text(
              text = "Employment status is independent of which profile is selected.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          Switch(
            checked = isCurrentlyEmployed,
            onCheckedChange = { isCurrentlyEmployed = it },
            modifier = Modifier.testTag("switch_currently_employed")
          )
        }

        OutlinedTextField(
          value = timeZoneId,
          onValueChange = { timeZoneId = it; validationError = null },
          label = { Text("Profile Timezone (IANA ID) *") },
          supportingText = {
            val valid = DateTimeUtils.isValidZoneId(timeZoneId.trim())
            Text(
              text = if (valid) {
                "Work dates, shifts, and salary cycles anchor to this timezone."
              } else {
                "Invalid IANA timezone ID (e.g., Asia/Kolkata, UTC)."
              },
              color = if (valid) {
                MaterialTheme.colorScheme.onSurfaceVariant
              } else {
                MaterialTheme.colorScheme.error
              }
            )
          },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_profile_timezone")
        )

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          CommonTimeZones.forEach { zone ->
            FilterChip(
              selected = timeZoneId.trim() == zone,
              onClick = { timeZoneId = zone; validationError = null },
              label = { Text(zone, style = MaterialTheme.typography.labelSmall) }
            )
          }
        }

        OutlinedTextField(
          value = currencyCode,
          onValueChange = { currencyCode = it.uppercase().take(3) },
          label = { Text("Currency Code") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_currency_code")
        )

        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it },
          label = { Text("Notes (Optional)") },
          minLines = 2,
          maxLines = 3,
          modifier = Modifier.fillMaxWidth()
        )

        if (isEditing) {
          OutlinedTextField(
            value = editReason,
            onValueChange = { editReason = it; validationError = null },
            label = { Text("Reason for change (Audit Log) *") },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("input_profile_edit_reason")
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val trimmedName = employerName.trim()
          val trimmedZone = timeZoneId.trim()
          val parsedJoin = runCatching { DateTimeUtils.parseIsoDate(joinDateText.trim()) }.getOrNull()
          val parsedExit = exitDateText.trim().takeIf { it.isNotEmpty() }?.let {
            runCatching { DateTimeUtils.parseIsoDate(it) }.getOrNull()
          }

          when {
            trimmedName.isEmpty() -> validationError = "Employer name cannot be blank."
            !DateTimeUtils.isValidZoneId(trimmedZone) ->
              validationError = "Enter a valid IANA timezone ID (e.g., Asia/Kolkata)."
            parsedJoin == null -> validationError = "Join date must use YYYY-MM-DD format."
            exitDateText.trim().isNotEmpty() && parsedExit == null ->
              validationError = "Exit date must use YYYY-MM-DD format."
            parsedExit != null && parsedExit.isBefore(parsedJoin) ->
              validationError = "Exit date cannot be before join date."
            editReason.trim().isEmpty() ->
              validationError = "Please enter an audit reason for this update."
            else -> {
              val model = WorkProfile(
                id = existingProfile?.id ?: 0L,
                employerName = trimmedName,
                roleTitle = roleTitle.trim().ifEmpty { null },
                currencyCode = currencyCode.trim().ifEmpty { "INR" },
                timeZoneId = trimmedZone,
                joinDate = parsedJoin,
                exitDate = parsedExit,
                isActive = isCurrentlyEmployed,
                isArchived = existingProfile?.isArchived ?: false,
                notes = notes.trim().ifEmpty { null },
                createdAtEpochMs = existingProfile?.createdAtEpochMs ?: 0L,
                updatedAtEpochMs = 0L
              )
              onSave(model, editReason.trim())
            }
          }
        },
        modifier = Modifier.testTag("btn_save_work_profile")
      ) {
        Text(if (isEditing) "Save Changes" else "Create Profile")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    }
  )
}

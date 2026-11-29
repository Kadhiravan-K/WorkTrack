package com.example.ui.profiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.ShiftTemplate
import com.example.domain.model.ShiftTimeUtils
import kotlin.math.roundToInt

@Composable
fun ShiftTemplateEditorDialog(
  workProfileId: Long,
  existingTemplate: ShiftTemplate?,
  onDismiss: () -> Unit,
  onSave: (ShiftTemplate, String) -> Unit
) {
  val isEditing = existingTemplate != null
  var name by remember(existingTemplate) { mutableStateOf(existingTemplate?.name.orEmpty()) }
  var startClock by remember(existingTemplate) {
    mutableStateOf(
      ShiftTimeUtils.formatMinutesAsClock(existingTemplate?.startMinutesFromMidnight ?: (9 * 60), true)
    )
  }
  var durationMinutesText by remember(existingTemplate) {
    mutableStateOf((existingTemplate?.durationMinutes ?: 540).toString())
  }
  var breakMinutesText by remember(existingTemplate) {
    mutableStateOf((existingTemplate?.breakMinutes ?: 60).toString())
  }
  var graceMinutesText by remember(existingTemplate) {
    mutableStateOf((existingTemplate?.graceLateMinutes ?: 15).toString())
  }
  var halfDayMinutesText by remember(existingTemplate) {
    mutableStateOf((existingTemplate?.halfDayThresholdMinutes ?: 240).toString())
  }
  var isDefault by remember(existingTemplate) { mutableStateOf(existingTemplate?.isDefault ?: false) }
  var overtimeEnabled by remember(existingTemplate) {
    mutableStateOf(existingTemplate?.overtimeEnabled ?: false)
  }
  var otThresholdText by remember(existingTemplate) {
    mutableStateOf((existingTemplate?.overtimeThresholdMinutes ?: 30).toString())
  }
  var otMultiplierText by remember(existingTemplate) {
    val bps = existingTemplate?.overtimeMultiplierBps ?: 15_000
    mutableStateOf(String.format("%.2f", bps / 10_000.0))
  }
  var reason by remember(existingTemplate) {
    mutableStateOf(if (isEditing) "" else "Created shift template")
  }
  var validationError by remember { mutableStateOf<String?>(null) }

  val previewStart = ShiftTimeUtils.parseClockMinutes(startClock)
  val previewDuration = durationMinutesText.toIntOrNull()
  val isOvernightPreview = previewStart != null && previewDuration != null &&
    previewDuration > 0 && ShiftTimeUtils.isOvernight(previewStart, previewDuration)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = if (isEditing) "Edit Shift Template" else "New Shift Template",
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
            modifier = Modifier.testTag("shift_editor_error")
          )
        }

        OutlinedTextField(
          value = name,
          onValueChange = { name = it; validationError = null },
          label = { Text("Shift Name *") },
          placeholder = { Text("e.g., General, Morning, Night") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_shift_name")
        )

        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          OutlinedTextField(
            value = startClock,
            onValueChange = { startClock = it; validationError = null },
            label = { Text("Start (HH:mm) *") },
            placeholder = { Text("09:00") },
            singleLine = true,
            modifier = Modifier
              .weight(1f)
              .testTag("input_shift_start")
          )
          OutlinedTextField(
            value = durationMinutesText,
            onValueChange = { durationMinutesText = it.filter(Char::isDigit); validationError = null },
            label = { Text("Duration (min) *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier
              .weight(1f)
              .testTag("input_shift_duration")
          )
        }

        if (previewStart != null && previewDuration != null && previewDuration in 1..1440) {
          val endClock = ShiftTimeUtils.formatMinutesAsClock(previewStart + previewDuration, true)
          Surface(
            shape = MaterialTheme.shapes.small,
            color = if (isOvernightPreview) {
              MaterialTheme.colorScheme.tertiaryContainer
            } else {
              MaterialTheme.colorScheme.surfaceVariant
            }
          ) {
            Text(
              text = if (isOvernightPreview) {
                "Overnight shift: $startClock → $endClock (+1 day, ${ShiftTimeUtils.formatDuration(previewDuration)})"
              } else {
                "Shift window: $startClock → $endClock (${ShiftTimeUtils.formatDuration(previewDuration)})"
              },
              style = MaterialTheme.typography.labelMedium,
              color = if (isOvernightPreview) {
                MaterialTheme.colorScheme.onTertiaryContainer
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("shift_overnight_indicator")
            )
          }
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          OutlinedTextField(
            value = breakMinutesText,
            onValueChange = { breakMinutesText = it.filter(Char::isDigit); validationError = null },
            label = { Text("Break (min)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = graceMinutesText,
            onValueChange = { graceMinutesText = it.filter(Char::isDigit); validationError = null },
            label = { Text("Grace (min)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }

        OutlinedTextField(
          value = halfDayMinutesText,
          onValueChange = { halfDayMinutesText = it.filter(Char::isDigit); validationError = null },
          label = { Text("Half-day threshold (min) *") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text("Set as default shift for this profile", style = MaterialTheme.typography.bodyMedium)
          Switch(
            checked = isDefault,
            onCheckedChange = { isDefault = it },
            modifier = Modifier.testTag("switch_shift_default")
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text("Enable overtime calculation", style = MaterialTheme.typography.bodyMedium)
          Switch(
            checked = overtimeEnabled,
            onCheckedChange = { overtimeEnabled = it },
            modifier = Modifier.testTag("switch_shift_overtime")
          )
        }

        if (overtimeEnabled) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            OutlinedTextField(
              value = otThresholdText,
              onValueChange = { otThresholdText = it.filter(Char::isDigit); validationError = null },
              label = { Text("OT min threshold") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = otMultiplierText,
              onValueChange = { otMultiplierText = it; validationError = null },
              label = { Text("Multiplier (e.g. 1.5)") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
          }
        }

        if (isEditing) {
          OutlinedTextField(
            value = reason,
            onValueChange = { reason = it; validationError = null },
            label = { Text("Reason for change (Audit Log) *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val trimmedName = name.trim()
          val startMin = ShiftTimeUtils.parseClockMinutes(startClock)
          val durationMin = durationMinutesText.toIntOrNull()
          val breakMin = breakMinutesText.toIntOrNull() ?: 0
          val graceMin = graceMinutesText.toIntOrNull() ?: 0
          val halfDayMin = halfDayMinutesText.toIntOrNull()
          val otThreshold = otThresholdText.toIntOrNull() ?: 0
          val otMultDouble = otMultiplierText.toDoubleOrNull()
          val otMultBps = otMultDouble?.let { (it * 10_000.0).roundToInt() }

          when {
            trimmedName.isEmpty() -> validationError = "Shift name cannot be blank."
            startMin == null -> validationError = "Start time must be HH:mm (00:00–23:59)."
            durationMin == null || durationMin !in 1..1440 ->
              validationError = "Duration must be between 1 and 1440 minutes."
            breakMin < 0 || breakMin >= durationMin ->
              validationError = "Break must be zero or less than shift duration."
            halfDayMin == null || halfDayMin !in 1..durationMin ->
              validationError = "Half-day threshold must be between 1 and shift duration."
            overtimeEnabled && (otMultBps == null || otMultBps < 10_000) ->
              validationError = "Overtime multiplier must be at least 1.0."
            reason.trim().isEmpty() -> validationError = "Please enter an audit reason."
            else -> {
              val model = ShiftTemplate(
                id = existingTemplate?.id ?: 0L,
                workProfileId = workProfileId,
                name = trimmedName,
                startMinutesFromMidnight = startMin,
                durationMinutes = durationMin,
                breakMinutes = breakMin,
                graceLateMinutes = graceMin,
                halfDayThresholdMinutes = halfDayMin,
                overtimeEnabled = overtimeEnabled,
                overtimeThresholdMinutes = otThreshold,
                overtimeMultiplierBps = otMultBps ?: 10_000,
                isDefault = isDefault,
                isArchived = existingTemplate?.isArchived ?: false,
                createdAtEpochMs = existingTemplate?.createdAtEpochMs ?: 0L,
                updatedAtEpochMs = 0L
              )
              onSave(model, reason.trim())
            }
          }
        },
        modifier = Modifier.testTag("btn_save_shift_template")
      ) {
        Text(if (isEditing) "Save Changes" else "Add Shift")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    }
  )
}

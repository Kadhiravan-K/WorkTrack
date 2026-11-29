package com.example.ui.commute

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.commute.CommuteJourney
import com.example.domain.commute.CommuteJourneyInput
import com.example.domain.commute.CommuteMode
import com.example.domain.commute.CommutePlace
import com.example.domain.commute.CommuteValidationResult
import com.example.domain.commute.CommuteValidator
import com.example.domain.commute.DailyCommuteRecord
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.GlobalAuditLogEntry
import com.example.ui.theme.MonoFontFamily
import java.time.LocalDate

@Composable
fun DailyCommuteEditorDialog(
  existing: DailyCommuteRecord?,
  profileName: String,
  defaultDate: LocalDate,
  allPlaces: List<CommutePlace>,
  activePlaces: List<CommutePlace>,
  allModes: List<CommuteMode>,
  activeModes: List<CommuteMode>,
  onDismiss: () -> Unit,
  onSave: (
    recordId: Long?,
    travelDate: LocalDate,
    outbound: CommuteJourneyInput?,
    returnJourney: CommuteJourneyInput?,
    auditReason: String?
  ) -> Unit
) {
  val isEdit = existing != null
  var dateText by remember(existing?.id, defaultDate) {
    mutableStateOf((existing?.travelDate ?: defaultDate).toString())
  }

  var includeOutbound by remember(existing?.id) {
    mutableStateOf(if (isEdit) existing?.outbound != null else true)
  }
  var outPickupId by remember(existing?.id, activePlaces) {
    mutableStateOf(existing?.outbound?.pickupPlaceId ?: activePlaces.firstOrNull()?.id)
  }
  var outDropId by remember(existing?.id, activePlaces) {
    mutableStateOf(
      existing?.outbound?.dropPlaceId
        ?: activePlaces.lastOrNull()?.id
        ?: activePlaces.firstOrNull()?.id
    )
  }
  var outModeId by remember(existing?.id, activeModes) {
    mutableStateOf(existing?.outbound?.modeId ?: activeModes.firstOrNull()?.id)
  }
  var outProvider by remember(existing?.id) {
    mutableStateOf(existing?.outbound?.providerOrPerson.orEmpty())
  }
  var outNotes by remember(existing?.id) {
    mutableStateOf(existing?.outbound?.notes.orEmpty())
  }

  var includeReturn by remember(existing?.id) {
    mutableStateOf(existing?.returnJourney != null)
  }
  var retPickupId by remember(existing?.id, activePlaces) {
    mutableStateOf(
      existing?.returnJourney?.pickupPlaceId
        ?: activePlaces.lastOrNull()?.id
        ?: activePlaces.firstOrNull()?.id
    )
  }
  var retDropId by remember(existing?.id, activePlaces) {
    mutableStateOf(existing?.returnJourney?.dropPlaceId ?: activePlaces.firstOrNull()?.id)
  }
  var retModeId by remember(existing?.id, activeModes) {
    mutableStateOf(existing?.returnJourney?.modeId ?: activeModes.firstOrNull()?.id)
  }
  var retProvider by remember(existing?.id) {
    mutableStateOf(existing?.returnJourney?.providerOrPerson.orEmpty())
  }
  var retNotes by remember(existing?.id) {
    mutableStateOf(existing?.returnJourney?.notes.orEmpty())
  }

  var auditReason by remember(existing?.id) { mutableStateOf("") }
  var localError by remember(existing?.id) { mutableStateOf<String?>(null) }

  val outPickupChoices = remember(activePlaces, allPlaces, existing?.outbound?.pickupPlaceId) {
    buildPlaceChoices(activePlaces, allPlaces, existing?.outbound?.pickupPlaceId)
  }
  val outDropChoices = remember(activePlaces, allPlaces, existing?.outbound?.dropPlaceId) {
    buildPlaceChoices(activePlaces, allPlaces, existing?.outbound?.dropPlaceId)
  }
  val outModeChoices = remember(activeModes, allModes, existing?.outbound?.modeId) {
    buildModeChoices(activeModes, allModes, existing?.outbound?.modeId)
  }

  val retPickupChoices = remember(activePlaces, allPlaces, existing?.returnJourney?.pickupPlaceId) {
    buildPlaceChoices(activePlaces, allPlaces, existing?.returnJourney?.pickupPlaceId)
  }
  val retDropChoices = remember(activePlaces, allPlaces, existing?.returnJourney?.dropPlaceId) {
    buildPlaceChoices(activePlaces, allPlaces, existing?.returnJourney?.dropPlaceId)
  }
  val retModeChoices = remember(activeModes, allModes, existing?.returnJourney?.modeId) {
    buildModeChoices(activeModes, allModes, existing?.returnJourney?.modeId)
  }

  val samePlaceWarnings = buildList {
    if (includeOutbound && outPickupId != null && outPickupId == outDropId) {
      add("Outbound pickup and drop are the same saved place (allowed).")
    }
    if (includeReturn && retPickupId != null && retPickupId == retDropId) {
      add("Return pickup and drop are the same saved place (allowed).")
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = if (isEdit) {
          stringResource(R.string.commute_dialog_edit_title)
        } else {
          stringResource(R.string.commute_dialog_add_title)
        }
      )
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Text(
          text = "Profile: $profileName",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
          value = dateText,
          onValueChange = { dateText = it; localError = null },
          label = { Text("Travel Date (YYYY-MM-DD)*") },
          placeholder = { Text("2026-05-20") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_commute_date")
        )

        JourneyEditorSection(
          sectionTagPrefix = "outbound",
          title = "${CommuteEmojiHelper.OUTBOUND_EMOJI} Outbound Journey",
          enabled = includeOutbound,
          onEnabledChange = { includeOutbound = it; localError = null },
          pickupChoices = outPickupChoices,
          dropChoices = outDropChoices,
          modeChoices = outModeChoices,
          selectedPickupId = outPickupId,
          selectedDropId = outDropId,
          selectedModeId = outModeId,
          providerText = outProvider,
          notesText = outNotes,
          onSelectPickup = { outPickupId = it; localError = null },
          onSelectDrop = { outDropId = it; localError = null },
          onSelectMode = { outModeId = it; localError = null },
          onProviderChange = { outProvider = it },
          onNotesChange = { outNotes = it }
        )

        JourneyEditorSection(
          sectionTagPrefix = "return",
          title = "${CommuteEmojiHelper.RETURN_EMOJI} Return Journey",
          enabled = includeReturn,
          onEnabledChange = { includeReturn = it; localError = null },
          pickupChoices = retPickupChoices,
          dropChoices = retDropChoices,
          modeChoices = retModeChoices,
          selectedPickupId = retPickupId,
          selectedDropId = retDropId,
          selectedModeId = retModeId,
          providerText = retProvider,
          notesText = retNotes,
          onSelectPickup = { retPickupId = it; localError = null },
          onSelectDrop = { retDropId = it; localError = null },
          onSelectMode = { retModeId = it; localError = null },
          onProviderChange = { retProvider = it },
          onNotesChange = { retNotes = it }
        )

        if (samePlaceWarnings.isNotEmpty()) {
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.tertiaryContainer,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("banner_commute_same_place_warning")
          ) {
            Text(
              text = "⚠️ ${samePlaceWarnings.joinToString(" ")}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
              modifier = Modifier.padding(10.dp)
            )
          }
        }

        OutlinedTextField(
          value = auditReason,
          onValueChange = { auditReason = it },
          label = { Text("Audit Note (optional)") },
          placeholder = { Text("e.g., Took colleague lift on return") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_commute_audit_reason")
        )

        localError?.let { err ->
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("text_commute_editor_error")
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val parsedDate = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
          if (parsedDate == null) {
            localError = "Travel date must be in YYYY-MM-DD format."
            return@TextButton
          }

          val outboundInput = if (includeOutbound) {
            CommuteJourneyInput(
              pickupPlaceId = outPickupId,
              dropPlaceId = outDropId,
              modeId = outModeId,
              providerOrPerson = CommuteValidator.normalizeOptionalText(outProvider),
              notes = CommuteValidator.normalizeOptionalText(outNotes)
            )
          } else {
            null
          }
          val returnInput = if (includeReturn) {
            CommuteJourneyInput(
              pickupPlaceId = retPickupId,
              dropPlaceId = retDropId,
              modeId = retModeId,
              providerOrPerson = CommuteValidator.normalizeOptionalText(retProvider),
              notes = CommuteValidator.normalizeOptionalText(retNotes)
            )
          } else {
            null
          }

          val validation = CommuteValidator.validateDailyCommute(outboundInput, returnInput)
          if (validation is CommuteValidationResult.Invalid) {
            localError = validation.message
            return@TextButton
          }

          onSave(
            existing?.id,
            parsedDate,
            outboundInput,
            returnInput,
            CommuteValidator.normalizeOptionalText(auditReason)
          )
        },
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("btn_save_daily_commute")
      ) {
        Text(if (isEdit) "Save Changes" else "Save Commute")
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
private fun JourneyEditorSection(
  sectionTagPrefix: String,
  title: String,
  enabled: Boolean,
  onEnabledChange: (Boolean) -> Unit,
  pickupChoices: List<CommutePlace>,
  dropChoices: List<CommutePlace>,
  modeChoices: List<CommuteMode>,
  selectedPickupId: Long?,
  selectedDropId: Long?,
  selectedModeId: Long?,
  providerText: String,
  notesText: String,
  onSelectPickup: (Long) -> Unit,
  onSelectDrop: (Long) -> Unit,
  onSelectMode: (Long) -> Unit,
  onProviderChange: (String) -> Unit,
  onNotesChange: (String) -> Unit
) {
  Surface(
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(text = title, style = MaterialTheme.typography.titleSmall)
        Switch(
          checked = enabled,
          onCheckedChange = onEnabledChange,
          modifier = Modifier.testTag("switch_commute_${sectionTagPrefix}_enabled")
        )
      }

      if (enabled) {
        Text("Pickup Point*", style = MaterialTheme.typography.labelMedium)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          pickupChoices.forEach { place ->
            FilterChip(
              selected = selectedPickupId == place.id,
              onClick = { onSelectPickup(place.id) },
              label = { Text(CommuteEmojiHelper.formatPlaceLabel(place)) },
              modifier = Modifier.testTag("chip_${sectionTagPrefix}_pickup_${place.id}")
            )
          }
        }

        Text("Drop Point*", style = MaterialTheme.typography.labelMedium)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          dropChoices.forEach { place ->
            FilterChip(
              selected = selectedDropId == place.id,
              onClick = { onSelectDrop(place.id) },
              label = { Text(CommuteEmojiHelper.formatPlaceLabel(place)) },
              modifier = Modifier.testTag("chip_${sectionTagPrefix}_drop_${place.id}")
            )
          }
        }

        Text("Travel Mode*", style = MaterialTheme.typography.labelMedium)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          modeChoices.forEach { mode ->
            FilterChip(
              selected = selectedModeId == mode.id,
              onClick = { onSelectMode(mode.id) },
              label = { Text(CommuteEmojiHelper.formatModeLabel(mode)) },
              modifier = Modifier.testTag("chip_${sectionTagPrefix}_mode_${mode.id}")
            )
          }
        }

        OutlinedTextField(
          value = providerText,
          onValueChange = onProviderChange,
          label = { Text("Driver / Colleague / Service (optional)") },
          placeholder = { Text("e.g., Bus 42, Arun, Rapido") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_${sectionTagPrefix}_provider")
        )

        OutlinedTextField(
          value = notesText,
          onValueChange = onNotesChange,
          label = { Text("Journey Notes (optional)") },
          placeholder = { Text("e.g., Rain delay or alternate stop") },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_${sectionTagPrefix}_notes")
        )
      }
    }
  }
}

@Composable
fun DeleteCommuteDialog(
  record: DailyCommuteRecord,
  onDismiss: () -> Unit,
  onConfirmDelete: (auditReason: String) -> Unit
) {
  var reasonText by remember(record.id) { mutableStateOf("") }
  var localError by remember(record.id) { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.commute_dialog_delete_title)) },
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
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Text(
              text = record.travelDate.toString(),
              style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily)
            )
            record.outbound?.let { leg ->
              Text(
                text = formatJourneyInlineSummary(CommuteEmojiHelper.OUTBOUND_EMOJI, leg),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            record.returnJourney?.let { leg ->
              Text(
                text = formatJourneyInlineSummary(CommuteEmojiHelper.RETURN_EMOJI, leg),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }

        Text(
          text = "A complete snapshot of this commute log will be recorded in the profile audit log before removal.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
          value = reasonText,
          onValueChange = { reasonText = it; localError = null },
          label = { Text("Removal Reason (required for audit)*") },
          placeholder = { Text("e.g., Logged on wrong date") },
          isError = localError != null && reasonText.isBlank(),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_delete_commute_reason")
        )

        localError?.let { err ->
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("text_delete_commute_error")
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val trimmed = reasonText.trim()
          if (trimmed.isEmpty()) {
            localError = "A non-blank audit reason is required to remove this commute log."
            return@TextButton
          }
          onConfirmDelete(trimmed)
        },
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("btn_confirm_delete_commute")
      ) {
        Text("Remove Log", color = MaterialTheme.colorScheme.error)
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
fun CommuteRecordAuditHistoryDialog(
  record: DailyCommuteRecord,
  profileTimeZoneId: String,
  entries: List<AuditLogEntry>,
  use24HourClock: Boolean,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("🧾 Commute Audit • ${record.travelDate}") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        if (entries.isEmpty()) {
          Text(
            text = "No audit log entries recorded for this commute entry.",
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
                  text = CommuteEmojiHelper.formatAuditTimestamp(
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
              val summary = CommuteEmojiHelper.summarizeAuditJson(entry.fieldChangesJson)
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
          .testTag("btn_close_commute_audit_dialog")
      ) {
        Text("Close")
      }
    }
  )
}

@Composable
fun CommuteGlobalAuditHistoryDialog(
  title: String,
  deviceTimeZoneId: String,
  entries: List<GlobalAuditLogEntry>,
  use24HourClock: Boolean,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(
          text = "Shared app-wide audit log (not attributed to any single Work Profile).",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (entries.isEmpty()) {
          Text(
            text = "No global audit entries recorded yet.",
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
                  text = CommuteEmojiHelper.formatAuditTimestamp(
                    epochMs = entry.createdAtEpochMs,
                    timeZoneId = deviceTimeZoneId,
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
              val summary = CommuteEmojiHelper.summarizeAuditJson(entry.fieldChangesJson)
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
          .testTag("btn_close_commute_global_audit_dialog")
      ) {
        Text("Close")
      }
    }
  )
}

internal fun formatJourneyInlineSummary(directionEmoji: String, leg: CommuteJourney): String {
  val modeEmoji = CommuteEmojiHelper.modeEmojiByName(leg.modeNameSnapshot)
  return "$directionEmoji ${leg.pickupNameSnapshot} → ${leg.dropNameSnapshot} ($modeEmoji ${leg.modeNameSnapshot})"
}

private fun buildPlaceChoices(
  activePlaces: List<CommutePlace>,
  allPlaces: List<CommutePlace>,
  preservedPlaceId: Long?
): List<CommutePlace> {
  if (preservedPlaceId == null || activePlaces.any { it.id == preservedPlaceId }) {
    return activePlaces
  }
  val preserved = allPlaces.firstOrNull { it.id == preservedPlaceId } ?: return activePlaces
  return activePlaces + preserved
}

private fun buildModeChoices(
  activeModes: List<CommuteMode>,
  allModes: List<CommuteMode>,
  preservedModeId: Long?
): List<CommuteMode> {
  if (preservedModeId == null || activeModes.any { it.id == preservedModeId }) {
    return activeModes
  }
  val preserved = allModes.firstOrNull { it.id == preservedModeId } ?: return activeModes
  return activeModes + preserved
}

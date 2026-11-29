package com.example.ui.kit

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
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.kit.KitItem
import com.example.domain.kit.KitItemWithLocation
import com.example.domain.kit.KitLocation
import com.example.domain.kit.KitValidationResult
import com.example.domain.kit.KitValidator
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.GlobalAuditLogEntry
import com.example.ui.theme.MonoFontFamily
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KitItemEditorDialog(
  existing: KitItemWithLocation?,
  profileName: String,
  activeLocations: List<KitLocation>,
  onDismiss: () -> Unit,
  onSave: (
    name: String,
    description: String?,
    issuedBy: String?,
    issueDate: LocalDate?,
    currentLocationId: Long,
    auditReason: String?
  ) -> Unit
) {
  val isEdit = existing != null
  val selectableLocations = remember(existing, activeLocations) {
    val base = activeLocations.toMutableList()
    if (existing != null && existing.location.isArchived && base.none { it.id == existing.location.id }) {
      base.add(existing.location)
    }
    base.toList()
  }

  var nameText by remember(existing?.item?.id) { mutableStateOf(existing?.item?.name.orEmpty()) }
  var descriptionText by remember(existing?.item?.id) { mutableStateOf(existing?.item?.description.orEmpty()) }
  var issuedByText by remember(existing?.item?.id) { mutableStateOf(existing?.item?.issuedBy.orEmpty()) }
  var issueDateText by remember(existing?.item?.id) {
    mutableStateOf(existing?.item?.issueDate?.toString().orEmpty())
  }
  var selectedLocationId by remember(existing?.item?.id, selectableLocations) {
    mutableStateOf(existing?.item?.currentLocationId ?: selectableLocations.firstOrNull()?.id)
  }
  var auditReasonText by remember(existing?.item?.id) { mutableStateOf("") }
  var localError by remember(existing?.item?.id) { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = if (isEdit) {
          stringResource(R.string.kit_dialog_edit_title)
        } else {
          stringResource(R.string.kit_dialog_add_title)
        }
      )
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

        OutlinedTextField(
          value = nameText,
          onValueChange = { nameText = it; localError = null },
          label = { Text("Item Name*") },
          placeholder = { Text("e.g., Safety Shoes, Multimeter, ID Badge") },
          singleLine = true,
          isError = localError != null && nameText.isBlank(),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_kit_item_name")
        )

        Text(
          text = "Current Location*",
          style = MaterialTheme.typography.labelMedium
        )
        if (selectableLocations.isEmpty()) {
          Text(
            text = "No active locations available. Add a location first.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
          )
        } else {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            selectableLocations.forEach { loc ->
              FilterChip(
                selected = selectedLocationId == loc.id,
                onClick = {
                  selectedLocationId = loc.id
                  localError = null
                },
                label = { Text(KitEmojiHelper.formatLocationChipLabel(loc)) },
                modifier = Modifier.testTag("chip_editor_kit_location_${loc.id}")
              )
            }
          }
        }

        OutlinedTextField(
          value = descriptionText,
          onValueChange = { descriptionText = it },
          label = { Text("Description / Notes (optional)") },
          placeholder = { Text("Size, serial number, or condition") },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_kit_item_description")
        )

        OutlinedTextField(
          value = issuedByText,
          onValueChange = { issuedByText = it },
          label = { Text("Issued By (optional)") },
          placeholder = { Text("e.g., Store Room, Supervisor, Self") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_kit_item_issued_by")
        )

        OutlinedTextField(
          value = issueDateText,
          onValueChange = { issueDateText = it; localError = null },
          label = { Text("Issue Date (optional, YYYY-MM-DD)") },
          placeholder = { Text("2026-05-20") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_kit_item_issue_date")
        )

        OutlinedTextField(
          value = auditReasonText,
          onValueChange = { auditReasonText = it },
          label = { Text("Audit Note (optional)") },
          placeholder = { Text("e.g., Issued at onboarding or updated location") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_kit_item_audit_reason")
        )

        localError?.let { err ->
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("text_kit_item_editor_error")
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val chosenLocation = selectableLocations.firstOrNull { it.id == selectedLocationId }
          val validation = KitValidator.validateItemInput(
            name = nameText,
            currentLocation = chosenLocation,
            allowArchivedLocationIfUnchanged = isEdit,
            existingLocationId = existing?.item?.currentLocationId
          )
          if (validation is KitValidationResult.Invalid) {
            localError = validation.message
            return@TextButton
          }
          val parsedDateResult = KitValidator.parseOptionalIsoDate(issueDateText)
          if (parsedDateResult.isFailure) {
            localError = parsedDateResult.exceptionOrNull()?.message
              ?: "Issue date must be in YYYY-MM-DD format."
            return@TextButton
          }
          onSave(
            nameText.trim(),
            KitValidator.normalizeOptionalText(descriptionText),
            KitValidator.normalizeOptionalText(issuedByText),
            parsedDateResult.getOrNull(),
            chosenLocation!!.id,
            KitValidator.normalizeOptionalText(auditReasonText)
          )
        },
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("btn_save_kit_item")
      ) {
        Text(if (isEdit) "Save Changes" else "Save Item")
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
fun DeleteKitItemDialog(
  entry: KitItemWithLocation,
  onDismiss: () -> Unit,
  onConfirmDelete: (auditReason: String) -> Unit
) {
  var reasonText by remember(entry.item.id) { mutableStateOf("") }
  var localError by remember(entry.item.id) { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.kit_dialog_delete_title)) },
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
              text = entry.item.name,
              style = MaterialTheme.typography.titleSmall
            )
            Text(
              text = KitEmojiHelper.formatLocationChipLabel(entry.location),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }

        Text(
          text = "A snapshot of this item will be recorded in the profile audit log before removal.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
          value = reasonText,
          onValueChange = { reasonText = it; localError = null },
          label = { Text("Removal Reason (required for audit)*") },
          placeholder = { Text("e.g., Returned to store room or replaced") },
          isError = localError != null && reasonText.isBlank(),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_delete_kit_reason")
        )

        localError?.let { err ->
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("text_delete_kit_error")
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val trimmed = reasonText.trim()
          if (trimmed.isEmpty()) {
            localError = "A non-blank audit reason is required to remove this item."
            return@TextButton
          }
          onConfirmDelete(trimmed)
        },
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("btn_confirm_delete_kit_item")
      ) {
        Text("Remove Item", color = MaterialTheme.colorScheme.error)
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
fun ManageKitLocationsDialog(
  allLocations: List<KitLocation>,
  onAddLocation: (name: String, onDone: (Result<KitLocation>) -> Unit) -> Unit,
  onRenameLocation: (locationId: Long, newName: String, onDone: (Result<KitLocation>) -> Unit) -> Unit,
  onArchiveLocation: (locationId: Long, onDone: (Result<KitLocation>) -> Unit) -> Unit,
  onRestoreLocation: (locationId: Long, onDone: (Result<KitLocation>) -> Unit) -> Unit,
  onOpenLocationAudit: (KitLocation) -> Unit,
  onDismiss: () -> Unit
) {
  var newLocationName by remember { mutableStateOf("") }
  var renamingLocationId by remember { mutableStateOf<Long?>(null) }
  var renameDraft by remember { mutableStateOf("") }
  var localError by remember { mutableStateOf<String?>(null) }

  val activeLocations = remember(allLocations) { allLocations.filter { !it.isArchived } }
  val archivedLocations = remember(allLocations) { allLocations.filter { it.isArchived } }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.kit_dialog_locations_title)) },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(
          text = stringResource(R.string.kit_locations_shared_note),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          OutlinedTextField(
            value = newLocationName,
            onValueChange = { newLocationName = it; localError = null },
            label = { Text("New Location") },
            placeholder = { Text("e.g., Bike Box") },
            singleLine = true,
            modifier = Modifier
              .weight(1f)
              .testTag("input_new_kit_location_name")
          )
          Button(
            onClick = {
              val validation = KitValidator.validateLocationName(newLocationName, allLocations)
              if (validation is KitValidationResult.Invalid) {
                localError = validation.message
                return@Button
              }
              onAddLocation(newLocationName.trim()) { result ->
                result.onSuccess {
                  newLocationName = ""
                  localError = null
                }.onFailure { err ->
                  localError = err.message ?: "Unable to add location."
                }
              }
            },
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("btn_add_kit_location")
          ) {
            Text("Add")
          }
        }

        localError?.let { err ->
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("text_manage_locations_error")
          )
        }

        HorizontalDivider()
        Text(
          text = "Active Locations (${activeLocations.size})",
          style = MaterialTheme.typography.labelLarge
        )

        activeLocations.forEach { loc ->
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("row_kit_location_${loc.id}")
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              if (renamingLocationId == loc.id) {
                OutlinedTextField(
                  value = renameDraft,
                  onValueChange = { renameDraft = it; localError = null },
                  label = { Text("Rename Location") },
                  singleLine = true,
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_rename_kit_location_${loc.id}")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  TextButton(
                    onClick = {
                      val validation = KitValidator.validateLocationName(
                        name = renameDraft,
                        existingLocations = allLocations,
                        excludeLocationId = loc.id
                      )
                      if (validation is KitValidationResult.Invalid) {
                        localError = validation.message
                        return@TextButton
                      }
                      onRenameLocation(loc.id, renameDraft.trim()) { result ->
                        result.onSuccess {
                          renamingLocationId = null
                          renameDraft = ""
                          localError = null
                        }.onFailure { err ->
                          localError = err.message ?: "Unable to rename location."
                        }
                      }
                    },
                    modifier = Modifier
                      .heightIn(min = 48.dp)
                      .testTag("btn_save_rename_kit_location_${loc.id}")
                  ) {
                    Text("Save")
                  }
                  TextButton(
                    onClick = {
                      renamingLocationId = null
                      renameDraft = ""
                      localError = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                  ) {
                    Text("Cancel")
                  }
                }
              } else {
                Text(
                  text = KitEmojiHelper.formatLocationChipLabel(loc),
                  style = MaterialTheme.typography.titleSmall
                )
                Row(
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  OutlinedButton(
                    onClick = {
                      renamingLocationId = loc.id
                      renameDraft = loc.name
                      localError = null
                    },
                    modifier = Modifier
                      .heightIn(min = 48.dp)
                      .testTag("btn_rename_kit_location_${loc.id}")
                  ) {
                    Text("Rename")
                  }
                  OutlinedButton(
                    onClick = {
                      val validation = KitValidator.validateArchiveLocation(loc, allLocations)
                      if (validation is KitValidationResult.Invalid) {
                        localError = validation.message
                        return@OutlinedButton
                      }
                      onArchiveLocation(loc.id) { result ->
                        result.onFailure { err ->
                          localError = err.message ?: "Unable to archive location."
                        }
                      }
                    },
                    modifier = Modifier
                      .heightIn(min = 48.dp)
                      .testTag("btn_archive_kit_location_${loc.id}")
                  ) {
                    Text("Archive")
                  }
                  TextButton(
                    onClick = { onOpenLocationAudit(loc) },
                    modifier = Modifier
                      .heightIn(min = 48.dp)
                      .testTag("btn_location_audit_${loc.id}")
                  ) {
                    Text("Audit")
                  }
                }
              }
            }
          }
        }

        if (archivedLocations.isNotEmpty()) {
          HorizontalDivider()
          Text(
            text = "Archived Locations (${archivedLocations.size})",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          archivedLocations.forEach { loc ->
            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("row_kit_location_${loc.id}")
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = KitEmojiHelper.formatLocationChipLabel(loc),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.weight(1f)
                )
                TextButton(
                  onClick = {
                    onRestoreLocation(loc.id) { result ->
                      result.onFailure { err ->
                        localError = err.message ?: "Unable to restore location."
                      }
                    }
                  },
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_restore_kit_location_${loc.id}")
                ) {
                  Text("Restore")
                }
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
          .testTag("btn_close_manage_locations")
      ) {
        Text("Done")
      }
    }
  )
}

@Composable
fun KitItemAuditHistoryDialog(
  item: KitItem,
  profileTimeZoneId: String,
  entries: List<AuditLogEntry>,
  use24HourClock: Boolean,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("🧾 Kit Audit • ${item.name}") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        if (entries.isEmpty()) {
          Text(
            text = "No audit log entries recorded for this kit item.",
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
                  text = KitEmojiHelper.formatAuditTimestamp(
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
              val summary = KitEmojiHelper.summarizeAuditJson(entry.fieldChangesJson)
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
          .testTag("btn_close_kit_audit_dialog")
      ) {
        Text("Close")
      }
    }
  )
}

@Composable
fun KitLocationAuditHistoryDialog(
  location: KitLocation,
  deviceTimeZoneId: String,
  entries: List<GlobalAuditLogEntry>,
  use24HourClock: Boolean,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("🧾 Location Audit • ${location.name}") },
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
            text = "No global audit entries recorded for this location yet.",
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
                  text = KitEmojiHelper.formatAuditTimestamp(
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
              val summary = KitEmojiHelper.summarizeAuditJson(entry.fieldChangesJson)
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
          .testTag("btn_close_location_audit_dialog")
      ) {
        Text("Close")
      }
    }
  )
}

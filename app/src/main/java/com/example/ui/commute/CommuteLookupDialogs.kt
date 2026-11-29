package com.example.ui.commute

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import com.example.domain.commute.CommuteMode
import com.example.domain.commute.CommutePlace
import com.example.domain.commute.CommuteValidationResult
import com.example.domain.commute.CommuteValidator

@Composable
fun ManageCommutePlacesDialog(
  allPlaces: List<CommutePlace>,
  onAddPlace: (name: String, onDone: (Result<CommutePlace>) -> Unit) -> Unit,
  onRenamePlace: (placeId: Long, newName: String, onDone: (Result<CommutePlace>) -> Unit) -> Unit,
  onArchivePlace: (placeId: Long, onDone: (Result<CommutePlace>) -> Unit) -> Unit,
  onRestorePlace: (placeId: Long, onDone: (Result<CommutePlace>) -> Unit) -> Unit,
  onOpenPlaceAudit: (CommutePlace) -> Unit,
  onDismiss: () -> Unit
) {
  var newName by remember { mutableStateOf("") }
  var renamingId by remember { mutableStateOf<Long?>(null) }
  var renameDraft by remember { mutableStateOf("") }
  var localError by remember { mutableStateOf<String?>(null) }

  val activePlaces = remember(allPlaces) { allPlaces.filter { !it.isArchived } }
  val archivedPlaces = remember(allPlaces) { allPlaces.filter { it.isArchived } }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.commute_dialog_places_title)) },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(
          text = stringResource(R.string.commute_places_shared_note),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          OutlinedTextField(
            value = newName,
            onValueChange = { newName = it; localError = null },
            label = { Text("New Saved Place") },
            placeholder = { Text("e.g., Gandhipuram") },
            singleLine = true,
            modifier = Modifier
              .weight(1f)
              .testTag("input_new_commute_place_name")
          )
          Button(
            onClick = {
              val validation = CommuteValidator.validatePlaceName(newName, allPlaces)
              if (validation is CommuteValidationResult.Invalid) {
                localError = validation.message
                return@Button
              }
              onAddPlace(newName.trim()) { result ->
                result.onSuccess {
                  newName = ""
                  localError = null
                }.onFailure { err ->
                  localError = err.message ?: "Unable to add saved place."
                }
              }
            },
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("btn_add_commute_place")
          ) {
            Text("Add")
          }
        }

        localError?.let { err ->
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("text_manage_places_error")
          )
        }

        HorizontalDivider()
        Text(
          text = "Active Saved Places (${activePlaces.size})",
          style = MaterialTheme.typography.labelLarge
        )

        activePlaces.forEach { place ->
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("row_commute_place_${place.id}")
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              if (renamingId == place.id) {
                OutlinedTextField(
                  value = renameDraft,
                  onValueChange = { renameDraft = it; localError = null },
                  label = { Text("Rename Saved Place") },
                  singleLine = true,
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_rename_commute_place_${place.id}")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  TextButton(
                    onClick = {
                      val validation = CommuteValidator.validatePlaceName(
                        name = renameDraft,
                        existingPlaces = allPlaces,
                        excludePlaceId = place.id
                      )
                      if (validation is CommuteValidationResult.Invalid) {
                        localError = validation.message
                        return@TextButton
                      }
                      onRenamePlace(place.id, renameDraft.trim()) { result ->
                        result.onSuccess {
                          renamingId = null
                          renameDraft = ""
                          localError = null
                        }.onFailure { err ->
                          localError = err.message ?: "Unable to rename saved place."
                        }
                      }
                    },
                    modifier = Modifier
                      .heightIn(min = 48.dp)
                      .testTag("btn_save_rename_commute_place_${place.id}")
                  ) {
                    Text("Save")
                  }
                  TextButton(
                    onClick = {
                      renamingId = null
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
                  text = CommuteEmojiHelper.formatPlaceLabel(place),
                  style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  OutlinedButton(
                    onClick = {
                      renamingId = place.id
                      renameDraft = place.name
                      localError = null
                    },
                    modifier = Modifier
                      .heightIn(min = 48.dp)
                      .testTag("btn_rename_commute_place_${place.id}")
                  ) {
                    Text("Rename")
                  }
                  OutlinedButton(
                    onClick = {
                      val validation = CommuteValidator.validateArchivePlace(place, allPlaces)
                      if (validation is CommuteValidationResult.Invalid) {
                        localError = validation.message
                        return@OutlinedButton
                      }
                      onArchivePlace(place.id) { result ->
                        result.onFailure { err ->
                          localError = err.message ?: "Unable to remove saved place."
                        }
                      }
                    },
                    modifier = Modifier
                      .heightIn(min = 48.dp)
                      .testTag("btn_archive_commute_place_${place.id}")
                  ) {
                    Text("Remove")
                  }
                  TextButton(
                    onClick = { onOpenPlaceAudit(place) },
                    modifier = Modifier
                      .heightIn(min = 48.dp)
                      .testTag("btn_place_audit_${place.id}")
                  ) {
                    Text("Audit")
                  }
                }
              }
            }
          }
        }

        if (archivedPlaces.isNotEmpty()) {
          HorizontalDivider()
          Text(
            text = "Removed / Archived Places (${archivedPlaces.size})",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          archivedPlaces.forEach { place ->
            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("row_commute_place_${place.id}")
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = CommuteEmojiHelper.formatPlaceLabel(place),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.weight(1f)
                )
                TextButton(
                  onClick = {
                    onRestorePlace(place.id) { result ->
                      result.onFailure { err ->
                        localError = err.message ?: "Unable to restore saved place."
                      }
                    }
                  },
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_restore_commute_place_${place.id}")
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
          .testTag("btn_close_manage_places")
      ) {
        Text("Done")
      }
    }
  )
}

@Composable
fun ManageCommuteModesDialog(
  allModes: List<CommuteMode>,
  onAddMode: (name: String, onDone: (Result<CommuteMode>) -> Unit) -> Unit,
  onRenameMode: (modeId: Long, newName: String, onDone: (Result<CommuteMode>) -> Unit) -> Unit,
  onArchiveMode: (modeId: Long, onDone: (Result<CommuteMode>) -> Unit) -> Unit,
  onRestoreMode: (modeId: Long, onDone: (Result<CommuteMode>) -> Unit) -> Unit,
  onOpenModeAudit: (CommuteMode) -> Unit,
  onDismiss: () -> Unit
) {
  var newName by remember { mutableStateOf("") }
  var renamingId by remember { mutableStateOf<Long?>(null) }
  var renameDraft by remember { mutableStateOf("") }
  var localError by remember { mutableStateOf<String?>(null) }

  val activeModes = remember(allModes) { allModes.filter { !it.isArchived } }
  val archivedModes = remember(allModes) { allModes.filter { it.isArchived } }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.commute_dialog_modes_title)) },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(
          text = stringResource(R.string.commute_modes_shared_note),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          OutlinedTextField(
            value = newName,
            onValueChange = { newName = it; localError = null },
            label = { Text("New Travel Mode") },
            placeholder = { Text("e.g., Company Shuttle") },
            singleLine = true,
            modifier = Modifier
              .weight(1f)
              .testTag("input_new_commute_mode_name")
          )
          Button(
            onClick = {
              val validation = CommuteValidator.validateModeName(newName, allModes)
              if (validation is CommuteValidationResult.Invalid) {
                localError = validation.message
                return@Button
              }
              onAddMode(newName.trim()) { result ->
                result.onSuccess {
                  newName = ""
                  localError = null
                }.onFailure { err ->
                  localError = err.message ?: "Unable to add travel mode."
                }
              }
            },
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("btn_add_commute_mode")
          ) {
            Text("Add")
          }
        }

        localError?.let { err ->
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("text_manage_modes_error")
          )
        }

        HorizontalDivider()
        Text(
          text = "Active Travel Modes (${activeModes.size})",
          style = MaterialTheme.typography.labelLarge
        )

        activeModes.forEach { mode ->
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("row_commute_mode_${mode.id}")
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              if (renamingId == mode.id) {
                OutlinedTextField(
                  value = renameDraft,
                  onValueChange = { renameDraft = it; localError = null },
                  label = { Text("Rename Travel Mode") },
                  singleLine = true,
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_rename_commute_mode_${mode.id}")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  TextButton(
                    onClick = {
                      val validation = CommuteValidator.validateModeName(
                        name = renameDraft,
                        existingModes = allModes,
                        excludeModeId = mode.id
                      )
                      if (validation is CommuteValidationResult.Invalid) {
                        localError = validation.message
                        return@TextButton
                      }
                      onRenameMode(mode.id, renameDraft.trim()) { result ->
                        result.onSuccess {
                          renamingId = null
                          renameDraft = ""
                          localError = null
                        }.onFailure { err ->
                          localError = err.message ?: "Unable to rename travel mode."
                        }
                      }
                    },
                    modifier = Modifier
                      .heightIn(min = 48.dp)
                      .testTag("btn_save_rename_commute_mode_${mode.id}")
                  ) {
                    Text("Save")
                  }
                  TextButton(
                    onClick = {
                      renamingId = null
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
                  text = CommuteEmojiHelper.formatModeLabel(mode),
                  style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  OutlinedButton(
                    onClick = {
                      renamingId = mode.id
                      renameDraft = mode.name
                      localError = null
                    },
                    modifier = Modifier
                      .heightIn(min = 48.dp)
                      .testTag("btn_rename_commute_mode_${mode.id}")
                  ) {
                    Text("Rename")
                  }
                  OutlinedButton(
                    onClick = {
                      val validation = CommuteValidator.validateArchiveMode(mode, allModes)
                      if (validation is CommuteValidationResult.Invalid) {
                        localError = validation.message
                        return@OutlinedButton
                      }
                      onArchiveMode(mode.id) { result ->
                        result.onFailure { err ->
                          localError = err.message ?: "Unable to remove travel mode."
                        }
                      }
                    },
                    modifier = Modifier
                      .heightIn(min = 48.dp)
                      .testTag("btn_archive_commute_mode_${mode.id}")
                  ) {
                    Text("Remove")
                  }
                  TextButton(
                    onClick = { onOpenModeAudit(mode) },
                    modifier = Modifier
                      .heightIn(min = 48.dp)
                      .testTag("btn_mode_audit_${mode.id}")
                  ) {
                    Text("Audit")
                  }
                }
              }
            }
          }
        }

        if (archivedModes.isNotEmpty()) {
          HorizontalDivider()
          Text(
            text = "Removed / Archived Modes (${archivedModes.size})",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          archivedModes.forEach { mode ->
            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("row_commute_mode_${mode.id}")
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = CommuteEmojiHelper.formatModeLabel(mode),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.weight(1f)
                )
                TextButton(
                  onClick = {
                    onRestoreMode(mode.id) { result ->
                      result.onFailure { err ->
                        localError = err.message ?: "Unable to restore travel mode."
                      }
                    }
                  },
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_restore_commute_mode_${mode.id}")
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
          .testTag("btn_close_manage_modes")
      ) {
        Text("Done")
      }
    }
  )
}

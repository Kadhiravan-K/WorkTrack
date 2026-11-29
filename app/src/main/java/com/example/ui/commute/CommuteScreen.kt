package com.example.ui.commute

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.example.domain.commute.CommuteJourney
import com.example.domain.commute.CommuteJourneyInput
import com.example.domain.commute.CommuteMode
import com.example.domain.commute.CommutePlace
import com.example.domain.commute.DailyCommuteRecord
import com.example.ui.theme.MonoFontFamily
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun CommuteScreen(
  uiState: CommuteUiState,
  onSelectProfileFilter: (Long?) -> Unit,
  onSearchQueryChanged: (String) -> Unit,
  onSaveDailyCommute: (
    recordId: Long?,
    workProfileId: Long,
    travelDate: LocalDate,
    outbound: CommuteJourneyInput?,
    returnJourney: CommuteJourneyInput?,
    auditReason: String?,
    onSaved: () -> Unit
  ) -> Unit,
  onDeleteDailyCommute: (recordId: Long, auditReason: String, onDeleted: () -> Unit) -> Unit,
  onAddPlace: (name: String, onDone: (Result<CommutePlace>) -> Unit) -> Unit,
  onRenamePlace: (placeId: Long, newName: String, onDone: (Result<CommutePlace>) -> Unit) -> Unit,
  onArchivePlace: (placeId: Long, onDone: (Result<CommutePlace>) -> Unit) -> Unit,
  onRestorePlace: (placeId: Long, onDone: (Result<CommutePlace>) -> Unit) -> Unit,
  onAddMode: (name: String, onDone: (Result<CommuteMode>) -> Unit) -> Unit,
  onRenameMode: (modeId: Long, newName: String, onDone: (Result<CommuteMode>) -> Unit) -> Unit,
  onArchiveMode: (modeId: Long, onDone: (Result<CommuteMode>) -> Unit) -> Unit,
  onRestoreMode: (modeId: Long, onDone: (Result<CommuteMode>) -> Unit) -> Unit,
  onOpenRecordAudit: (DailyCommuteRecord) -> Unit,
  onDismissRecordAudit: () -> Unit,
  onOpenPlaceAudit: (CommutePlace) -> Unit,
  onDismissPlaceAudit: () -> Unit,
  onOpenModeAudit: (CommuteMode) -> Unit,
  onDismissModeAudit: () -> Unit,
  onClearMessages: () -> Unit,
  onOpenProfiles: () -> Unit
) {
  var showAddDialog by remember { mutableStateOf(false) }
  var editingRecord by remember { mutableStateOf<DailyCommuteRecord?>(null) }
  var deletingRecord by remember { mutableStateOf<DailyCommuteRecord?>(null) }
  var showManagePlacesDialog by remember { mutableStateOf(false) }
  var showManageModesDialog by remember { mutableStateOf(false) }

  val displayedProfile = uiState.displayedProfile
  val isArchivedProfile = displayedProfile?.isArchived == true

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("screen_commute"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    uiState.errorMessage?.let { err ->
      item(key = "commute_error_banner") {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.errorContainer,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("banner_commute_error")
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = err,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.weight(1f)
            )
            TextButton(
              onClick = onClearMessages,
              modifier = Modifier.heightIn(min = 48.dp)
            ) {
              Text("Dismiss")
            }
          }
        }
      }
    }

    uiState.warningMessage?.let { warn ->
      item(key = "commute_warning_banner") {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.tertiaryContainer,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("banner_commute_warning")
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = "⚠️ $warn",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
              modifier = Modifier.weight(1f)
            )
            TextButton(
              onClick = onClearMessages,
              modifier = Modifier.heightIn(min = 48.dp)
            ) {
              Text("OK")
            }
          }
        }
      }
    }

    uiState.feedbackMessage?.let { msg ->
      item(key = "commute_feedback_banner") {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.secondaryContainer,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("banner_commute_feedback")
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = msg,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.weight(1f)
            )
            TextButton(
              onClick = onClearMessages,
              modifier = Modifier.heightIn(min = 48.dp)
            ) {
              Text("OK")
            }
          }
        }
      }
    }

    // Header & primary actions card
    item(key = "commute_header_card") {
      Card(
        colors = CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            text = "${CommuteEmojiHelper.HEADER_EMOJI} ${stringResource(R.string.commute_screen_title)}",
            style = MaterialTheme.typography.titleLarge
          )
          Text(
            text = displayedProfile?.let {
              "${it.employerName} • ${uiState.allRecordsForDisplayedProfile.size} day(s) logged"
            } ?: stringResource(R.string.commute_no_profile_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )

          if (displayedProfile != null && !isArchivedProfile) {
            Button(
              onClick = {
                val todayRec = uiState.todayRecordForDisplayedProfile
                if (todayRec != null) {
                  editingRecord = todayRec
                } else {
                  showAddDialog = true
                }
              },
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("btn_log_commute")
            ) {
              Text(
                if (uiState.todayRecordForDisplayedProfile != null) {
                  "✏️ Update Today's Commute (${uiState.profileToday})"
                } else {
                  "+ Log Daily Commute"
                }
              )
            }
            if (uiState.todayRecordForDisplayedProfile != null) {
              OutlinedButton(
                onClick = { showAddDialog = true },
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag("btn_log_another_date_commute")
              ) {
                Text("+ Log Another Date")
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            OutlinedButton(
              onClick = { showManagePlacesDialog = true },
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("btn_manage_commute_places")
            ) {
              Text("📍 Places (${uiState.activePlaces.size})")
            }
            OutlinedButton(
              onClick = { showManageModesDialog = true },
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("btn_manage_commute_modes")
            ) {
              Text("🚌 Modes (${uiState.activeModes.size})")
            }
          }
        }
      }
    }

    // Profile switcher when multiple profiles exist
    if (uiState.allProfiles.size > 1) {
      item(key = "commute_profile_filter") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Work Profile",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(uiState.allProfiles, key = { it.id }) { profile ->
              val selected = displayedProfile?.id == profile.id
              val label = buildString {
                append(profile.employerName)
                if (profile.isArchived) append(" (Archived)")
              }
              FilterChip(
                selected = selected,
                onClick = { onSelectProfileFilter(profile.id) },
                label = { Text(label) },
                modifier = Modifier.testTag("chip_commute_profile_${profile.id}")
              )
            }
          }
        }
      }
    }

    if (displayedProfile == null) {
      item(key = "commute_no_profile_card") {
        Card(
          colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
          ),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("card_commute_no_profile")
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Text(
              text = "${CommuteEmojiHelper.HEADER_EMOJI} Create a Work Profile First",
              style = MaterialTheme.typography.titleMedium
            )
            Text(
              text = stringResource(R.string.commute_no_profile_body),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
              onClick = onOpenProfiles,
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("btn_commute_open_profiles")
            ) {
              Text("Open Profiles")
            }
          }
        }
      }
    } else {
      if (isArchivedProfile) {
        item(key = "commute_archived_banner") {
          Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.tertiaryContainer,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("banner_commute_archived_readonly")
          ) {
            Text(
              text = "🔒 Archived Work Profile — Commute logs for ${displayedProfile.employerName} are read-only. You can still inspect history or manage shared places and travel modes.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
              modifier = Modifier.padding(12.dp)
            )
          }
        }
      }

      // Search input
      item(key = "commute_search_bar") {
        OutlinedTextField(
          value = uiState.searchQuery,
          onValueChange = onSearchQueryChanged,
          label = { Text("🔍 Filter by place, mode, driver, or date") },
          placeholder = { Text("e.g., Bus, Karpagam, 2026-05") },
          singleLine = true,
          trailingIcon = if (uiState.searchQuery.isNotEmpty()) {
            {
              TextButton(
                onClick = { onSearchQueryChanged("") },
                modifier = Modifier.testTag("btn_commute_clear_search")
              ) {
                Text("Clear")
              }
            }
          } else {
            null
          },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_commute_search")
        )
      }

      if (uiState.allRecordsForDisplayedProfile.isEmpty()) {
        item(key = "commute_empty_card") {
          Card(
            colors = CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainer
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("card_commute_empty")
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Text(
                text = "${CommuteEmojiHelper.HEADER_EMOJI} No Commute Logs Yet",
                style = MaterialTheme.typography.titleMedium
              )
              Text(
                text = "Record Outbound (➡️) and Return (⬅️) pickup/drop points separately using your saved places and travel modes (🚌 Bus, 🚗 Lift, 🚶 Walk, 🛵 Rapido, or custom).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }
      } else if (uiState.filteredRecords.isEmpty()) {
        item(key = "commute_no_matches_card") {
          Card(
            colors = CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainer
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("card_commute_no_matches")
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Text(
                text = "No matching commute logs",
                style = MaterialTheme.typography.titleSmall
              )
              OutlinedButton(
                onClick = { onSearchQueryChanged("") },
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("btn_commute_reset_search")
              ) {
                Text("Clear Filter")
              }
            }
          }
        }
      } else {
        items(uiState.filteredRecords, key = { "commute_record_${it.id}" }) { record ->
          DailyCommuteCard(
            record = record,
            isToday = record.travelDate == uiState.profileToday,
            isReadOnly = isArchivedProfile,
            onEdit = { editingRecord = record },
            onDelete = { deletingRecord = record },
            onOpenAudit = { onOpenRecordAudit(record) }
          )
        }
      }
    }
  }

  // Dialogs
  if (showAddDialog && displayedProfile != null && !isArchivedProfile) {
    DailyCommuteEditorDialog(
      existing = null,
      profileName = displayedProfile.employerName,
      defaultDate = uiState.profileToday,
      allPlaces = uiState.allPlaces,
      activePlaces = uiState.activePlaces,
      allModes = uiState.allModes,
      activeModes = uiState.activeModes,
      onDismiss = { showAddDialog = false },
      onSave = { recordId, travelDate, outbound, returnJourney, auditReason ->
        onSaveDailyCommute(
          recordId,
          displayedProfile.id,
          travelDate,
          outbound,
          returnJourney,
          auditReason
        ) {
          showAddDialog = false
        }
      }
    )
  }

  editingRecord?.let { current ->
    if (displayedProfile != null && !isArchivedProfile) {
      DailyCommuteEditorDialog(
        existing = current,
        profileName = displayedProfile.employerName,
        defaultDate = current.travelDate,
        allPlaces = uiState.allPlaces,
        activePlaces = uiState.activePlaces,
        allModes = uiState.allModes,
        activeModes = uiState.activeModes,
        onDismiss = { editingRecord = null },
        onSave = { recordId, travelDate, outbound, returnJourney, auditReason ->
          onSaveDailyCommute(
            recordId,
            displayedProfile.id,
            travelDate,
            outbound,
            returnJourney,
            auditReason
          ) {
            editingRecord = null
          }
        }
      )
    }
  }

  deletingRecord?.let { target ->
    if (!isArchivedProfile) {
      DeleteCommuteDialog(
        record = target,
        onDismiss = { deletingRecord = null },
        onConfirmDelete = { reason ->
          onDeleteDailyCommute(target.id, reason) {
            deletingRecord = null
          }
        }
      )
    }
  }

  if (showManagePlacesDialog) {
    ManageCommutePlacesDialog(
      allPlaces = uiState.allPlaces,
      onAddPlace = onAddPlace,
      onRenamePlace = onRenamePlace,
      onArchivePlace = onArchivePlace,
      onRestorePlace = onRestorePlace,
      onOpenPlaceAudit = onOpenPlaceAudit,
      onDismiss = { showManagePlacesDialog = false }
    )
  }

  if (showManageModesDialog) {
    ManageCommuteModesDialog(
      allModes = uiState.allModes,
      onAddMode = onAddMode,
      onRenameMode = onRenameMode,
      onArchiveMode = onArchiveMode,
      onRestoreMode = onRestoreMode,
      onOpenModeAudit = onOpenModeAudit,
      onDismiss = { showManageModesDialog = false }
    )
  }

  uiState.inspectedAuditRecord?.let { record ->
    CommuteRecordAuditHistoryDialog(
      record = record,
      profileTimeZoneId = displayedProfile?.timeZoneId ?: ZoneId.systemDefault().id,
      entries = uiState.inspectedRecordAuditEntries,
      use24HourClock = uiState.preferences.use24HourClock,
      onDismiss = onDismissRecordAudit
    )
  }

  uiState.inspectedAuditPlace?.let { place ->
    CommuteGlobalAuditHistoryDialog(
      title = "🧾 Place Audit • ${place.name}",
      deviceTimeZoneId = ZoneId.systemDefault().id,
      entries = uiState.inspectedPlaceAuditEntries,
      use24HourClock = uiState.preferences.use24HourClock,
      onDismiss = onDismissPlaceAudit
    )
  }

  uiState.inspectedAuditMode?.let { mode ->
    CommuteGlobalAuditHistoryDialog(
      title = "🧾 Mode Audit • ${mode.name}",
      deviceTimeZoneId = ZoneId.systemDefault().id,
      entries = uiState.inspectedModeAuditEntries,
      use24HourClock = uiState.preferences.use24HourClock,
      onDismiss = onDismissModeAudit
    )
  }
}

@Composable
private fun DailyCommuteCard(
  record: DailyCommuteRecord,
  isToday: Boolean,
  isReadOnly: Boolean,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
  onOpenAudit: () -> Unit
) {
  Card(
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainer
    ),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("card_commute_record_${record.id}")
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = "📅 ${record.travelDate}",
          style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily)
        )
        if (isToday) {
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primaryContainer
          ) {
            Text(
              text = "Today",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
          }
        }
      }

      CommuteJourneyDetailBlock(
        label = "${CommuteEmojiHelper.OUTBOUND_EMOJI} Outbound",
        journey = record.outbound,
        testTag = "block_commute_outbound_${record.id}"
      )

      CommuteJourneyDetailBlock(
        label = "${CommuteEmojiHelper.RETURN_EMOJI} Return",
        journey = record.returnJourney,
        testTag = "block_commute_return_${record.id}"
      )

      HorizontalDivider()
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        TextButton(
          onClick = onEdit,
          enabled = !isReadOnly,
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("btn_commute_edit_${record.id}")
        ) {
          Text("Edit")
        }
        TextButton(
          onClick = onDelete,
          enabled = !isReadOnly,
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("btn_commute_delete_${record.id}")
        ) {
          Text(
            text = "Remove",
            color = if (isReadOnly) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
          )
        }
        TextButton(
          onClick = onOpenAudit,
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("btn_commute_audit_${record.id}")
        ) {
          Text("🧾 History")
        }
      }
    }
  }
}

@Composable
private fun CommuteJourneyDetailBlock(
  label: String,
  journey: CommuteJourney?,
  testTag: String
) {
  Surface(
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    modifier = Modifier
      .fillMaxWidth()
      .testTag(testTag)
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = label,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary
        )
        if (journey != null) {
          Surface(
            shape = MaterialTheme.shapes.extraSmall,
            color = MaterialTheme.colorScheme.secondaryContainer
          ) {
            Text(
              text = "${CommuteEmojiHelper.modeEmojiByName(journey.modeNameSnapshot)} ${journey.modeNameSnapshot}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
          }
        } else {
          Text(
            text = "Not logged",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }

      if (journey != null) {
        Text(
          text = "${CommuteEmojiHelper.placeEmojiByName(journey.pickupNameSnapshot)} ${journey.pickupNameSnapshot}  →  ${CommuteEmojiHelper.placeEmojiByName(journey.dropNameSnapshot)} ${journey.dropNameSnapshot}",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface
        )
        journey.providerOrPerson?.let { provider ->
          Text(
            text = "👤 $provider",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        journey.notes?.let { notes ->
          Text(
            text = "📝 $notes",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    }
  }
}

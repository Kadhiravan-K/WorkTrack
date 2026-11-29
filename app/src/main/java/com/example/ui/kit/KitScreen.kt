package com.example.ui.kit

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import com.example.domain.kit.KitItem
import com.example.domain.kit.KitItemWithLocation
import com.example.domain.kit.KitLocation
import com.example.ui.theme.MonoFontFamily
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KitScreen(
  uiState: KitUiState,
  onSelectProfileFilter: (Long?) -> Unit,
  onSearchQueryChanged: (String) -> Unit,
  onSelectLocationFilter: (Long?) -> Unit,
  onAddItem: (
    workProfileId: Long,
    name: String,
    description: String?,
    issuedBy: String?,
    issueDate: LocalDate?,
    currentLocationId: Long,
    auditReason: String?,
    onSaved: () -> Unit
  ) -> Unit,
  onUpdateItem: (
    itemId: Long,
    name: String,
    description: String?,
    issuedBy: String?,
    issueDate: LocalDate?,
    currentLocationId: Long,
    auditReason: String?,
    onSaved: () -> Unit
  ) -> Unit,
  onMoveItemLocation: (itemId: Long, newLocationId: Long) -> Unit,
  onDeleteItem: (itemId: Long, auditReason: String, onDeleted: () -> Unit) -> Unit,
  onAddLocation: (name: String, onDone: (Result<KitLocation>) -> Unit) -> Unit,
  onRenameLocation: (locationId: Long, newName: String, onDone: (Result<KitLocation>) -> Unit) -> Unit,
  onArchiveLocation: (locationId: Long, onDone: (Result<KitLocation>) -> Unit) -> Unit,
  onRestoreLocation: (locationId: Long, onDone: (Result<KitLocation>) -> Unit) -> Unit,
  onOpenItemAudit: (KitItem) -> Unit,
  onDismissItemAudit: () -> Unit,
  onOpenLocationAudit: (KitLocation) -> Unit,
  onDismissLocationAudit: () -> Unit,
  onClearMessages: () -> Unit,
  onOpenProfiles: () -> Unit
) {
  var showAddDialog by remember { mutableStateOf(false) }
  var editingItem by remember { mutableStateOf<KitItemWithLocation?>(null) }
  var deletingItem by remember { mutableStateOf<KitItemWithLocation?>(null) }
  var showManageLocationsDialog by remember { mutableStateOf(false) }

  val displayedProfile = uiState.displayedProfile
  val isArchivedProfile = displayedProfile?.isArchived == true

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("screen_kit"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    // Messages
    uiState.errorMessage?.let { err ->
      item(key = "kit_error_banner") {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.errorContainer,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("banner_kit_error")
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

    uiState.feedbackMessage?.let { msg ->
      item(key = "kit_feedback_banner") {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.secondaryContainer,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("banner_kit_feedback")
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

    // Header summary card
    item(key = "kit_header_card") {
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
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "${KitEmojiHelper.KIT_HEADER_EMOJI} ${stringResource(R.string.kit_screen_title)}",
                style = MaterialTheme.typography.titleLarge
              )
              Text(
                text = displayedProfile?.let {
                  "${it.employerName} • ${uiState.allItemsForDisplayedProfile.size} item(s)"
                } ?: stringResource(R.string.kit_no_profile_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            if (displayedProfile != null && !isArchivedProfile) {
              Button(
                onClick = { showAddDialog = true },
                modifier = Modifier
                  .weight(1f)
                  .heightIn(min = 48.dp)
                  .testTag("btn_add_kit_item")
              ) {
                Text("+ Add Item")
              }
            }
            OutlinedButton(
              onClick = { showManageLocationsDialog = true },
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("btn_manage_kit_locations")
            ) {
              Text("📍 Locations (${uiState.activeLocations.size})")
            }
          }
        }
      }
    }

    // Profile selector when multiple profiles exist
    if (uiState.allProfiles.size > 1) {
      item(key = "kit_profile_filter") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Work Profile",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            items(uiState.allProfiles, key = { it.id }) { profile ->
              val isSelected = displayedProfile?.id == profile.id
              val label = buildString {
                append(profile.employerName)
                if (profile.isArchived) append(" (Archived)")
              }
              FilterChip(
                selected = isSelected,
                onClick = { onSelectProfileFilter(profile.id) },
                label = { Text(label) },
                modifier = Modifier.testTag("chip_kit_profile_${profile.id}")
              )
            }
          }
        }
      }
    }

    // No profile configured state
    if (displayedProfile == null) {
      item(key = "kit_no_profile_card") {
        Card(
          colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
          ),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("card_kit_no_profile")
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Text(
              text = "${KitEmojiHelper.KIT_HEADER_EMOJI} Create a Work Profile First",
              style = MaterialTheme.typography.titleMedium
            )
            Text(
              text = stringResource(R.string.kit_no_profile_body),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
              onClick = onOpenProfiles,
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("btn_kit_open_profiles")
            ) {
              Text("Open Profiles")
            }
          }
        }
      }
    } else {
      // Archived profile read-only banner
      if (isArchivedProfile) {
        item(key = "kit_archived_banner") {
          Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.tertiaryContainer,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("banner_kit_archived_readonly")
          ) {
            Text(
              text = "🔒 Archived Work Profile — Kit items for ${displayedProfile.employerName} are read-only. You can still inspect history or manage shared locations.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
              modifier = Modifier.padding(12.dp)
            )
          }
        }
      }

      // Search & Location Filter controls
      item(key = "kit_search_and_filter") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchQueryChanged,
            label = { Text("🔍 Search kit items by name") },
            placeholder = { Text("e.g., Safety Shoes, Multimeter") },
            singleLine = true,
            trailingIcon = if (uiState.searchQuery.isNotEmpty()) {
              {
                TextButton(
                  onClick = { onSearchQueryChanged("") },
                  modifier = Modifier.testTag("btn_kit_clear_search")
                ) {
                  Text("Clear")
                }
              }
            } else {
              null
            },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("input_kit_search")
          )

          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            item(key = "loc_filter_all") {
              FilterChip(
                selected = uiState.selectedLocationFilterId == null,
                onClick = { onSelectLocationFilter(null) },
                label = { Text("All (${uiState.allItemsForDisplayedProfile.size})") },
                modifier = Modifier.testTag("chip_kit_filter_all")
              )
            }
            items(uiState.visibleFilterLocations, key = { it.id }) { loc ->
              val count = uiState.countByLocationId[loc.id] ?: 0
              FilterChip(
                selected = uiState.selectedLocationFilterId == loc.id,
                onClick = { onSelectLocationFilter(loc.id) },
                label = { Text(KitEmojiHelper.formatLocationChipLabel(loc, count)) },
                modifier = Modifier.testTag("chip_kit_filter_location_${loc.id}")
              )
            }
          }
        }
      }

      // Items list or empty states
      if (uiState.allItemsForDisplayedProfile.isEmpty()) {
        item(key = "kit_empty_list") {
          Card(
            colors = CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainer
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("card_kit_empty")
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Text(
                text = "${KitEmojiHelper.KIT_HEADER_EMOJI} No Kit Items Tracked Yet",
                style = MaterialTheme.typography.titleMedium
              )
              Text(
                text = "Keep track of work gear, safety equipment, badges, and personal tools across 🔐 Locker, 🎒 Bag, 🏠 Home, 🏢 Office, or your own custom spots.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }
      } else if (uiState.filteredItems.isEmpty()) {
        item(key = "kit_no_filter_matches") {
          Card(
            colors = CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainer
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("card_kit_no_matches")
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Text(
                text = "No matching kit items",
                style = MaterialTheme.typography.titleSmall
              )
              Text(
                text = "Try clearing the search text or switching back to All locations.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
              OutlinedButton(
                onClick = {
                  onSearchQueryChanged("")
                  onSelectLocationFilter(null)
                },
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("btn_kit_reset_filters")
              ) {
                Text("Reset Filters")
              }
            }
          }
        }
      } else {
        items(uiState.filteredItems, key = { "kit_item_${it.item.id}" }) { entry ->
          KitItemCard(
            entry = entry,
            activeLocations = uiState.activeLocations,
            isReadOnly = isArchivedProfile,
            onQuickMove = { targetLocId -> onMoveItemLocation(entry.item.id, targetLocId) },
            onEdit = { editingItem = entry },
            onDelete = { deletingItem = entry },
            onOpenAudit = { onOpenItemAudit(entry.item) }
          )
        }
      }
    }
  }

  // Dialogs
  if (showAddDialog && displayedProfile != null && !isArchivedProfile) {
    KitItemEditorDialog(
      existing = null,
      profileName = displayedProfile.employerName,
      activeLocations = uiState.activeLocations,
      onDismiss = { showAddDialog = false },
      onSave = { name, desc, issuedBy, issueDate, locId, auditReason ->
        onAddItem(
          displayedProfile.id,
          name,
          desc,
          issuedBy,
          issueDate,
          locId,
          auditReason
        ) {
          showAddDialog = false
        }
      }
    )
  }

  editingItem?.let { current ->
    if (displayedProfile != null && !isArchivedProfile) {
      KitItemEditorDialog(
        existing = current,
        profileName = displayedProfile.employerName,
        activeLocations = uiState.activeLocations,
        onDismiss = { editingItem = null },
        onSave = { name, desc, issuedBy, issueDate, locId, auditReason ->
          onUpdateItem(
            current.item.id,
            name,
            desc,
            issuedBy,
            issueDate,
            locId,
            auditReason
          ) {
            editingItem = null
          }
        }
      )
    }
  }

  deletingItem?.let { target ->
    if (!isArchivedProfile) {
      DeleteKitItemDialog(
        entry = target,
        onDismiss = { deletingItem = null },
        onConfirmDelete = { reason ->
          onDeleteItem(target.item.id, reason) {
            deletingItem = null
          }
        }
      )
    }
  }

  if (showManageLocationsDialog) {
    ManageKitLocationsDialog(
      allLocations = uiState.allLocations,
      onAddLocation = onAddLocation,
      onRenameLocation = onRenameLocation,
      onArchiveLocation = onArchiveLocation,
      onRestoreLocation = onRestoreLocation,
      onOpenLocationAudit = { loc -> onOpenLocationAudit(loc) },
      onDismiss = { showManageLocationsDialog = false }
    )
  }

  uiState.inspectedAuditItem?.let { item ->
    KitItemAuditHistoryDialog(
      item = item,
      profileTimeZoneId = displayedProfile?.timeZoneId ?: ZoneId.systemDefault().id,
      entries = uiState.inspectedAuditEntries,
      use24HourClock = uiState.preferences.use24HourClock,
      onDismiss = onDismissItemAudit
    )
  }

  uiState.inspectedAuditLocation?.let { loc ->
    KitLocationAuditHistoryDialog(
      location = loc,
      deviceTimeZoneId = ZoneId.systemDefault().id,
      entries = uiState.inspectedLocationAuditEntries,
      use24HourClock = uiState.preferences.use24HourClock,
      onDismiss = onDismissLocationAudit
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KitItemCard(
  entry: KitItemWithLocation,
  activeLocations: List<KitLocation>,
  isReadOnly: Boolean,
  onQuickMove: (Long) -> Unit,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
  onOpenAudit: () -> Unit
) {
  val item = entry.item
  val loc = entry.location

  Card(
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainer
    ),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("card_kit_item_${item.id}")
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
        Text(
          text = item.name,
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.weight(1f)
        )
        Surface(
          shape = MaterialTheme.shapes.small,
          color = if (loc.isArchived) {
            MaterialTheme.colorScheme.tertiaryContainer
          } else {
            MaterialTheme.colorScheme.primaryContainer
          },
          modifier = Modifier.testTag("badge_kit_item_location_${item.id}")
        ) {
          Text(
            text = KitEmojiHelper.formatLocationChipLabel(loc),
            style = MaterialTheme.typography.labelMedium,
            color = if (loc.isArchived) {
              MaterialTheme.colorScheme.onTertiaryContainer
            } else {
              MaterialTheme.colorScheme.onPrimaryContainer
            },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
          )
        }
      }

      item.description?.let { desc ->
        Text(
          text = desc,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }

      if (item.issuedBy != null || item.issueDate != null) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          item.issuedBy?.let { issuer ->
            Text(
              text = "🏷️ Issued by: $issuer",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          item.issueDate?.let { date ->
            Text(
              text = "📅 Issued: $date",
              style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }

      if (activeLocations.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "Quick Move Location",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            activeLocations.forEach { targetLoc ->
              val isCurrent = targetLoc.id == item.currentLocationId
              FilterChip(
                selected = isCurrent,
                enabled = !isReadOnly && !isCurrent,
                onClick = { onQuickMove(targetLoc.id) },
                label = { Text(KitEmojiHelper.formatLocationChipLabel(targetLoc)) },
                modifier = Modifier.testTag("chip_quick_move_${item.id}_${targetLoc.id}")
              )
            }
          }
        }
      }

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
            .testTag("btn_kit_edit_${item.id}")
        ) {
          Text("Edit")
        }
        TextButton(
          onClick = onDelete,
          enabled = !isReadOnly,
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("btn_kit_delete_${item.id}")
        ) {
          Text("Remove", color = if (isReadOnly) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
        }
        TextButton(
          onClick = onOpenAudit,
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("btn_kit_audit_${item.id}")
        ) {
          Text("🧾 History")
        }
      }
    }
  }
}

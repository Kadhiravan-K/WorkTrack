package com.example.ui.profiles

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.example.domain.model.PolicyVersion
import com.example.domain.model.ShiftTemplate
import com.example.domain.model.ThemeMode
import com.example.domain.model.WorkProfile
import com.example.domain.policy.BackdatedPolicyAction
import com.example.ui.theme.MonoFontFamily

private enum class ProfileWorkspaceTab(val label: String, val tag: String) {
  SHIFTS("Shifts", "tab_profile_shifts"),
  POLICIES("Policies", "tab_profile_policies"),
  AUDIT_PREFS("Audit", "tab_profile_audit_prefs")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfilesScreen(
  uiState: ProfilesUiState,
  onSelectProfile: (Long) -> Unit,
  onSaveProfile: (WorkProfile, String, () -> Unit) -> Unit,
  onSetProfileArchived: (WorkProfile, Boolean, String) -> Unit,
  onToggleShowArchivedProfiles: (Boolean) -> Unit,
  onSaveShiftTemplate: (ShiftTemplate, String, () -> Unit) -> Unit,
  onSetShiftTemplateArchived: (ShiftTemplate, Boolean, String) -> Unit,
  onToggleShowArchivedShifts: (Boolean) -> Unit,
  onRequestPolicyPreview: (PolicyVersion, Boolean, String) -> Unit,
  onConfirmPolicySave: (BackdatedPolicyAction, String, () -> Unit) -> Unit,
  onDismissPolicyConfirmation: () -> Unit,
  onThemeModeSelected: (ThemeMode) -> Unit,
  onUse24HourClockChanged: (Boolean) -> Unit,
  onClearMessages: () -> Unit
) {
  var selectedTab by remember { mutableStateOf(ProfileWorkspaceTab.POLICIES) }
  var showProfileDialog by remember { mutableStateOf(false) }
  var editingProfile by remember { mutableStateOf<WorkProfile?>(null) }
  var pendingArchiveProfile by remember { mutableStateOf<WorkProfile?>(null) }
  var showShiftDialog by remember { mutableStateOf(false) }
  var editingShift by remember { mutableStateOf<ShiftTemplate?>(null) }
  var showPolicyDialog by remember { mutableStateOf(false) }
  var editingPolicy by remember { mutableStateOf<PolicyVersion?>(null) }

  val visibleProfiles = remember(uiState.allProfiles, uiState.showArchivedProfiles) {
    if (uiState.showArchivedProfiles) uiState.allProfiles
    else uiState.allProfiles.filter { !it.isArchived }
  }
  val visibleShifts = remember(uiState.shiftTemplates, uiState.showArchivedShifts) {
    if (uiState.showArchivedShifts) uiState.shiftTemplates
    else uiState.shiftTemplates.filter { !it.isArchived }
  }
  val selectedProfile = uiState.selectedProfile

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("screen_profiles"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    if (uiState.errorMessage != null) {
      item {
        BannerMessage(
          text = uiState.errorMessage,
          isError = true,
          onDismiss = onClearMessages,
          tag = "profiles_error_banner"
        )
      }
    } else if (uiState.feedbackMessage != null) {
      item {
        BannerMessage(
          text = uiState.feedbackMessage,
          isError = false,
          onDismiss = onClearMessages,
          tag = "profiles_feedback_banner"
        )
      }
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.section_profiles_title),
            style = MaterialTheme.typography.headlineSmall
          )
          Text(
            text = "Manage employer profiles, timezones, shift templates, and effective-dated policies.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        Button(
          onClick = {
            editingProfile = null
            showProfileDialog = true
          },
          modifier = Modifier.testTag("btn_add_work_profile")
        ) {
          Icon(Icons.Outlined.Add, contentDescription = "Add Work Profile")
          Text("New", modifier = Modifier.padding(start = 4.dp))
        }
      }
    }

    if (uiState.allProfiles.any { it.isArchived }) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text(
            text = "Show archived profiles (${uiState.allProfiles.count { it.isArchived }})",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Switch(
            checked = uiState.showArchivedProfiles,
            onCheckedChange = onToggleShowArchivedProfiles,
            modifier = Modifier.testTag("switch_show_archived_profiles")
          )
        }
      }
    }

    if (visibleProfiles.isEmpty()) {
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Text("No Active Work Profiles", style = MaterialTheme.typography.titleMedium)
            Text(
              text = "Create your first Work Profile to configure its timezone, named shift templates, and effective-dated salary/EPFO policies.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
    } else {
      items(visibleProfiles, key = { it.id }) { profile ->
        WorkProfileCard(
          profile = profile,
          isSelected = selectedProfile?.id == profile.id,
          hasOpenSession = uiState.openSessionProfileIds.contains(profile.id),
          onSelect = { onSelectProfile(profile.id) },
          onEdit = {
            editingProfile = profile
            showProfileDialog = true
          },
          onToggleArchive = { pendingArchiveProfile = profile }
        )
      }
    }

    if (selectedProfile != null) {
      item {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          ProfileWorkspaceTab.entries.forEach { tab ->
            FilterChip(
              selected = selectedTab == tab,
              onClick = { selectedTab = tab },
              label = { Text(tab.label) },
              modifier = Modifier.testTag(tab.tag)
            )
          }
        }
      }

      when (selectedTab) {
        ProfileWorkspaceTab.POLICIES -> {
          item {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text(
                text = "Policies • ${selectedProfile.employerName}",
                style = MaterialTheme.typography.titleMedium
              )
              OutlinedButton(
                onClick = {
                  editingPolicy = null
                  showPolicyDialog = true
                },
                modifier = Modifier.testTag("btn_add_policy_version")
              ) {
                Icon(Icons.Outlined.Add, contentDescription = "Add Policy Version")
                Text("Add Policy", modifier = Modifier.padding(start = 4.dp))
              }
            }
          }

          if (uiState.coverageGaps.isNotEmpty()) {
            item {
              Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("policy_coverage_gap_banner")
              ) {
                Column(
                  modifier = Modifier.padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.WarningAmber,
                      contentDescription = "Policy coverage gap",
                      tint = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Text(
                      text = "Uncovered Policy Date Gaps",
                      style = MaterialTheme.typography.titleSmall,
                      color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                  }
                  uiState.coverageGaps.forEach { gap ->
                    Text(
                      text = "• ${gap.startDate} to ${gap.endDate}",
                      style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                      color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                  }
                }
              }
            }
          }

          if (uiState.policyVersions.isEmpty()) {
            item {
              Text(
                text = "No policy versions yet. Add Policy v1 starting on ${selectedProfile.joinDate}.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          } else {
            items(uiState.policyVersions, key = { it.id }) { policy ->
              PolicyVersionCard(
                policy = policy,
                currencyCode = selectedProfile.currencyCode,
                onEdit = {
                  editingPolicy = policy
                  showPolicyDialog = true
                }
              )
            }
          }
        }

        ProfileWorkspaceTab.SHIFTS -> {
          item {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text(
                text = "Shift Templates • ${selectedProfile.employerName}",
                style = MaterialTheme.typography.titleMedium
              )
              OutlinedButton(
                onClick = {
                  editingShift = null
                  showShiftDialog = true
                },
                modifier = Modifier.testTag("btn_add_shift_template")
              ) {
                Icon(Icons.Outlined.Add, contentDescription = "Add Shift Template")
                Text("Add Shift", modifier = Modifier.padding(start = 4.dp))
              }
            }
          }

          if (uiState.shiftTemplates.any { it.isArchived }) {
            item {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Text(
                  text = "Show archived shifts",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Switch(
                  checked = uiState.showArchivedShifts,
                  onCheckedChange = onToggleShowArchivedShifts
                )
              }
            }
          }

          if (visibleShifts.isEmpty()) {
            item {
              Text(
                text = "No shift templates yet. Add named shifts (e.g., General, Morning, Night) with break, grace, and overtime settings.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          } else {
            items(visibleShifts, key = { it.id }) { shift ->
              ShiftTemplateCard(
                shift = shift,
                use24Hour = uiState.preferences.use24HourClock,
                onEdit = {
                  editingShift = shift
                  showShiftDialog = true
                },
                onToggleArchive = {
                  val targetArchived = !shift.isArchived
                  val reason = if (targetArchived) "Archived shift template" else "Restored shift template"
                  onSetShiftTemplateArchived(shift, targetArchived, reason)
                }
              )
            }
          }
        }

        ProfileWorkspaceTab.AUDIT_PREFS -> {
          item {
            Text(
              text = "Recent Audit Trail (${uiState.auditEntries.size})",
              style = MaterialTheme.typography.titleMedium
            )
          }
          if (uiState.auditEntries.isEmpty()) {
            item {
              Text(
                text = "All profile, shift, and policy changes are recorded here atomically.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          } else {
            items(uiState.auditEntries.take(15), key = { it.id }) { entry ->
              AuditEntryCard(entry = entry, timeZoneId = selectedProfile.timeZoneId)
            }
          }
        }
      }
    }

    item {
      AppPreferencesCard(
        themeMode = uiState.preferences.themeMode,
        use24HourClock = uiState.preferences.use24HourClock,
        onThemeModeSelected = onThemeModeSelected,
        onUse24HourClockChanged = onUse24HourClockChanged
      )
    }
  }

  if (showProfileDialog) {
    WorkProfileEditorDialog(
      existingProfile = editingProfile,
      defaultTimeZoneId = uiState.deviceZoneId,
      defaultJoinDate = uiState.profileToday,
      onDismiss = { showProfileDialog = false },
      onSave = { model, reason ->
        onSaveProfile(model, reason) { showProfileDialog = false }
      }
    )
  }

  if (showShiftDialog && selectedProfile != null) {
    ShiftTemplateEditorDialog(
      workProfileId = selectedProfile.id,
      existingTemplate = editingShift,
      onDismiss = { showShiftDialog = false },
      onSave = { model, reason ->
        onSaveShiftTemplate(model, reason) { showShiftDialog = false }
      }
    )
  }

  if (showPolicyDialog && selectedProfile != null) {
    val hasOpenEndedPrior = uiState.policyVersions.any { it.effectiveTo == null }
    val defaultFrom = if (uiState.policyVersions.isEmpty()) selectedProfile.joinDate else uiState.profileToday
    PolicyVersionEditorDialog(
      workProfileId = selectedProfile.id,
      defaultEffectiveFrom = defaultFrom,
      existingPolicy = editingPolicy,
      shiftTemplates = uiState.shiftTemplates,
      hasOpenEndedPriorPolicy = hasOpenEndedPrior,
      onDismiss = { showPolicyDialog = false },
      onPreviewRequested = { candidate, autoClose, reason ->
        onRequestPolicyPreview(candidate, autoClose, reason)
      }
    )
  }

  uiState.pendingPolicySave?.let { pending ->
    PolicySaveConfirmationDialog(
      pending = pending,
      onDismiss = onDismissPolicyConfirmation,
      onConfirm = { action, reason ->
        onConfirmPolicySave(action, reason) {
          showPolicyDialog = false
        }
      }
    )
  }

  pendingArchiveProfile?.let { target ->
    ProfileArchiveConfirmationDialog(
      target = target,
      hasOpenSession = uiState.openSessionProfileIds.contains(target.id),
      onDismiss = { pendingArchiveProfile = null },
      onConfirmArchiveToggle = onSetProfileArchived
    )
  }
}

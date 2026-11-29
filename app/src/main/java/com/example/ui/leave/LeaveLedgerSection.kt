package com.example.ui.leave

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.example.domain.leave.AnnualLeaveQuotaSummary
import com.example.domain.leave.CompOffLedgerSummary
import com.example.domain.leave.LeaveCompOffCalculator
import com.example.domain.leave.LeaveQuotaBalance
import com.example.domain.model.DayFraction
import com.example.domain.model.LeaveRecord
import com.example.domain.model.LeaveType
import com.example.ui.theme.MonoFontFamily
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LeaveLedgerSection(
  uiState: LeaveUiState,
  onSelectProfileFilter: (Long?) -> Unit,
  onSelectYear: (Int) -> Unit,
  onAddLeave: (
    workProfileId: Long,
    date: LocalDate,
    leaveType: LeaveType,
    customTypeName: String?,
    dayFraction: DayFraction,
    expiresOnOverride: LocalDate?,
    reason: String?,
    auditReason: String?,
    onSaved: () -> Unit
  ) -> Unit,
  onUpdateLeave: (
    leaveId: Long,
    date: LocalDate,
    leaveType: LeaveType,
    customTypeName: String?,
    dayFraction: DayFraction,
    expiresOnOverride: LocalDate?,
    reason: String?,
    auditReason: String,
    onSaved: () -> Unit
  ) -> Unit,
  onRemoveLeave: (
    leaveId: Long,
    auditReason: String,
    onRemoved: () -> Unit
  ) -> Unit,
  onOpenAudit: (LeaveRecord) -> Unit,
  onDismissAudit: () -> Unit,
  onClearMessages: () -> Unit,
  onOpenProfiles: () -> Unit,
  modifier: Modifier = Modifier
) {
  var showAddDialog by remember { mutableStateOf(false) }
  var editingLeave by remember { mutableStateOf<LeaveRecord?>(null) }
  var removingLeave by remember { mutableStateOf<LeaveRecord?>(null) }

  val displayedProfile = uiState.displayedProfile
  val isArchivedReadOnly = displayedProfile?.isArchived == true

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("screen_leave_ledger"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    uiState.feedbackMessage?.let { msg ->
      item(key = "leave_feedback") {
        LeaveStatusBanner(
          message = msg,
          kind = LeaveBannerKind.INFO,
          onDismiss = onClearMessages,
          tag = "banner_leave_feedback"
        )
      }
    }

    uiState.warningMessage?.let { warn ->
      item(key = "leave_warning") {
        LeaveStatusBanner(
          message = warn,
          kind = LeaveBannerKind.WARNING,
          onDismiss = onClearMessages,
          tag = "banner_leave_warning"
        )
      }
    }

    uiState.errorMessage?.let { err ->
      item(key = "leave_error") {
        LeaveStatusBanner(
          message = err,
          kind = LeaveBannerKind.ERROR,
          onDismiss = onClearMessages,
          tag = "banner_leave_error"
        )
      }
    }

    if (displayedProfile == null) {
      item(key = "leave_no_profile") {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("card_leave_no_profile")
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Text(
              text = "Leave & Comp-Off Ledger",
              style = MaterialTheme.typography.titleMedium
            )
            Text(
              text = "Create or restore a Work Profile with an active Policy Version to track leave quotas and comp-off balances.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
              onClick = onOpenProfiles,
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("btn_leave_open_profiles")
            ) {
              Text("Open Work Profiles")
            }
          }
        }
      }
    } else {
      item(key = "leave_filters") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Profile & Year Filter",
            style = MaterialTheme.typography.titleSmall
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            uiState.allProfiles.forEach { profile ->
              val isDisplayed = displayedProfile.id == profile.id
              val label = if (profile.isArchived) "${profile.employerName} (Archived)" else profile.employerName
              FilterChip(
                selected = isDisplayed,
                onClick = {
                  val target = if (profile.id == uiState.selectedProfile?.id) null else profile.id
                  onSelectProfileFilter(target)
                },
                label = { Text(label) },
                modifier = Modifier.testTag("chip_leave_profile_${profile.id}")
              )
            }
          }
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            uiState.availableYears.forEach { year ->
              FilterChip(
                selected = uiState.selectedYear == year,
                onClick = { onSelectYear(year) },
                label = { Text(year.toString()) },
                modifier = Modifier.testTag("chip_leave_year_$year")
              )
            }
          }
          if (isArchivedReadOnly) {
            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.tertiaryContainer,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("banner_leave_archived_readonly")
            ) {
              Text(
                text = "Read-only history for archived profile '${displayedProfile.employerName}'. Adding, editing, and removing entries are disabled.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.padding(10.dp)
              )
            }
          }
        }
      }

      uiState.annualQuotaSummary?.let { summary ->
        item(key = "leave_quotas_card") {
          AnnualQuotaSummaryCard(summary = summary)
        }
      }

      uiState.compOffSummary?.let { compOff ->
        item(key = "comp_off_summary_card") {
          CompOffSummaryCard(
            summary = compOff,
            compOffEnabledToday = uiState.compOffEnabledToday
          )
        }
      }

      if (!isArchivedReadOnly) {
        item(key = "leave_add_action") {
          Button(
            onClick = { showAddDialog = true },
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("btn_add_leave")
          ) {
            Icon(
              imageVector = Icons.Outlined.Add,
              contentDescription = "Add leave or comp-off entry",
              modifier = Modifier.size(18.dp)
            )
            Text(
              text = "Add Leave / Comp-Off",
              modifier = Modifier.padding(start = 8.dp)
            )
          }
        }
      }

      item(key = "leave_history_heading") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = "${uiState.selectedYear} Entries (${uiState.filteredYearLeaves.size})",
            style = MaterialTheme.typography.titleSmall
          )
          Text(
            text = "Newest first",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }

      if (uiState.filteredYearLeaves.isEmpty()) {
        item(key = "leave_empty") {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("card_leave_empty")
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              Text(
                text = "No leave or comp-off records in ${uiState.selectedYear}",
                style = MaterialTheme.typography.titleSmall
              )
              Text(
                text = "Add full-day or half-day leave entries, or credit comp-off from completed Work on Off Day attendance sessions.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }
      } else {
        items(
          items = uiState.filteredYearLeaves,
          key = { "leave_${it.id}" }
        ) { record ->
          LeaveRecordCard(
            record = record,
            isLockedBySalaryCycle = record.id in uiState.lockedLeaveIds,
            isArchivedProfile = isArchivedReadOnly,
            onViewAudit = { onOpenAudit(record) },
            onEdit = { editingLeave = record },
            onRemove = { removingLeave = record }
          )
        }
      }
    }
  }

  if (showAddDialog && displayedProfile != null && !isArchivedReadOnly) {
    LeaveEditorDialog(
      existing = null,
      profileName = displayedProfile.employerName,
      defaultDate = if (uiState.selectedYear == uiState.profileToday.year) {
        uiState.profileToday
      } else {
        LocalDate.of(uiState.selectedYear, 1, 1)
      },
      policies = uiState.displayedPolicies,
      onDismiss = { showAddDialog = false },
      onSave = { date, type, customName, fraction, expiresOn, reason, auditReason ->
        onAddLeave(
          displayedProfile.id,
          date,
          type,
          customName,
          fraction,
          expiresOn,
          reason,
          auditReason
        ) {
          showAddDialog = false
        }
      }
    )
  }

  editingLeave?.let { target ->
    if (displayedProfile != null && !isArchivedReadOnly) {
      LeaveEditorDialog(
        existing = target,
        profileName = displayedProfile.employerName,
        defaultDate = target.date,
        policies = uiState.displayedPolicies,
        onDismiss = { editingLeave = null },
        onSave = { date, type, customName, fraction, expiresOn, reason, auditReason ->
          onUpdateLeave(
            target.id,
            date,
            type,
            customName,
            fraction,
            expiresOn,
            reason,
            auditReason.orEmpty()
          ) {
            editingLeave = null
          }
        }
      )
    }
  }

  removingLeave?.let { target ->
    RemoveLeaveDialog(
      record = target,
      onDismiss = { removingLeave = null },
      onConfirmRemove = { auditReason ->
        onRemoveLeave(target.id, auditReason) {
          removingLeave = null
        }
      }
    )
  }

  uiState.inspectedAuditLeave?.let { audited ->
    LeaveAuditHistoryDialog(
      record = audited,
      profileTimeZoneId = displayedProfile?.timeZoneId ?: "UTC",
      entries = uiState.inspectedAuditEntries,
      use24HourClock = uiState.preferences.use24HourClock,
      onDismiss = onDismissAudit
    )
  }
}

@Composable
private fun AnnualQuotaSummaryCard(summary: AnnualLeaveQuotaSummary) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("card_leave_quotas")
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = "${summary.year} Annual Leave Quotas",
          style = MaterialTheme.typography.titleMedium
        )
        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
          Text(
            text = summary.sourcePolicyVersionNumber?.let { "Policy v$it" } ?: "No Policy",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }

      QuotaRow(label = "Casual", balance = summary.casual)
      QuotaRow(label = "Sick", balance = summary.sick)
      QuotaRow(label = "Earned", balance = summary.earned)

      val extraParts = buildList {
        if (summary.unpaidLopHalfUnits > 0) {
          add("Unpaid LOP: ${LeaveCompOffCalculator.formatHalfUnits(summary.unpaidLopHalfUnits)} d")
        }
        if (summary.publicHolidayHalfUnits > 0) {
          add("Holidays: ${LeaveCompOffCalculator.formatHalfUnits(summary.publicHolidayHalfUnits)} d")
        }
        if (summary.customLeaveHalfUnits > 0) {
          add("Custom: ${LeaveCompOffCalculator.formatHalfUnits(summary.customLeaveHalfUnits)} d")
        }
      }
      if (extraParts.isNotEmpty()) {
        Text(
          text = extraParts.joinToString(" • "),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
  }
}

@Composable
private fun QuotaRow(
  label: String,
  balance: LeaveQuotaBalance
) {
  val usedText = LeaveCompOffCalculator.formatHalfUnits(balance.usedHalfUnits)
  val quotaText = LeaveCompOffCalculator.formatHalfUnits(balance.quotaHalfUnits)
  val remainingText = LeaveCompOffCalculator.formatHalfUnits(balance.remainingHalfUnits)
  val progress = if (balance.quotaHalfUnits <= 0) {
    if (balance.usedHalfUnits > 0) 1f else 0f
  } else {
    (balance.usedHalfUnits.toFloat() / balance.quotaHalfUnits.toFloat()).coerceIn(0f, 1f)
  }

  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(text = label, style = MaterialTheme.typography.titleSmall)
        if (balance.isOverQuota) {
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.testTag("badge_over_quota_${balance.leaveType.name}")
          ) {
            Text(
              text = "Over Quota (+${LeaveCompOffCalculator.formatHalfUnits(balance.overQuotaHalfUnits)} d)",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
          }
        }
      }
      Text(
        text = "$usedText / $quotaText d  (Rem $remainingText)",
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
        color = if (balance.isOverQuota) {
          MaterialTheme.colorScheme.error
        } else {
          MaterialTheme.colorScheme.onSurfaceVariant
        }
      )
    }
    LinearProgressIndicator(
      progress = { progress },
      color = if (balance.isOverQuota) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
      trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
      modifier = Modifier.fillMaxWidth()
    )
  }
}

@Composable
private fun CompOffSummaryCard(
  summary: CompOffLedgerSummary,
  compOffEnabledToday: Boolean
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("card_comp_off_summary")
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
        Text(
          text = "Comp-Off Balance (FIFO)",
          style = MaterialTheme.typography.titleMedium
        )
        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.primaryContainer
        ) {
          Text(
            text = "${LeaveCompOffCalculator.formatHalfUnits(summary.availableHalfUnits)} d available",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        CompOffStatColumn("Earned", LeaveCompOffCalculator.formatHalfUnits(summary.totalEarnedHalfUnits))
        CompOffStatColumn("Used", LeaveCompOffCalculator.formatHalfUnits(summary.totalUsedHalfUnits))
        CompOffStatColumn("Expired", LeaveCompOffCalculator.formatHalfUnits(summary.totalExpiredHalfUnits))
        CompOffStatColumn("Available", LeaveCompOffCalculator.formatHalfUnits(summary.availableHalfUnits))
      }

      if (summary.futureEarnedHalfUnits > 0) {
        Text(
          text = "Future-dated earned credits: ${LeaveCompOffCalculator.formatHalfUnits(summary.futureEarnedHalfUnits)} d (available starting on earned date).",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }

      if (summary.expiringSoonHalfUnits > 0) {
        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.tertiaryContainer,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("banner_comp_off_expiring_soon")
        ) {
          Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(
              imageVector = Icons.Outlined.WarningAmber,
              contentDescription = "Comp-off expiring soon",
              tint = MaterialTheme.colorScheme.onTertiaryContainer,
              modifier = Modifier.size(18.dp)
            )
            Text(
              text = "Expiring soon: ${LeaveCompOffCalculator.formatHalfUnits(summary.expiringSoonHalfUnits)} d" +
                (summary.nextExpiringDate?.let { " (next expiry $it)" } ?: ""),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onTertiaryContainer
            )
          }
        }
      }

      if (!compOffEnabledToday) {
        Text(
          text = "Comp-off is disabled under today's active policy version.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
  }
}

@Composable
private fun CompOffStatColumn(label: String, value: String) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(
      text = "$value d",
      style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily)
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LeaveRecordCard(
  record: LeaveRecord,
  isLockedBySalaryCycle: Boolean,
  isArchivedProfile: Boolean,
  onViewAudit: () -> Unit,
  onEdit: () -> Unit,
  onRemove: () -> Unit
) {
  val isCredit = record.leaveType == LeaveType.COMP_OFF_EARNED
  val canMutate = !isLockedBySalaryCycle && !isArchivedProfile

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("card_leave_record_${record.id}")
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
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = record.date.toString(),
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily)
          )
          Text(
            text = formatLeaveTypeLabel(record.leaveType, record.customTypeName),
            style = MaterialTheme.typography.bodyMedium
          )
        }
        Surface(
          shape = MaterialTheme.shapes.small,
          color = if (isCredit) {
            MaterialTheme.colorScheme.primaryContainer
          } else {
            MaterialTheme.colorScheme.secondaryContainer
          }
        ) {
          Text(
            text = formatDayFractionLabel(record.dayFraction),
            style = MaterialTheme.typography.labelMedium,
            color = if (isCredit) {
              MaterialTheme.colorScheme.onPrimaryContainer
            } else {
              MaterialTheme.colorScheme.onSecondaryContainer
            },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        if (isCredit) {
          val expText = record.expiresOn?.let { "Expires $it" } ?: "No expiry"
          LeaveMetaPill(label = expText)
          record.linkedAttendanceId?.let { attId ->
            LeaveMetaPill(label = "Linked Session #$attId")
          }
        }
        if (record.leaveType == LeaveType.CUSTOM && !record.customTypeName.isNullOrBlank()) {
          LeaveMetaPill(label = "Custom")
        }
        if (isLockedBySalaryCycle) {
          LeaveMetaPill(
            label = "Locked Cycle",
            highlightError = true,
            tag = "badge_leave_locked_${record.id}"
          )
        }
      }

      record.reason?.let { note ->
        Text(
          text = note,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
      ) {
        TextButton(
          onClick = onViewAudit,
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("btn_leave_audit_${record.id}")
        ) {
          Icon(
            imageVector = Icons.Outlined.History,
            contentDescription = "View leave audit history",
            modifier = Modifier.size(16.dp)
          )
          Text("Audit", modifier = Modifier.padding(start = 4.dp))
        }
        TextButton(
          onClick = onEdit,
          enabled = canMutate,
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("btn_leave_edit_${record.id}")
        ) {
          Icon(
            imageVector = if (isLockedBySalaryCycle) Icons.Outlined.Lock else Icons.Outlined.Edit,
            contentDescription = if (isLockedBySalaryCycle) "Locked by salary cycle" else "Edit leave entry",
            modifier = Modifier.size(16.dp)
          )
          Text(
            text = if (isLockedBySalaryCycle) "Locked" else "Edit",
            modifier = Modifier.padding(start = 4.dp)
          )
        }
        TextButton(
          onClick = onRemove,
          enabled = canMutate,
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("btn_leave_remove_${record.id}")
        ) {
          Icon(
            imageVector = Icons.Outlined.DeleteOutline,
            contentDescription = "Remove leave entry",
            modifier = Modifier.size(16.dp)
          )
          Text("Remove", modifier = Modifier.padding(start = 4.dp))
        }
      }
    }
  }
}

@Composable
private fun LeaveMetaPill(
  label: String,
  highlightError: Boolean = false,
  tag: String? = null
) {
  Surface(
    shape = MaterialTheme.shapes.small,
    color = if (highlightError) {
      MaterialTheme.colorScheme.errorContainer
    } else {
      MaterialTheme.colorScheme.surfaceContainerHigh
    },
    modifier = if (tag != null) Modifier.testTag(tag) else Modifier
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = if (highlightError) {
        MaterialTheme.colorScheme.onErrorContainer
      } else {
        MaterialTheme.colorScheme.onSurfaceVariant
      },
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
    )
  }
}

private enum class LeaveBannerKind { INFO, WARNING, ERROR }

@Composable
private fun LeaveStatusBanner(
  message: String,
  kind: LeaveBannerKind,
  onDismiss: () -> Unit,
  tag: String
) {
  val containerColor = when (kind) {
    LeaveBannerKind.INFO -> MaterialTheme.colorScheme.secondaryContainer
    LeaveBannerKind.WARNING -> MaterialTheme.colorScheme.tertiaryContainer
    LeaveBannerKind.ERROR -> MaterialTheme.colorScheme.errorContainer
  }
  val contentColor = when (kind) {
    LeaveBannerKind.INFO -> MaterialTheme.colorScheme.onSecondaryContainer
    LeaveBannerKind.WARNING -> MaterialTheme.colorScheme.onTertiaryContainer
    LeaveBannerKind.ERROR -> MaterialTheme.colorScheme.onErrorContainer
  }
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = containerColor,
    modifier = Modifier
      .fillMaxWidth()
      .testTag(tag)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = contentColor,
        modifier = Modifier.weight(1f)
      )
      IconButton(onClick = onDismiss) {
        Icon(
          imageVector = Icons.Outlined.Close,
          contentDescription = "Dismiss message",
          tint = contentColor
        )
      }
    }
  }
}

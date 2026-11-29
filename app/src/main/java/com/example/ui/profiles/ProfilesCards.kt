package com.example.ui.profiles

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.money.MoneyMath
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.PolicyVersion
import com.example.domain.model.ShiftTemplate
import com.example.domain.model.ShiftTimeUtils
import com.example.domain.model.ThemeMode
import com.example.domain.model.WeeklyOffMask
import com.example.domain.model.WorkProfile
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WorkProfileCard(
  profile: WorkProfile,
  isSelected: Boolean,
  hasOpenSession: Boolean,
  onSelect: () -> Unit,
  onEdit: () -> Unit,
  onToggleArchive: () -> Unit
) {
  Card(
    colors = CardDefaults.cardColors(
      containerColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
      } else {
        MaterialTheme.colorScheme.surfaceContainer
      }
    ),
    border = BorderStroke(
      width = if (isSelected) 1.5.dp else 1.dp,
      color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    ),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("profile_card_${profile.id}")
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(text = profile.employerName, style = MaterialTheme.typography.titleMedium)
          if (!profile.roleTitle.isNullOrBlank()) {
            Text(
              text = profile.roleTitle,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
        Row {
          IconButton(
            onClick = onEdit,
            modifier = Modifier.testTag("btn_edit_profile_${profile.id}")
          ) {
            Icon(Icons.Outlined.Edit, contentDescription = "Edit ${profile.employerName}")
          }
          IconButton(
            onClick = onToggleArchive,
            modifier = Modifier.testTag("btn_archive_profile_${profile.id}")
          ) {
            Icon(
              imageVector = if (profile.isArchived) Icons.Outlined.Restore else Icons.Outlined.Archive,
              contentDescription = if (profile.isArchived) "Unarchive ${profile.employerName}" else "Archive ${profile.employerName}"
            )
          }
        }
      }

      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (isSelected) {
          StatusPill("Selected", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        }
        StatusPill(
          text = if (profile.isActive) "Current Employer" else "Past Employer",
          containerColor = MaterialTheme.colorScheme.secondaryContainer,
          contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        )
        if (profile.isArchived) {
          StatusPill("Archived", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (hasOpenSession) {
          StatusPill("Open Shift", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
        }
      }

      Text(
        text = "${profile.joinDate} → ${profile.exitDate ?: "Present"} • ${profile.timeZoneId} • ${profile.currencyCode}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )

      if (!profile.isArchived && !isSelected) {
        OutlinedButton(
          onClick = onSelect,
          modifier = Modifier.testTag("btn_select_profile_${profile.id}")
        ) {
          Icon(Icons.Outlined.CheckCircle, contentDescription = "Switch to ${profile.employerName}")
          Text("Switch to Profile", modifier = Modifier.padding(start = 6.dp))
        }
      }
    }
  }
}

@Composable
internal fun ShiftTemplateCard(
  shift: ShiftTemplate,
  use24Hour: Boolean,
  onEdit: () -> Unit,
  onToggleArchive: () -> Unit
) {
  val startLabel = ShiftTimeUtils.formatMinutesAsClock(shift.startMinutesFromMidnight, use24Hour)
  val endLabel = ShiftTimeUtils.formatMinutesAsClock(shift.startMinutesFromMidnight + shift.durationMinutes, use24Hour)
  val overnight = ShiftTimeUtils.isOvernight(shift.startMinutesFromMidnight, shift.durationMinutes)

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("shift_card_${shift.id}")
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f)
        ) {
          Icon(Icons.Outlined.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Text(shift.name, style = MaterialTheme.typography.titleMedium)
          if (shift.isDefault) {
            StatusPill("Default", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
          }
          if (overnight) {
            StatusPill("Overnight", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
          }
          if (shift.isArchived) {
            StatusPill("Archived", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
        Row {
          IconButton(onClick = onEdit, modifier = Modifier.testTag("btn_edit_shift_${shift.id}")) {
            Icon(Icons.Outlined.Edit, contentDescription = "Edit ${shift.name}")
          }
          IconButton(onClick = onToggleArchive, modifier = Modifier.testTag("btn_archive_shift_${shift.id}")) {
            Icon(
              imageVector = if (shift.isArchived) Icons.Outlined.Restore else Icons.Outlined.Archive,
              contentDescription = if (shift.isArchived) "Restore ${shift.name}" else "Archive ${shift.name}"
            )
          }
        }
      }
      Text(
        text = "$startLabel → $endLabel (${ShiftTimeUtils.formatDuration(shift.durationMinutes)}) • Break ${shift.breakMinutes}m • Grace ${shift.graceLateMinutes}m • Half-day ${shift.halfDayThresholdMinutes}m",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      if (shift.overtimeEnabled) {
        Text(
          text = "Overtime enabled: >${shift.overtimeThresholdMinutes}m at ${String.format("%.2fx", shift.overtimeMultiplierBps / 10_000.0)}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary
        )
      }
    }
  }
}

@Composable
internal fun PolicyVersionCard(
  policy: PolicyVersion,
  currencyCode: String,
  onEdit: () -> Unit
) {
  val totalFixedPaise = policy.basicPaise + policy.daPaise + policy.hraPaise + policy.specialAllowancePaise
  val symbol = if (currencyCode == "INR") "₹" else "$currencyCode "

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("policy_card_${policy.id}")
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Policy v${policy.versionNumber}", style = MaterialTheme.typography.titleMedium)
          Text(
            text = "${policy.effectiveFrom} → ${policy.effectiveTo ?: "Open-ended"} (inclusive)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
          )
        }
        IconButton(onClick = onEdit, modifier = Modifier.testTag("btn_edit_policy_${policy.id}")) {
          Icon(Icons.Outlined.Edit, contentDescription = "Edit Policy v${policy.versionNumber}")
        }
      }
      Text(
        text = "Cycle starts day ${policy.payCycleStartDay} • Pay day ${policy.payDateDay} • Fixed base ${MoneyMath.formatMinorUnits(totalFixedPaise, symbol)}",
        style = MaterialTheme.typography.bodySmall
      )
      Text(
        text = "Weekly off: ${WeeklyOffMask.formatShort(policy.weeklyOffDaysMask)} • Canteen: ${policy.canteenChargeMode.name.replace('_', ' ')}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Text(
        text = if (policy.epfEnabled) {
          "EPF estimates: Emp ${policy.employeeEpfRateBps / 100.0}% / Er EPF ${policy.employerEpfRateBps / 100.0}% / EPS ${policy.employerEpsRateBps / 100.0}% • Rounding ${policy.epfRoundingMode.name.replace('_', ' ')}"
        } else {
          "EPF estimates: Disabled"
        },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}

@Composable
internal fun AuditEntryCard(entry: AuditLogEntry, timeZoneId: String) {
  val formattedTime = remember(entry.createdAtEpochMs, timeZoneId) {
    val zone = runCatching { ZoneId.of(timeZoneId) }.getOrDefault(ZoneId.systemDefault())
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
      .format(Instant.ofEpochMilli(entry.createdAtEpochMs).atZone(zone))
  }
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        text = "${entry.entityType.name} • ${entry.action.name}",
        style = MaterialTheme.typography.labelLarge
      )
      Text(text = entry.reason, style = MaterialTheme.typography.bodySmall)
      Text(
        text = "$formattedTime ($timeZoneId)",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}

@Composable
internal fun AppPreferencesCard(
  themeMode: ThemeMode,
  use24HourClock: Boolean,
  onThemeModeSelected: (ThemeMode) -> Unit,
  onUse24HourClockChanged: (Boolean) -> Unit
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Text(text = stringResource(R.string.theme_mode_label), style = MaterialTheme.typography.titleMedium)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        FilterChip(
          selected = themeMode == ThemeMode.SYSTEM,
          onClick = { onThemeModeSelected(ThemeMode.SYSTEM) },
          label = { Text(stringResource(R.string.theme_system)) },
          modifier = Modifier.testTag("theme_chip_system")
        )
        FilterChip(
          selected = themeMode == ThemeMode.LIGHT,
          onClick = { onThemeModeSelected(ThemeMode.LIGHT) },
          label = { Text(stringResource(R.string.theme_light)) },
          modifier = Modifier.testTag("theme_chip_light")
        )
        FilterChip(
          selected = themeMode == ThemeMode.DARK,
          onClick = { onThemeModeSelected(ThemeMode.DARK) },
          label = { Text(stringResource(R.string.theme_dark)) },
          modifier = Modifier.testTag("theme_chip_dark")
        )
      }
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Text(text = stringResource(R.string.clock_format_label), style = MaterialTheme.typography.bodyLarge)
        Switch(
          checked = use24HourClock,
          onCheckedChange = onUse24HourClockChanged,
          modifier = Modifier.testTag("toggle_24h_clock")
        )
      }
    }
  }
}

@Composable
internal fun StatusPill(
  text: String,
  containerColor: Color,
  contentColor: Color
) {
  Surface(shape = MaterialTheme.shapes.extraSmall, color = containerColor) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = contentColor,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
    )
  }
}

@Composable
internal fun BannerMessage(
  text: String,
  isError: Boolean,
  onDismiss: () -> Unit,
  tag: String
) {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
    modifier = Modifier
      .fillMaxWidth()
      .testTag(tag)
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.weight(1f)
      )
      TextButton(onClick = onDismiss) { Text("Dismiss") }
    }
  }
}

@Composable
internal fun ProfileArchiveConfirmationDialog(
  target: WorkProfile,
  hasOpenSession: Boolean,
  onDismiss: () -> Unit,
  onConfirmArchiveToggle: (WorkProfile, Boolean, String) -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = if (target.isArchived) "Unarchive Work Profile?" else "Archive Work Profile?",
        style = MaterialTheme.typography.titleLarge
      )
    },
    text = {
      Text(
        text = if (!target.isArchived && hasOpenSession) {
          "'${target.employerName}' currently has an open attendance session. Clock out before archiving."
        } else if (!target.isArchived) {
          "Archiving hides '${target.employerName}' from active selection without changing employment status or deleting attendance, salary, EPF, or audit history."
        } else {
          "Restore '${target.employerName}' so it can be selected again."
        },
        style = MaterialTheme.typography.bodyMedium
      )
    },
    confirmButton = {
      if (target.isArchived || !hasOpenSession) {
        TextButton(
          onClick = {
            val nextArchived = !target.isArchived
            val reason = if (nextArchived) "Archived work profile" else "Unarchived work profile"
            onConfirmArchiveToggle(target, nextArchived, reason)
            onDismiss()
          },
          modifier = Modifier.testTag("btn_confirm_profile_archive")
        ) {
          Text(if (target.isArchived) "Unarchive" else "Archive")
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
    }
  )
}

package com.example.ui.profiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.EpfRoundingMode
import com.example.domain.model.EpfWageBasis
import com.example.domain.model.VpfMode
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
internal fun PolicySectionHeading(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PolicyEpfSection(
  epfEnabled: Boolean,
  onEpfEnabledChange: (Boolean) -> Unit,
  epfWageBasis: EpfWageBasis,
  onEpfWageBasisChange: (EpfWageBasis) -> Unit,
  epfCustomWageRupees: String,
  onEpfCustomWageChange: (String) -> Unit,
  empRatePct: String,
  onEmpRatePctChange: (String) -> Unit,
  erEpfRatePct: String,
  onErEpfRatePctChange: (String) -> Unit,
  erEpsRatePct: String,
  onErEpsRatePctChange: (String) -> Unit,
  epfCeilingRupees: String,
  onEpfCeilingChange: (String) -> Unit,
  epsCapRupees: String,
  onEpsCapChange: (String) -> Unit,
  capEmployee: Boolean,
  onCapEmployeeChange: (Boolean) -> Unit,
  capEmployerEpf: Boolean,
  onCapEmployerEpfChange: (Boolean) -> Unit,
  capEmployerEps: Boolean,
  onCapEmployerEpsChange: (Boolean) -> Unit,
  vpfMode: VpfMode,
  onVpfModeChange: (VpfMode) -> Unit,
  vpfValueText: String,
  onVpfValueTextChange: (String) -> Unit,
  epfRounding: EpfRoundingMode,
  onEpfRoundingChange: (EpfRoundingMode) -> Unit
) {
  PolicySectionHeading("Configurable EPFO Settings (Estimates Only)")
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .defaultMinSize(minHeight = 48.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Text("Enable EPFO estimates for this policy", style = MaterialTheme.typography.bodyMedium)
    Switch(
      checked = epfEnabled,
      onCheckedChange = onEpfEnabledChange,
      modifier = Modifier.testTag("switch_policy_epf_enabled")
    )
  }
  if (!epfEnabled) return

  Text(
    text = "All rates, wage basis, ceilings, VPF, and rounding are employer-specific and effective-dated. Calculated values remain Estimates until passbook-verified.",
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant
  )
  FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    EpfWageBasis.entries.forEach { basis ->
      FilterChip(
        selected = epfWageBasis == basis,
        onClick = { onEpfWageBasisChange(basis) },
        label = { Text(basis.name.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
      )
    }
  }
  if (epfWageBasis == EpfWageBasis.CUSTOM_FIXED_WAGE) {
    OutlinedTextField(
      value = epfCustomWageRupees,
      onValueChange = onEpfCustomWageChange,
      label = { Text("Custom EPF Wage *") },
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      singleLine = true,
      modifier = Modifier.fillMaxWidth()
    )
  }
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(
      value = empRatePct,
      onValueChange = onEmpRatePctChange,
      label = { Text("Emp EPF %") },
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      singleLine = true,
      modifier = Modifier.weight(1f)
    )
    OutlinedTextField(
      value = erEpfRatePct,
      onValueChange = onErEpfRatePctChange,
      label = { Text("Er EPF %") },
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      singleLine = true,
      modifier = Modifier.weight(1f)
    )
    OutlinedTextField(
      value = erEpsRatePct,
      onValueChange = onErEpsRatePctChange,
      label = { Text("Er EPS %") },
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      singleLine = true,
      modifier = Modifier.weight(1f)
    )
  }
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(
      value = epfCeilingRupees,
      onValueChange = onEpfCeilingChange,
      label = { Text("Wage Ceiling (Blank=None)") },
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      singleLine = true,
      modifier = Modifier.weight(1f)
    )
    OutlinedTextField(
      value = epsCapRupees,
      onValueChange = onEpsCapChange,
      label = { Text("EPS Cap (Optional)") },
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      singleLine = true,
      modifier = Modifier.weight(1f)
    )
  }
  AccessibleCheckboxRow(
    label = "Cap Employee EPF",
    checked = capEmployee,
    onCheckedChange = onCapEmployeeChange
  )
  AccessibleCheckboxRow(
    label = "Cap Employer EPF",
    checked = capEmployerEpf,
    onCheckedChange = onCapEmployerEpfChange
  )
  AccessibleCheckboxRow(
    label = "Cap Employer EPS",
    checked = capEmployerEps,
    onCheckedChange = onCapEmployerEpsChange
  )
  FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    VpfMode.entries.forEach { mode ->
      FilterChip(
        selected = vpfMode == mode,
        onClick = { onVpfModeChange(mode) },
        label = { Text("VPF: ${mode.name.replace('_', ' ')}", style = MaterialTheme.typography.labelSmall) }
      )
    }
  }
  if (vpfMode != VpfMode.NONE) {
    OutlinedTextField(
      value = vpfValueText,
      onValueChange = onVpfValueTextChange,
      label = {
        Text(
          if (vpfMode == VpfMode.PERCENT_OF_WAGE_BASIS) "VPF % of Wage Basis"
          else "VPF Fixed Monthly Amount"
        )
      },
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      singleLine = true,
      modifier = Modifier.fillMaxWidth()
    )
  }
  FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    EpfRoundingMode.entries.forEach { mode ->
      FilterChip(
        selected = epfRounding == mode,
        onClick = { onEpfRoundingChange(mode) },
        label = { Text(mode.name.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
      )
    }
  }
}

@Composable
private fun AccessibleCheckboxRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .defaultMinSize(minHeight = 48.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Checkbox(checked = checked, onCheckedChange = onCheckedChange)
    Text(label, style = MaterialTheme.typography.bodySmall)
  }
}

internal fun paiseToRupeeInput(paise: Long): String {
  if (paise == 0L) return "0"
  return if (paise % 100L == 0L) (paise / 100L).toString()
  else String.format(Locale.US, "%.2f", paise / 100.0)
}

internal fun parseRupeesToPaise(input: String): Long? {
  val trimmed = input.trim()
  if (trimmed.isEmpty()) return 0L
  val value = trimmed.toDoubleOrNull() ?: return null
  if (value < 0.0) return null
  return (value * 100.0).roundToLong()
}

internal fun bpsToPercentInput(bps: Int): String {
  if (bps == 0) return "0"
  return if (bps % 100 == 0) (bps / 100).toString()
  else String.format(Locale.US, "%.2f", bps / 100.0)
}

internal fun parsePercentToBps(input: String): Int? {
  val trimmed = input.trim()
  if (trimmed.isEmpty()) return 0
  val value = trimmed.toDoubleOrNull() ?: return null
  if (value < 0.0 || value > 100.0) return null
  return (value * 100.0).roundToInt()
}

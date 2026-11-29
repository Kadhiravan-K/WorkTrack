package com.example.ui.profiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.time.DateTimeUtils
import com.example.domain.model.AlternateSaturdayRule
import com.example.domain.model.CanteenChargeMode
import com.example.domain.model.CycleLabelRule
import com.example.domain.model.EpfRoundingMode
import com.example.domain.model.EpfWageBasis
import com.example.domain.model.LeaveQuotasConfig
import com.example.domain.model.PolicyJsonCodec
import com.example.domain.model.PolicyVersion
import com.example.domain.model.ProrationMode
import com.example.domain.model.SalaryBasis
import com.example.domain.model.ShiftTemplate
import com.example.domain.model.VpfMode
import com.example.domain.model.WeeklyOffMask
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PolicyVersionEditorDialog(
  workProfileId: Long,
  defaultEffectiveFrom: LocalDate,
  existingPolicy: PolicyVersion?,
  shiftTemplates: List<ShiftTemplate>,
  hasOpenEndedPriorPolicy: Boolean,
  onDismiss: () -> Unit,
  onPreviewRequested: (candidate: PolicyVersion, autoClosePrior: Boolean, reason: String) -> Unit
) {
  val isEditing = existingPolicy != null
  val activeShifts = remember(shiftTemplates) { shiftTemplates.filter { !it.isArchived } }
  val initialQuotas = remember(existingPolicy) {
    existingPolicy?.leaveQuotasJson?.let(PolicyJsonCodec::decodeLeaveQuotas) ?: LeaveQuotasConfig()
  }

  var effectiveFromText by remember(existingPolicy) {
    mutableStateOf(
      existingPolicy?.effectiveFrom?.let(DateTimeUtils::formatIsoDate)
        ?: DateTimeUtils.formatIsoDate(defaultEffectiveFrom)
    )
  }
  var effectiveToText by remember(existingPolicy) {
    mutableStateOf(existingPolicy?.effectiveTo?.let(DateTimeUtils::formatIsoDate).orEmpty())
  }
  var autoClosePrior by remember(existingPolicy, hasOpenEndedPriorPolicy) {
    mutableStateOf(!isEditing && hasOpenEndedPriorPolicy)
  }
  var changeReason by remember(existingPolicy) {
    mutableStateOf(existingPolicy?.changeReason ?: if (isEditing) "" else "Initial policy rules")
  }

  var payCycleStartDayText by remember(existingPolicy) {
    mutableStateOf((existingPolicy?.payCycleStartDay ?: 1).toString())
  }
  var payDateDayText by remember(existingPolicy) {
    mutableStateOf((existingPolicy?.payDateDay ?: 1).toString())
  }
  var cycleLabelRule by remember(existingPolicy) {
    mutableStateOf(existingPolicy?.cycleLabelRule ?: CycleLabelRule.END_DATE_MONTH)
  }
  var salaryBasis by remember(existingPolicy) {
    mutableStateOf(existingPolicy?.salaryBasis ?: SalaryBasis.MONTHLY_FIXED)
  }
  var prorationMode by remember(existingPolicy) {
    mutableStateOf(existingPolicy?.prorationMode ?: ProrationMode.CYCLE_CALENDAR_DAYS)
  }
  var basicRupees by remember(existingPolicy) { mutableStateOf(paiseToRupeeInput(existingPolicy?.basicPaise ?: 0L)) }
  var daRupees by remember(existingPolicy) { mutableStateOf(paiseToRupeeInput(existingPolicy?.daPaise ?: 0L)) }
  var hraRupees by remember(existingPolicy) { mutableStateOf(paiseToRupeeInput(existingPolicy?.hraPaise ?: 0L)) }
  var specialRupees by remember(existingPolicy) {
    mutableStateOf(paiseToRupeeInput(existingPolicy?.specialAllowancePaise ?: 0L))
  }

  var selectedDefaultShiftId by remember(existingPolicy) { mutableStateOf(existingPolicy?.defaultShiftTemplateId) }
  var weeklyOffMask by remember(existingPolicy) {
    mutableIntStateOf(existingPolicy?.weeklyOffDaysMask ?: WeeklyOffMask.bitFor(DayOfWeek.SUNDAY))
  }
  var altSatRule by remember(existingPolicy) {
    mutableStateOf(existingPolicy?.alternateSaturdayRule ?: AlternateSaturdayRule.NONE)
  }
  var defaultOtThresholdText by remember(existingPolicy) {
    mutableStateOf((existingPolicy?.defaultOvertimeThresholdMinutes ?: 30).toString())
  }
  var defaultOtMultiplierText by remember(existingPolicy) {
    val bps = existingPolicy?.defaultOvertimeMultiplierBps ?: 15_000
    mutableStateOf(String.format(Locale.US, "%.2f", bps / 10_000.0))
  }

  var casualLeaveText by remember(existingPolicy) { mutableStateOf(initialQuotas.casualDays.toString()) }
  var sickLeaveText by remember(existingPolicy) { mutableStateOf(initialQuotas.sickDays.toString()) }
  var earnedLeaveText by remember(existingPolicy) { mutableStateOf(initialQuotas.earnedDays.toString()) }
  var compOffEnabled by remember(existingPolicy) { mutableStateOf(existingPolicy?.compOffEnabled ?: false) }
  var compOffExpiryText by remember(existingPolicy) {
    mutableStateOf(existingPolicy?.compOffExpiryDays?.toString().orEmpty())
  }

  var canteenMode by remember(existingPolicy) {
    mutableStateOf(existingPolicy?.canteenChargeMode ?: CanteenChargeMode.NONE)
  }
  var canteenRateRupees by remember(existingPolicy) {
    mutableStateOf(paiseToRupeeInput(existingPolicy?.canteenRatePaise ?: 0L))
  }
  var profTaxRupees by remember(existingPolicy) {
    mutableStateOf(paiseToRupeeInput(existingPolicy?.professionalTaxPaise ?: 0L))
  }

  var epfEnabled by remember(existingPolicy) { mutableStateOf(existingPolicy?.epfEnabled ?: false) }
  var epfWageBasis by remember(existingPolicy) { mutableStateOf(existingPolicy?.epfWageBasis ?: EpfWageBasis.BASIC_ONLY) }
  var epfCustomWageRupees by remember(existingPolicy) {
    mutableStateOf(existingPolicy?.epfCustomWagePaise?.let(::paiseToRupeeInput).orEmpty())
  }
  var epfCeilingRupees by remember(existingPolicy) {
    mutableStateOf(existingPolicy?.epfWageCeilingPaise?.let(::paiseToRupeeInput).orEmpty())
  }
  var capEmployee by remember(existingPolicy) { mutableStateOf(existingPolicy?.capAppliesToEmployee ?: false) }
  var capEmployerEpf by remember(existingPolicy) { mutableStateOf(existingPolicy?.capAppliesToEmployerEpf ?: false) }
  var capEmployerEps by remember(existingPolicy) { mutableStateOf(existingPolicy?.capAppliesToEmployerEps ?: false) }
  var empRatePct by remember(existingPolicy) { mutableStateOf(bpsToPercentInput(existingPolicy?.employeeEpfRateBps ?: 0)) }
  var erEpfRatePct by remember(existingPolicy) { mutableStateOf(bpsToPercentInput(existingPolicy?.employerEpfRateBps ?: 0)) }
  var erEpsRatePct by remember(existingPolicy) { mutableStateOf(bpsToPercentInput(existingPolicy?.employerEpsRateBps ?: 0)) }
  var epsCapRupees by remember(existingPolicy) {
    mutableStateOf(existingPolicy?.epsMonthlyCapPaise?.let(::paiseToRupeeInput).orEmpty())
  }
  var vpfMode by remember(existingPolicy) { mutableStateOf(existingPolicy?.vpfMode ?: VpfMode.NONE) }
  var vpfValueText by remember(existingPolicy) {
    val initial = when (existingPolicy?.vpfMode) {
      VpfMode.PERCENT_OF_WAGE_BASIS -> bpsToPercentInput(existingPolicy.vpfValue.toInt())
      VpfMode.FIXED_AMOUNT -> paiseToRupeeInput(existingPolicy.vpfValue)
      else -> "0"
    }
    mutableStateOf(initial)
  }
  var epfRounding by remember(existingPolicy) {
    mutableStateOf(existingPolicy?.epfRoundingMode ?: EpfRoundingMode.NEAREST_RUPEE)
  }
  var validationError by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = if (isEditing) "Edit Policy v${existingPolicy!!.versionNumber}" else "New Policy Version",
        style = MaterialTheme.typography.titleLarge
      )
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 500.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        if (validationError != null) {
          Text(
            text = validationError!!,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("policy_editor_error")
          )
        }

        PolicySectionHeading("Effective Dates (Inclusive)")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = effectiveFromText,
            onValueChange = { effectiveFromText = it; validationError = null },
            label = { Text("Effective From *") },
            placeholder = { Text("YYYY-MM-DD") },
            singleLine = true,
            modifier = Modifier
              .weight(1f)
              .testTag("input_policy_effective_from")
          )
          OutlinedTextField(
            value = effectiveToText,
            onValueChange = { effectiveToText = it; validationError = null },
            label = { Text("Effective To") },
            placeholder = { Text("Open-ended") },
            singleLine = true,
            modifier = Modifier
              .weight(1f)
              .testTag("input_policy_effective_to")
          )
        }

        if (!isEditing && hasOpenEndedPriorPolicy) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .defaultMinSize(minHeight = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(
              text = "Auto-close prior open-ended policy on day before",
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.weight(1f)
            )
            Switch(
              checked = autoClosePrior,
              onCheckedChange = { autoClosePrior = it },
              modifier = Modifier.testTag("switch_policy_autoclose")
            )
          }
        }

        OutlinedTextField(
          value = changeReason,
          onValueChange = { changeReason = it; validationError = null },
          label = { Text("Reason / Change Summary *") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_policy_reason")
        )

        HorizontalDivider()
        PolicySectionHeading("Pay Cycle & Salary Components")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = payCycleStartDayText,
            onValueChange = { payCycleStartDayText = it.filter(Char::isDigit) },
            label = { Text("Cycle Start Day (1–31)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier
              .weight(1f)
              .testTag("input_pay_cycle_start_day")
          )
          OutlinedTextField(
            value = payDateDayText,
            onValueChange = { payDateDayText = it.filter(Char::isDigit) },
            label = { Text("Pay Date Day (1–31)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          CycleLabelRule.entries.forEach { rule ->
            FilterChip(
              selected = cycleLabelRule == rule,
              onClick = { cycleLabelRule = rule },
              label = { Text(rule.name.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
            )
          }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          SalaryBasis.entries.forEach { basis ->
            FilterChip(
              selected = salaryBasis == basis,
              onClick = { salaryBasis = basis },
              label = { Text(basis.name.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
            )
          }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ProrationMode.entries.forEach { mode ->
            FilterChip(
              selected = prorationMode == mode,
              onClick = { prorationMode = mode },
              label = { Text(mode.name.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
            )
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = basicRupees,
            onValueChange = { basicRupees = it },
            label = { Text("Basic") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier
              .weight(1f)
              .testTag("input_policy_basic")
          )
          OutlinedTextField(
            value = daRupees,
            onValueChange = { daRupees = it },
            label = { Text("DA") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = hraRupees,
            onValueChange = { hraRupees = it },
            label = { Text("HRA") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = specialRupees,
            onValueChange = { specialRupees = it },
            label = { Text("Special Allow.") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }

        HorizontalDivider()
        PolicySectionHeading("Weekly Offs, Shift & Overtime Defaults")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          DayOfWeek.entries.forEach { day ->
            FilterChip(
              selected = WeeklyOffMask.isOff(weeklyOffMask, day),
              onClick = { weeklyOffMask = WeeklyOffMask.toggle(weeklyOffMask, day) },
              label = { Text(day.name.take(3)) }
            )
          }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          AlternateSaturdayRule.entries.forEach { rule ->
            FilterChip(
              selected = altSatRule == rule,
              onClick = { altSatRule = rule },
              label = { Text(rule.name.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
            )
          }
        }
        if (activeShifts.isNotEmpty()) {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
              selected = selectedDefaultShiftId == null,
              onClick = { selectedDefaultShiftId = null },
              label = { Text("No Default Shift") }
            )
            activeShifts.forEach { shift ->
              FilterChip(
                selected = selectedDefaultShiftId == shift.id,
                onClick = { selectedDefaultShiftId = shift.id },
                label = { Text(shift.name) }
              )
            }
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = defaultOtThresholdText,
            onValueChange = { defaultOtThresholdText = it.filter(Char::isDigit) },
            label = { Text("Default OT min") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = defaultOtMultiplierText,
            onValueChange = { defaultOtMultiplierText = it },
            label = { Text("Default OT Mult.") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }

        HorizontalDivider()
        PolicySectionHeading("Leave Quotas & Comp-Off")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = casualLeaveText,
            onValueChange = { casualLeaveText = it.filter(Char::isDigit) },
            label = { Text("CL / yr") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = sickLeaveText,
            onValueChange = { sickLeaveText = it.filter(Char::isDigit) },
            label = { Text("SL / yr") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = earnedLeaveText,
            onValueChange = { earnedLeaveText = it.filter(Char::isDigit) },
            label = { Text("EL / yr") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text("Comp-off enabled", style = MaterialTheme.typography.bodyMedium)
          Switch(checked = compOffEnabled, onCheckedChange = { compOffEnabled = it })
        }
        if (compOffEnabled) {
          OutlinedTextField(
            value = compOffExpiryText,
            onValueChange = { compOffExpiryText = it.filter(Char::isDigit) },
            label = { Text("Comp-off expiry days (Optional)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }

        HorizontalDivider()
        PolicySectionHeading("Canteen & Deductions")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          CanteenChargeMode.entries.forEach { mode ->
            FilterChip(
              selected = canteenMode == mode,
              onClick = { canteenMode = mode },
              label = { Text(mode.name.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
            )
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = canteenRateRupees,
            onValueChange = { canteenRateRupees = it },
            label = { Text("Canteen Rate") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = profTaxRupees,
            onValueChange = { profTaxRupees = it },
            label = { Text("Prof. Tax") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }

        HorizontalDivider()
        PolicyEpfSection(
          epfEnabled = epfEnabled,
          onEpfEnabledChange = { epfEnabled = it },
          epfWageBasis = epfWageBasis,
          onEpfWageBasisChange = { epfWageBasis = it },
          epfCustomWageRupees = epfCustomWageRupees,
          onEpfCustomWageChange = { epfCustomWageRupees = it },
          empRatePct = empRatePct,
          onEmpRatePctChange = { empRatePct = it },
          erEpfRatePct = erEpfRatePct,
          onErEpfRatePctChange = { erEpfRatePct = it },
          erEpsRatePct = erEpsRatePct,
          onErEpsRatePctChange = { erEpsRatePct = it },
          epfCeilingRupees = epfCeilingRupees,
          onEpfCeilingChange = { epfCeilingRupees = it },
          epsCapRupees = epsCapRupees,
          onEpsCapChange = { epsCapRupees = it },
          capEmployee = capEmployee,
          onCapEmployeeChange = { capEmployee = it },
          capEmployerEpf = capEmployerEpf,
          onCapEmployerEpfChange = { capEmployerEpf = it },
          capEmployerEps = capEmployerEps,
          onCapEmployerEpsChange = { capEmployerEps = it },
          vpfMode = vpfMode,
          onVpfModeChange = { vpfMode = it },
          vpfValueText = vpfValueText,
          onVpfValueTextChange = { vpfValueText = it },
          epfRounding = epfRounding,
          onEpfRoundingChange = { epfRounding = it }
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val parsedFrom = runCatching { DateTimeUtils.parseIsoDate(effectiveFromText.trim()) }.getOrNull()
          val parsedTo = effectiveToText.trim().takeIf { it.isNotEmpty() }?.let {
            runCatching { DateTimeUtils.parseIsoDate(it) }.getOrNull()
          }
          val startDay = payCycleStartDayText.toIntOrNull()
          val payDay = payDateDayText.toIntOrNull()
          val basic = parseRupeesToPaise(basicRupees)
          val da = parseRupeesToPaise(daRupees)
          val hra = parseRupeesToPaise(hraRupees)
          val special = parseRupeesToPaise(specialRupees)
          val canteen = parseRupeesToPaise(canteenRateRupees)
          val profTax = parseRupeesToPaise(profTaxRupees)
          val otThreshold = defaultOtThresholdText.toIntOrNull() ?: 0
          val otMultBps = defaultOtMultiplierText.toDoubleOrNull()?.let { (it * 10_000.0).roundToInt() }
          val empBps = parsePercentToBps(empRatePct)
          val erEpfBps = parsePercentToBps(erEpfRatePct)
          val erEpsBps = parsePercentToBps(erEpsRatePct)
          val ceilingPaise = epfCeilingRupees.trim().takeIf { it.isNotEmpty() }?.let(::parseRupeesToPaise)
          val epsCapPaise = epsCapRupees.trim().takeIf { it.isNotEmpty() }?.let(::parseRupeesToPaise)
          val customWagePaise = epfCustomWageRupees.trim().takeIf { it.isNotEmpty() }?.let(::parseRupeesToPaise)
          val compOffExpiry = compOffExpiryText.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()
          val parsedVpfValue: Long? = when (vpfMode) {
            VpfMode.NONE -> 0L
            VpfMode.PERCENT_OF_WAGE_BASIS -> parsePercentToBps(vpfValueText)?.toLong()
            VpfMode.FIXED_AMOUNT -> parseRupeesToPaise(vpfValueText)
          }

          when {
            parsedFrom == null -> validationError = "Effective From must use YYYY-MM-DD."
            effectiveToText.trim().isNotEmpty() && parsedTo == null ->
              validationError = "Effective To must use YYYY-MM-DD or be left blank."
            parsedTo != null && parsedTo.isBefore(parsedFrom) ->
              validationError = "Effective To cannot be before Effective From."
            changeReason.trim().isEmpty() ->
              validationError = "Please provide a reason for this policy version."
            startDay == null || startDay !in 1..31 -> validationError = "Pay cycle start day must be 1–31."
            payDay == null || payDay !in 1..31 -> validationError = "Pay date day must be 1–31."
            basic == null || da == null || hra == null || special == null || canteen == null || profTax == null ->
              validationError = "Check salary/deduction amounts for valid non-negative numbers."
            otMultBps == null || otMultBps < 10_000 ->
              validationError = "Default overtime multiplier must be at least 1.0."
            compOffEnabled && compOffExpiryText.trim().isNotEmpty() && (compOffExpiry == null || compOffExpiry <= 0) ->
              validationError = "Comp-off expiry days must be a positive whole number or blank."
            epfEnabled && (empBps == null || erEpfBps == null || erEpsBps == null) ->
              validationError = "Check EPF percentage rates (0–100%)."
            epfEnabled && epfWageBasis == EpfWageBasis.CUSTOM_FIXED_WAGE && (customWagePaise == null || customWagePaise <= 0L) ->
              validationError = "Enter a positive Custom EPF Wage."
            epfEnabled && epfCeilingRupees.trim().isNotEmpty() && (ceilingPaise == null || ceilingPaise <= 0L) ->
              validationError = "EPF wage ceiling must be a positive number or blank."
            epfEnabled && epsCapRupees.trim().isNotEmpty() && epsCapPaise == null ->
              validationError = "EPS monthly cap must be a valid non-negative number or blank."
            epfEnabled && parsedVpfValue == null ->
              validationError = "Check VPF value (valid percentage 0–100% or non-negative amount)."
            else -> {
              val quotasJson = PolicyJsonCodec.encodeLeaveQuotas(
                LeaveQuotasConfig(
                  casualDays = casualLeaveText.toIntOrNull() ?: 0,
                  sickDays = sickLeaveText.toIntOrNull() ?: 0,
                  earnedDays = earnedLeaveText.toIntOrNull() ?: 0
                )
              )
              val candidate = PolicyVersion(
                id = existingPolicy?.id ?: 0L,
                workProfileId = workProfileId,
                versionNumber = existingPolicy?.versionNumber ?: 0,
                effectiveFrom = parsedFrom,
                effectiveTo = parsedTo,
                changeReason = changeReason.trim(),
                payCycleStartDay = startDay,
                payDateDay = payDay,
                cycleLabelRule = cycleLabelRule,
                salaryBasis = salaryBasis,
                basicPaise = basic,
                daPaise = da,
                hraPaise = hra,
                specialAllowancePaise = special,
                otherFixedAllowancesJson = existingPolicy?.otherFixedAllowancesJson ?: "[]",
                prorationMode = prorationMode,
                defaultShiftTemplateId = selectedDefaultShiftId,
                weeklyOffDaysMask = weeklyOffMask,
                alternateSaturdayRule = altSatRule,
                defaultOvertimeThresholdMinutes = otThreshold,
                defaultOvertimeMultiplierBps = otMultBps,
                leaveQuotasJson = quotasJson,
                compOffEnabled = compOffEnabled,
                compOffExpiryDays = if (compOffEnabled) compOffExpiry else null,
                canteenChargeMode = canteenMode,
                canteenRatePaise = canteen,
                professionalTaxPaise = profTax,
                customDeductionsJson = existingPolicy?.customDeductionsJson ?: "[]",
                epfEnabled = epfEnabled,
                epfWageBasis = epfWageBasis,
                epfCustomWagePaise = if (epfWageBasis == EpfWageBasis.CUSTOM_FIXED_WAGE) customWagePaise else null,
                epfCustomComponentKeysJson = existingPolicy?.epfCustomComponentKeysJson,
                epfWageCeilingPaise = ceilingPaise,
                capAppliesToEmployee = capEmployee,
                capAppliesToEmployerEpf = capEmployerEpf,
                capAppliesToEmployerEps = capEmployerEps,
                employeeEpfRateBps = empBps ?: 0,
                employerEpfRateBps = erEpfBps ?: 0,
                employerEpsRateBps = erEpsBps ?: 0,
                epsMonthlyCapPaise = epsCapPaise,
                vpfMode = if (epfEnabled) vpfMode else VpfMode.NONE,
                vpfValue = if (epfEnabled) (parsedVpfValue ?: 0L) else 0L,
                epfRoundingMode = epfRounding,
                createdAtEpochMs = existingPolicy?.createdAtEpochMs ?: 0L
              )
              onPreviewRequested(candidate, autoClosePrior, changeReason.trim())
            }
          }
        },
        modifier = Modifier.testTag("btn_review_policy_save")
      ) {
        Text("Review & Save")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    }
  )
}

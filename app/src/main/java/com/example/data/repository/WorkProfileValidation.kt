package com.example.data.repository

import com.example.core.time.DateTimeUtils
import com.example.domain.model.EpfWageBasis
import com.example.domain.model.PolicyVersion
import com.example.domain.model.ShiftTemplate
import com.example.domain.model.VpfMode
import com.example.domain.model.WorkProfile

internal object WorkProfileValidation {

  fun validateProfileFields(profile: WorkProfile): WorkProfile {
    val trimmedEmployer = profile.employerName.trim()
    val trimmedRole = profile.roleTitle?.trim()?.ifEmpty { null }
    val trimmedCurrency = profile.currencyCode.trim().uppercase().ifEmpty { "INR" }
    val trimmedZone = profile.timeZoneId.trim()
    val trimmedNotes = profile.notes?.trim()?.ifEmpty { null }

    require(trimmedEmployer.isNotEmpty()) { "Employer name cannot be blank." }
    require(DateTimeUtils.isValidZoneId(trimmedZone)) {
      "Invalid IANA timezone ID: '$trimmedZone'. Example: Asia/Kolkata"
    }
    if (profile.exitDate != null) {
      require(!profile.exitDate.isBefore(profile.joinDate)) {
        "Exit date (${profile.exitDate}) cannot be before join date (${profile.joinDate})."
      }
    }
    return profile.copy(
      employerName = trimmedEmployer,
      roleTitle = trimmedRole,
      currencyCode = trimmedCurrency,
      timeZoneId = trimmedZone,
      notes = trimmedNotes
    )
  }

  fun validateShiftTemplateFields(template: ShiftTemplate): ShiftTemplate {
    val trimmedName = template.name.trim()
    require(trimmedName.isNotEmpty()) { "Shift template name cannot be blank." }
    require(template.startMinutesFromMidnight in 0..1439) {
      "Shift start time must be between 00:00 and 23:59."
    }
    require(template.durationMinutes in 1..(24 * 60)) {
      "Shift duration must be between 1 and 1440 minutes."
    }
    require(template.breakMinutes in 0 until template.durationMinutes) {
      "Break duration must be zero or less than total shift duration."
    }
    require(template.graceLateMinutes >= 0) { "Grace time cannot be negative." }
    require(template.halfDayThresholdMinutes in 1..template.durationMinutes) {
      "Half-day threshold must be between 1 minute and total shift duration."
    }
    require(template.overtimeThresholdMinutes >= 0) {
      "Overtime threshold cannot be negative."
    }
    if (template.overtimeEnabled) {
      require(template.overtimeMultiplierBps >= 10_000) {
        "Overtime multiplier must be at least 1.0x (10000 bps)."
      }
    }
    return template.copy(
      name = trimmedName,
      isDefault = if (template.isArchived) false else template.isDefault
    )
  }

  fun validatePolicyNumbers(policy: PolicyVersion) {
    require(policy.payCycleStartDay in 1..31) { "Pay cycle start day must be between 1 and 31." }
    require(policy.payDateDay in 1..31) { "Pay date day must be between 1 and 31." }
    require(
      policy.basicPaise >= 0L &&
        policy.daPaise >= 0L &&
        policy.hraPaise >= 0L &&
        policy.specialAllowancePaise >= 0L
    ) {
      "Salary components cannot be negative."
    }
    require(policy.canteenRatePaise >= 0L && policy.professionalTaxPaise >= 0L) {
      "Deductions and canteen rates cannot be negative."
    }
    require(policy.defaultOvertimeThresholdMinutes >= 0) { "Default overtime threshold cannot be negative." }
    require(policy.defaultOvertimeMultiplierBps >= 10_000) { "Default overtime multiplier must be at least 1.0x." }
    if (policy.compOffExpiryDays != null) {
      require(policy.compOffExpiryDays > 0) { "Comp-off expiry days must be positive when set." }
    }
    if (policy.epfEnabled) {
      require(policy.employeeEpfRateBps in 0..10_000) { "Employee EPF rate must be between 0% and 100%." }
      require(policy.employerEpfRateBps in 0..10_000) { "Employer EPF rate must be between 0% and 100%." }
      require(policy.employerEpsRateBps in 0..10_000) { "Employer EPS rate must be between 0% and 100%." }
      if (policy.epfWageBasis == EpfWageBasis.CUSTOM_FIXED_WAGE) {
        require((policy.epfCustomWagePaise ?: 0L) > 0L) {
          "Custom EPF wage must be positive when Custom Fixed Wage basis is selected."
        }
      }
      if (policy.epfWageCeilingPaise != null) {
        require(policy.epfWageCeilingPaise > 0L) { "EPF wage ceiling must be positive when set." }
      }
      if (policy.epsMonthlyCapPaise != null) {
        require(policy.epsMonthlyCapPaise >= 0L) { "EPS monthly cap cannot be negative." }
      }
      require(policy.vpfValue >= 0L) { "VPF value cannot be negative." }
      if (policy.vpfMode == VpfMode.PERCENT_OF_WAGE_BASIS) {
        require(policy.vpfValue <= 10_000L) { "VPF percentage cannot exceed 100%." }
      }
    }
  }

  fun jsonQuote(value: String): String {
    val escaped = value
      .replace("\\", "\\\\")
      .replace("\"", "\\\"")
      .replace("\n", "\\n")
      .replace("\r", "\\r")
    return "\"$escaped\""
  }

  fun jsonNullable(value: String?): String = value?.let(::jsonQuote) ?: "null"
}

package com.example.data.repository

import com.example.core.time.DateTimeUtils
import com.example.data.local.db.entity.AttendanceRecordEntity
import com.example.data.local.db.entity.AuditLogEntryEntity
import com.example.data.local.db.entity.EpfRecordEntity
import com.example.data.local.db.entity.LeaveRecordEntity
import com.example.data.local.db.entity.PolicyVersionEntity
import com.example.data.local.db.entity.SalaryRecordEntity
import com.example.data.local.db.entity.ShiftTemplateEntity
import com.example.data.local.db.entity.WorkProfileEntity
import com.example.domain.model.AlternateSaturdayRule
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.AuditAction
import com.example.domain.model.AuditEntityType
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.CanteenChargeMode
import com.example.domain.model.CycleLabelRule
import com.example.domain.model.DayFraction
import com.example.domain.model.EpfPassbookStatus
import com.example.domain.model.EpfRecord
import com.example.domain.model.EpfRoundingMode
import com.example.domain.model.EpfWageBasis
import com.example.domain.model.LeaveRecord
import com.example.domain.model.LeaveType
import com.example.domain.model.PolicyVersion
import com.example.domain.model.ProrationMode
import com.example.domain.model.SalaryBasis
import com.example.domain.model.SalaryRecord
import com.example.domain.model.SalaryStatus
import com.example.domain.model.ShiftTemplate
import com.example.domain.model.VpfMode
import com.example.domain.model.WorkProfile

fun WorkProfileEntity.toDomain(): WorkProfile = WorkProfile(
  id = id,
  employerName = employerName,
  roleTitle = roleTitle,
  currencyCode = currencyCode,
  timeZoneId = timeZoneId,
  joinDate = DateTimeUtils.parseIsoDate(joinDate),
  exitDate = exitDate?.let(DateTimeUtils::parseIsoDate),
  isActive = isActive,
  isArchived = isArchived,
  notes = notes,
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs
)

fun WorkProfile.toEntity(): WorkProfileEntity = WorkProfileEntity(
  id = id,
  employerName = employerName,
  roleTitle = roleTitle,
  currencyCode = currencyCode,
  timeZoneId = timeZoneId,
  joinDate = DateTimeUtils.formatIsoDate(joinDate),
  exitDate = exitDate?.let(DateTimeUtils::formatIsoDate),
  isActive = isActive,
  isArchived = isArchived,
  notes = notes,
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs
)

fun ShiftTemplateEntity.toDomain(): ShiftTemplate = ShiftTemplate(
  id = id,
  workProfileId = workProfileId,
  name = name,
  startMinutesFromMidnight = startMinutesFromMidnight,
  durationMinutes = durationMinutes,
  breakMinutes = breakMinutes,
  graceLateMinutes = graceLateMinutes,
  halfDayThresholdMinutes = halfDayThresholdMinutes,
  overtimeEnabled = overtimeEnabled,
  overtimeThresholdMinutes = overtimeThresholdMinutes,
  overtimeMultiplierBps = overtimeMultiplierBps,
  isDefault = isDefault,
  isArchived = isArchived,
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs
)

fun ShiftTemplate.toEntity(): ShiftTemplateEntity = ShiftTemplateEntity(
  id = id,
  workProfileId = workProfileId,
  name = name,
  startMinutesFromMidnight = startMinutesFromMidnight,
  durationMinutes = durationMinutes,
  breakMinutes = breakMinutes,
  graceLateMinutes = graceLateMinutes,
  halfDayThresholdMinutes = halfDayThresholdMinutes,
  overtimeEnabled = overtimeEnabled,
  overtimeThresholdMinutes = overtimeThresholdMinutes,
  overtimeMultiplierBps = overtimeMultiplierBps,
  isDefault = isDefault,
  isArchived = isArchived,
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs
)

fun PolicyVersionEntity.toDomain(): PolicyVersion = PolicyVersion(
  id = id,
  workProfileId = workProfileId,
  versionNumber = versionNumber,
  effectiveFrom = DateTimeUtils.parseIsoDate(effectiveFrom),
  effectiveTo = effectiveTo?.let(DateTimeUtils::parseIsoDate),
  changeReason = changeReason,
  payCycleStartDay = payCycleStartDay,
  payDateDay = payDateDay,
  cycleLabelRule = CycleLabelRule.valueOf(cycleLabelRule),
  salaryBasis = SalaryBasis.valueOf(salaryBasis),
  basicPaise = basicPaise,
  daPaise = daPaise,
  hraPaise = hraPaise,
  specialAllowancePaise = specialAllowancePaise,
  otherFixedAllowancesJson = otherFixedAllowancesJson,
  prorationMode = ProrationMode.valueOf(prorationMode),
  defaultShiftTemplateId = defaultShiftTemplateId,
  weeklyOffDaysMask = weeklyOffDaysMask,
  alternateSaturdayRule = AlternateSaturdayRule.valueOf(alternateSaturdayRule),
  defaultOvertimeThresholdMinutes = defaultOvertimeThresholdMinutes,
  defaultOvertimeMultiplierBps = defaultOvertimeMultiplierBps,
  leaveQuotasJson = leaveQuotasJson,
  compOffEnabled = compOffEnabled,
  compOffExpiryDays = compOffExpiryDays,
  canteenChargeMode = CanteenChargeMode.valueOf(canteenChargeMode),
  canteenRatePaise = canteenRatePaise,
  professionalTaxPaise = professionalTaxPaise,
  customDeductionsJson = customDeductionsJson,
  epfEnabled = epfEnabled,
  epfWageBasis = EpfWageBasis.valueOf(epfWageBasis),
  epfCustomWagePaise = epfCustomWagePaise,
  epfCustomComponentKeysJson = epfCustomComponentKeysJson,
  epfWageCeilingPaise = epfWageCeilingPaise,
  capAppliesToEmployee = capAppliesToEmployee,
  capAppliesToEmployerEpf = capAppliesToEmployerEpf,
  capAppliesToEmployerEps = capAppliesToEmployerEps,
  employeeEpfRateBps = employeeEpfRateBps,
  employerEpfRateBps = employerEpfRateBps,
  employerEpsRateBps = employerEpsRateBps,
  epsMonthlyCapPaise = epsMonthlyCapPaise,
  vpfMode = VpfMode.valueOf(vpfMode),
  vpfValue = vpfValue,
  epfRoundingMode = EpfRoundingMode.valueOf(epfRoundingMode),
  createdAtEpochMs = createdAtEpochMs
)

fun PolicyVersion.toEntity(): PolicyVersionEntity = PolicyVersionEntity(
  id = id,
  workProfileId = workProfileId,
  versionNumber = versionNumber,
  effectiveFrom = DateTimeUtils.formatIsoDate(effectiveFrom),
  effectiveTo = effectiveTo?.let(DateTimeUtils::formatIsoDate),
  changeReason = changeReason,
  payCycleStartDay = payCycleStartDay,
  payDateDay = payDateDay,
  cycleLabelRule = cycleLabelRule.name,
  salaryBasis = salaryBasis.name,
  basicPaise = basicPaise,
  daPaise = daPaise,
  hraPaise = hraPaise,
  specialAllowancePaise = specialAllowancePaise,
  otherFixedAllowancesJson = otherFixedAllowancesJson,
  prorationMode = prorationMode.name,
  defaultShiftTemplateId = defaultShiftTemplateId,
  weeklyOffDaysMask = weeklyOffDaysMask,
  alternateSaturdayRule = alternateSaturdayRule.name,
  defaultOvertimeThresholdMinutes = defaultOvertimeThresholdMinutes,
  defaultOvertimeMultiplierBps = defaultOvertimeMultiplierBps,
  leaveQuotasJson = leaveQuotasJson,
  compOffEnabled = compOffEnabled,
  compOffExpiryDays = compOffExpiryDays,
  canteenChargeMode = canteenChargeMode.name,
  canteenRatePaise = canteenRatePaise,
  professionalTaxPaise = professionalTaxPaise,
  customDeductionsJson = customDeductionsJson,
  epfEnabled = epfEnabled,
  epfWageBasis = epfWageBasis.name,
  epfCustomWagePaise = epfCustomWagePaise,
  epfCustomComponentKeysJson = epfCustomComponentKeysJson,
  epfWageCeilingPaise = epfWageCeilingPaise,
  capAppliesToEmployee = capAppliesToEmployee,
  capAppliesToEmployerEpf = capAppliesToEmployerEpf,
  capAppliesToEmployerEps = capAppliesToEmployerEps,
  employeeEpfRateBps = employeeEpfRateBps,
  employerEpfRateBps = employerEpfRateBps,
  employerEpsRateBps = employerEpsRateBps,
  epsMonthlyCapPaise = epsMonthlyCapPaise,
  vpfMode = vpfMode.name,
  vpfValue = vpfValue,
  epfRoundingMode = epfRoundingMode.name,
  createdAtEpochMs = createdAtEpochMs
)

fun AttendanceRecordEntity.toDomain(): AttendanceRecord = AttendanceRecord(
  id = id,
  workProfileId = workProfileId,
  shiftTemplateId = shiftTemplateId,
  policyVersionId = policyVersionId,
  workDate = DateTimeUtils.parseIsoDate(workDate),
  sessionSequence = sessionSequence,
  profileTimeZoneId = profileTimeZoneId,
  status = AttendanceStatus.valueOf(status),
  clockInEpochMs = clockInEpochMs,
  clockInOffsetSeconds = clockInOffsetSeconds,
  clockOutEpochMs = clockOutEpochMs,
  clockOutOffsetSeconds = clockOutOffsetSeconds,
  workedMinutes = workedMinutes,
  overtimeMinutes = overtimeMinutes,
  overtimeOverridden = overtimeOverridden,
  isLate = isLate,
  canteenUsedCount = canteenUsedCount,
  isCorrected = isCorrected,
  notes = notes,
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs
)

fun AttendanceRecord.toEntity(): AttendanceRecordEntity = AttendanceRecordEntity(
  id = id,
  workProfileId = workProfileId,
  shiftTemplateId = shiftTemplateId,
  policyVersionId = policyVersionId,
  workDate = DateTimeUtils.formatIsoDate(workDate),
  sessionSequence = sessionSequence,
  profileTimeZoneId = profileTimeZoneId,
  status = status.name,
  clockInEpochMs = clockInEpochMs,
  clockInOffsetSeconds = clockInOffsetSeconds,
  clockOutEpochMs = clockOutEpochMs,
  clockOutOffsetSeconds = clockOutOffsetSeconds,
  workedMinutes = workedMinutes,
  overtimeMinutes = overtimeMinutes,
  overtimeOverridden = overtimeOverridden,
  isLate = isLate,
  canteenUsedCount = canteenUsedCount,
  isCorrected = isCorrected,
  notes = notes,
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs
)

fun LeaveRecordEntity.toDomain(): LeaveRecord = LeaveRecord(
  id = id,
  workProfileId = workProfileId,
  date = DateTimeUtils.parseIsoDate(date),
  leaveType = LeaveType.valueOf(leaveType),
  customTypeName = customTypeName,
  dayFraction = DayFraction.valueOf(dayFraction),
  linkedAttendanceId = linkedAttendanceId,
  expiresOn = expiresOn?.let(DateTimeUtils::parseIsoDate),
  reason = reason,
  createdAtEpochMs = createdAtEpochMs
)

fun LeaveRecord.toEntity(): LeaveRecordEntity = LeaveRecordEntity(
  id = id,
  workProfileId = workProfileId,
  date = DateTimeUtils.formatIsoDate(date),
  leaveType = leaveType.name,
  customTypeName = customTypeName,
  dayFraction = dayFraction.name,
  linkedAttendanceId = linkedAttendanceId,
  expiresOn = expiresOn?.let(DateTimeUtils::formatIsoDate),
  reason = reason,
  createdAtEpochMs = createdAtEpochMs
)

fun SalaryRecordEntity.toDomain(): SalaryRecord = SalaryRecord(
  id = id,
  workProfileId = workProfileId,
  cycleStartDate = DateTimeUtils.parseIsoDate(cycleStartDate),
  cycleEndDate = DateTimeUtils.parseIsoDate(cycleEndDate),
  cycleDisplayLabel = cycleDisplayLabel,
  cycleYearMonth = cycleYearMonth,
  policyVersionIdsUsedJson = policyVersionIdsUsedJson,
  payableDaysX100 = payableDaysX100,
  lopDaysX100 = lopDaysX100,
  grossEarnedPaise = grossEarnedPaise,
  overtimePayPaise = overtimePayPaise,
  bonusOrArrearsPaise = bonusOrArrearsPaise,
  estimatedEpfEmployeePaise = estimatedEpfEmployeePaise,
  canteenDeductionPaise = canteenDeductionPaise,
  otherDeductionsPaise = otherDeductionsPaise,
  estimatedNetPaise = estimatedNetPaise,
  status = SalaryStatus.valueOf(status),
  actualCreditedPaise = actualCreditedPaise,
  creditedDate = creditedDate?.let(DateTimeUtils::parseIsoDate),
  breakdownSnapshotJson = breakdownSnapshotJson,
  finalizedAtEpochMs = finalizedAtEpochMs,
  notes = notes,
  updatedAtEpochMs = updatedAtEpochMs
)

fun SalaryRecord.toEntity(): SalaryRecordEntity = SalaryRecordEntity(
  id = id,
  workProfileId = workProfileId,
  cycleStartDate = DateTimeUtils.formatIsoDate(cycleStartDate),
  cycleEndDate = DateTimeUtils.formatIsoDate(cycleEndDate),
  cycleDisplayLabel = cycleDisplayLabel,
  cycleYearMonth = cycleYearMonth,
  policyVersionIdsUsedJson = policyVersionIdsUsedJson,
  payableDaysX100 = payableDaysX100,
  lopDaysX100 = lopDaysX100,
  grossEarnedPaise = grossEarnedPaise,
  overtimePayPaise = overtimePayPaise,
  bonusOrArrearsPaise = bonusOrArrearsPaise,
  estimatedEpfEmployeePaise = estimatedEpfEmployeePaise,
  canteenDeductionPaise = canteenDeductionPaise,
  otherDeductionsPaise = otherDeductionsPaise,
  estimatedNetPaise = estimatedNetPaise,
  status = status.name,
  actualCreditedPaise = actualCreditedPaise,
  creditedDate = creditedDate?.let(DateTimeUtils::formatIsoDate),
  breakdownSnapshotJson = breakdownSnapshotJson,
  finalizedAtEpochMs = finalizedAtEpochMs,
  notes = notes,
  updatedAtEpochMs = updatedAtEpochMs
)

fun EpfRecordEntity.toDomain(): EpfRecord = EpfRecord(
  id = id,
  workProfileId = workProfileId,
  linkedSalaryRecordId = linkedSalaryRecordId,
  periodStartDate = DateTimeUtils.parseIsoDate(periodStartDate),
  periodEndDate = DateTimeUtils.parseIsoDate(periodEndDate),
  wageMonthLabel = wageMonthLabel,
  estimatedEpfWagesPaise = estimatedEpfWagesPaise,
  estimatedEmployeePaise = estimatedEmployeePaise,
  estimatedEmployerEpfPaise = estimatedEmployerEpfPaise,
  estimatedEmployerEpsPaise = estimatedEmployerEpsPaise,
  estimatedVpfPaise = estimatedVpfPaise,
  assumptionsSnapshotJson = assumptionsSnapshotJson,
  deductedEmployeePaise = deductedEmployeePaise,
  deductedVpfPaise = deductedVpfPaise,
  payslipEmployerEpfPaise = payslipEmployerEpfPaise,
  payslipEmployerEpsPaise = payslipEmployerEpsPaise,
  passbookStatus = EpfPassbookStatus.valueOf(passbookStatus),
  verifiedEmployeePaise = verifiedEmployeePaise,
  verifiedEmployerEpfPaise = verifiedEmployerEpfPaise,
  verifiedEmployerEpsPaise = verifiedEmployerEpsPaise,
  verifiedVpfPaise = verifiedVpfPaise,
  passbookCreditDate = passbookCreditDate?.let(DateTimeUtils::parseIsoDate),
  passbookCheckedAtEpochMs = passbookCheckedAtEpochMs,
  verificationNotes = verificationNotes,
  updatedAtEpochMs = updatedAtEpochMs
)

fun EpfRecord.toEntity(): EpfRecordEntity = EpfRecordEntity(
  id = id,
  workProfileId = workProfileId,
  linkedSalaryRecordId = linkedSalaryRecordId,
  periodStartDate = DateTimeUtils.formatIsoDate(periodStartDate),
  periodEndDate = DateTimeUtils.formatIsoDate(periodEndDate),
  wageMonthLabel = wageMonthLabel,
  estimatedEpfWagesPaise = estimatedEpfWagesPaise,
  estimatedEmployeePaise = estimatedEmployeePaise,
  estimatedEmployerEpfPaise = estimatedEmployerEpfPaise,
  estimatedEmployerEpsPaise = estimatedEmployerEpsPaise,
  estimatedVpfPaise = estimatedVpfPaise,
  assumptionsSnapshotJson = assumptionsSnapshotJson,
  deductedEmployeePaise = deductedEmployeePaise,
  deductedVpfPaise = deductedVpfPaise,
  payslipEmployerEpfPaise = payslipEmployerEpfPaise,
  payslipEmployerEpsPaise = payslipEmployerEpsPaise,
  passbookStatus = passbookStatus.name,
  verifiedEmployeePaise = verifiedEmployeePaise,
  verifiedEmployerEpfPaise = verifiedEmployerEpfPaise,
  verifiedEmployerEpsPaise = verifiedEmployerEpsPaise,
  verifiedVpfPaise = verifiedVpfPaise,
  passbookCreditDate = passbookCreditDate?.let(DateTimeUtils::formatIsoDate),
  passbookCheckedAtEpochMs = passbookCheckedAtEpochMs,
  verificationNotes = verificationNotes,
  updatedAtEpochMs = updatedAtEpochMs
)

fun AuditLogEntryEntity.toDomain(): AuditLogEntry = AuditLogEntry(
  id = id,
  workProfileId = workProfileId,
  entityType = AuditEntityType.valueOf(entityType),
  entityId = entityId,
  action = AuditAction.valueOf(action),
  fieldChangesJson = fieldChangesJson,
  reason = reason,
  createdAtEpochMs = createdAtEpochMs
)

fun AuditLogEntry.toEntity(): AuditLogEntryEntity = AuditLogEntryEntity(
  id = id,
  workProfileId = workProfileId,
  entityType = entityType.name,
  entityId = entityId,
  action = action.name,
  fieldChangesJson = fieldChangesJson,
  reason = reason,
  createdAtEpochMs = createdAtEpochMs
)

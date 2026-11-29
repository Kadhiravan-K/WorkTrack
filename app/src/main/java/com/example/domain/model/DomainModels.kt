package com.example.domain.model

import java.time.LocalDate

data class WorkProfile(
  val id: Long = 0L,
  val employerName: String,
  val roleTitle: String? = null,
  val currencyCode: String = "INR",
  val timeZoneId: String,
  val joinDate: LocalDate,
  val exitDate: LocalDate? = null,
  val isActive: Boolean = true,
  val isArchived: Boolean = false,
  val notes: String? = null,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long
)

data class ShiftTemplate(
  val id: Long = 0L,
  val workProfileId: Long,
  val name: String,
  val startMinutesFromMidnight: Int,
  val durationMinutes: Int,
  val breakMinutes: Int = 0,
  val graceLateMinutes: Int = 0,
  val halfDayThresholdMinutes: Int = 240,
  val overtimeEnabled: Boolean = false,
  val overtimeThresholdMinutes: Int = 30,
  val overtimeMultiplierBps: Int = 10_000,
  val isDefault: Boolean = false,
  val isArchived: Boolean = false,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long
)

/**
 * Effective-dated policy snapshot for a Work Profile.
 * All rates, ceilings, wage basis, canteen charges, and deductions are configurable per employer.
 */
data class PolicyVersion(
  val id: Long = 0L,
  val workProfileId: Long,
  val versionNumber: Int,
  val effectiveFrom: LocalDate,
  val effectiveTo: LocalDate? = null,
  val changeReason: String? = null,
  val payCycleStartDay: Int = 1,
  val payDateDay: Int = 1,
  val cycleLabelRule: CycleLabelRule = CycleLabelRule.END_DATE_MONTH,
  val salaryBasis: SalaryBasis = SalaryBasis.MONTHLY_FIXED,
  val basicPaise: Long = 0L,
  val daPaise: Long = 0L,
  val hraPaise: Long = 0L,
  val specialAllowancePaise: Long = 0L,
  val otherFixedAllowancesJson: String = "[]",
  val prorationMode: ProrationMode = ProrationMode.CYCLE_CALENDAR_DAYS,
  val defaultShiftTemplateId: Long? = null,
  val weeklyOffDaysMask: Int = 0,
  val alternateSaturdayRule: AlternateSaturdayRule = AlternateSaturdayRule.NONE,
  val defaultOvertimeThresholdMinutes: Int = 30,
  val defaultOvertimeMultiplierBps: Int = 10_000,
  val leaveQuotasJson: String = "{}",
  val compOffEnabled: Boolean = false,
  val compOffExpiryDays: Int? = null,
  val canteenChargeMode: CanteenChargeMode = CanteenChargeMode.NONE,
  val canteenRatePaise: Long = 0L,
  val professionalTaxPaise: Long = 0L,
  val customDeductionsJson: String = "[]",
  val epfEnabled: Boolean = false,
  val epfWageBasis: EpfWageBasis = EpfWageBasis.BASIC_ONLY,
  val epfCustomWagePaise: Long? = null,
  val epfCustomComponentKeysJson: String? = null,
  val epfWageCeilingPaise: Long? = null,
  val capAppliesToEmployee: Boolean = false,
  val capAppliesToEmployerEpf: Boolean = false,
  val capAppliesToEmployerEps: Boolean = false,
  val employeeEpfRateBps: Int = 0,
  val employerEpfRateBps: Int = 0,
  val employerEpsRateBps: Int = 0,
  val epsMonthlyCapPaise: Long? = null,
  val vpfMode: VpfMode = VpfMode.NONE,
  val vpfValue: Long = 0L,
  val epfRoundingMode: EpfRoundingMode = EpfRoundingMode.NEAREST_RUPEE,
  val createdAtEpochMs: Long
)

data class AttendanceRecord(
  val id: Long = 0L,
  val workProfileId: Long,
  val shiftTemplateId: Long? = null,
  val policyVersionId: Long,
  val workDate: LocalDate,
  val sessionSequence: Int = 1,
  val profileTimeZoneId: String,
  val status: AttendanceStatus,
  val clockInEpochMs: Long? = null,
  val clockInOffsetSeconds: Int? = null,
  val clockOutEpochMs: Long? = null,
  val clockOutOffsetSeconds: Int? = null,
  val workedMinutes: Int? = null,
  val overtimeMinutes: Int = 0,
  val overtimeOverridden: Boolean = false,
  val isLate: Boolean = false,
  val canteenUsedCount: Int = 0,
  val isCorrected: Boolean = false,
  val notes: String? = null,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long
)

data class LeaveRecord(
  val id: Long = 0L,
  val workProfileId: Long,
  val date: LocalDate,
  val leaveType: LeaveType,
  val customTypeName: String? = null,
  val dayFraction: DayFraction = DayFraction.FULL,
  val linkedAttendanceId: Long? = null,
  val expiresOn: LocalDate? = null,
  val reason: String? = null,
  val createdAtEpochMs: Long
)

data class SalaryRecord(
  val id: Long = 0L,
  val workProfileId: Long,
  val cycleStartDate: LocalDate,
  val cycleEndDate: LocalDate,
  val cycleDisplayLabel: String,
  val cycleYearMonth: String,
  val policyVersionIdsUsedJson: String = "[]",
  val payableDaysX100: Int = 0,
  val lopDaysX100: Int = 0,
  val grossEarnedPaise: Long = 0L,
  val overtimePayPaise: Long = 0L,
  val bonusOrArrearsPaise: Long = 0L,
  val estimatedEpfEmployeePaise: Long = 0L,
  val canteenDeductionPaise: Long = 0L,
  val otherDeductionsPaise: Long = 0L,
  val estimatedNetPaise: Long = 0L,
  val status: SalaryStatus = SalaryStatus.DRAFT_ESTIMATE,
  val actualCreditedPaise: Long? = null,
  val creditedDate: LocalDate? = null,
  val breakdownSnapshotJson: String = "{}",
  val finalizedAtEpochMs: Long? = null,
  val notes: String? = null,
  val updatedAtEpochMs: Long
)

data class EpfRecord(
  val id: Long = 0L,
  val workProfileId: Long,
  val linkedSalaryRecordId: Long? = null,
  val periodStartDate: LocalDate,
  val periodEndDate: LocalDate,
  val wageMonthLabel: String,
  val estimatedEpfWagesPaise: Long = 0L,
  val estimatedEmployeePaise: Long = 0L,
  val estimatedEmployerEpfPaise: Long = 0L,
  val estimatedEmployerEpsPaise: Long = 0L,
  val estimatedVpfPaise: Long = 0L,
  val assumptionsSnapshotJson: String = "{}",
  val deductedEmployeePaise: Long? = null,
  val deductedVpfPaise: Long? = null,
  val payslipEmployerEpfPaise: Long? = null,
  val payslipEmployerEpsPaise: Long? = null,
  val passbookStatus: EpfPassbookStatus = EpfPassbookStatus.NOT_VERIFIED,
  val verifiedEmployeePaise: Long? = null,
  val verifiedEmployerEpfPaise: Long? = null,
  val verifiedEmployerEpsPaise: Long? = null,
  val verifiedVpfPaise: Long? = null,
  val passbookCreditDate: LocalDate? = null,
  val passbookCheckedAtEpochMs: Long? = null,
  val verificationNotes: String? = null,
  val updatedAtEpochMs: Long
)

data class AuditLogEntry(
  val id: Long = 0L,
  val workProfileId: Long,
  val entityType: AuditEntityType,
  val entityId: Long,
  val action: AuditAction,
  val fieldChangesJson: String,
  val reason: String,
  val createdAtEpochMs: Long
)

/**
 * Audit record for app-wide shared lookup entities (such as Kit Locations, Commute Places,
 * and Travel Modes) that are not owned by a single employer Work Profile.
 */
data class GlobalAuditLogEntry(
  val id: Long = 0L,
  val entityType: AuditEntityType,
  val entityId: Long,
  val action: AuditAction,
  val fieldChangesJson: String,
  val reason: String,
  val createdAtEpochMs: Long
)

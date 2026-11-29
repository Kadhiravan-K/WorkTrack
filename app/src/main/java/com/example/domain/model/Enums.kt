package com.example.domain.model

enum class SalaryBasis {
  MONTHLY_FIXED,
  DAILY_RATE,
  HOURLY_RATE
}

enum class ProrationMode {
  CYCLE_CALENDAR_DAYS,
  FIXED_30_DAYS,
  WORKING_DAYS
}

enum class CycleLabelRule {
  END_DATE_MONTH,
  START_DATE_MONTH,
  PAY_DATE_MONTH
}

enum class AlternateSaturdayRule {
  NONE,
  SECOND_AND_FOURTH_OFF,
  FIRST_AND_THIRD_OFF,
  ALL_SATURDAYS_OFF
}

enum class CanteenChargeMode {
  NONE,
  MONTHLY_FIXED,
  PER_PRESENT_DAY,
  MANUAL_DAILY_COUNT
}

enum class EpfWageBasis {
  BASIC_ONLY,
  BASIC_PLUS_DA,
  GROSS_EXCLUDING_HRA,
  CUSTOM_FIXED_WAGE,
  CUSTOM_COMPONENTS
}

enum class VpfMode {
  NONE,
  FIXED_AMOUNT,
  PERCENT_OF_WAGE_BASIS
}

enum class EpfRoundingMode {
  NEAREST_RUPEE,
  FLOOR_RUPEE,
  CEIL_RUPEE,
  EXACT_PAISE
}

enum class AttendanceStatus {
  OPEN,
  PRESENT,
  HALF_DAY,
  ABSENT,
  WEEKLY_OFF,
  HOLIDAY,
  ON_LEAVE,
  WORK_ON_OFF_DAY
}

enum class LeaveType {
  CASUAL,
  SICK,
  EARNED,
  COMP_OFF_EARNED,
  COMP_OFF_USED,
  UNPAID_LOP,
  PUBLIC_HOLIDAY,
  CUSTOM
}

enum class DayFraction {
  FULL,
  FIRST_HALF,
  SECOND_HALF
}

enum class SalaryStatus {
  DRAFT_ESTIMATE,
  FINALIZED,
  RECONCILED
}

enum class EpfPassbookStatus {
  NOT_VERIFIED,
  VERIFIED_MATCH,
  VERIFIED_MISMATCH,
  MISSING_IN_PASSBOOK
}

enum class AuditEntityType {
  WORK_PROFILE,
  SHIFT_TEMPLATE,
  POLICY_VERSION,
  ATTENDANCE,
  LEAVE,
  SALARY,
  EPF,
  KIT_LOCATION,
  KIT_ITEM,
  COMMUTE_PLACE,
  COMMUTE_MODE,
  DAILY_COMMUTE
}

enum class AuditAction {
  CREATE,
  UPDATE,
  CORRECT,
  BACKDATE_POLICY_APPLY,
  UNLOCK_SNAPSHOT,
  FINALIZE,
  RECONCILE,
  VERIFY_PASSBOOK,
  ARCHIVE,
  RESTORE
}

enum class ThemeMode {
  SYSTEM,
  LIGHT,
  DARK
}

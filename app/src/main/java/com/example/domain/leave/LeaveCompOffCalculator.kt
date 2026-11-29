package com.example.domain.leave

import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.DayFraction
import com.example.domain.model.LeaveRecord
import com.example.domain.model.LeaveType
import com.example.domain.model.PolicyJsonCodec
import com.example.domain.model.PolicyVersion
import com.example.domain.policy.PolicyValidator
import java.time.LocalDate

data class LeaveQuotaBalance(
  val leaveType: LeaveType,
  val quotaHalfUnits: Int,
  val usedHalfUnits: Int
) {
  val remainingHalfUnits: Int get() = quotaHalfUnits - usedHalfUnits
  val isOverQuota: Boolean get() = usedHalfUnits > quotaHalfUnits
  val overQuotaHalfUnits: Int get() = (usedHalfUnits - quotaHalfUnits).coerceAtLeast(0)

  val quotaDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(quotaHalfUnits)
  val usedDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(usedHalfUnits)
  val remainingDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(remainingHalfUnits)
  val overQuotaDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(overQuotaHalfUnits)
}

data class AnnualLeaveQuotaSummary(
  val year: Int,
  val referenceDate: LocalDate,
  val sourcePolicyId: Long?,
  val sourcePolicyVersionNumber: Int?,
  val casual: LeaveQuotaBalance,
  val sick: LeaveQuotaBalance,
  val earned: LeaveQuotaBalance,
  val unpaidLopHalfUnits: Int,
  val publicHolidayHalfUnits: Int,
  val customLeaveHalfUnits: Int
) {
  val unpaidLopDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(unpaidLopHalfUnits)
  val publicHolidayDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(publicHolidayHalfUnits)
  val customLeaveDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(customLeaveHalfUnits)
}

data class LeaveQuotaWarning(
  val leaveType: LeaveType,
  val year: Int,
  val quotaHalfUnits: Int,
  val projectedUsedHalfUnits: Int,
  val sourcePolicyVersionNumber: Int?
) {
  val overQuotaHalfUnits: Int get() = (projectedUsedHalfUnits - quotaHalfUnits).coerceAtLeast(0)
  val quotaDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(quotaHalfUnits)
  val projectedUsedDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(projectedUsedHalfUnits)
  val overQuotaDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(overQuotaHalfUnits)
}

data class CompOffCreditStatus(
  val creditRecordId: Long,
  val earnedDate: LocalDate,
  val expiresOn: LocalDate?,
  val linkedAttendanceId: Long?,
  val earnedHalfUnits: Int,
  val consumedHalfUnits: Int,
  val remainingHalfUnits: Int,
  val isExpiredAsOfDate: Boolean,
  val isFutureAsOfDate: Boolean
) {
  val earnedDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(earnedHalfUnits)
  val consumedDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(consumedHalfUnits)
  val remainingDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(remainingHalfUnits)
}

data class CompOffConsumptionAllocation(
  val usageRecordId: Long,
  val usageDate: LocalDate,
  val creditRecordId: Long,
  val allocatedHalfUnits: Int
) {
  val allocatedDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(allocatedHalfUnits)
}

data class CompOffInsufficientUsage(
  val usageRecordId: Long,
  val usageDate: LocalDate,
  val requestedHalfUnits: Int,
  val availableHalfUnits: Int,
  val shortfallHalfUnits: Int
) {
  val requestedDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(requestedHalfUnits)
  val availableDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(availableHalfUnits)
  val shortfallDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(shortfallHalfUnits)
}

data class CompOffLedgerSummary(
  val asOfDate: LocalDate,
  val totalEarnedHalfUnits: Int,
  val totalUsedHalfUnits: Int,
  val totalExpiredHalfUnits: Int,
  val availableHalfUnits: Int,
  val futureEarnedHalfUnits: Int,
  val creditStatuses: List<CompOffCreditStatus>,
  val allocations: List<CompOffConsumptionAllocation>,
  val insufficientUsages: List<CompOffInsufficientUsage>,
  val nextExpiringDate: LocalDate?,
  val expiringSoonHalfUnits: Int
) {
  val isTimelineValid: Boolean get() = insufficientUsages.isEmpty()

  val totalEarnedDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(totalEarnedHalfUnits)
  val totalUsedDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(totalUsedHalfUnits)
  val totalExpiredDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(totalExpiredHalfUnits)
  val availableDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(availableHalfUnits)
  val futureEarnedDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(futureEarnedHalfUnits)
  val expiringSoonDays: Double get() = LeaveCompOffCalculator.halfUnitsToDays(expiringSoonHalfUnits)
}

sealed class CompOffTimelineValidation {
  data class Valid(val summary: CompOffLedgerSummary) : CompOffTimelineValidation()

  data class InsufficientBalance(
    val firstShortfall: CompOffInsufficientUsage,
    val allShortfalls: List<CompOffInsufficientUsage>,
    val summary: CompOffLedgerSummary
  ) : CompOffTimelineValidation()
}

sealed class LeaveConflictResult {
  data object Clear : LeaveConflictResult()

  data class InvalidCustomTypeName(val message: String) : LeaveConflictResult()

  data class InvalidExpiryDate(val message: String) : LeaveConflictResult()

  data class DuplicateLinkedAttendanceCredit(
    val linkedAttendanceId: Long,
    val existingLeaveId: Long
  ) : LeaveConflictResult()

  data class OverlappingSameDayLeave(
    val date: LocalDate,
    val conflictingLeaveIds: List<Long>,
    val message: String
  ) : LeaveConflictResult()

  data class ConflictsWithAttendanceSession(
    val date: LocalDate,
    val conflictingAttendanceIds: List<Long>,
    val message: String
  ) : LeaveConflictResult()
}

/**
 * Pure Kotlin leave and comp-off calculator using exact integer half-day units internally
 * (FULL = 2, FIRST_HALF / SECOND_HALF = 1) to eliminate floating-point drift.
 */
object LeaveCompOffCalculator {

  const val HALF_UNITS_PER_DAY: Int = 2
  const val DEFAULT_EXPIRING_SOON_WINDOW_DAYS: Long = 14L

  private val WORKED_OR_OPEN_ATTENDANCE_STATUSES = setOf(
    AttendanceStatus.OPEN,
    AttendanceStatus.PRESENT,
    AttendanceStatus.HALF_DAY,
    AttendanceStatus.WORK_ON_OFF_DAY
  )

  fun halfUnitsOf(dayFraction: DayFraction): Int = when (dayFraction) {
    DayFraction.FULL -> 2
    DayFraction.FIRST_HALF, DayFraction.SECOND_HALF -> 1
  }

  fun halfUnitsToDays(halfUnits: Int): Double = halfUnits / 2.0

  fun formatHalfUnits(halfUnits: Int): String {
    val sign = if (halfUnits < 0) "-" else ""
    val absUnits = kotlin.math.abs(halfUnits)
    val whole = absUnits / 2
    val hasHalf = (absUnits % 2) == 1
    return if (hasHalf) "$sign$whole.5" else "$sign$whole"
  }

  fun isTimeOffLeaveType(type: LeaveType): Boolean = type != LeaveType.COMP_OFF_EARNED

  fun isQuotaTrackedLeaveType(type: LeaveType): Boolean =
    type == LeaveType.CASUAL || type == LeaveType.SICK || type == LeaveType.EARNED

  /**
   * Computes default comp-off expiry date for [earnedDate] under [policy].
   * Returns null when [PolicyVersion.compOffExpiryDays] is null or non-positive (no expiry).
   */
  fun defaultCompOffExpiryDate(earnedDate: LocalDate, policy: PolicyVersion): LocalDate? {
    val expiryDays = policy.compOffExpiryDays ?: return null
    if (expiryDays <= 0) return null
    return earnedDate.plusDays(expiryDays.toLong())
  }

  /**
   * Resolves which effective-dated [PolicyVersion] supplies annual leave quotas for calendar [year].
   * Uses [profileToday] when [year] is the current year, or Dec 31 for other years.
   * If no policy covers that reference date (e.g., partial-year employment), falls back to the
   * latest policy overlapping calendar [year].
   */
  fun resolveQuotaPolicyForYear(
    policies: List<PolicyVersion>,
    year: Int,
    profileToday: LocalDate
  ): Pair<LocalDate, PolicyVersion?> {
    val yearStart = LocalDate.of(year, 1, 1)
    val yearEnd = LocalDate.of(year, 12, 31)
    val referenceDate = if (profileToday.year == year) profileToday else yearEnd

    val direct = PolicyValidator.resolveForDate(policies, referenceDate)
    if (direct != null) {
      return referenceDate to direct
    }

    val latestInYear = policies
      .filter { policy ->
        PolicyValidator.rangesOverlap(
          startA = yearStart,
          endA = yearEnd,
          startB = policy.effectiveFrom,
          endB = policy.effectiveTo
        )
      }
      .maxWithOrNull(compareBy<PolicyVersion>({ it.effectiveFrom }, { it.versionNumber }, { it.id }))

    return referenceDate to latestInYear
  }

  /**
   * Computes calendar-year quota balances (Jan 1 – Dec 31) for CASUAL, SICK, and EARNED leaves
   * plus annual usage totals for UNPAID_LOP, PUBLIC_HOLIDAY, and CUSTOM leaves.
   */
  fun computeAnnualQuotaSummary(
    records: List<LeaveRecord>,
    policies: List<PolicyVersion>,
    year: Int,
    profileToday: LocalDate
  ): AnnualLeaveQuotaSummary {
    val (referenceDate, sourcePolicy) = resolveQuotaPolicyForYear(policies, year, profileToday)
    val quotas = sourcePolicy?.let { PolicyJsonCodec.decodeLeaveQuotas(it.leaveQuotasJson) }

    val yearRecords = records.filter { it.date.year == year }
    fun sumUnits(type: LeaveType): Int =
      yearRecords.filter { it.leaveType == type }.sumOf { halfUnitsOf(it.dayFraction) }

    return AnnualLeaveQuotaSummary(
      year = year,
      referenceDate = referenceDate,
      sourcePolicyId = sourcePolicy?.id,
      sourcePolicyVersionNumber = sourcePolicy?.versionNumber,
      casual = LeaveQuotaBalance(
        leaveType = LeaveType.CASUAL,
        quotaHalfUnits = (quotas?.casualDays ?: 0).coerceAtLeast(0) * HALF_UNITS_PER_DAY,
        usedHalfUnits = sumUnits(LeaveType.CASUAL)
      ),
      sick = LeaveQuotaBalance(
        leaveType = LeaveType.SICK,
        quotaHalfUnits = (quotas?.sickDays ?: 0).coerceAtLeast(0) * HALF_UNITS_PER_DAY,
        usedHalfUnits = sumUnits(LeaveType.SICK)
      ),
      earned = LeaveQuotaBalance(
        leaveType = LeaveType.EARNED,
        quotaHalfUnits = (quotas?.earnedDays ?: 0).coerceAtLeast(0) * HALF_UNITS_PER_DAY,
        usedHalfUnits = sumUnits(LeaveType.EARNED)
      ),
      unpaidLopHalfUnits = sumUnits(LeaveType.UNPAID_LOP),
      publicHolidayHalfUnits = sumUnits(LeaveType.PUBLIC_HOLIDAY),
      customLeaveHalfUnits = sumUnits(LeaveType.CUSTOM)
    )
  }

  /**
   * Returns a non-blocking warning if saving [candidate] causes annual usage for CASUAL, SICK,
   * or EARNED leave to exceed the configured calendar-year quota.
   */
  fun evaluateQuotaWarning(
    existingRecords: List<LeaveRecord>,
    policies: List<PolicyVersion>,
    candidate: LeaveRecord,
    profileToday: LocalDate
  ): LeaveQuotaWarning? {
    if (!isQuotaTrackedLeaveType(candidate.leaveType)) return null
    val projected = existingRecords.filter { it.id == 0L || it.id != candidate.id } + candidate
    val summary = computeAnnualQuotaSummary(
      records = projected,
      policies = policies,
      year = candidate.date.year,
      profileToday = profileToday
    )
    val balance = when (candidate.leaveType) {
      LeaveType.CASUAL -> summary.casual
      LeaveType.SICK -> summary.sick
      LeaveType.EARNED -> summary.earned
      else -> return null
    }
    if (!balance.isOverQuota) return null
    return LeaveQuotaWarning(
      leaveType = candidate.leaveType,
      year = candidate.date.year,
      quotaHalfUnits = balance.quotaHalfUnits,
      projectedUsedHalfUnits = balance.usedHalfUnits,
      sourcePolicyVersionNumber = summary.sourcePolicyVersionNumber
    )
  }

  /**
   * Evaluates the profile's comp-off ledger using strict FIFO allocation:
   * - Usages are processed chronologically by (date, createdAtEpochMs, id).
   * - For each usage on date D, only credits with earnedDate <= D and
   *   (expiresOn == null || expiresOn >= D) are eligible.
   * - Eligible credits are consumed in earliest-expiry-first order (null expiry last),
   *   breaking ties deterministically by (earnedDate, createdAtEpochMs, id).
   */
  fun evaluateCompOffLedger(
    records: List<LeaveRecord>,
    asOfDate: LocalDate,
    expiringSoonWindowDays: Long = DEFAULT_EXPIRING_SOON_WINDOW_DAYS
  ): CompOffLedgerSummary {
    val credits = records
      .filter { it.leaveType == LeaveType.COMP_OFF_EARNED }
      .sortedWith(
        compareBy<LeaveRecord>(
          { it.expiresOn == null },
          { it.expiresOn ?: LocalDate.MAX },
          { it.date },
          { it.createdAtEpochMs },
          { it.id }
        )
      )

    val usages = records
      .filter { it.leaveType == LeaveType.COMP_OFF_USED }
      .sortedWith(
        compareBy<LeaveRecord>(
          { it.date },
          { it.createdAtEpochMs },
          { it.id }
        )
      )

    val initialUnits = IntArray(credits.size) { idx -> halfUnitsOf(credits[idx].dayFraction) }
    val remainingUnits = initialUnits.copyOf()
    val allocations = mutableListOf<CompOffConsumptionAllocation>()
    val insufficientUsages = mutableListOf<CompOffInsufficientUsage>()

    for (usage in usages) {
      val requested = halfUnitsOf(usage.dayFraction)
      var remainingToAllocate = requested
      var allocatedForUsage = 0

      for (i in credits.indices) {
        if (remainingToAllocate == 0) break
        val avail = remainingUnits[i]
        if (avail <= 0) continue

        val credit = credits[i]
        val earnedOnOrBeforeUsage = !credit.date.isAfter(usage.date)
        val notExpiredOnUsage = credit.expiresOn == null || !credit.expiresOn.isBefore(usage.date)
        if (!earnedOnOrBeforeUsage || !notExpiredOnUsage) continue

        val take = minOf(remainingToAllocate, avail)
        remainingUnits[i] -= take
        remainingToAllocate -= take
        allocatedForUsage += take
        allocations.add(
          CompOffConsumptionAllocation(
            usageRecordId = usage.id,
            usageDate = usage.date,
            creditRecordId = credit.id,
            allocatedHalfUnits = take
          )
        )
      }

      if (remainingToAllocate > 0) {
        insufficientUsages.add(
          CompOffInsufficientUsage(
            usageRecordId = usage.id,
            usageDate = usage.date,
            requestedHalfUnits = requested,
            availableHalfUnits = allocatedForUsage,
            shortfallHalfUnits = remainingToAllocate
          )
        )
      }
    }

    val creditStatuses = credits.mapIndexed { i, credit ->
      val earned = initialUnits[i]
      val remaining = remainingUnits[i]
      val consumed = earned - remaining
      val isFuture = credit.date.isAfter(asOfDate)
      val isExpired = !isFuture && credit.expiresOn != null && credit.expiresOn.isBefore(asOfDate)
      CompOffCreditStatus(
        creditRecordId = credit.id,
        earnedDate = credit.date,
        expiresOn = credit.expiresOn,
        linkedAttendanceId = credit.linkedAttendanceId,
        earnedHalfUnits = earned,
        consumedHalfUnits = consumed,
        remainingHalfUnits = remaining,
        isExpiredAsOfDate = isExpired,
        isFutureAsOfDate = isFuture
      )
    }

    val totalEarned = creditStatuses.filter { !it.isFutureAsOfDate }.sumOf { it.earnedHalfUnits }
    val futureEarned = creditStatuses.filter { it.isFutureAsOfDate }.sumOf { it.earnedHalfUnits }
    val totalUsed = allocations.sumOf { it.allocatedHalfUnits }
    val totalExpired = creditStatuses.filter { it.isExpiredAsOfDate }.sumOf { it.remainingHalfUnits }
    val activeAvailableCredits = creditStatuses.filter {
      !it.isFutureAsOfDate && !it.isExpiredAsOfDate && it.remainingHalfUnits > 0
    }
    val available = activeAvailableCredits.sumOf { it.remainingHalfUnits }

    val soonCutoff = asOfDate.plusDays(expiringSoonWindowDays.coerceAtLeast(0L))
    val expiringSoon = activeAvailableCredits
      .filter { it.expiresOn != null && !it.expiresOn.isAfter(soonCutoff) }
      .sumOf { it.remainingHalfUnits }
    val nextExpiringDate = activeAvailableCredits
      .mapNotNull { it.expiresOn }
      .minOrNull()

    return CompOffLedgerSummary(
      asOfDate = asOfDate,
      totalEarnedHalfUnits = totalEarned,
      totalUsedHalfUnits = totalUsed,
      totalExpiredHalfUnits = totalExpired,
      availableHalfUnits = available,
      futureEarnedHalfUnits = futureEarned,
      creditStatuses = creditStatuses,
      allocations = allocations,
      insufficientUsages = insufficientUsages,
      nextExpiringDate = nextExpiringDate,
      expiringSoonHalfUnits = expiringSoon
    )
  }

  /**
   * Validates that EVERY COMP_OFF_USED entry in [projectedRecords] has sufficient unexpired
   * COMP_OFF_EARNED balance as of its own usage date under FIFO rules.
   */
  fun validateCompOffTimeline(
    projectedRecords: List<LeaveRecord>,
    asOfDate: LocalDate
  ): CompOffTimelineValidation {
    val summary = evaluateCompOffLedger(projectedRecords, asOfDate)
    val first = summary.insufficientUsages.firstOrNull()
    return if (first == null) {
      CompOffTimelineValidation.Valid(summary)
    } else {
      CompOffTimelineValidation.InsufficientBalance(
        firstShortfall = first,
        allShortfalls = summary.insufficientUsages,
        summary = summary
      )
    }
  }

  /**
   * Validates day-level rules for saving [candidate] against same-day leaves and attendance
   * sessions in the same Work Profile.
   */
  fun validateDayConflicts(
    candidate: LeaveRecord,
    sameDayLeaves: List<LeaveRecord>,
    sameDayAttendance: List<AttendanceRecord>,
    allProfileCompOffEarned: List<LeaveRecord> = sameDayLeaves
  ): LeaveConflictResult {
    if (candidate.leaveType == LeaveType.CUSTOM && candidate.customTypeName.isNullOrBlank()) {
      return LeaveConflictResult.InvalidCustomTypeName(
        "Custom leave requires a non-blank label."
      )
    }

    if (candidate.leaveType == LeaveType.COMP_OFF_EARNED) {
      val expiry = candidate.expiresOn
      if (expiry != null && expiry.isBefore(candidate.date)) {
        return LeaveConflictResult.InvalidExpiryDate(
          "Comp-off expiry date ($expiry) cannot be earlier than earned date (${candidate.date})."
        )
      }
      val linkedId = candidate.linkedAttendanceId
      if (linkedId != null) {
        val duplicate = allProfileCompOffEarned.firstOrNull { existing ->
          existing.leaveType == LeaveType.COMP_OFF_EARNED &&
            existing.linkedAttendanceId == linkedId &&
            (candidate.id == 0L || existing.id != candidate.id)
        }
        if (duplicate != null) {
          return LeaveConflictResult.DuplicateLinkedAttendanceCredit(
            linkedAttendanceId = linkedId,
            existingLeaveId = duplicate.id
          )
        }
      }
      // COMP_OFF_EARNED is a credit entry and coexists with WORK_ON_OFF_DAY attendance and leaves.
      return LeaveConflictResult.Clear
    }

    val otherTimeOffLeaves = sameDayLeaves.filter { existing ->
      existing.date == candidate.date &&
        isTimeOffLeaveType(existing.leaveType) &&
        (candidate.id == 0L || existing.id != candidate.id)
    }

    val conflictingLeaves = otherTimeOffLeaves.filter { existing ->
      fractionsOverlap(candidate.dayFraction, existing.dayFraction)
    }
    if (conflictingLeaves.isNotEmpty()) {
      return LeaveConflictResult.OverlappingSameDayLeave(
        date = candidate.date,
        conflictingLeaveIds = conflictingLeaves.map { it.id },
        message = "Leave (${candidate.dayFraction.name}) conflicts with an existing leave on ${candidate.date}."
      )
    }

    val workedOrOpenAttendance = sameDayAttendance.filter { session ->
      session.workDate == candidate.date && session.status in WORKED_OR_OPEN_ATTENDANCE_STATUSES
    }
    if (workedOrOpenAttendance.isNotEmpty()) {
      val totalTimeOffHalfUnits = otherTimeOffLeaves.sumOf { halfUnitsOf(it.dayFraction) } +
        halfUnitsOf(candidate.dayFraction)
      if (candidate.dayFraction == DayFraction.FULL || totalTimeOffHalfUnits >= HALF_UNITS_PER_DAY) {
        return LeaveConflictResult.ConflictsWithAttendanceSession(
          date = candidate.date,
          conflictingAttendanceIds = workedOrOpenAttendance.map { it.id },
          message = "Full-day time off on ${candidate.date} conflicts with an existing attendance session."
        )
      }
    }

    return LeaveConflictResult.Clear
  }

  fun fractionsOverlap(a: DayFraction, b: DayFraction): Boolean = when {
    a == DayFraction.FULL || b == DayFraction.FULL -> true
    else -> a == b
  }
}

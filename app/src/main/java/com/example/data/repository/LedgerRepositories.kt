package com.example.data.repository

import androidx.room.withTransaction
import com.example.core.time.DateTimeUtils
import com.example.data.local.db.WorkTrackDatabase
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.EpfPassbookStatus
import com.example.domain.model.EpfRecord
import com.example.domain.model.SalaryRecord
import com.example.domain.model.SalaryStatus
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SalaryRepository(
  private val database: WorkTrackDatabase
) {
  private val salaryDao = database.salaryDao()

  fun observeSalaryRecords(workProfileId: Long): Flow<List<SalaryRecord>> =
    salaryDao.observeSalaryRecordsForProfile(workProfileId).map { list ->
      list.map { it.toDomain() }
    }

  suspend fun getByCycleDates(
    workProfileId: Long,
    cycleStartDate: LocalDate,
    cycleEndDate: LocalDate
  ): SalaryRecord? =
    salaryDao.getByCycleDates(
      workProfileId = workProfileId,
      cycleStartDate = DateTimeUtils.formatIsoDate(cycleStartDate),
      cycleEndDate = DateTimeUtils.formatIsoDate(cycleEndDate)
    )?.toDomain()

  /**
   * Saves a draft salary cycle keyed by (workProfileId, cycleStartDate, cycleEndDate).
   * Prevents overlapping cycle date ranges and refuses silent modification of finalized/reconciled snapshots.
   */
  suspend fun upsertDraftCycle(record: SalaryRecord): Result<Long> {
    if (record.cycleEndDate.isBefore(record.cycleStartDate)) {
      return Result.failure(IllegalArgumentException("cycleEndDate cannot be before cycleStartDate."))
    }
    return database.withTransaction {
      val startIso = DateTimeUtils.formatIsoDate(record.cycleStartDate)
      val endIso = DateTimeUtils.formatIsoDate(record.cycleEndDate)
      val existing = salaryDao.getByCycleDates(record.workProfileId, startIso, endIso)
      if (existing != null) {
        val existingStatus = SalaryStatus.valueOf(existing.status)
        if (existingStatus != SalaryStatus.DRAFT_ESTIMATE) {
          return@withTransaction Result.failure(
            IllegalStateException(
              "Finalized or reconciled salary snapshot ($startIso to $endIso) cannot be silently modified."
            )
          )
        }
        salaryDao.update(record.copy(id = existing.id).toEntity())
        return@withTransaction Result.success(existing.id)
      }

      val overlapping = salaryDao.getOverlappingCycles(
        workProfileId = record.workProfileId,
        cycleStartDate = startIso,
        cycleEndDate = endIso
      )
      if (overlapping.isNotEmpty()) {
        return@withTransaction Result.failure(
          IllegalStateException("Salary cycle dates overlap an existing cycle for this Work Profile.")
        )
      }

      val id = salaryDao.insert(record.toEntity())
      Result.success(id)
    }
  }
}

class EpfRepository(
  private val database: WorkTrackDatabase
) {
  private val epfDao = database.epfDao()

  fun observeEpfRecords(workProfileId: Long): Flow<List<EpfRecord>> =
    epfDao.observeEpfRecordsForProfile(workProfileId).map { list -> list.map { it.toDomain() } }

  suspend fun getByPeriod(
    workProfileId: Long,
    periodStartDate: LocalDate,
    periodEndDate: LocalDate
  ): EpfRecord? =
    epfDao.getByPeriod(
      workProfileId = workProfileId,
      periodStartDate = DateTimeUtils.formatIsoDate(periodStartDate),
      periodEndDate = DateTimeUtils.formatIsoDate(periodEndDate)
    )?.toDomain()

  /**
   * Saves calculated EPF estimates. Passbook verification status is always preserved and
   * never auto-marked as verified during estimate generation.
   */
  suspend fun upsertEstimate(record: EpfRecord): Long {
    require(record.passbookStatus == EpfPassbookStatus.NOT_VERIFIED || record.passbookCheckedAtEpochMs != null) {
      "EPF passbook verification status requires an explicit user passbook check."
    }
    return database.withTransaction {
      val existing = epfDao.getByPeriod(
        workProfileId = record.workProfileId,
        periodStartDate = DateTimeUtils.formatIsoDate(record.periodStartDate),
        periodEndDate = DateTimeUtils.formatIsoDate(record.periodEndDate)
      )
      if (existing == null) {
        epfDao.insert(record.copy(passbookStatus = EpfPassbookStatus.NOT_VERIFIED).toEntity())
      } else {
        val merged = existing.toDomain().copy(
          linkedSalaryRecordId = record.linkedSalaryRecordId,
          wageMonthLabel = record.wageMonthLabel,
          estimatedEpfWagesPaise = record.estimatedEpfWagesPaise,
          estimatedEmployeePaise = record.estimatedEmployeePaise,
          estimatedEmployerEpfPaise = record.estimatedEmployerEpfPaise,
          estimatedEmployerEpsPaise = record.estimatedEmployerEpsPaise,
          estimatedVpfPaise = record.estimatedVpfPaise,
          assumptionsSnapshotJson = record.assumptionsSnapshotJson,
          updatedAtEpochMs = record.updatedAtEpochMs
        )
        epfDao.update(merged.toEntity())
        existing.id
      }
    }
  }
}

class AuditRepository(
  private val database: WorkTrackDatabase
) {
  private val auditLogDao = database.auditLogDao()

  fun observeForProfile(workProfileId: Long): Flow<List<AuditLogEntry>> =
    auditLogDao.observeForProfile(workProfileId).map { list -> list.map { it.toDomain() } }

  fun observeForEntity(
    workProfileId: Long,
    entityType: com.example.domain.model.AuditEntityType,
    entityId: Long
  ): Flow<List<AuditLogEntry>> =
    auditLogDao.observeForEntity(
      workProfileId = workProfileId,
      entityType = entityType.name,
      entityId = entityId
    ).map { list -> list.map { it.toDomain() } }

  fun observeTotalAuditCount(): Flow<Int> = auditLogDao.observeTotalAuditCount()

  suspend fun append(entry: AuditLogEntry): Long {
    require(entry.reason.isNotBlank()) { "Audit log entries require a non-blank reason." }
    return auditLogDao.insert(entry.toEntity())
  }
}

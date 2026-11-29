package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Salary cycle record keyed uniquely by (workProfileId, cycleStartDate, cycleEndDate)
 * so non-calendar cycles (e.g., 26th to 25th) and partial exit cycles are modeled reliably.
 * cycleYearMonth and cycleDisplayLabel are display/grouping labels only.
 */
@Entity(
  tableName = "salary_records",
  foreignKeys = [
    ForeignKey(
      entity = WorkProfileEntity::class,
      parentColumns = ["id"],
      childColumns = ["workProfileId"],
      onDelete = ForeignKey.RESTRICT
    )
  ],
  indices = [
    Index(value = ["workProfileId", "cycleStartDate", "cycleEndDate"], unique = true),
    Index(value = ["workProfileId", "cycleYearMonth"])
  ]
)
data class SalaryRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val workProfileId: Long,
  val cycleStartDate: String,
  val cycleEndDate: String,
  val cycleDisplayLabel: String,
  val cycleYearMonth: String,
  val policyVersionIdsUsedJson: String,
  val payableDaysX100: Int,
  val lopDaysX100: Int,
  val grossEarnedPaise: Long,
  val overtimePayPaise: Long,
  val bonusOrArrearsPaise: Long,
  val estimatedEpfEmployeePaise: Long,
  val canteenDeductionPaise: Long,
  val otherDeductionsPaise: Long,
  val estimatedNetPaise: Long,
  val status: String,
  val actualCreditedPaise: Long?,
  val creditedDate: String?,
  val breakdownSnapshotJson: String,
  val finalizedAtEpochMs: Long?,
  val notes: String?,
  val updatedAtEpochMs: Long
)

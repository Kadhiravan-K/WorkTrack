package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * EPFO tracking record that keeps Estimated (calculated), Deducted (payslip), and
 * Passbook-Verified (user-recorded) amounts strictly separate.
 */
@Entity(
  tableName = "epf_records",
  foreignKeys = [
    ForeignKey(
      entity = WorkProfileEntity::class,
      parentColumns = ["id"],
      childColumns = ["workProfileId"],
      onDelete = ForeignKey.RESTRICT
    ),
    ForeignKey(
      entity = SalaryRecordEntity::class,
      parentColumns = ["id"],
      childColumns = ["linkedSalaryRecordId"],
      onDelete = ForeignKey.SET_NULL
    )
  ],
  indices = [
    Index(value = ["workProfileId", "periodStartDate", "periodEndDate"], unique = true),
    Index(value = ["linkedSalaryRecordId"])
  ]
)
data class EpfRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val workProfileId: Long,
  val linkedSalaryRecordId: Long?,
  val periodStartDate: String,
  val periodEndDate: String,
  val wageMonthLabel: String,
  val estimatedEpfWagesPaise: Long,
  val estimatedEmployeePaise: Long,
  val estimatedEmployerEpfPaise: Long,
  val estimatedEmployerEpsPaise: Long,
  val estimatedVpfPaise: Long,
  val assumptionsSnapshotJson: String,
  val deductedEmployeePaise: Long?,
  val deductedVpfPaise: Long?,
  val payslipEmployerEpfPaise: Long?,
  val payslipEmployerEpsPaise: Long?,
  val passbookStatus: String,
  val verifiedEmployeePaise: Long?,
  val verifiedEmployerEpfPaise: Long?,
  val verifiedEmployerEpsPaise: Long?,
  val verifiedVpfPaise: Long?,
  val passbookCreditDate: String?,
  val passbookCheckedAtEpochMs: Long?,
  val verificationNotes: String?,
  val updatedAtEpochMs: Long
)

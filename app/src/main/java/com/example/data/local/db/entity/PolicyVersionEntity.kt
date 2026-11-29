package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "policy_versions",
  foreignKeys = [
    ForeignKey(
      entity = WorkProfileEntity::class,
      parentColumns = ["id"],
      childColumns = ["workProfileId"],
      onDelete = ForeignKey.RESTRICT
    ),
    ForeignKey(
      entity = ShiftTemplateEntity::class,
      parentColumns = ["id"],
      childColumns = ["defaultShiftTemplateId"],
      onDelete = ForeignKey.SET_NULL
    )
  ],
  indices = [
    Index(value = ["workProfileId", "versionNumber"], unique = true),
    Index(value = ["workProfileId", "effectiveFrom"]),
    Index(value = ["defaultShiftTemplateId"])
  ]
)
data class PolicyVersionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val workProfileId: Long,
  val versionNumber: Int,
  val effectiveFrom: String,
  val effectiveTo: String?,
  val changeReason: String?,
  val payCycleStartDay: Int,
  val payDateDay: Int,
  val cycleLabelRule: String,
  val salaryBasis: String,
  val basicPaise: Long,
  val daPaise: Long,
  val hraPaise: Long,
  val specialAllowancePaise: Long,
  val otherFixedAllowancesJson: String,
  val prorationMode: String,
  val defaultShiftTemplateId: Long?,
  val weeklyOffDaysMask: Int,
  val alternateSaturdayRule: String,
  val defaultOvertimeThresholdMinutes: Int,
  val defaultOvertimeMultiplierBps: Int,
  val leaveQuotasJson: String,
  val compOffEnabled: Boolean,
  val compOffExpiryDays: Int?,
  val canteenChargeMode: String,
  val canteenRatePaise: Long,
  val professionalTaxPaise: Long,
  val customDeductionsJson: String,
  val epfEnabled: Boolean,
  val epfWageBasis: String,
  val epfCustomWagePaise: Long?,
  val epfCustomComponentKeysJson: String?,
  val epfWageCeilingPaise: Long?,
  val capAppliesToEmployee: Boolean,
  val capAppliesToEmployerEpf: Boolean,
  val capAppliesToEmployerEps: Boolean,
  val employeeEpfRateBps: Int,
  val employerEpfRateBps: Int,
  val employerEpsRateBps: Int,
  val epsMonthlyCapPaise: Long?,
  val vpfMode: String,
  val vpfValue: Long,
  val epfRoundingMode: String,
  val createdAtEpochMs: Long
)

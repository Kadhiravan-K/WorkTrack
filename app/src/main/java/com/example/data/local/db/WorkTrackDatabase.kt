package com.example.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.local.db.dao.AttendanceDao
import com.example.data.local.db.dao.AuditLogDao
import com.example.data.local.db.dao.CommuteDao
import com.example.data.local.db.dao.EpfDao
import com.example.data.local.db.dao.GlobalAuditLogDao
import com.example.data.local.db.dao.KitDao
import com.example.data.local.db.dao.LeaveDao
import com.example.data.local.db.dao.PolicyVersionDao
import com.example.data.local.db.dao.SalaryDao
import com.example.data.local.db.dao.ShiftTemplateDao
import com.example.data.local.db.dao.WorkProfileDao
import com.example.data.local.db.entity.AttendanceRecordEntity
import com.example.data.local.db.entity.AuditLogEntryEntity
import com.example.data.local.db.entity.CommuteModeEntity
import com.example.data.local.db.entity.CommutePlaceEntity
import com.example.data.local.db.entity.DailyCommuteRecordEntity
import com.example.data.local.db.entity.EpfRecordEntity
import com.example.data.local.db.entity.GlobalAuditLogEntryEntity
import com.example.data.local.db.entity.KitItemEntity
import com.example.data.local.db.entity.KitLocationEntity
import com.example.data.local.db.entity.LeaveRecordEntity
import com.example.data.local.db.entity.PolicyVersionEntity
import com.example.data.local.db.entity.SalaryRecordEntity
import com.example.data.local.db.entity.ShiftTemplateEntity
import com.example.data.local.db.entity.WorkProfileEntity

@Database(
  entities = [
    WorkProfileEntity::class,
    ShiftTemplateEntity::class,
    PolicyVersionEntity::class,
    AttendanceRecordEntity::class,
    LeaveRecordEntity::class,
    SalaryRecordEntity::class,
    EpfRecordEntity::class,
    AuditLogEntryEntity::class,
    GlobalAuditLogEntryEntity::class,
    KitLocationEntity::class,
    KitItemEntity::class,
    CommutePlaceEntity::class,
    CommuteModeEntity::class,
    DailyCommuteRecordEntity::class
  ],
  version = 2,
  exportSchema = true
)
abstract class WorkTrackDatabase : RoomDatabase() {
  abstract fun workProfileDao(): WorkProfileDao
  abstract fun shiftTemplateDao(): ShiftTemplateDao
  abstract fun policyVersionDao(): PolicyVersionDao
  abstract fun attendanceDao(): AttendanceDao
  abstract fun leaveDao(): LeaveDao
  abstract fun salaryDao(): SalaryDao
  abstract fun epfDao(): EpfDao
  abstract fun auditLogDao(): AuditLogDao
  abstract fun globalAuditLogDao(): GlobalAuditLogDao
  abstract fun kitDao(): KitDao
  abstract fun commuteDao(): CommuteDao

  companion object {
    const val DATABASE_NAME = "worktrack_local.db"

    fun build(context: Context): WorkTrackDatabase {
      return Room.databaseBuilder(
        context.applicationContext,
        WorkTrackDatabase::class.java,
        DATABASE_NAME
      )
        .addMigrations(WorkTrackMigrations.MIGRATION_1_2)
        .addCallback(WorkTrackMigrations.SEED_DEFAULTS_CALLBACK)
        .build()
    }
  }
}

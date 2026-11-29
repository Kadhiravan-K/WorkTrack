package com.example

import android.app.Application
import com.example.core.time.ClockProvider
import com.example.core.time.SystemClockProvider
import com.example.data.local.db.WorkTrackDatabase
import com.example.data.local.prefs.UserPreferencesDataStore
import com.example.data.repository.AttendanceRepository
import com.example.data.repository.AuditRepository
import com.example.data.repository.CommuteRepository
import com.example.data.repository.EpfRepository
import com.example.data.repository.GlobalAuditRepository
import com.example.data.repository.KitRepository
import com.example.data.repository.LeaveRepository
import com.example.data.repository.SalaryRepository
import com.example.data.repository.WorkProfileRepository

/**
 * Simple manual dependency container keeping Phase 1 lightweight and easy to test
 * without introducing heavy reflection or third-party DI frameworks.
 */
class AppContainer(application: Application) {
  val clockProvider: ClockProvider = SystemClockProvider()
  val database: WorkTrackDatabase = WorkTrackDatabase.build(application)
  val userPreferences: UserPreferencesDataStore = UserPreferencesDataStore(application)

  val workProfileRepository: WorkProfileRepository = WorkProfileRepository(database)
  val attendanceRepository: AttendanceRepository = AttendanceRepository(database)
  val leaveRepository: LeaveRepository = LeaveRepository(database)
  val salaryRepository: SalaryRepository = SalaryRepository(database)
  val epfRepository: EpfRepository = EpfRepository(database)
  val auditRepository: AuditRepository = AuditRepository(database)
  val globalAuditRepository: GlobalAuditRepository = GlobalAuditRepository(database)
  val kitRepository: KitRepository = KitRepository(database)
  val commuteRepository: CommuteRepository = CommuteRepository(database)
}

class WorkTrackApp : Application() {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
  }
}

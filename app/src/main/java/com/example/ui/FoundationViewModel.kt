package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.time.ClockProvider
import com.example.data.local.prefs.UserPreferences
import com.example.data.local.prefs.UserPreferencesDataStore
import com.example.data.repository.AttendanceRepository
import com.example.data.repository.AuditRepository
import com.example.data.repository.WorkProfileRepository
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class FoundationUiState(
  val preferences: UserPreferences = UserPreferences(),
  val profileCount: Int = 0,
  val policyCount: Int = 0,
  val attendanceSessionCount: Int = 0,
  val auditEntryCount: Int = 0,
  val deviceZoneId: String = ""
)

class FoundationViewModel(
  workProfileRepository: WorkProfileRepository,
  attendanceRepository: AttendanceRepository,
  auditRepository: AuditRepository,
  private val userPreferencesDataStore: UserPreferencesDataStore,
  clockProvider: ClockProvider
) : ViewModel() {

  val uiState: StateFlow<FoundationUiState> = combine(
    userPreferencesDataStore.preferencesFlow,
    workProfileRepository.observeProfileCount(),
    workProfileRepository.observeTotalPolicyCount(),
    attendanceRepository.observeTotalSessionCount(),
    auditRepository.observeTotalAuditCount()
  ) { prefs, profiles, policies, sessions, audits ->
    FoundationUiState(
      preferences = prefs,
      profileCount = profiles,
      policyCount = policies,
      attendanceSessionCount = sessions,
      auditEntryCount = audits,
      deviceZoneId = clockProvider.deviceZoneId().id
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = FoundationUiState(deviceZoneId = clockProvider.deviceZoneId().id)
  )

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch {
      userPreferencesDataStore.setThemeMode(mode)
    }
  }

  fun setUse24HourClock(enabled: Boolean) {
    viewModelScope.launch {
      userPreferencesDataStore.setUse24HourClock(enabled)
    }
  }

  class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return FoundationViewModel(
        workProfileRepository = container.workProfileRepository,
        attendanceRepository = container.attendanceRepository,
        auditRepository = container.auditRepository,
        userPreferencesDataStore = container.userPreferences,
        clockProvider = container.clockProvider
      ) as T
    }
  }
}

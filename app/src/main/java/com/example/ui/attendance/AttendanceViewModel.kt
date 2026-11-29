package com.example.ui.attendance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.time.ClockProvider
import com.example.core.time.DateTimeUtils
import com.example.data.local.prefs.UserPreferences
import com.example.data.local.prefs.UserPreferencesDataStore
import com.example.data.repository.AttendanceCorrectionRequest
import com.example.data.repository.AttendanceRepository
import com.example.data.repository.AuditRepository
import com.example.data.repository.PastSessionRequest
import com.example.data.repository.SalaryRepository
import com.example.data.repository.WorkProfileRepository
import com.example.domain.attendance.AttendanceEvaluator
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.AuditEntityType
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.PolicyVersion
import com.example.domain.model.SalaryRecord
import com.example.domain.model.SalaryStatus
import com.example.domain.model.ShiftTemplate
import com.example.domain.model.WorkProfile
import com.example.domain.policy.PolicyValidator
import com.example.ui.profiles.ProfilesViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AttendanceUiState(
  val allProfiles: List<WorkProfile> = emptyList(),
  val selectedProfile: WorkProfile? = null,
  val displayedProfile: WorkProfile? = null,
  val isHistoryFilteredToOtherProfile: Boolean = false,
  val openSessionForSelectedProfile: AttendanceRecord? = null,
  val otherOpenProfileNames: List<String> = emptyList(),
  val activeShiftsForSelected: List<ShiftTemplate> = emptyList(),
  val activePolicyTodayForSelected: PolicyVersion? = null,
  val displayedShifts: List<ShiftTemplate> = emptyList(),
  val displayedSessions: List<AttendanceRecord> = emptyList(),
  val shiftNameById: Map<Long, String> = emptyMap(),
  val policyVersionNumberById: Map<Long, Int> = emptyMap(),
  val lockedSessionIds: Set<Long> = emptySet(),
  val inspectedAuditSession: AttendanceRecord? = null,
  val inspectedAuditEntries: List<AuditLogEntry> = emptyList(),
  val preferences: UserPreferences = UserPreferences(),
  val selectedProfileToday: LocalDate = LocalDate.now(),
  val feedbackMessage: String? = null,
  val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class AttendanceViewModel(
  private val workProfileRepository: WorkProfileRepository,
  private val attendanceRepository: AttendanceRepository,
  private val salaryRepository: SalaryRepository,
  private val auditRepository: AuditRepository,
  private val userPreferencesDataStore: UserPreferencesDataStore,
  private val clockProvider: ClockProvider
) : ViewModel() {

  private val filterProfileIdFlow = MutableStateFlow<Long?>(null)
  private val inspectedAuditSessionFlow = MutableStateFlow<AttendanceRecord?>(null)
  private val feedbackFlow = MutableStateFlow<String?>(null)
  private val errorFlow = MutableStateFlow<String?>(null)

  private val profileSelectionFlow = combine(
    workProfileRepository.observeAllProfiles(),
    userPreferencesDataStore.preferencesFlow,
    filterProfileIdFlow
  ) { allProfiles, prefs, filterId ->
    val selected = ProfilesViewModel.resolveSelectedProfile(allProfiles, prefs.activeWorkProfileId)
    val explicitFilter = filterId?.let { id -> allProfiles.firstOrNull { it.id == id } }
    val displayed = explicitFilter ?: selected
    ProfileSelectionBundle(
      allProfiles = allProfiles,
      selectedProfile = selected,
      displayedProfile = displayed,
      isFilteredToOther = explicitFilter != null && explicitFilter.id != selected?.id,
      preferences = prefs
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = ProfileSelectionBundle()
  )

  private val selectedProfileMetaFlow = profileSelectionFlow.flatMapLatest { bundle ->
    val selected = bundle.selectedProfile
    if (selected == null) {
      flowOf(SelectedProfileMeta())
    } else {
      combine(
        workProfileRepository.observeAllShiftTemplates(selected.id),
        workProfileRepository.observePolicyVersions(selected.id)
      ) { allShifts, policies ->
        val zone = DateTimeUtils.parseZoneIdOrDefault(selected.timeZoneId, clockProvider.deviceZoneId())
        val today = clockProvider.todayIn(zone)
        SelectedProfileMeta(
          activeShifts = allShifts.filter { !it.isArchived },
          activePolicyToday = PolicyValidator.resolveForDate(policies, today),
          profileToday = today
        )
      }
    }
  }

  private val displayedProfileLedgerFlow = profileSelectionFlow.flatMapLatest { bundle ->
    val displayed = bundle.displayedProfile
    if (displayed == null) {
      flowOf(DisplayedProfileLedger())
    } else {
      combine(
        attendanceRepository.observeAllForProfile(displayed.id),
        workProfileRepository.observeAllShiftTemplates(displayed.id),
        workProfileRepository.observePolicyVersions(displayed.id),
        salaryRepository.observeSalaryRecords(displayed.id)
      ) { sessions, shifts, policies, salaries ->
        DisplayedProfileLedger(
          sessions = sessions,
          shifts = shifts,
          policies = policies,
          salaries = salaries
        )
      }
    }
  }

  private val inspectedAuditFlow = inspectedAuditSessionFlow.flatMapLatest { session ->
    if (session == null) {
      flowOf(Pair<AttendanceRecord?, List<AuditLogEntry>>(null, emptyList()))
    } else {
      auditRepository.observeForEntity(
        workProfileId = session.workProfileId,
        entityType = AuditEntityType.ATTENDANCE,
        entityId = session.id
      ).combine(flowOf(session)) { entries, current ->
        Pair(current, entries)
      }
    }
  }

  private val messagesFlow = combine(feedbackFlow, errorFlow) { feedback, error ->
    feedback to error
  }

  val uiState: StateFlow<AttendanceUiState> = combine(
    profileSelectionFlow,
    attendanceRepository.observeAllOpenSessions(),
    selectedProfileMetaFlow,
    displayedProfileLedgerFlow,
    combine(inspectedAuditFlow, messagesFlow) { auditPair, msgPair -> auditPair to msgPair }
  ) { selection, allOpenSessions, selectedMeta, ledger, (auditPair, msgPair) ->
    val selected = selection.selectedProfile
    val openForSelected = selected?.let { sel ->
      allOpenSessions.firstOrNull { it.workProfileId == sel.id }
    }
    val profileNameById = selection.allProfiles.associate { it.id to it.employerName }
    val otherOpenNames = if (selected == null) {
      emptyList()
    } else {
      allOpenSessions
        .filter { it.workProfileId != selected.id }
        .mapNotNull { profileNameById[it.workProfileId] }
        .distinct()
    }

    val lockedCycles = ledger.salaries.filter {
      it.status == SalaryStatus.FINALIZED || it.status == SalaryStatus.RECONCILED
    }
    val lockedSessionIds = if (lockedCycles.isEmpty()) {
      emptySet()
    } else {
      ledger.sessions.filter { session ->
        val endDate = session.clockOutEpochMs?.let {
          DateTimeUtils.workDateForInstant(it, session.profileTimeZoneId)
        } ?: session.workDate
        val safeEnd = if (endDate.isBefore(session.workDate)) session.workDate else endDate
        lockedCycles.any { cycle ->
          PolicyValidator.rangesOverlap(
            session.workDate,
            safeEnd,
            cycle.cycleStartDate,
            cycle.cycleEndDate
          )
        }
      }.map { it.id }.toSet()
    }

    AttendanceUiState(
      allProfiles = selection.allProfiles,
      selectedProfile = selected,
      displayedProfile = selection.displayedProfile,
      isHistoryFilteredToOtherProfile = selection.isFilteredToOther,
      openSessionForSelectedProfile = openForSelected,
      otherOpenProfileNames = otherOpenNames,
      activeShiftsForSelected = selectedMeta.activeShifts,
      activePolicyTodayForSelected = selectedMeta.activePolicyToday,
      displayedShifts = ledger.shifts,
      displayedSessions = ledger.sessions,
      shiftNameById = ledger.shifts.associate { it.id to it.name },
      policyVersionNumberById = ledger.policies.associate { it.id to it.versionNumber },
      lockedSessionIds = lockedSessionIds,
      inspectedAuditSession = auditPair.first,
      inspectedAuditEntries = auditPair.second,
      preferences = selection.preferences,
      selectedProfileToday = selectedMeta.profileToday,
      feedbackMessage = msgPair.first,
      errorMessage = msgPair.second
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = AttendanceUiState(
      selectedProfileToday = clockProvider.todayIn(clockProvider.deviceZoneId())
    )
  )

  fun setHistoryFilterProfile(profileId: Long?) {
    filterProfileIdFlow.value = profileId
  }

  fun clearMessages() {
    feedbackFlow.value = null
    errorFlow.value = null
  }

  fun openAuditForSession(session: AttendanceRecord) {
    inspectedAuditSessionFlow.value = session
  }

  fun dismissAuditDialog() {
    inspectedAuditSessionFlow.value = null
  }

  fun clockIn(shiftTemplateId: Long?, notes: String? = null) {
    viewModelScope.launch {
      clearMessages()
      val selected = uiState.value.selectedProfile
        ?: workProfileRepository.getAllProfiles().firstOrNull { !it.isArchived }
      if (selected == null) {
        errorFlow.value = "Create or restore a Work Profile before clocking in."
        return@launch
      }
      val now = clockProvider.nowEpochMs()
      val offsetSeconds = clockProvider.deviceOffsetSecondsAt(Instant.ofEpochMilli(now))
      attendanceRepository.clockInWithPolicy(
        workProfileId = selected.id,
        shiftTemplateId = shiftTemplateId,
        nowEpochMs = now,
        deviceOffsetSeconds = offsetSeconds,
        notes = notes
      ).onSuccess { outcome ->
        feedbackFlow.value = buildString {
          append("Clocked in for '${selected.employerName}' (Policy v${outcome.policyVersionNumber}).")
          if (outcome.otherProfileOpenSessionIds.isNotEmpty()) {
            append(" Note: another Work Profile still has an open session.")
          }
        }
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to clock in."
      }
    }
  }

  fun clockOut(notes: String? = null) {
    viewModelScope.launch {
      clearMessages()
      val selected = uiState.value.selectedProfile
        ?: workProfileRepository.getAllProfiles().firstOrNull { !it.isArchived }
      if (selected == null) {
        errorFlow.value = "No active Work Profile selected."
        return@launch
      }
      val now = clockProvider.nowEpochMs()
      val offsetSeconds = clockProvider.deviceOffsetSecondsAt(Instant.ofEpochMilli(now))
      attendanceRepository.clockOutWithPolicy(
        workProfileId = selected.id,
        nowEpochMs = now,
        deviceOffsetSeconds = offsetSeconds,
        notes = notes
      ).onSuccess { closed ->
        val workedLabel = AttendanceEvaluator.formatMinutesSummary(closed.workedMinutes ?: 0)
        val otLabel = if (closed.overtimeMinutes > 0) {
          " • OT ${AttendanceEvaluator.formatMinutesSummary(closed.overtimeMinutes)}"
        } else {
          ""
        }
        feedbackFlow.value = "Clocked out: $workedLabel worked$otLabel (${closed.status.name.replace('_', ' ')})."
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to clock out."
      }
    }
  }

  fun addPastSession(
    workProfileId: Long,
    shiftTemplateId: Long?,
    clockInEpochMs: Long,
    clockInOffsetSeconds: Int,
    clockOutEpochMs: Long,
    clockOutOffsetSeconds: Int,
    overrideWorkedMinutes: Int?,
    overrideOvertimeMinutes: Int?,
    overrideStatus: AttendanceStatus?,
    canteenUsedCount: Int?,
    notes: String?,
    auditReason: String,
    onSaved: () -> Unit = {}
  ) {
    viewModelScope.launch {
      clearMessages()
      val now = clockProvider.nowEpochMs()
      attendanceRepository.addPastSessionWithAudit(
        PastSessionRequest(
          workProfileId = workProfileId,
          shiftTemplateId = shiftTemplateId,
          clockInEpochMs = clockInEpochMs,
          clockInOffsetSeconds = clockInOffsetSeconds,
          clockOutEpochMs = clockOutEpochMs,
          clockOutOffsetSeconds = clockOutOffsetSeconds,
          overrideWorkedMinutes = overrideWorkedMinutes,
          overrideOvertimeMinutes = overrideOvertimeMinutes,
          overrideStatus = overrideStatus,
          canteenUsedCount = canteenUsedCount,
          notes = notes,
          auditReason = auditReason,
          nowEpochMs = now
        )
      ).onSuccess { saved ->
        feedbackFlow.value = "Logged past session on ${saved.workDate} (${AttendanceEvaluator.formatMinutesSummary(saved.workedMinutes ?: 0)})."
        onSaved()
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to add past session."
      }
    }
  }

  fun correctSession(
    sessionId: Long,
    shiftTemplateId: Long?,
    clockInEpochMs: Long,
    clockInOffsetSeconds: Int,
    clockOutEpochMs: Long?,
    clockOutOffsetSeconds: Int?,
    overrideWorkedMinutes: Int?,
    overrideOvertimeMinutes: Int?,
    overrideStatus: AttendanceStatus?,
    canteenUsedCount: Int,
    notes: String?,
    auditReason: String,
    onSaved: () -> Unit = {}
  ) {
    viewModelScope.launch {
      clearMessages()
      val now = clockProvider.nowEpochMs()
      attendanceRepository.correctSessionWithAudit(
        AttendanceCorrectionRequest(
          sessionId = sessionId,
          shiftTemplateId = shiftTemplateId,
          clockInEpochMs = clockInEpochMs,
          clockInOffsetSeconds = clockInOffsetSeconds,
          clockOutEpochMs = clockOutEpochMs,
          clockOutOffsetSeconds = clockOutOffsetSeconds,
          overrideWorkedMinutes = overrideWorkedMinutes,
          overrideOvertimeMinutes = overrideOvertimeMinutes,
          overrideStatus = overrideStatus,
          canteenUsedCount = canteenUsedCount,
          notes = notes,
          auditReason = auditReason,
          nowEpochMs = now
        )
      ).onSuccess { updated ->
        feedbackFlow.value = "Saved audited correction for ${updated.workDate}."
        onSaved()
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to save correction."
      }
    }
  }

  fun offsetSecondsForProfileAt(profileTimeZoneId: String, epochMs: Long): Int {
    val zone = DateTimeUtils.parseZoneIdOrDefault(profileTimeZoneId, ZoneId.systemDefault())
    return zone.rules.getOffset(Instant.ofEpochMilli(epochMs)).totalSeconds
  }

  class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return AttendanceViewModel(
        workProfileRepository = container.workProfileRepository,
        attendanceRepository = container.attendanceRepository,
        salaryRepository = container.salaryRepository,
        auditRepository = container.auditRepository,
        userPreferencesDataStore = container.userPreferences,
        clockProvider = container.clockProvider
      ) as T
    }
  }
}

private data class ProfileSelectionBundle(
  val allProfiles: List<WorkProfile> = emptyList(),
  val selectedProfile: WorkProfile? = null,
  val displayedProfile: WorkProfile? = null,
  val isFilteredToOther: Boolean = false,
  val preferences: UserPreferences = UserPreferences()
)

private data class SelectedProfileMeta(
  val activeShifts: List<ShiftTemplate> = emptyList(),
  val activePolicyToday: PolicyVersion? = null,
  val profileToday: LocalDate = LocalDate.now()
)

private data class DisplayedProfileLedger(
  val sessions: List<AttendanceRecord> = emptyList(),
  val shifts: List<ShiftTemplate> = emptyList(),
  val policies: List<PolicyVersion> = emptyList(),
  val salaries: List<SalaryRecord> = emptyList()
)

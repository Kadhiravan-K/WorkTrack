package com.example.ui.leave

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.time.ClockProvider
import com.example.core.time.DateTimeUtils
import com.example.data.local.prefs.UserPreferences
import com.example.data.local.prefs.UserPreferencesDataStore
import com.example.data.repository.AddLeaveRequest
import com.example.data.repository.AuditRepository
import com.example.data.repository.EarnCompOffFromAttendanceRequest
import com.example.data.repository.LeaveRepository
import com.example.data.repository.RemoveLeaveRequest
import com.example.data.repository.SalaryRepository
import com.example.data.repository.UpdateLeaveRequest
import com.example.data.repository.WorkProfileRepository
import com.example.domain.leave.AnnualLeaveQuotaSummary
import com.example.domain.leave.CompOffLedgerSummary
import com.example.domain.leave.LeaveCompOffCalculator
import com.example.domain.leave.LeaveQuotaWarning
import com.example.domain.model.AuditEntityType
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.DayFraction
import com.example.domain.model.LeaveRecord
import com.example.domain.model.LeaveType
import com.example.domain.model.PolicyVersion
import com.example.domain.model.SalaryRecord
import com.example.domain.model.SalaryStatus
import com.example.domain.model.WorkProfile
import com.example.domain.policy.PolicyValidator
import com.example.ui.profiles.ProfilesViewModel
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LeaveUiState(
  val allProfiles: List<WorkProfile> = emptyList(),
  val selectedProfile: WorkProfile? = null,
  val displayedProfile: WorkProfile? = null,
  val isFilteredToOtherProfile: Boolean = false,
  val selectedYear: Int = LocalDate.now().year,
  val availableYears: List<Int> = emptyList(),
  val profileToday: LocalDate = LocalDate.now(),
  val annualQuotaSummary: AnnualLeaveQuotaSummary? = null,
  val compOffSummary: CompOffLedgerSummary? = null,
  val compOffEnabledToday: Boolean = false,
  val displayedPolicies: List<PolicyVersion> = emptyList(),
  val allLeavesForDisplayedProfile: List<LeaveRecord> = emptyList(),
  val filteredYearLeaves: List<LeaveRecord> = emptyList(),
  val creditedAttendanceIds: Set<Long> = emptySet(),
  val lockedLeaveIds: Set<Long> = emptySet(),
  val inspectedAuditLeave: LeaveRecord? = null,
  val inspectedAuditEntries: List<AuditLogEntry> = emptyList(),
  val preferences: UserPreferences = UserPreferences(),
  val feedbackMessage: String? = null,
  val warningMessage: String? = null,
  val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class LeaveViewModel(
  private val workProfileRepository: WorkProfileRepository,
  private val leaveRepository: LeaveRepository,
  private val salaryRepository: SalaryRepository,
  private val auditRepository: AuditRepository,
  private val userPreferencesDataStore: UserPreferencesDataStore,
  private val clockProvider: ClockProvider
) : ViewModel() {

  private val filterProfileIdFlow = MutableStateFlow<Long?>(null)
  private val selectedYearFlow = MutableStateFlow<Int?>(null)
  private val inspectedAuditLeaveFlow = MutableStateFlow<LeaveRecord?>(null)
  private val feedbackFlow = MutableStateFlow<String?>(null)
  private val warningFlow = MutableStateFlow<String?>(null)
  private val errorFlow = MutableStateFlow<String?>(null)

  private val profileSelectionFlow = combine(
    workProfileRepository.observeAllProfiles(),
    userPreferencesDataStore.preferencesFlow,
    filterProfileIdFlow
  ) { allProfiles, prefs, filterId ->
    val selected = ProfilesViewModel.resolveSelectedProfile(allProfiles, prefs.activeWorkProfileId)
    val explicitFilter = filterId?.let { id -> allProfiles.firstOrNull { it.id == id } }
    val displayed = explicitFilter ?: selected
    LeaveProfileSelection(
      allProfiles = allProfiles,
      selectedProfile = selected,
      displayedProfile = displayed,
      isFilteredToOther = explicitFilter != null && explicitFilter.id != selected?.id,
      preferences = prefs
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = LeaveProfileSelection()
  )

  private val displayedProfileLedgerFlow = profileSelectionFlow.flatMapLatest { selection ->
    val displayed = selection.displayedProfile
    if (displayed == null) {
      flowOf(DisplayedLeaveLedger())
    } else {
      combine(
        leaveRepository.observeAllLeavesForProfile(displayed.id),
        workProfileRepository.observePolicyVersions(displayed.id),
        salaryRepository.observeSalaryRecords(displayed.id)
      ) { leaves, policies, salaries ->
        DisplayedLeaveLedger(
          leaves = leaves,
          policies = policies,
          salaries = salaries
        )
      }
    }
  }

  private val inspectedAuditFlow = inspectedAuditLeaveFlow.flatMapLatest { record ->
    if (record == null) {
      flowOf(Pair<LeaveRecord?, List<AuditLogEntry>>(null, emptyList()))
    } else {
      auditRepository.observeForEntity(
        workProfileId = record.workProfileId,
        entityType = AuditEntityType.LEAVE,
        entityId = record.id
      ).combine(flowOf(record)) { entries, current ->
        Pair(current, entries)
      }
    }
  }

  private val messagesFlow = combine(feedbackFlow, warningFlow, errorFlow) { feedback, warning, error ->
    LeaveMessages(feedback = feedback, warning = warning, error = error)
  }

  val uiState: StateFlow<LeaveUiState> = combine(
    profileSelectionFlow,
    displayedProfileLedgerFlow,
    selectedYearFlow,
    inspectedAuditFlow,
    messagesFlow
  ) { selection, ledger, chosenYear, auditPair, messages ->
    val displayed = selection.displayedProfile
    val zone = displayed?.let {
      DateTimeUtils.parseZoneIdOrDefault(it.timeZoneId, clockProvider.deviceZoneId())
    } ?: clockProvider.deviceZoneId()
    val profileToday = clockProvider.todayIn(zone)
    val effectiveYear = chosenYear ?: profileToday.year

    val availableYears = buildSet {
      add(profileToday.year)
      add(effectiveYear)
      ledger.leaves.forEach { add(it.date.year) }
    }.sortedDescending()

    val quotaSummary = displayed?.let {
      LeaveCompOffCalculator.computeAnnualQuotaSummary(
        records = ledger.leaves,
        policies = ledger.policies,
        year = effectiveYear,
        profileToday = profileToday
      )
    }

    val compOffSummary = displayed?.let {
      LeaveCompOffCalculator.evaluateCompOffLedger(
        records = ledger.leaves,
        asOfDate = profileToday
      )
    }

    val compOffEnabledToday = displayed != null &&
      PolicyValidator.resolveForDate(ledger.policies, profileToday)?.compOffEnabled == true

    val creditedAttendanceIds = ledger.leaves
      .filter { it.leaveType == LeaveType.COMP_OFF_EARNED }
      .mapNotNull { it.linkedAttendanceId }
      .toSet()

    val lockedCycles = ledger.salaries.filter {
      it.status == SalaryStatus.FINALIZED || it.status == SalaryStatus.RECONCILED
    }
    val lockedLeaveIds = if (lockedCycles.isEmpty()) {
      emptySet()
    } else {
      ledger.leaves.filter { record ->
        lockedCycles.any { cycle ->
          PolicyValidator.rangesOverlap(
            record.date,
            record.date,
            cycle.cycleStartDate,
            cycle.cycleEndDate
          )
        }
      }.map { it.id }.toSet()
    }

    val filteredYearLeaves = ledger.leaves.filter { it.date.year == effectiveYear }

    LeaveUiState(
      allProfiles = selection.allProfiles,
      selectedProfile = selection.selectedProfile,
      displayedProfile = displayed,
      isFilteredToOtherProfile = selection.isFilteredToOther,
      selectedYear = effectiveYear,
      availableYears = availableYears,
      profileToday = profileToday,
      annualQuotaSummary = quotaSummary,
      compOffSummary = compOffSummary,
      compOffEnabledToday = compOffEnabledToday,
      displayedPolicies = ledger.policies,
      allLeavesForDisplayedProfile = ledger.leaves,
      filteredYearLeaves = filteredYearLeaves,
      creditedAttendanceIds = creditedAttendanceIds,
      lockedLeaveIds = lockedLeaveIds,
      inspectedAuditLeave = auditPair.first,
      inspectedAuditEntries = auditPair.second,
      preferences = selection.preferences,
      feedbackMessage = messages.feedback,
      warningMessage = messages.warning,
      errorMessage = messages.error
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = LeaveUiState(
      selectedYear = clockProvider.todayIn(clockProvider.deviceZoneId()).year,
      profileToday = clockProvider.todayIn(clockProvider.deviceZoneId())
    )
  )

  fun setFilterProfile(profileId: Long?) {
    filterProfileIdFlow.value = profileId
    selectedYearFlow.value = null
  }

  fun setSelectedYear(year: Int) {
    selectedYearFlow.value = year
  }

  fun clearMessages() {
    feedbackFlow.value = null
    warningFlow.value = null
    errorFlow.value = null
  }

  fun openAuditForLeave(record: LeaveRecord) {
    inspectedAuditLeaveFlow.value = record
  }

  fun dismissAuditDialog() {
    inspectedAuditLeaveFlow.value = null
  }

  fun addLeave(
    workProfileId: Long,
    date: LocalDate,
    leaveType: LeaveType,
    customTypeName: String?,
    dayFraction: DayFraction,
    expiresOnOverride: LocalDate?,
    reason: String?,
    auditReason: String?,
    onSaved: () -> Unit = {}
  ) {
    viewModelScope.launch {
      clearMessages()
      val now = clockProvider.nowEpochMs()
      leaveRepository.addLeaveWithAudit(
        AddLeaveRequest(
          workProfileId = workProfileId,
          date = date,
          leaveType = leaveType,
          customTypeName = customTypeName,
          dayFraction = dayFraction,
          expiresOnOverride = expiresOnOverride,
          reason = reason,
          auditReason = auditReason,
          nowEpochMs = now
        )
      ).onSuccess { outcome ->
        selectedYearFlow.value = date.year
        val typeLabel = formatLeaveTypeLabel(outcome.record.leaveType, outcome.record.customTypeName)
        feedbackFlow.value = "Saved $typeLabel (${formatDayFractionLabel(outcome.record.dayFraction)}) on ${outcome.record.date}."
        outcome.quotaWarning?.let { warning ->
          warningFlow.value = formatQuotaWarningMessage(warning)
        }
        onSaved()
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to save leave entry."
      }
    }
  }

  fun earnCompOffFromAttendance(
    workProfileId: Long,
    attendanceId: Long,
    dayFraction: DayFraction,
    expiresOnOverride: LocalDate?,
    reason: String?,
    auditReason: String?,
    onSaved: () -> Unit = {}
  ) {
    viewModelScope.launch {
      clearMessages()
      val now = clockProvider.nowEpochMs()
      leaveRepository.earnCompOffFromAttendanceWithAudit(
        EarnCompOffFromAttendanceRequest(
          workProfileId = workProfileId,
          attendanceId = attendanceId,
          dayFraction = dayFraction,
          expiresOnOverride = expiresOnOverride,
          reason = reason,
          auditReason = auditReason,
          nowEpochMs = now
        )
      ).onSuccess { outcome ->
        val expiryText = outcome.record.expiresOn?.let { " (expires $it)" } ?: " (no expiry)"
        feedbackFlow.value = "Credited ${formatDayFractionLabel(outcome.record.dayFraction)} comp-off for ${outcome.record.date}$expiryText."
        onSaved()
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to credit comp-off for this session."
      }
    }
  }

  fun updateLeave(
    leaveId: Long,
    date: LocalDate,
    leaveType: LeaveType,
    customTypeName: String?,
    dayFraction: DayFraction,
    expiresOnOverride: LocalDate?,
    reason: String?,
    auditReason: String,
    onSaved: () -> Unit = {}
  ) {
    viewModelScope.launch {
      clearMessages()
      val now = clockProvider.nowEpochMs()
      leaveRepository.updateLeaveWithAudit(
        UpdateLeaveRequest(
          leaveId = leaveId,
          date = date,
          leaveType = leaveType,
          customTypeName = customTypeName,
          dayFraction = dayFraction,
          expiresOnOverride = expiresOnOverride,
          reason = reason,
          auditReason = auditReason,
          nowEpochMs = now
        )
      ).onSuccess { outcome ->
        selectedYearFlow.value = date.year
        val typeLabel = formatLeaveTypeLabel(outcome.record.leaveType, outcome.record.customTypeName)
        feedbackFlow.value = "Updated $typeLabel on ${outcome.record.date} (audit recorded)."
        outcome.quotaWarning?.let { warning ->
          warningFlow.value = formatQuotaWarningMessage(warning)
        }
        onSaved()
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to update leave entry."
      }
    }
  }

  fun removeLeave(
    leaveId: Long,
    auditReason: String,
    onRemoved: () -> Unit = {}
  ) {
    viewModelScope.launch {
      clearMessages()
      val now = clockProvider.nowEpochMs()
      leaveRepository.removeLeaveWithAudit(
        RemoveLeaveRequest(
          leaveId = leaveId,
          auditReason = auditReason,
          nowEpochMs = now
        )
      ).onSuccess { removed ->
        val typeLabel = formatLeaveTypeLabel(removed.leaveType, removed.customTypeName)
        feedbackFlow.value = "Removed $typeLabel on ${removed.date}. Audit snapshot preserved."
        onRemoved()
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to remove leave entry."
      }
    }
  }

  private fun formatQuotaWarningMessage(warning: LeaveQuotaWarning): String {
    val label = formatLeaveTypeLabel(warning.leaveType)
    val used = LeaveCompOffCalculator.formatHalfUnits(warning.projectedUsedHalfUnits)
    val quota = LeaveCompOffCalculator.formatHalfUnits(warning.quotaHalfUnits)
    val over = LeaveCompOffCalculator.formatHalfUnits(warning.overQuotaHalfUnits)
    val policyText = warning.sourcePolicyVersionNumber?.let { " (Policy v$it)" } ?: ""
    return "Over-quota warning: $label usage for ${warning.year} is now $used / $quota day(s) (+$over over quota)$policyText."
  }

  class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return LeaveViewModel(
        workProfileRepository = container.workProfileRepository,
        leaveRepository = container.leaveRepository,
        salaryRepository = container.salaryRepository,
        auditRepository = container.auditRepository,
        userPreferencesDataStore = container.userPreferences,
        clockProvider = container.clockProvider
      ) as T
    }
  }
}

private data class LeaveProfileSelection(
  val allProfiles: List<WorkProfile> = emptyList(),
  val selectedProfile: WorkProfile? = null,
  val displayedProfile: WorkProfile? = null,
  val isFilteredToOther: Boolean = false,
  val preferences: UserPreferences = UserPreferences()
)

private data class DisplayedLeaveLedger(
  val leaves: List<LeaveRecord> = emptyList(),
  val policies: List<PolicyVersion> = emptyList(),
  val salaries: List<SalaryRecord> = emptyList()
)

private data class LeaveMessages(
  val feedback: String? = null,
  val warning: String? = null,
  val error: String? = null
)

package com.example.ui.profiles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.time.ClockProvider
import com.example.data.local.prefs.UserPreferences
import com.example.data.local.prefs.UserPreferencesDataStore
import com.example.data.repository.AttendanceRepository
import com.example.data.repository.AuditRepository
import com.example.data.repository.PolicySaveOutcome
import com.example.data.repository.PolicySavePreview
import com.example.data.repository.WorkProfileRepository
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.PolicyVersion
import com.example.domain.model.ShiftTemplate
import com.example.domain.model.ThemeMode
import com.example.domain.model.WorkProfile
import com.example.domain.policy.BackdatedPolicyAction
import com.example.domain.policy.DateRangeGap
import com.example.domain.policy.PolicyValidator
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ProfilesUiState(
  val allProfiles: List<WorkProfile> = emptyList(),
  val selectedProfile: WorkProfile? = null,
  val openSessionProfileIds: Set<Long> = emptySet(),
  val shiftTemplates: List<ShiftTemplate> = emptyList(),
  val policyVersions: List<PolicyVersion> = emptyList(),
  val coverageGaps: List<DateRangeGap> = emptyList(),
  val auditEntries: List<AuditLogEntry> = emptyList(),
  val preferences: UserPreferences = UserPreferences(),
  val deviceZoneId: String = "",
  val profileToday: java.time.LocalDate = java.time.LocalDate.now(),
  val showArchivedProfiles: Boolean = false,
  val showArchivedShifts: Boolean = false,
  val feedbackMessage: String? = null,
  val errorMessage: String? = null,
  val pendingPolicySave: PendingPolicyConfirmation? = null
)

data class PendingPolicyConfirmation(
  val candidate: PolicyVersion,
  val autoClosePriorOpenEnded: Boolean,
  val preview: PolicySavePreview,
  val initialReason: String
)

@OptIn(ExperimentalCoroutinesApi::class)
class ProfilesViewModel(
  private val workProfileRepository: WorkProfileRepository,
  attendanceRepository: AttendanceRepository,
  private val auditRepository: AuditRepository,
  private val userPreferencesDataStore: UserPreferencesDataStore,
  private val clockProvider: ClockProvider
) : ViewModel() {

  private val showArchivedProfilesFlow = MutableStateFlow(false)
  private val showArchivedShiftsFlow = MutableStateFlow(false)
  private val feedbackFlow = MutableStateFlow<String?>(null)
  private val errorFlow = MutableStateFlow<String?>(null)
  private val pendingPolicyFlow = MutableStateFlow<PendingPolicyConfirmation?>(null)

  private val selectedProfileFlow: StateFlow<WorkProfile?> = combine(
    workProfileRepository.observeAllProfiles(),
    userPreferencesDataStore.preferencesFlow
  ) { profiles, prefs ->
    resolveSelectedProfile(profiles, prefs.activeWorkProfileId)
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = null
  )

  private val selectedProfileDetailsFlow = selectedProfileFlow.flatMapLatest { profile ->
    if (profile == null) {
      flowOf(Triple(emptyList<ShiftTemplate>(), emptyList<PolicyVersion>(), emptyList<AuditLogEntry>()))
    } else {
      combine(
        workProfileRepository.observeAllShiftTemplates(profile.id),
        workProfileRepository.observePolicyVersions(profile.id),
        auditRepository.observeForProfile(profile.id)
      ) { shifts, policies, audits ->
        Triple(shifts, policies, audits)
      }
    }
  }

  private val uiFlagsFlow = combine(
    showArchivedProfilesFlow,
    showArchivedShiftsFlow,
    feedbackFlow,
    errorFlow,
    pendingPolicyFlow
  ) { showArchivedProfiles, showArchivedShifts, feedback, error, pendingPolicy ->
    UiTransientFlags(
      showArchivedProfiles = showArchivedProfiles,
      showArchivedShifts = showArchivedShifts,
      feedback = feedback,
      error = error,
      pendingPolicy = pendingPolicy
    )
  }

  val uiState: StateFlow<ProfilesUiState> = combine(
    workProfileRepository.observeAllProfiles(),
    selectedProfileFlow,
    attendanceRepository.observeAllOpenSessions(),
    selectedProfileDetailsFlow,
    combine(userPreferencesDataStore.preferencesFlow, uiFlagsFlow) { prefs, flags -> prefs to flags }
  ) { allProfiles, selectedProfile, openSessions, details, (prefs, flags) ->
    val (shifts, policies, audits) = details
    val activeZone = selectedProfile?.let {
      runCatching { ZoneId.of(it.timeZoneId) }.getOrDefault(clockProvider.deviceZoneId())
    } ?: clockProvider.deviceZoneId()
    val todayInProfile = clockProvider.todayIn(activeZone)

    val gaps = if (selectedProfile != null) {
      val coverageEnd = selectedProfile.exitDate ?: todayInProfile
      if (coverageEnd.isBefore(selectedProfile.joinDate)) {
        emptyList()
      } else {
        PolicyValidator.detectCoverageGaps(policies, selectedProfile.joinDate, coverageEnd)
      }
    } else {
      emptyList()
    }

    ProfilesUiState(
      allProfiles = allProfiles,
      selectedProfile = selectedProfile,
      openSessionProfileIds = openSessions.map { it.workProfileId }.toSet(),
      shiftTemplates = shifts,
      policyVersions = policies,
      coverageGaps = gaps,
      auditEntries = audits,
      preferences = prefs,
      deviceZoneId = clockProvider.deviceZoneId().id,
      profileToday = todayInProfile,
      showArchivedProfiles = flags.showArchivedProfiles,
      showArchivedShifts = flags.showArchivedShifts,
      feedbackMessage = flags.feedback,
      errorMessage = flags.error,
      pendingPolicySave = flags.pendingPolicy
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = ProfilesUiState(
      deviceZoneId = clockProvider.deviceZoneId().id,
      profileToday = clockProvider.todayIn(clockProvider.deviceZoneId())
    )
  )

  fun selectProfile(profileId: Long) {
    viewModelScope.launch {
      clearMessages()
      val target = workProfileRepository.getProfileById(profileId)
      if (target == null || target.isArchived) {
        errorFlow.value = "Cannot select an archived or missing Work Profile."
      } else {
        userPreferencesDataStore.setActiveWorkProfileId(profileId)
      }
    }
  }

  fun setShowArchivedProfiles(show: Boolean) {
    showArchivedProfilesFlow.value = show
  }

  fun setShowArchivedShifts(show: Boolean) {
    showArchivedShiftsFlow.value = show
  }

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch { userPreferencesDataStore.setThemeMode(mode) }
  }

  fun setUse24HourClock(enabled: Boolean) {
    viewModelScope.launch { userPreferencesDataStore.setUse24HourClock(enabled) }
  }

  fun clearMessages() {
    feedbackFlow.value = null
    errorFlow.value = null
  }

  fun dismissPendingPolicyConfirmation() {
    pendingPolicyFlow.value = null
  }

  fun saveWorkProfile(
    profile: WorkProfile,
    reason: String,
    onSaved: () -> Unit = {}
  ) {
    viewModelScope.launch {
      clearMessages()
      val now = clockProvider.nowEpochMs()
      val isNew = profile.id == 0L
      val stamped = if (isNew) {
        profile.copy(createdAtEpochMs = now, updatedAtEpochMs = now)
      } else {
        profile.copy(updatedAtEpochMs = now)
      }

      if (isNew) {
        workProfileRepository.createProfileWithAudit(stamped, reason)
          .onSuccess { newId ->
            userPreferencesDataStore.setActiveWorkProfileId(newId)
            feedbackFlow.value = "Created work profile '${stamped.employerName.trim()}'."
            onSaved()
          }
          .onFailure { err ->
            errorFlow.value = err.message ?: "Failed to create work profile."
          }
      } else {
        workProfileRepository.updateProfileWithAudit(stamped, reason)
          .onSuccess {
            feedbackFlow.value = "Updated work profile '${stamped.employerName.trim()}'."
            onSaved()
          }
          .onFailure { err ->
            errorFlow.value = err.message ?: "Failed to update work profile."
          }
      }
    }
  }

  fun setProfileArchived(profile: WorkProfile, archived: Boolean, reason: String) {
    viewModelScope.launch {
      clearMessages()
      val now = clockProvider.nowEpochMs()
      workProfileRepository.setProfileArchived(
        profileId = profile.id,
        archived = archived,
        reason = reason,
        updatedAtEpochMs = now
      ).onSuccess {
        val freshProfiles = workProfileRepository.getAllProfiles()
        val currentPrefId = userPreferencesDataStore.preferencesFlow.first().activeWorkProfileId
        val nonArchived = freshProfiles.filter { !it.isArchived }
        val currentPrefStillValid = currentPrefId != null && nonArchived.any { it.id == currentPrefId }
        if (archived && (currentPrefId == profile.id || !currentPrefStillValid)) {
          userPreferencesDataStore.setActiveWorkProfileId(nonArchived.firstOrNull()?.id)
        } else if (!archived && !currentPrefStillValid) {
          userPreferencesDataStore.setActiveWorkProfileId(profile.id)
        }
        feedbackFlow.value = if (archived) {
          "Archived '${profile.employerName}'. Historical records remain preserved."
        } else {
          "Restored '${profile.employerName}'."
        }
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to change archive state."
      }
    }
  }

  fun saveShiftTemplate(
    template: ShiftTemplate,
    reason: String,
    onSaved: () -> Unit = {}
  ) {
    viewModelScope.launch {
      clearMessages()
      val now = clockProvider.nowEpochMs()
      val stamped = if (template.id == 0L) {
        template.copy(createdAtEpochMs = now, updatedAtEpochMs = now)
      } else {
        template.copy(updatedAtEpochMs = now)
      }
      workProfileRepository.saveShiftTemplateWithAudit(stamped, reason)
        .onSuccess {
          feedbackFlow.value = "Saved shift template '${stamped.name.trim()}'."
          onSaved()
        }
        .onFailure { err ->
          errorFlow.value = err.message ?: "Failed to save shift template."
        }
    }
  }

  fun setShiftTemplateArchived(template: ShiftTemplate, archived: Boolean, reason: String) {
    viewModelScope.launch {
      clearMessages()
      val now = clockProvider.nowEpochMs()
      workProfileRepository.setShiftTemplateArchived(
        templateId = template.id,
        archived = archived,
        reason = reason,
        updatedAtEpochMs = now
      ).onSuccess {
        feedbackFlow.value = if (archived) {
          "Archived shift template '${template.name}'."
        } else {
          "Restored shift template '${template.name}'."
        }
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Failed to update shift template."
      }
    }
  }

  fun requestPolicyPreview(
    candidate: PolicyVersion,
    autoClosePriorOpenEnded: Boolean,
    initialReason: String,
    onPreviewError: (String) -> Unit = {}
  ) {
    viewModelScope.launch {
      clearMessages()
      val now = clockProvider.nowEpochMs()
      val stamped = if (candidate.id == 0L) candidate.copy(createdAtEpochMs = now) else candidate
      workProfileRepository.previewPolicySave(
        candidate = stamped,
        autoClosePriorOpenEnded = autoClosePriorOpenEnded,
        nowEpochMs = now
      ).onSuccess { preview ->
        pendingPolicyFlow.value = PendingPolicyConfirmation(
          candidate = stamped,
          autoClosePriorOpenEnded = autoClosePriorOpenEnded,
          preview = preview,
          initialReason = initialReason
        )
      }.onFailure { err ->
        val msg = err.message ?: "Invalid policy configuration."
        errorFlow.value = msg
        onPreviewError(msg)
      }
    }
  }

  fun confirmPolicySave(
    backdatedAction: BackdatedPolicyAction,
    auditReason: String,
    onSaved: (PolicySaveOutcome) -> Unit = {}
  ) {
    val pending = pendingPolicyFlow.value ?: return
    viewModelScope.launch {
      clearMessages()
      val now = clockProvider.nowEpochMs()
      workProfileRepository.savePolicyVersionWithSafeguards(
        candidate = pending.candidate,
        autoClosePriorOpenEnded = pending.autoClosePriorOpenEnded,
        backdatedAction = backdatedAction,
        auditReason = auditReason,
        nowEpochMs = now
      ).onSuccess { outcome ->
        pendingPolicyFlow.value = null
        feedbackFlow.value = buildString {
          append("Saved Policy v${outcome.versionNumber}.")
          if (outcome.relinkedAttendanceCount > 0) {
            append(" Re-linked ${outcome.relinkedAttendanceCount} unfinalized session(s); punch timestamps preserved.")
          }
          if (outcome.lockedFinalizedSalaryCount > 0) {
            append(" ${outcome.lockedFinalizedSalaryCount} finalized/reconciled cycle(s) remained locked.")
          }
        }
        onSaved(outcome)
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Failed to save policy version."
      }
    }
  }

  companion object {
    /**
     * Resolves selected UI profile strictly separately from [WorkProfile.isActive] employment status.
     * Prefers [preferredProfileId] if it exists and is not archived; otherwise falls back to the
     * first non-archived profile (or null if none remain).
     */
    fun resolveSelectedProfile(
      profiles: List<WorkProfile>,
      preferredProfileId: Long?
    ): WorkProfile? {
      val nonArchived = profiles.filter { !it.isArchived }
      if (nonArchived.isEmpty()) return null
      if (preferredProfileId != null) {
        nonArchived.firstOrNull { it.id == preferredProfileId }?.let { return it }
      }
      return nonArchived.first()
    }
  }

  class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return ProfilesViewModel(
        workProfileRepository = container.workProfileRepository,
        attendanceRepository = container.attendanceRepository,
        auditRepository = container.auditRepository,
        userPreferencesDataStore = container.userPreferences,
        clockProvider = container.clockProvider
      ) as T
    }
  }
}

private data class UiTransientFlags(
  val showArchivedProfiles: Boolean,
  val showArchivedShifts: Boolean,
  val feedback: String?,
  val error: String?,
  val pendingPolicy: PendingPolicyConfirmation?
)

package com.example.ui.commute

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.time.ClockProvider
import com.example.core.time.DateTimeUtils
import com.example.data.local.prefs.UserPreferences
import com.example.data.local.prefs.UserPreferencesDataStore
import com.example.data.repository.AuditRepository
import com.example.data.repository.CommuteRepository
import com.example.data.repository.GlobalAuditRepository
import com.example.data.repository.SaveDailyCommuteRequest
import com.example.data.repository.WorkProfileRepository
import com.example.domain.commute.CommuteJourneyInput
import com.example.domain.commute.CommuteMode
import com.example.domain.commute.CommutePlace
import com.example.domain.commute.DailyCommuteRecord
import com.example.domain.model.AuditEntityType
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.GlobalAuditLogEntry
import com.example.domain.model.WorkProfile
import com.example.ui.profiles.ProfilesViewModel
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CommuteTodaySummary(
  val profileName: String? = null,
  val todayDate: LocalDate = LocalDate.now(),
  val todayRecord: DailyCommuteRecord? = null,
  val totalLoggedDays: Int = 0
)

data class CommuteUiState(
  val allProfiles: List<WorkProfile> = emptyList(),
  val selectedProfile: WorkProfile? = null,
  val displayedProfile: WorkProfile? = null,
  val isFilteredToOtherProfile: Boolean = false,
  val profileToday: LocalDate = LocalDate.now(),
  val allPlaces: List<CommutePlace> = emptyList(),
  val activePlaces: List<CommutePlace> = emptyList(),
  val allModes: List<CommuteMode> = emptyList(),
  val activeModes: List<CommuteMode> = emptyList(),
  val allRecordsForDisplayedProfile: List<DailyCommuteRecord> = emptyList(),
  val filteredRecords: List<DailyCommuteRecord> = emptyList(),
  val todayRecordForDisplayedProfile: DailyCommuteRecord? = null,
  val searchQuery: String = "",
  val todaySummary: CommuteTodaySummary = CommuteTodaySummary(),
  val inspectedAuditRecord: DailyCommuteRecord? = null,
  val inspectedRecordAuditEntries: List<AuditLogEntry> = emptyList(),
  val inspectedAuditPlace: CommutePlace? = null,
  val inspectedPlaceAuditEntries: List<GlobalAuditLogEntry> = emptyList(),
  val inspectedAuditMode: CommuteMode? = null,
  val inspectedModeAuditEntries: List<GlobalAuditLogEntry> = emptyList(),
  val preferences: UserPreferences = UserPreferences(),
  val feedbackMessage: String? = null,
  val warningMessage: String? = null,
  val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class CommuteViewModel(
  private val workProfileRepository: WorkProfileRepository,
  private val commuteRepository: CommuteRepository,
  private val auditRepository: AuditRepository,
  private val globalAuditRepository: GlobalAuditRepository,
  private val userPreferencesDataStore: UserPreferencesDataStore,
  private val clockProvider: ClockProvider
) : ViewModel() {

  private val filterProfileIdFlow = MutableStateFlow<Long?>(null)
  private val searchQueryFlow = MutableStateFlow("")
  private val inspectedAuditRecordFlow = MutableStateFlow<DailyCommuteRecord?>(null)
  private val inspectedAuditPlaceFlow = MutableStateFlow<CommutePlace?>(null)
  private val inspectedAuditModeFlow = MutableStateFlow<CommuteMode?>(null)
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
    CommuteProfileSelection(
      allProfiles = allProfiles,
      selectedProfile = selected,
      displayedProfile = displayed,
      isFilteredToOther = explicitFilter != null && explicitFilter.id != selected?.id,
      preferences = prefs
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = CommuteProfileSelection()
  )

  private val displayedRecordsFlow = profileSelectionFlow.flatMapLatest { selection ->
    val displayed = selection.displayedProfile
    if (displayed == null) flowOf(emptyList()) else commuteRepository.observeRecordsForProfile(displayed.id)
  }

  private val selectedRecordsFlow = profileSelectionFlow.flatMapLatest { selection ->
    val selected = selection.selectedProfile
    if (selected == null) flowOf(emptyList()) else commuteRepository.observeRecordsForProfile(selected.id)
  }

  private val lookupsFlow = combine(
    commuteRepository.observeAllPlaces(),
    commuteRepository.observeAllModes()
  ) { places, modes ->
    CommuteLookups(places = places, modes = modes)
  }

  private val inspectedRecordAuditFlow = inspectedAuditRecordFlow.flatMapLatest { record ->
    if (record == null) {
      flowOf(Pair<DailyCommuteRecord?, List<AuditLogEntry>>(null, emptyList()))
    } else {
      auditRepository.observeForEntity(
        workProfileId = record.workProfileId,
        entityType = AuditEntityType.DAILY_COMMUTE,
        entityId = record.id
      ).combine(flowOf(record)) { entries, current -> Pair(current, entries) }
    }
  }

  private val inspectedPlaceAuditFlow = inspectedAuditPlaceFlow.flatMapLatest { place ->
    if (place == null) {
      flowOf(Pair<CommutePlace?, List<GlobalAuditLogEntry>>(null, emptyList()))
    } else {
      globalAuditRepository.observeForEntity(
        entityType = AuditEntityType.COMMUTE_PLACE,
        entityId = place.id
      ).combine(flowOf(place)) { entries, current -> Pair(current, entries) }
    }
  }

  private val inspectedModeAuditFlow = inspectedAuditModeFlow.flatMapLatest { mode ->
    if (mode == null) {
      flowOf(Pair<CommuteMode?, List<GlobalAuditLogEntry>>(null, emptyList()))
    } else {
      globalAuditRepository.observeForEntity(
        entityType = AuditEntityType.COMMUTE_MODE,
        entityId = mode.id
      ).combine(flowOf(mode)) { entries, current -> Pair(current, entries) }
    }
  }

  private val auditStateFlow = combine(
    inspectedRecordAuditFlow,
    inspectedPlaceAuditFlow,
    inspectedModeAuditFlow
  ) { recordAudit, placeAudit, modeAudit ->
    CommuteAuditInspection(
      record = recordAudit.first,
      recordEntries = recordAudit.second,
      place = placeAudit.first,
      placeEntries = placeAudit.second,
      mode = modeAudit.first,
      modeEntries = modeAudit.second
    )
  }

  private val queryAndMessagesFlow = combine(
    searchQueryFlow,
    feedbackFlow,
    warningFlow,
    errorFlow
  ) { query, feedback, warning, error ->
    CommuteQueryAndMessages(
      searchQuery = query,
      feedbackMessage = feedback,
      warningMessage = warning,
      errorMessage = error
    )
  }

  val uiState: StateFlow<CommuteUiState> = combine(
    profileSelectionFlow,
    lookupsFlow,
    displayedRecordsFlow,
    selectedRecordsFlow,
    combine(queryAndMessagesFlow, auditStateFlow) { qm, a -> Pair(qm, a) }
  ) { selection, lookups, displayedRecords, selectedRecords, qmAndAudit ->
    val qm = qmAndAudit.first
    val audit = qmAndAudit.second

    val displayedZone = selection.displayedProfile?.let {
      DateTimeUtils.parseZoneIdOrDefault(it.timeZoneId, clockProvider.deviceZoneId())
    } ?: clockProvider.deviceZoneId()
    val profileToday = clockProvider.todayIn(displayedZone)

    val selectedZone = selection.selectedProfile?.let {
      DateTimeUtils.parseZoneIdOrDefault(it.timeZoneId, clockProvider.deviceZoneId())
    } ?: clockProvider.deviceZoneId()
    val selectedToday = clockProvider.todayIn(selectedZone)

    val normalizedQuery = qm.searchQuery.trim().lowercase(Locale.ROOT)
    val filteredRecords = if (normalizedQuery.isEmpty()) {
      displayedRecords
    } else {
      displayedRecords.filter { rec ->
        matchesQuery(rec, normalizedQuery)
      }
    }

    val todayRecordDisplayed = displayedRecords.firstOrNull { it.travelDate == profileToday }
    val todayRecordSelected = selectedRecords.firstOrNull { it.travelDate == selectedToday }

    CommuteUiState(
      allProfiles = selection.allProfiles,
      selectedProfile = selection.selectedProfile,
      displayedProfile = selection.displayedProfile,
      isFilteredToOtherProfile = selection.isFilteredToOther,
      profileToday = profileToday,
      allPlaces = lookups.places,
      activePlaces = lookups.places.filter { !it.isArchived },
      allModes = lookups.modes,
      activeModes = lookups.modes.filter { !it.isArchived },
      allRecordsForDisplayedProfile = displayedRecords,
      filteredRecords = filteredRecords,
      todayRecordForDisplayedProfile = todayRecordDisplayed,
      searchQuery = qm.searchQuery,
      todaySummary = CommuteTodaySummary(
        profileName = selection.selectedProfile?.employerName,
        todayDate = selectedToday,
        todayRecord = todayRecordSelected,
        totalLoggedDays = selectedRecords.size
      ),
      inspectedAuditRecord = audit.record,
      inspectedRecordAuditEntries = audit.recordEntries,
      inspectedAuditPlace = audit.place,
      inspectedPlaceAuditEntries = audit.placeEntries,
      inspectedAuditMode = audit.mode,
      inspectedModeAuditEntries = audit.modeEntries,
      preferences = selection.preferences,
      feedbackMessage = qm.feedbackMessage,
      warningMessage = qm.warningMessage,
      errorMessage = qm.errorMessage
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = CommuteUiState(
      profileToday = clockProvider.todayIn(clockProvider.deviceZoneId())
    )
  )

  fun setFilterProfile(profileId: Long?) {
    filterProfileIdFlow.value = profileId
  }

  fun setSearchQuery(query: String) {
    searchQueryFlow.value = query
  }

  fun clearMessages() {
    feedbackFlow.value = null
    warningFlow.value = null
    errorFlow.value = null
  }

  fun openAuditForRecord(record: DailyCommuteRecord) {
    inspectedAuditRecordFlow.value = record
  }

  fun dismissRecordAuditDialog() {
    inspectedAuditRecordFlow.value = null
  }

  fun openAuditForPlace(place: CommutePlace) {
    inspectedAuditPlaceFlow.value = place
  }

  fun dismissPlaceAuditDialog() {
    inspectedAuditPlaceFlow.value = null
  }

  fun openAuditForMode(mode: CommuteMode) {
    inspectedAuditModeFlow.value = mode
  }

  fun dismissModeAuditDialog() {
    inspectedAuditModeFlow.value = null
  }

  fun saveDailyCommute(
    recordId: Long?,
    workProfileId: Long,
    travelDate: LocalDate,
    outbound: CommuteJourneyInput?,
    returnJourney: CommuteJourneyInput?,
    auditReason: String?,
    onSaved: () -> Unit = {}
  ) {
    viewModelScope.launch {
      clearMessages()
      commuteRepository.saveDailyCommute(
        SaveDailyCommuteRequest(
          recordId = recordId,
          workProfileId = workProfileId,
          travelDate = travelDate,
          outbound = outbound,
          returnJourney = returnJourney,
          auditReason = auditReason,
          nowEpochMs = clockProvider.nowEpochMs()
        )
      ).onSuccess { outcome ->
        val verb = if (outcome.wasUpdate) "Updated" else "Saved"
        feedbackFlow.value = "$verb daily commute for ${outcome.record.travelDate}."
        if (outcome.warnings.isNotEmpty()) {
          warningFlow.value = outcome.warnings.joinToString(" ")
        }
        onSaved()
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to save daily commute."
      }
    }
  }

  fun deleteDailyCommute(
    recordId: Long,
    auditReason: String,
    onDeleted: () -> Unit = {}
  ) {
    viewModelScope.launch {
      clearMessages()
      commuteRepository.deleteDailyCommute(
        recordId = recordId,
        auditReason = auditReason,
        nowEpochMs = clockProvider.nowEpochMs()
      ).onSuccess { removed ->
        feedbackFlow.value = "Removed commute log for ${removed.travelDate}. Audit snapshot preserved."
        onDeleted()
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to remove commute log."
      }
    }
  }

  fun addPlace(name: String, onResult: (Result<CommutePlace>) -> Unit = {}) {
    viewModelScope.launch {
      clearMessages()
      val result = commuteRepository.addPlace(name = name, nowEpochMs = clockProvider.nowEpochMs())
      result.onSuccess { place ->
        feedbackFlow.value = "Added saved place '${place.name}'."
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to add saved place."
      }
      onResult(result)
    }
  }

  fun renamePlace(placeId: Long, newName: String, onResult: (Result<CommutePlace>) -> Unit = {}) {
    viewModelScope.launch {
      clearMessages()
      val result = commuteRepository.renamePlace(
        placeId = placeId,
        newName = newName,
        nowEpochMs = clockProvider.nowEpochMs()
      )
      result.onSuccess { place ->
        feedbackFlow.value = "Renamed saved place to '${place.name}'."
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to rename saved place."
      }
      onResult(result)
    }
  }

  fun archivePlace(placeId: Long, onResult: (Result<CommutePlace>) -> Unit = {}) {
    viewModelScope.launch {
      clearMessages()
      val result = commuteRepository.archivePlace(
        placeId = placeId,
        nowEpochMs = clockProvider.nowEpochMs()
      )
      result.onSuccess { place ->
        feedbackFlow.value = "Archived saved place '${place.name}'. Past commute logs remain intact."
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to archive saved place."
      }
      onResult(result)
    }
  }

  fun restorePlace(placeId: Long, onResult: (Result<CommutePlace>) -> Unit = {}) {
    viewModelScope.launch {
      clearMessages()
      val result = commuteRepository.restorePlace(
        placeId = placeId,
        nowEpochMs = clockProvider.nowEpochMs()
      )
      result.onSuccess { place ->
        feedbackFlow.value = "Restored saved place '${place.name}'."
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to restore saved place."
      }
      onResult(result)
    }
  }

  fun addMode(name: String, onResult: (Result<CommuteMode>) -> Unit = {}) {
    viewModelScope.launch {
      clearMessages()
      val result = commuteRepository.addMode(name = name, nowEpochMs = clockProvider.nowEpochMs())
      result.onSuccess { mode ->
        feedbackFlow.value = "Added travel mode '${mode.name}'."
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to add travel mode."
      }
      onResult(result)
    }
  }

  fun renameMode(modeId: Long, newName: String, onResult: (Result<CommuteMode>) -> Unit = {}) {
    viewModelScope.launch {
      clearMessages()
      val result = commuteRepository.renameMode(
        modeId = modeId,
        newName = newName,
        nowEpochMs = clockProvider.nowEpochMs()
      )
      result.onSuccess { mode ->
        feedbackFlow.value = "Renamed travel mode to '${mode.name}'."
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to rename travel mode."
      }
      onResult(result)
    }
  }

  fun archiveMode(modeId: Long, onResult: (Result<CommuteMode>) -> Unit = {}) {
    viewModelScope.launch {
      clearMessages()
      val result = commuteRepository.archiveMode(
        modeId = modeId,
        nowEpochMs = clockProvider.nowEpochMs()
      )
      result.onSuccess { mode ->
        feedbackFlow.value = "Archived travel mode '${mode.name}'. Past commute logs remain intact."
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to archive travel mode."
      }
      onResult(result)
    }
  }

  fun restoreMode(modeId: Long, onResult: (Result<CommuteMode>) -> Unit = {}) {
    viewModelScope.launch {
      clearMessages()
      val result = commuteRepository.restoreMode(
        modeId = modeId,
        nowEpochMs = clockProvider.nowEpochMs()
      )
      result.onSuccess { mode ->
        feedbackFlow.value = "Restored travel mode '${mode.name}'."
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to restore travel mode."
      }
      onResult(result)
    }
  }

  private fun matchesQuery(record: DailyCommuteRecord, query: String): Boolean {
    if (record.travelDate.toString().lowercase(Locale.ROOT).contains(query)) return true
    val legs = listOfNotNull(record.outbound, record.returnJourney)
    return legs.any { leg ->
      leg.pickupNameSnapshot.lowercase(Locale.ROOT).contains(query) ||
        leg.dropNameSnapshot.lowercase(Locale.ROOT).contains(query) ||
        leg.modeNameSnapshot.lowercase(Locale.ROOT).contains(query) ||
        (leg.providerOrPerson?.lowercase(Locale.ROOT)?.contains(query) == true) ||
        (leg.notes?.lowercase(Locale.ROOT)?.contains(query) == true)
    }
  }

  class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return CommuteViewModel(
        workProfileRepository = container.workProfileRepository,
        commuteRepository = container.commuteRepository,
        auditRepository = container.auditRepository,
        globalAuditRepository = container.globalAuditRepository,
        userPreferencesDataStore = container.userPreferences,
        clockProvider = container.clockProvider
      ) as T
    }
  }
}

private data class CommuteProfileSelection(
  val allProfiles: List<WorkProfile> = emptyList(),
  val selectedProfile: WorkProfile? = null,
  val displayedProfile: WorkProfile? = null,
  val isFilteredToOther: Boolean = false,
  val preferences: UserPreferences = UserPreferences()
)

private data class CommuteLookups(
  val places: List<CommutePlace> = emptyList(),
  val modes: List<CommuteMode> = emptyList()
)

private data class CommuteQueryAndMessages(
  val searchQuery: String = "",
  val feedbackMessage: String? = null,
  val warningMessage: String? = null,
  val errorMessage: String? = null
)

private data class CommuteAuditInspection(
  val record: DailyCommuteRecord? = null,
  val recordEntries: List<AuditLogEntry> = emptyList(),
  val place: CommutePlace? = null,
  val placeEntries: List<GlobalAuditLogEntry> = emptyList(),
  val mode: CommuteMode? = null,
  val modeEntries: List<GlobalAuditLogEntry> = emptyList()
)

package com.example.ui.kit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.time.ClockProvider
import com.example.data.local.prefs.UserPreferences
import com.example.data.local.prefs.UserPreferencesDataStore
import com.example.data.repository.AddKitItemRequest
import com.example.data.repository.AuditRepository
import com.example.data.repository.GlobalAuditRepository
import com.example.data.repository.KitRepository
import com.example.data.repository.UpdateKitItemRequest
import com.example.data.repository.WorkProfileRepository
import com.example.domain.kit.KitItem
import com.example.domain.kit.KitItemWithLocation
import com.example.domain.kit.KitLocation
import com.example.domain.kit.KitValidator
import com.example.domain.model.AuditEntityType
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.GlobalAuditLogEntry
import com.example.domain.model.WorkProfile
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

data class KitLocationCount(
  val location: KitLocation,
  val itemCount: Int
)

data class KitTodaySummary(
  val profileName: String? = null,
  val totalItems: Int = 0,
  val locationCounts: List<KitLocationCount> = emptyList()
)

data class KitUiState(
  val allProfiles: List<WorkProfile> = emptyList(),
  val selectedProfile: WorkProfile? = null,
  val displayedProfile: WorkProfile? = null,
  val isFilteredToOtherProfile: Boolean = false,
  val allLocations: List<KitLocation> = emptyList(),
  val activeLocations: List<KitLocation> = emptyList(),
  val visibleFilterLocations: List<KitLocation> = emptyList(),
  val allItemsForDisplayedProfile: List<KitItemWithLocation> = emptyList(),
  val filteredItems: List<KitItemWithLocation> = emptyList(),
  val countByLocationId: Map<Long, Int> = emptyMap(),
  val searchQuery: String = "",
  val selectedLocationFilterId: Long? = null,
  val todaySummary: KitTodaySummary = KitTodaySummary(),
  val inspectedAuditItem: KitItem? = null,
  val inspectedAuditEntries: List<AuditLogEntry> = emptyList(),
  val inspectedAuditLocation: KitLocation? = null,
  val inspectedLocationAuditEntries: List<GlobalAuditLogEntry> = emptyList(),
  val preferences: UserPreferences = UserPreferences(),
  val feedbackMessage: String? = null,
  val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class KitViewModel(
  private val workProfileRepository: WorkProfileRepository,
  private val kitRepository: KitRepository,
  private val auditRepository: AuditRepository,
  private val globalAuditRepository: GlobalAuditRepository,
  private val userPreferencesDataStore: UserPreferencesDataStore,
  private val clockProvider: ClockProvider
) : ViewModel() {

  private val filterProfileIdFlow = MutableStateFlow<Long?>(null)
  private val searchQueryFlow = MutableStateFlow("")
  private val selectedLocationFilterIdFlow = MutableStateFlow<Long?>(null)
  private val inspectedAuditItemFlow = MutableStateFlow<KitItem?>(null)
  private val inspectedAuditLocationFlow = MutableStateFlow<KitLocation?>(null)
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
    KitProfileSelection(
      allProfiles = allProfiles,
      selectedProfile = selected,
      displayedProfile = displayed,
      isFilteredToOther = explicitFilter != null && explicitFilter.id != selected?.id,
      preferences = prefs
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = KitProfileSelection()
  )

  private val displayedItemsFlow = profileSelectionFlow.flatMapLatest { selection ->
    val displayed = selection.displayedProfile
    if (displayed == null) {
      flowOf(emptyList())
    } else {
      kitRepository.observeItemsWithLocations(displayed.id)
    }
  }

  private val selectedProfileItemsFlow = profileSelectionFlow.flatMapLatest { selection ->
    val selected = selection.selectedProfile
    if (selected == null) {
      flowOf(emptyList())
    } else {
      kitRepository.observeItemsWithLocations(selected.id)
    }
  }

  private val inspectedItemAuditFlow = inspectedAuditItemFlow.flatMapLatest { item ->
    if (item == null) {
      flowOf(Pair<KitItem?, List<AuditLogEntry>>(null, emptyList()))
    } else {
      auditRepository.observeForEntity(
        workProfileId = item.workProfileId,
        entityType = AuditEntityType.KIT_ITEM,
        entityId = item.id
      ).combine(flowOf(item)) { entries, current ->
        Pair(current, entries)
      }
    }
  }

  private val inspectedLocationAuditFlow = inspectedAuditLocationFlow.flatMapLatest { location ->
    if (location == null) {
      flowOf(Pair<KitLocation?, List<GlobalAuditLogEntry>>(null, emptyList()))
    } else {
      globalAuditRepository.observeForEntity(
        entityType = AuditEntityType.KIT_LOCATION,
        entityId = location.id
      ).combine(flowOf(location)) { entries, current ->
        Pair(current, entries)
      }
    }
  }

  private val filterStateFlow = combine(
    searchQueryFlow,
    selectedLocationFilterIdFlow,
    feedbackFlow,
    errorFlow
  ) { query, locFilterId, feedback, error ->
    KitFilterAndMessages(
      searchQuery = query,
      selectedLocationFilterId = locFilterId,
      feedbackMessage = feedback,
      errorMessage = error
    )
  }

  private val auditStateFlow = combine(
    inspectedItemAuditFlow,
    inspectedLocationAuditFlow
  ) { itemAudit, locationAudit ->
    KitAuditInspection(
      item = itemAudit.first,
      itemEntries = itemAudit.second,
      location = locationAudit.first,
      locationEntries = locationAudit.second
    )
  }

  val uiState: StateFlow<KitUiState> = combine(
    profileSelectionFlow,
    kitRepository.observeAllLocations(),
    displayedItemsFlow,
    selectedProfileItemsFlow,
    combine(filterStateFlow, auditStateFlow) { f, a -> Pair(f, a) }
  ) { selection, allLocations, displayedItems, selectedItems, filterAndAudit ->
    val filterMsg = filterAndAudit.first
    val audit = filterAndAudit.second

    val activeLocations = allLocations.filter { !it.isArchived }
    val rawDisplayedItems = displayedItems.map { it.item }
    val visibleFilters = KitValidator.visibleFilterLocations(allLocations, rawDisplayedItems)
    val effectiveLocationFilterId = filterMsg.selectedLocationFilterId?.takeIf { id ->
      visibleFilters.any { it.id == id }
    }

    val filteredRawIds = KitValidator.filterItems(
      items = rawDisplayedItems,
      query = filterMsg.searchQuery,
      locationIdFilter = effectiveLocationFilterId
    ).map { it.id }.toSet()

    val filteredItems = displayedItems.filter { it.item.id in filteredRawIds }
    val countByLocationId = displayedItems.groupingBy { it.item.currentLocationId }.eachCount()

    val selectedCountsByLoc = selectedItems.groupingBy { it.item.currentLocationId }.eachCount()
    val todayLocationCounts = KitValidator.visibleFilterLocations(
      allLocations = allLocations,
      items = selectedItems.map { it.item }
    ).mapNotNull { loc ->
      val count = selectedCountsByLoc[loc.id] ?: 0
      if (count > 0) KitLocationCount(location = loc, itemCount = count) else null
    }

    KitUiState(
      allProfiles = selection.allProfiles,
      selectedProfile = selection.selectedProfile,
      displayedProfile = selection.displayedProfile,
      isFilteredToOtherProfile = selection.isFilteredToOther,
      allLocations = allLocations,
      activeLocations = activeLocations,
      visibleFilterLocations = visibleFilters,
      allItemsForDisplayedProfile = displayedItems,
      filteredItems = filteredItems,
      countByLocationId = countByLocationId,
      searchQuery = filterMsg.searchQuery,
      selectedLocationFilterId = effectiveLocationFilterId,
      todaySummary = KitTodaySummary(
        profileName = selection.selectedProfile?.employerName,
        totalItems = selectedItems.size,
        locationCounts = todayLocationCounts
      ),
      inspectedAuditItem = audit.item,
      inspectedAuditEntries = audit.itemEntries,
      inspectedAuditLocation = audit.location,
      inspectedLocationAuditEntries = audit.locationEntries,
      preferences = selection.preferences,
      feedbackMessage = filterMsg.feedbackMessage,
      errorMessage = filterMsg.errorMessage
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = KitUiState()
  )

  fun setFilterProfile(profileId: Long?) {
    filterProfileIdFlow.value = profileId
    selectedLocationFilterIdFlow.value = null
  }

  fun setSearchQuery(query: String) {
    searchQueryFlow.value = query
  }

  fun setLocationFilter(locationId: Long?) {
    selectedLocationFilterIdFlow.value = locationId
  }

  fun clearMessages() {
    feedbackFlow.value = null
    errorFlow.value = null
  }

  fun openAuditForItem(item: KitItem) {
    inspectedAuditItemFlow.value = item
  }

  fun dismissItemAuditDialog() {
    inspectedAuditItemFlow.value = null
  }

  fun openAuditForLocation(location: KitLocation) {
    inspectedAuditLocationFlow.value = location
  }

  fun dismissLocationAuditDialog() {
    inspectedAuditLocationFlow.value = null
  }

  fun addItem(
    workProfileId: Long,
    name: String,
    description: String?,
    issuedBy: String?,
    issueDate: LocalDate?,
    currentLocationId: Long,
    auditReason: String?,
    onSaved: () -> Unit = {}
  ) {
    viewModelScope.launch {
      clearMessages()
      kitRepository.addItem(
        AddKitItemRequest(
          workProfileId = workProfileId,
          name = name,
          description = description,
          issuedBy = issuedBy,
          issueDate = issueDate,
          currentLocationId = currentLocationId,
          auditReason = auditReason,
          nowEpochMs = clockProvider.nowEpochMs()
        )
      ).onSuccess { saved ->
        feedbackFlow.value = "Added kit item '${saved.name}'."
        onSaved()
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to add kit item."
      }
    }
  }

  fun updateItem(
    itemId: Long,
    name: String,
    description: String?,
    issuedBy: String?,
    issueDate: LocalDate?,
    currentLocationId: Long,
    auditReason: String?,
    onSaved: () -> Unit = {}
  ) {
    viewModelScope.launch {
      clearMessages()
      kitRepository.updateItem(
        UpdateKitItemRequest(
          itemId = itemId,
          name = name,
          description = description,
          issuedBy = issuedBy,
          issueDate = issueDate,
          currentLocationId = currentLocationId,
          auditReason = auditReason,
          nowEpochMs = clockProvider.nowEpochMs()
        )
      ).onSuccess { updated ->
        feedbackFlow.value = "Updated kit item '${updated.name}'."
        onSaved()
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to update kit item."
      }
    }
  }

  fun moveItemLocation(itemId: Long, newLocationId: Long) {
    viewModelScope.launch {
      clearMessages()
      val targetName = uiState.value.allLocations.firstOrNull { it.id == newLocationId }?.name
      kitRepository.moveItemLocation(
        itemId = itemId,
        newLocationId = newLocationId,
        nowEpochMs = clockProvider.nowEpochMs()
      ).onSuccess { moved ->
        feedbackFlow.value = if (targetName != null) {
          "Moved '${moved.name}' to $targetName."
        } else {
          "Updated location for '${moved.name}'."
        }
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to move kit item."
      }
    }
  }

  fun deleteItem(
    itemId: Long,
    auditReason: String,
    onDeleted: () -> Unit = {}
  ) {
    viewModelScope.launch {
      clearMessages()
      kitRepository.deleteItem(
        itemId = itemId,
        auditReason = auditReason,
        nowEpochMs = clockProvider.nowEpochMs()
      ).onSuccess { removed ->
        feedbackFlow.value = "Removed kit item '${removed.name}'. Audit snapshot preserved."
        onDeleted()
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to remove kit item."
      }
    }
  }

  fun addLocation(
    name: String,
    onResult: (Result<KitLocation>) -> Unit = {}
  ) {
    viewModelScope.launch {
      clearMessages()
      val result = kitRepository.addLocation(
        name = name,
        nowEpochMs = clockProvider.nowEpochMs()
      )
      result.onSuccess { loc ->
        feedbackFlow.value = "Added shared location '${loc.name}'."
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to add kit location."
      }
      onResult(result)
    }
  }

  fun renameLocation(
    locationId: Long,
    newName: String,
    onResult: (Result<KitLocation>) -> Unit = {}
  ) {
    viewModelScope.launch {
      clearMessages()
      val result = kitRepository.renameLocation(
        locationId = locationId,
        newName = newName,
        nowEpochMs = clockProvider.nowEpochMs()
      )
      result.onSuccess { loc ->
        feedbackFlow.value = "Renamed shared location to '${loc.name}'."
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to rename kit location."
      }
      onResult(result)
    }
  }

  fun archiveLocation(
    locationId: Long,
    onResult: (Result<KitLocation>) -> Unit = {}
  ) {
    viewModelScope.launch {
      clearMessages()
      val result = kitRepository.archiveLocation(
        locationId = locationId,
        nowEpochMs = clockProvider.nowEpochMs()
      )
      result.onSuccess { loc ->
        feedbackFlow.value = "Archived location '${loc.name}'. Existing items keep their reference."
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to archive kit location."
      }
      onResult(result)
    }
  }

  fun restoreLocation(
    locationId: Long,
    onResult: (Result<KitLocation>) -> Unit = {}
  ) {
    viewModelScope.launch {
      clearMessages()
      val result = kitRepository.restoreLocation(
        locationId = locationId,
        nowEpochMs = clockProvider.nowEpochMs()
      )
      result.onSuccess { loc ->
        feedbackFlow.value = "Restored shared location '${loc.name}'."
      }.onFailure { err ->
        errorFlow.value = err.message ?: "Unable to restore kit location."
      }
      onResult(result)
    }
  }

  class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return KitViewModel(
        workProfileRepository = container.workProfileRepository,
        kitRepository = container.kitRepository,
        auditRepository = container.auditRepository,
        globalAuditRepository = container.globalAuditRepository,
        userPreferencesDataStore = container.userPreferences,
        clockProvider = container.clockProvider
      ) as T
    }
  }
}

private data class KitProfileSelection(
  val allProfiles: List<WorkProfile> = emptyList(),
  val selectedProfile: WorkProfile? = null,
  val displayedProfile: WorkProfile? = null,
  val isFilteredToOther: Boolean = false,
  val preferences: UserPreferences = UserPreferences()
)

private data class KitFilterAndMessages(
  val searchQuery: String = "",
  val selectedLocationFilterId: Long? = null,
  val feedbackMessage: String? = null,
  val errorMessage: String? = null
)

private data class KitAuditInspection(
  val item: KitItem? = null,
  val itemEntries: List<AuditLogEntry> = emptyList(),
  val location: KitLocation? = null,
  val locationEntries: List<GlobalAuditLogEntry> = emptyList()
)

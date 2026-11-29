package com.example.domain.kit

import java.time.LocalDate
import java.util.Locale

sealed class KitValidationResult {
  data object Valid : KitValidationResult()
  data class Invalid(val message: String) : KitValidationResult()
}

/**
 * Pure Kotlin validation and filtering rules for Personal Kit & Tools Tracker.
 */
object KitValidator {

  fun normalizeOptionalText(raw: String?): String? =
    raw?.trim()?.ifEmpty { null }

  fun parseOptionalIsoDate(raw: String?): Result<LocalDate?> {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return Result.success(null)
    return runCatching { LocalDate.parse(trimmed) }
      .recoverCatching {
        throw IllegalArgumentException("Issue date must be in YYYY-MM-DD format.")
      }
  }

  fun validateItemInput(
    name: String,
    currentLocation: KitLocation?,
    allowArchivedLocationIfUnchanged: Boolean = false,
    existingLocationId: Long? = null
  ): KitValidationResult {
    if (name.trim().isEmpty()) {
      return KitValidationResult.Invalid("Item name is required.")
    }
    if (currentLocation == null) {
      return KitValidationResult.Invalid("Select a current location for this item.")
    }
    val keepingExistingArchived = allowArchivedLocationIfUnchanged &&
      existingLocationId != null &&
      currentLocation.id == existingLocationId
    if (currentLocation.isArchived && !keepingExistingArchived) {
      return KitValidationResult.Invalid(
        "Location '${currentLocation.name}' is archived. Choose an active location."
      )
    }
    return KitValidationResult.Valid
  }

  fun validateLocationName(
    name: String,
    existingLocations: List<KitLocation>,
    excludeLocationId: Long? = null
  ): KitValidationResult {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) {
      return KitValidationResult.Invalid("Location name cannot be blank.")
    }
    val normalized = trimmed.lowercase(Locale.ROOT)
    val duplicate = existingLocations.any { loc ->
      !loc.isArchived &&
        (excludeLocationId == null || loc.id != excludeLocationId) &&
        loc.name.trim().lowercase(Locale.ROOT) == normalized
    }
    if (duplicate) {
      return KitValidationResult.Invalid("An active location named '$trimmed' already exists.")
    }
    return KitValidationResult.Valid
  }

  fun validateArchiveLocation(
    target: KitLocation,
    allLocations: List<KitLocation>
  ): KitValidationResult {
    if (target.isArchived) {
      return KitValidationResult.Invalid("Location '${target.name}' is already removed.")
    }
    val activeCount = allLocations.count { !it.isArchived }
    if (activeCount <= 1) {
      return KitValidationResult.Invalid(
        "Cannot remove the last active Kit Location. At least one active location is required."
      )
    }
    return KitValidationResult.Valid
  }

  /**
   * Filters items by case-insensitive item name substring and optional exact location ID
   * (supports filtering by both active and archived locations).
   */
  fun filterItems(
    items: List<KitItem>,
    query: String,
    locationIdFilter: Long?
  ): List<KitItem> {
    val normalizedQuery = query.trim().lowercase(Locale.ROOT)
    return items.filter { item ->
      val matchesName = normalizedQuery.isEmpty() ||
        item.name.lowercase(Locale.ROOT).contains(normalizedQuery)
      val matchesLocation = locationIdFilter == null || item.currentLocationId == locationIdFilter
      matchesName && matchesLocation
    }
  }

  /**
   * Returns locations to display in the Kit filter bar: all active locations plus any archived
   * location that still has at least one assigned item, keeping active locations first.
   */
  fun visibleFilterLocations(
    allLocations: List<KitLocation>,
    items: List<KitItem>
  ): List<KitLocation> {
    val referencedLocationIds = items.map { it.currentLocationId }.toSet()
    return allLocations
      .filter { !it.isArchived || it.id in referencedLocationIds }
      .sortedWith(
        compareBy<KitLocation>(
          { it.isArchived },
          { it.sortOrder },
          { it.name.lowercase(Locale.ROOT) },
          { it.id }
        )
      )
  }
}

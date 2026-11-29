package com.example.domain.commute

import java.util.Locale

data class CommuteJourneyInput(
  val pickupPlaceId: Long?,
  val dropPlaceId: Long?,
  val modeId: Long?,
  val providerOrPerson: String? = null,
  val notes: String? = null
)

sealed class CommuteValidationResult {
  data class Valid(val warnings: List<String> = emptyList()) : CommuteValidationResult()
  data class Invalid(val message: String) : CommuteValidationResult()
}

/**
 * Pure Kotlin validation rules for Daily Pickup & Drop / Commute Tracker.
 */
object CommuteValidator {

  fun normalizeOptionalText(raw: String?): String? =
    raw?.trim()?.ifEmpty { null }

  /**
   * Validates a daily commute entry with independently optional Outbound and Return journeys.
   * - Requires at least one journey (Outbound or Return).
   * - Any included journey must specify pickupPlaceId, dropPlaceId, and modeId.
   * - Identical pickup and drop points are ALLOWED and produce a non-blocking warning.
   */
  fun validateDailyCommute(
    outbound: CommuteJourneyInput?,
    returnJourney: CommuteJourneyInput?
  ): CommuteValidationResult {
    if (outbound == null && returnJourney == null) {
      return CommuteValidationResult.Invalid(
        "Record at least an Outbound or a Return journey."
      )
    }

    val warnings = mutableListOf<String>()
    outbound?.let { leg ->
      val legResult = validateJourneyLeg(leg, label = "Outbound")
      if (legResult is CommuteValidationResult.Invalid) return legResult
      if (legResult is CommuteValidationResult.Valid) warnings.addAll(legResult.warnings)
    }
    returnJourney?.let { leg ->
      val legResult = validateJourneyLeg(leg, label = "Return")
      if (legResult is CommuteValidationResult.Invalid) return legResult
      if (legResult is CommuteValidationResult.Valid) warnings.addAll(legResult.warnings)
    }
    return CommuteValidationResult.Valid(warnings = warnings)
  }

  private fun validateJourneyLeg(
    leg: CommuteJourneyInput,
    label: String
  ): CommuteValidationResult {
    if (leg.pickupPlaceId == null) {
      return CommuteValidationResult.Invalid("$label journey requires a pickup point.")
    }
    if (leg.dropPlaceId == null) {
      return CommuteValidationResult.Invalid("$label journey requires a drop point.")
    }
    if (leg.modeId == null) {
      return CommuteValidationResult.Invalid("$label journey requires a travel mode.")
    }
    val warnings = if (leg.pickupPlaceId == leg.dropPlaceId) {
      listOf("$label pickup and drop are the same saved place.")
    } else {
      emptyList()
    }
    return CommuteValidationResult.Valid(warnings = warnings)
  }

  fun validatePlaceName(
    name: String,
    existingPlaces: List<CommutePlace>,
    excludePlaceId: Long? = null
  ): CommuteValidationResult {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) {
      return CommuteValidationResult.Invalid("Saved place name cannot be blank.")
    }
    val normalized = trimmed.lowercase(Locale.ROOT)
    val duplicate = existingPlaces.any { place ->
      !place.isArchived &&
        (excludePlaceId == null || place.id != excludePlaceId) &&
        place.name.trim().lowercase(Locale.ROOT) == normalized
    }
    if (duplicate) {
      return CommuteValidationResult.Invalid("An active saved place named '$trimmed' already exists.")
    }
    return CommuteValidationResult.Valid()
  }

  fun validateModeName(
    name: String,
    existingModes: List<CommuteMode>,
    excludeModeId: Long? = null
  ): CommuteValidationResult {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) {
      return CommuteValidationResult.Invalid("Travel mode name cannot be blank.")
    }
    val normalized = trimmed.lowercase(Locale.ROOT)
    val duplicate = existingModes.any { mode ->
      !mode.isArchived &&
        (excludeModeId == null || mode.id != excludeModeId) &&
        mode.name.trim().lowercase(Locale.ROOT) == normalized
    }
    if (duplicate) {
      return CommuteValidationResult.Invalid("An active travel mode named '$trimmed' already exists.")
    }
    return CommuteValidationResult.Valid()
  }

  fun validateArchivePlace(
    target: CommutePlace,
    allPlaces: List<CommutePlace>
  ): CommuteValidationResult {
    if (target.isArchived) {
      return CommuteValidationResult.Invalid("Saved place '${target.name}' is already removed.")
    }
    val activeCount = allPlaces.count { !it.isArchived }
    if (activeCount <= 1) {
      return CommuteValidationResult.Invalid(
        "Cannot remove the last active Saved Place. At least one active place is required."
      )
    }
    return CommuteValidationResult.Valid()
  }

  fun validateArchiveMode(
    target: CommuteMode,
    allModes: List<CommuteMode>
  ): CommuteValidationResult {
    if (target.isArchived) {
      return CommuteValidationResult.Invalid("Travel mode '${target.name}' is already removed.")
    }
    val activeCount = allModes.count { !it.isArchived }
    if (activeCount <= 1) {
      return CommuteValidationResult.Invalid(
        "Cannot remove the last active Travel Mode. At least one active travel mode is required."
      )
    }
    return CommuteValidationResult.Valid()
  }
}

package com.example.domain

import com.example.domain.commute.CommuteDefaultSeeds
import com.example.domain.commute.CommuteJourneyInput
import com.example.domain.commute.CommuteMode
import com.example.domain.commute.CommutePlace
import com.example.domain.commute.CommuteValidationResult
import com.example.domain.commute.CommuteValidator
import com.example.domain.kit.KitDefaultSeeds
import com.example.domain.kit.KitItem
import com.example.domain.kit.KitLocation
import com.example.domain.kit.KitValidationResult
import com.example.domain.kit.KitValidator
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KitAndCommuteValidatorTest {

  private val locker = KitLocation(1L, "Locker", "LOCKER", 1, false, 1L, 1L)
  private val bag = KitLocation(2L, "Bag", "BAG", 2, false, 1L, 1L)
  private val archivedOldDesk = KitLocation(3L, "Old Desk", null, 5, true, 1L, 1L)

  private val ottakalmandapam = CommutePlace(1L, "Ottakalmandapam", "OTTAKALMANDAPAM", 1, false, 1L, 1L)
  private val karpagam = CommutePlace(3L, "Karpagam", "KARPAGAM", 3, false, 1L, 1L)
  private val office = CommutePlace(4L, "Office", "OFFICE", 4, false, 1L, 1L)
  private val archivedStop = CommutePlace(5L, "Old Gate", null, 5, true, 1L, 1L)

  private val bus = CommuteMode(1L, "Bus", "BUS", 1, false, 1L, 1L)
  private val lift = CommuteMode(2L, "Lift", "LIFT", 2, false, 1L, 1L)
  private val walk = CommuteMode(3L, "Walk", "WALK", 3, false, 1L, 1L)

  @Test
  fun `kit item validation rejects blank name, missing location, and newly chosen archived location`() {
    assertTrue(KitValidator.validateItemInput("   ", locker) is KitValidationResult.Invalid)
    assertTrue(KitValidator.validateItemInput("ESD Shoes", null) is KitValidationResult.Invalid)
    assertTrue(KitValidator.validateItemInput("ESD Shoes", archivedOldDesk) is KitValidationResult.Invalid)

    assertEquals(KitValidationResult.Valid, KitValidator.validateItemInput("ESD Shoes", locker))
    assertEquals(
      KitValidationResult.Valid,
      KitValidator.validateItemInput(
        name = "ESD Shoes",
        currentLocation = archivedOldDesk,
        allowArchivedLocationIfUnchanged = true,
        existingLocationId = archivedOldDesk.id
      )
    )
  }

  @Test
  fun `kit optional issue date parsing and optional text normalization handle blank valid and invalid inputs`() {
    assertNull(KitValidator.normalizeOptionalText("   "))
    assertEquals("Senior A", KitValidator.normalizeOptionalText("  Senior A  "))
    assertNull(KitValidator.parseOptionalIsoDate("").getOrThrow())
    assertEquals(
      LocalDate.parse("2026-05-15"),
      KitValidator.parseOptionalIsoDate(" 2026-05-15 ").getOrThrow()
    )
    assertTrue(KitValidator.parseOptionalIsoDate("15/05/2026").isFailure)
  }

  @Test
  fun `kit location name validation rejects blank and case-insensitive active duplicates but allows archived names`() {
    val all = listOf(locker, bag, archivedOldDesk)
    assertTrue(KitValidator.validateLocationName(" ", all) is KitValidationResult.Invalid)
    assertTrue(KitValidator.validateLocationName("locker", all) is KitValidationResult.Invalid)
    assertEquals(
      KitValidationResult.Valid,
      KitValidator.validateLocationName("Locker", all, excludeLocationId = locker.id)
    )
    assertEquals(KitValidationResult.Valid, KitValidator.validateLocationName("Old Desk", all))
    assertEquals(KitValidationResult.Valid, KitValidator.validateLocationName("Car Trunk", all))
  }

  @Test
  fun `kit archive guard blocks removing last active location and permits archiving when another active exists`() {
    assertTrue(KitValidator.validateArchiveLocation(locker, listOf(locker, archivedOldDesk)) is KitValidationResult.Invalid)
    assertTrue(KitValidator.validateArchiveLocation(archivedOldDesk, listOf(locker, archivedOldDesk)) is KitValidationResult.Invalid)
    assertEquals(KitValidationResult.Valid, KitValidator.validateArchiveLocation(locker, listOf(locker, bag)))
  }

  @Test
  fun `kit search and location filter match case-insensitive name substring and include referenced archived locations`() {
    val items = listOf(
      KitItem(10L, 1L, "ESD Shoes", currentLocationId = locker.id, createdAtEpochMs = 1L, updatedAtEpochMs = 1L),
      KitItem(11L, 1L, "Safety Shoes", currentLocationId = bag.id, createdAtEpochMs = 2L, updatedAtEpochMs = 2L),
      KitItem(12L, 1L, "Apron", currentLocationId = archivedOldDesk.id, createdAtEpochMs = 3L, updatedAtEpochMs = 3L)
    )

    val shoeMatches = KitValidator.filterItems(items, query = "shoes", locationIdFilter = null)
    assertEquals(listOf(10L, 11L), shoeMatches.map { it.id })

    val archivedLocationMatches = KitValidator.filterItems(items, query = "", locationIdFilter = archivedOldDesk.id)
    assertEquals(listOf(12L), archivedLocationMatches.map { it.id })

    val unusedArchived = KitLocation(4L, "Unused Shelf", null, 6, true, 1L, 1L)
    val filterLocations = KitValidator.visibleFilterLocations(
      allLocations = listOf(unusedArchived, archivedOldDesk, bag, locker),
      items = items
    )
    assertEquals(listOf(locker.id, bag.id, archivedOldDesk.id), filterLocations.map { it.id })
  }

  @Test
  fun `commute validation rejects empty record with neither outbound nor return journey`() {
    val result = CommuteValidator.validateDailyCommute(outbound = null, returnJourney = null)
    assertTrue(result is CommuteValidationResult.Invalid)
  }

  @Test
  fun `commute validation accepts outbound-only and return-only single-journey records`() {
    val outboundOnly = CommuteValidator.validateDailyCommute(
      outbound = CommuteJourneyInput(ottakalmandapam.id, office.id, bus.id),
      returnJourney = null
    )
    assertEquals(CommuteValidationResult.Valid(emptyList()), outboundOnly)

    val returnOnly = CommuteValidator.validateDailyCommute(
      outbound = null,
      returnJourney = CommuteJourneyInput(office.id, karpagam.id, walk.id)
    )
    assertEquals(CommuteValidationResult.Valid(emptyList()), returnOnly)
  }

  @Test
  fun `commute validation rejects partially filled outbound or return leg`() {
    assertTrue(
      CommuteValidator.validateDailyCommute(
        outbound = CommuteJourneyInput(null, office.id, bus.id),
        returnJourney = null
      ) is CommuteValidationResult.Invalid
    )
    assertTrue(
      CommuteValidator.validateDailyCommute(
        outbound = CommuteJourneyInput(ottakalmandapam.id, null, bus.id),
        returnJourney = null
      ) is CommuteValidationResult.Invalid
    )
    assertTrue(
      CommuteValidator.validateDailyCommute(
        outbound = CommuteJourneyInput(ottakalmandapam.id, office.id, bus.id),
        returnJourney = CommuteJourneyInput(office.id, karpagam.id, null)
      ) is CommuteValidationResult.Invalid
    )
  }

  @Test
  fun `commute validation allows identical pickup and drop place with non-blocking warning`() {
    val result = CommuteValidator.validateDailyCommute(
      outbound = CommuteJourneyInput(office.id, office.id, walk.id),
      returnJourney = CommuteJourneyInput(karpagam.id, karpagam.id, lift.id)
    )
    assertTrue(result is CommuteValidationResult.Valid)
    val warnings = (result as CommuteValidationResult.Valid).warnings
    assertEquals(2, warnings.size)
    assertTrue(warnings[0].contains("Outbound"))
    assertTrue(warnings[1].contains("Return"))
  }

  @Test
  fun `commute validation supports independent outbound and return travel modes`() {
    val busAndLift = CommuteValidator.validateDailyCommute(
      outbound = CommuteJourneyInput(ottakalmandapam.id, office.id, bus.id),
      returnJourney = CommuteJourneyInput(office.id, ottakalmandapam.id, lift.id, providerOrPerson = "Colleague A")
    )
    assertEquals(CommuteValidationResult.Valid(emptyList()), busAndLift)

    val liftAndWalk = CommuteValidator.validateDailyCommute(
      outbound = CommuteJourneyInput(karpagam.id, office.id, lift.id),
      returnJourney = CommuteJourneyInput(office.id, karpagam.id, walk.id)
    )
    assertEquals(CommuteValidationResult.Valid(emptyList()), liftAndWalk)
  }

  @Test
  fun `commute place and travel mode name validation and last-active archive guards behave consistently`() {
    val places = listOf(ottakalmandapam, office, archivedStop)
    assertTrue(CommuteValidator.validatePlaceName("  ", places) is CommuteValidationResult.Invalid)
    assertTrue(CommuteValidator.validatePlaceName("OFFICE", places) is CommuteValidationResult.Invalid)
    assertEquals(CommuteValidationResult.Valid(), CommuteValidator.validatePlaceName("Old Gate", places))
    assertTrue(CommuteValidator.validateArchivePlace(office, listOf(office, archivedStop)) is CommuteValidationResult.Invalid)
    assertEquals(CommuteValidationResult.Valid(), CommuteValidator.validateArchivePlace(office, places))

    val modes = listOf(bus, lift)
    assertTrue(CommuteValidator.validateModeName("", modes) is CommuteValidationResult.Invalid)
    assertTrue(CommuteValidator.validateModeName("bus", modes) is CommuteValidationResult.Invalid)
    assertEquals(CommuteValidationResult.Valid(), CommuteValidator.validateModeName("Auto", modes))
    assertTrue(CommuteValidator.validateArchiveMode(bus, listOf(bus)) is CommuteValidationResult.Invalid)
    assertEquals(CommuteValidationResult.Valid(), CommuteValidator.validateArchiveMode(bus, modes))
  }

  @Test
  fun `default seeds match required initial kit locations, commute places, and travel modes`() {
    assertEquals(
      listOf("Locker", "Bag", "Home", "Office"),
      KitDefaultSeeds.INITIAL_LOCATIONS.map { it.name }
    )
    assertEquals(
      listOf("Ottakalmandapam", "Malumichampatti", "Karpagam", "Office"),
      CommuteDefaultSeeds.INITIAL_PLACES.map { it.name }
    )
    assertEquals(
      listOf("Bus", "Lift", "Walk", "Rapido"),
      CommuteDefaultSeeds.INITIAL_MODES.map { it.name }
    )
  }
}

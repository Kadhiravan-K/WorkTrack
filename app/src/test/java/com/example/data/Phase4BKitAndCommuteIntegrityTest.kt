package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.WorkTrackDatabase
import com.example.data.local.db.WorkTrackMigrations
import com.example.data.repository.AddKitItemRequest
import com.example.data.repository.AuditRepository
import com.example.data.repository.CommuteRepository
import com.example.data.repository.GlobalAuditRepository
import com.example.data.repository.KitRepository
import com.example.data.repository.SaveDailyCommuteRequest
import com.example.data.repository.UpdateKitItemRequest
import com.example.data.repository.WorkProfileRepository
import com.example.domain.commute.CommuteJourneyInput
import com.example.domain.model.AuditAction
import com.example.domain.model.AuditEntityType
import com.example.domain.model.GlobalAuditLogEntry
import com.example.domain.model.WorkProfile
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4BKitAndCommuteIntegrityTest {

  private lateinit var db: WorkTrackDatabase
  private lateinit var workProfileRepository: WorkProfileRepository
  private lateinit var kitRepository: KitRepository
  private lateinit var commuteRepository: CommuteRepository
  private lateinit var auditRepository: AuditRepository
  private lateinit var globalAuditRepository: GlobalAuditRepository

  private val baseEpochMs = Instant.parse("2026-05-20T04:00:00Z").toEpochMilli()

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, WorkTrackDatabase::class.java)
      .addCallback(WorkTrackMigrations.SEED_DEFAULTS_CALLBACK)
      .allowMainThreadQueries()
      .build()
    workProfileRepository = WorkProfileRepository(db)
    kitRepository = KitRepository(db)
    commuteRepository = CommuteRepository(db)
    auditRepository = AuditRepository(db)
    globalAuditRepository = GlobalAuditRepository(db)
  }

  @After
  fun tearDown() {
    db.close()
  }

  private suspend fun createProfile(employerName: String): Long {
    return workProfileRepository.createProfile(
      WorkProfile(
        employerName = employerName,
        timeZoneId = "Asia/Kolkata",
        joinDate = LocalDate.parse("2026-01-01"),
        createdAtEpochMs = baseEpochMs,
        updatedAtEpochMs = baseEpochMs
      )
    )
  }

  @Test
  fun `shared lookup mutations work with zero Work Profiles and write exclusively to global_audit_log_entries`() = runTest {
    assertEquals(0, db.workProfileDao().getAllProfiles().size)

    val addedLoc = kitRepository.addLocation("Desk Drawer", baseEpochMs).getOrThrow()
    val renamedLoc = kitRepository.renameLocation(addedLoc.id, "Top Drawer", baseEpochMs + 1_000L).getOrThrow()
    val archivedLoc = kitRepository.archiveLocation(renamedLoc.id, baseEpochMs + 2_000L).getOrThrow()
    val restoredLoc = kitRepository.restoreLocation(archivedLoc.id, baseEpochMs + 3_000L).getOrThrow()
    assertFalse(restoredLoc.isArchived)

    val addedPlace = commuteRepository.addPlace("Gandhipuram", baseEpochMs + 4_000L).getOrThrow()
    val renamedPlace = commuteRepository.renamePlace(addedPlace.id, "Gandhipuram Stand", baseEpochMs + 5_000L).getOrThrow()
    commuteRepository.archivePlace(renamedPlace.id, baseEpochMs + 6_000L).getOrThrow()

    val addedMode = commuteRepository.addMode("Company Van", baseEpochMs + 7_000L).getOrThrow()
    val renamedMode = commuteRepository.renameMode(addedMode.id, "Shuttle Van", baseEpochMs + 8_000L).getOrThrow()
    commuteRepository.archiveMode(renamedMode.id, baseEpochMs + 9_000L).getOrThrow()

    // Profile-scoped audit table MUST remain completely empty (no employer attribution!).
    assertEquals(0, auditRepository.observeTotalAuditCount().first())

    val locAudits = globalAuditRepository.getForEntity(AuditEntityType.KIT_LOCATION, addedLoc.id)
    assertEquals(
      listOf(AuditAction.RESTORE, AuditAction.ARCHIVE, AuditAction.UPDATE, AuditAction.CREATE),
      locAudits.map { it.action }
    )
    assertTrue(locAudits.any { it.fieldChangesJson.contains("Desk Drawer") && it.fieldChangesJson.contains("Top Drawer") })

    val placeAudits = globalAuditRepository.getForEntity(AuditEntityType.COMMUTE_PLACE, addedPlace.id)
    assertEquals(
      listOf(AuditAction.ARCHIVE, AuditAction.UPDATE, AuditAction.CREATE),
      placeAudits.map { it.action }
    )

    val modeAudits = globalAuditRepository.getForEntity(AuditEntityType.COMMUTE_MODE, addedMode.id)
    assertEquals(
      listOf(AuditAction.ARCHIVE, AuditAction.UPDATE, AuditAction.CREATE),
      modeAudits.map { it.action }
    )
  }

  @Test
  fun `prevents archiving the last active Kit Location, Commute Place, and Travel Mode without writing audit noise`() = runTest {
    val locations = kitRepository.getAllLocations()
    assertEquals(4, locations.size)
    locations.take(3).forEachIndexed { idx, loc ->
      assertTrue(kitRepository.archiveLocation(loc.id, baseEpochMs + idx * 100L).isSuccess)
    }
    val lastLoc = locations.last()
    val lastLocAuditBefore = globalAuditRepository.getForEntity(AuditEntityType.KIT_LOCATION, lastLoc.id).size
    val lastLocArchive = kitRepository.archiveLocation(lastLoc.id, baseEpochMs + 500L)
    assertTrue(lastLocArchive.isFailure)
    assertTrue(lastLocArchive.exceptionOrNull()!!.message!!.contains("last active Kit Location"))
    assertFalse(kitRepository.getLocationById(lastLoc.id)!!.isArchived)
    assertEquals(lastLocAuditBefore, globalAuditRepository.getForEntity(AuditEntityType.KIT_LOCATION, lastLoc.id).size)

    val places = commuteRepository.getAllPlaces()
    assertEquals(4, places.size)
    places.take(3).forEachIndexed { idx, place ->
      assertTrue(commuteRepository.archivePlace(place.id, baseEpochMs + 1_000L + idx * 100L).isSuccess)
    }
    val lastPlace = places.last()
    val lastPlaceArchive = commuteRepository.archivePlace(lastPlace.id, baseEpochMs + 1_500L)
    assertTrue(lastPlaceArchive.isFailure)
    assertTrue(lastPlaceArchive.exceptionOrNull()!!.message!!.contains("last active Saved Place"))
    assertEquals(0, globalAuditRepository.getForEntity(AuditEntityType.COMMUTE_PLACE, lastPlace.id).size)

    val modes = commuteRepository.getAllModes()
    assertEquals(4, modes.size)
    modes.take(3).forEachIndexed { idx, mode ->
      assertTrue(commuteRepository.archiveMode(mode.id, baseEpochMs + 2_000L + idx * 100L).isSuccess)
    }
    val lastMode = modes.last()
    val lastModeArchive = commuteRepository.archiveMode(lastMode.id, baseEpochMs + 2_500L)
    assertTrue(lastModeArchive.isFailure)
    assertTrue(lastModeArchive.exceptionOrNull()!!.message!!.contains("last active Travel Mode"))
    assertEquals(0, globalAuditRepository.getForEntity(AuditEntityType.COMMUTE_MODE, lastMode.id).size)
  }

  @Test
  fun `rejects duplicate active lookup names case-insensitively and blocks conflicting restore`() = runTest {
    val auditCountBefore = globalAuditRepository.observeAll().first().size

    assertTrue(kitRepository.addLocation("  locker  ", baseEpochMs).isFailure)
    assertTrue(commuteRepository.addPlace("OFFICE", baseEpochMs).isFailure)
    assertTrue(commuteRepository.addMode("bus", baseEpochMs).isFailure)
    assertEquals(auditCountBefore, globalAuditRepository.observeAll().first().size)

    // Archive Locker, create a fresh active "Locker", then verify restoring the archived one fails cleanly.
    val originalLocker = kitRepository.getAllLocations().first { it.name == "Locker" }
    kitRepository.archiveLocation(originalLocker.id, baseEpochMs + 100L).getOrThrow()
    val replacementLocker = kitRepository.addLocation("Locker", baseEpochMs + 200L).getOrThrow()
    assertTrue(replacementLocker.id != originalLocker.id)

    val restoreCollision = kitRepository.restoreLocation(originalLocker.id, baseEpochMs + 300L)
    assertTrue(restoreCollision.isFailure)
    assertTrue(kitRepository.getLocationById(originalLocker.id)!!.isArchived)
  }

  @Test
  fun `kit item create, edit, quick move, and delete are atomic and write profile-scoped audits only`() = runTest {
    val profileId = createProfile("Precision Works")
    val locker = kitRepository.getAllLocations().first { it.name == "Locker" }
    val bag = kitRepository.getAllLocations().first { it.name == "Bag" }

    val added = kitRepository.addItem(
      AddKitItemRequest(
        workProfileId = profileId,
        name = "  Safety Shoes  ",
        description = "Steel toe size 9",
        issuedBy = "Safety Store",
        issueDate = LocalDate.parse("2026-02-15"),
        currentLocationId = locker.id,
        nowEpochMs = baseEpochMs
      )
    ).getOrThrow()
    assertEquals("Safety Shoes", added.name)
    assertEquals(locker.id, added.currentLocationId)

    val edited = kitRepository.updateItem(
      UpdateKitItemRequest(
        itemId = added.id,
        name = "Safety Shoes (Pair)",
        description = "Steel toe size 9 - new laces",
        issuedBy = "Safety Store",
        issueDate = LocalDate.parse("2026-02-15"),
        currentLocationId = locker.id,
        nowEpochMs = baseEpochMs + 1_000L
      )
    ).getOrThrow()
    assertEquals("Safety Shoes (Pair)", edited.name)

    val moved = kitRepository.moveItemLocation(
      itemId = added.id,
      newLocationId = bag.id,
      nowEpochMs = baseEpochMs + 2_000L
    ).getOrThrow()
    assertEquals(bag.id, moved.currentLocationId)

    // Delete without audit reason MUST fail atomically and leave item intact.
    assertTrue(kitRepository.deleteItem(added.id, "   ", baseEpochMs + 3_000L).isFailure)
    assertNotNull(kitRepository.getItemById(added.id))

    // Delete with audit reason succeeds and logs removal snapshot.
    kitRepository.deleteItem(added.id, "Returned to store", baseEpochMs + 4_000L).getOrThrow()
    assertNull(kitRepository.getItemById(added.id))

    val itemAudits = auditRepository.observeForEntity(profileId, AuditEntityType.KIT_ITEM, added.id).first()
    assertEquals(
      listOf(AuditAction.CORRECT, AuditAction.UPDATE, AuditAction.UPDATE, AuditAction.CREATE),
      itemAudits.map { it.action }
    )
    assertTrue(itemAudits.first().fieldChangesJson.contains("\"removed\":true"))
    assertEquals(0, globalAuditRepository.observeAll().first().size)
  }

  @Test
  fun `kit items remain intact when their location is archived and block moving to a different archived location`() = runTest {
    val profileId = createProfile("Field Ops")
    val locker = kitRepository.getAllLocations().first { it.name == "Locker" }
    val home = kitRepository.getAllLocations().first { it.name == "Home" }
    val bag = kitRepository.getAllLocations().first { it.name == "Bag" }

    val item = kitRepository.addItem(
      AddKitItemRequest(
        workProfileId = profileId,
        name = "ID Badge",
        currentLocationId = locker.id,
        nowEpochMs = baseEpochMs
      )
    ).getOrThrow()

    // Archive Locker and Home.
    kitRepository.archiveLocation(locker.id, baseEpochMs + 100L).getOrThrow()
    kitRepository.archiveLocation(home.id, baseEpochMs + 200L).getOrThrow()

    // Item still resolves cleanly with its archived Locker assignment.
    val itemsWithLoc = kitRepository.observeItemsWithLocations(profileId).first()
    assertEquals(1, itemsWithLoc.size)
    assertEquals("Locker", itemsWithLoc.first().location.name)
    assertTrue(itemsWithLoc.first().location.isArchived)

    // Editing item description while keeping its existing archived location succeeds.
    val editedSameLoc = kitRepository.updateItem(
      UpdateKitItemRequest(
        itemId = item.id,
        name = "ID Badge",
        description = "With lanyard",
        currentLocationId = locker.id,
        nowEpochMs = baseEpochMs + 300L
      )
    )
    assertTrue(editedSameLoc.isSuccess)

    // Moving to a DIFFERENT archived location (Home) is rejected.
    val moveToOtherArchived = kitRepository.moveItemLocation(
      itemId = item.id,
      newLocationId = home.id,
      nowEpochMs = baseEpochMs + 400L
    )
    assertTrue(moveToOtherArchived.isFailure)
    assertEquals(locker.id, kitRepository.getItemById(item.id)!!.currentLocationId)

    // Adding a brand-new item at an archived location is rejected.
    val addAtArchived = kitRepository.addItem(
      AddKitItemRequest(
        workProfileId = profileId,
        name = "Helmet",
        currentLocationId = locker.id,
        nowEpochMs = baseEpochMs + 500L
      )
    )
    assertTrue(addAtArchived.isFailure)

    // Moving to an active location (Bag) succeeds.
    val movedToBag = kitRepository.moveItemLocation(
      itemId = item.id,
      newLocationId = bag.id,
      nowEpochMs = baseEpochMs + 600L
    ).getOrThrow()
    assertEquals(bag.id, movedToBag.currentLocationId)
  }

  @Test
  fun `daily commute supports outbound-only, return-only, date upsert, identical pickup-drop warning, and profile-scoped audits`() = runTest {
    val profileId = createProfile("Metro Plant")
    val otta = commuteRepository.getAllPlaces().first { it.name == "Ottakalmandapam" }
    val office = commuteRepository.getAllPlaces().first { it.name == "Office" }
    val bus = commuteRepository.getAllModes().first { it.name == "Bus" }
    val lift = commuteRepository.getAllModes().first { it.name == "Lift" }
    val date1 = LocalDate.parse("2026-05-20")
    val date2 = LocalDate.parse("2026-05-21")

    // Reject empty commute (neither outbound nor return).
    val emptyResult = commuteRepository.saveDailyCommute(
      SaveDailyCommuteRequest(
        workProfileId = profileId,
        travelDate = date1,
        outbound = null,
        returnJourney = null,
        nowEpochMs = baseEpochMs
      )
    )
    assertTrue(emptyResult.isFailure)

    // 1) Save Outbound-only record.
    val outboundOnly = commuteRepository.saveDailyCommute(
      SaveDailyCommuteRequest(
        workProfileId = profileId,
        travelDate = date1,
        outbound = CommuteJourneyInput(
          pickupPlaceId = otta.id,
          dropPlaceId = office.id,
          modeId = bus.id,
          providerOrPerson = "Route 42"
        ),
        returnJourney = null,
        nowEpochMs = baseEpochMs + 100L
      )
    ).getOrThrow()
    assertFalse(outboundOnly.wasUpdate)
    assertTrue(outboundOnly.warnings.isEmpty())
    assertNotNull(outboundOnly.record.outbound)
    assertNull(outboundOnly.record.returnJourney)

    // 2) Upsert same date adding Return leg — updates existing single row.
    val withReturn = commuteRepository.saveDailyCommute(
      SaveDailyCommuteRequest(
        workProfileId = profileId,
        travelDate = date1,
        outbound = CommuteJourneyInput(
          pickupPlaceId = otta.id,
          dropPlaceId = office.id,
          modeId = bus.id,
          providerOrPerson = "Route 42"
        ),
        returnJourney = CommuteJourneyInput(
          pickupPlaceId = office.id,
          dropPlaceId = otta.id,
          modeId = lift.id,
          providerOrPerson = "Colleague Arun"
        ),
        nowEpochMs = baseEpochMs + 200L
      )
    ).getOrThrow()
    assertTrue(withReturn.wasUpdate)
    assertEquals(outboundOnly.record.id, withReturn.record.id)
    assertEquals(1, commuteRepository.getRecordsForProfile(profileId).size)
    assertEquals("Colleague Arun", withReturn.record.returnJourney!!.providerOrPerson)

    // 3) Return-only with identical pickup & drop succeeds with non-blocking warning.
    val samePointReturn = commuteRepository.saveDailyCommute(
      SaveDailyCommuteRequest(
        workProfileId = profileId,
        travelDate = date2,
        outbound = null,
        returnJourney = CommuteJourneyInput(
          pickupPlaceId = office.id,
          dropPlaceId = office.id,
          modeId = bus.id,
          notes = "Round trip errand"
        ),
        nowEpochMs = baseEpochMs + 300L
      )
    ).getOrThrow()
    assertNull(samePointReturn.record.outbound)
    assertNotNull(samePointReturn.record.returnJourney)
    assertEquals(1, samePointReturn.warnings.size)
    assertTrue(samePointReturn.warnings.first().contains("same saved place"))

    // 4) Delete requires non-blank audit reason; succeeds when provided.
    assertTrue(commuteRepository.deleteDailyCommute(samePointReturn.record.id, "", baseEpochMs + 400L).isFailure)
    commuteRepository.deleteDailyCommute(samePointReturn.record.id, "Duplicate entry", baseEpochMs + 500L).getOrThrow()
    assertNull(commuteRepository.getRecordForDate(profileId, date2))

    val date1Audits = auditRepository.observeForEntity(profileId, AuditEntityType.DAILY_COMMUTE, outboundOnly.record.id).first()
    assertEquals(listOf(AuditAction.UPDATE, AuditAction.CREATE), date1Audits.map { it.action })
    val date2Audits = auditRepository.observeForEntity(profileId, AuditEntityType.DAILY_COMMUTE, samePointReturn.record.id).first()
    assertEquals(listOf(AuditAction.CORRECT, AuditAction.CREATE), date2Audits.map { it.action })
    assertEquals(0, globalAuditRepository.observeAll().first().size)
  }

  @Test
  fun `historical commute snapshots remain immutable after place and mode rename or archive even when adding return leg later`() = runTest {
    val profileId = createProfile("Snapshot Works")
    val otta = commuteRepository.getAllPlaces().first { it.name == "Ottakalmandapam" }
    val office = commuteRepository.getAllPlaces().first { it.name == "Office" }
    val karpagam = commuteRepository.getAllPlaces().first { it.name == "Karpagam" }
    val bus = commuteRepository.getAllModes().first { it.name == "Bus" }
    val walk = commuteRepository.getAllModes().first { it.name == "Walk" }
    val day1 = LocalDate.parse("2026-05-20")
    val day2 = LocalDate.parse("2026-05-21")

    val savedDay1 = commuteRepository.saveDailyCommute(
      SaveDailyCommuteRequest(
        workProfileId = profileId,
        travelDate = day1,
        outbound = CommuteJourneyInput(
          pickupPlaceId = otta.id,
          dropPlaceId = office.id,
          modeId = bus.id
        ),
        returnJourney = null,
        nowEpochMs = baseEpochMs
      )
    ).getOrThrow().record

    // Rename Ottakalmandapam and archive Bus.
    commuteRepository.renamePlace(otta.id, "Ottakalmandapam Main", baseEpochMs + 100L).getOrThrow()
    commuteRepository.archiveMode(bus.id, baseEpochMs + 200L).getOrThrow()

    // Historical day1 record still preserves original "Ottakalmandapam" and "Bus" snapshots.
    val reloadedDay1 = commuteRepository.getRecordById(savedDay1.id)!!
    assertEquals("Ottakalmandapam", reloadedDay1.outbound!!.pickupNameSnapshot)
    assertEquals("Bus", reloadedDay1.outbound.modeNameSnapshot)

    // Adding a Return leg to day1 while keeping existing Outbound IDs preserves Outbound's original snapshots!
    val updatedDay1 = commuteRepository.saveDailyCommute(
      SaveDailyCommuteRequest(
        recordId = savedDay1.id,
        workProfileId = profileId,
        travelDate = day1,
        outbound = CommuteJourneyInput(
          pickupPlaceId = otta.id,
          dropPlaceId = office.id,
          modeId = bus.id
        ),
        returnJourney = CommuteJourneyInput(
          pickupPlaceId = office.id,
          dropPlaceId = karpagam.id,
          modeId = walk.id
        ),
        nowEpochMs = baseEpochMs + 300L
      )
    ).getOrThrow().record
    assertEquals("Ottakalmandapam", updatedDay1.outbound!!.pickupNameSnapshot)
    assertEquals("Bus", updatedDay1.outbound.modeNameSnapshot)
    assertEquals("Karpagam", updatedDay1.returnJourney!!.dropNameSnapshot)

    // New day2 record rejects archived Bus, and captures the new renamed place name "Ottakalmandapam Main".
    val archivedModeAttempt = commuteRepository.saveDailyCommute(
      SaveDailyCommuteRequest(
        workProfileId = profileId,
        travelDate = day2,
        outbound = CommuteJourneyInput(
          pickupPlaceId = otta.id,
          dropPlaceId = office.id,
          modeId = bus.id
        ),
        nowEpochMs = baseEpochMs + 400L
      )
    )
    assertTrue(archivedModeAttempt.isFailure)

    val day2Saved = commuteRepository.saveDailyCommute(
      SaveDailyCommuteRequest(
        workProfileId = profileId,
        travelDate = day2,
        outbound = CommuteJourneyInput(
          pickupPlaceId = otta.id,
          dropPlaceId = office.id,
          modeId = walk.id
        ),
        nowEpochMs = baseEpochMs + 500L
      )
    ).getOrThrow().record
    assertEquals("Ottakalmandapam Main", day2Saved.outbound!!.pickupNameSnapshot)
  }

  @Test
  fun `archived Work Profile blocks Kit and Commute writes while keeping history readable and other profiles writable`() = runTest {
    val profileA = createProfile("Old Employer")
    val profileB = createProfile("New Employer")
    val locker = kitRepository.getAllLocations().first { it.name == "Locker" }
    val bag = kitRepository.getAllLocations().first { it.name == "Bag" }
    val otta = commuteRepository.getAllPlaces().first { it.name == "Ottakalmandapam" }
    val office = commuteRepository.getAllPlaces().first { it.name == "Office" }
    val bus = commuteRepository.getAllModes().first { it.name == "Bus" }

    val existingItemA = kitRepository.addItem(
      AddKitItemRequest(profileA, "Access Card", currentLocationId = locker.id, nowEpochMs = baseEpochMs)
    ).getOrThrow()
    val existingCommuteA = commuteRepository.saveDailyCommute(
      SaveDailyCommuteRequest(
        workProfileId = profileA,
        travelDate = LocalDate.parse("2026-05-15"),
        outbound = CommuteJourneyInput(otta.id, office.id, bus.id),
        nowEpochMs = baseEpochMs
      )
    ).getOrThrow().record

    // Archive Profile A.
    workProfileRepository.setProfileArchived(
      profileId = profileA,
      archived = true,
      reason = "Changed employer",
      updatedAtEpochMs = baseEpochMs + 100L
    ).getOrThrow()

    // All writes under archived Profile A must fail atomically.
    val auditsBeforeA = auditRepository.observeForProfile(profileA).first().size
    assertTrue(
      kitRepository.addItem(
        AddKitItemRequest(profileA, "New Tool", currentLocationId = locker.id, nowEpochMs = baseEpochMs + 200L)
      ).isFailure
    )
    assertTrue(
      kitRepository.updateItem(
        UpdateKitItemRequest(existingItemA.id, "Renamed Card", currentLocationId = locker.id, nowEpochMs = baseEpochMs + 200L)
      ).isFailure
    )
    assertTrue(kitRepository.moveItemLocation(existingItemA.id, bag.id, baseEpochMs + 200L).isFailure)
    assertTrue(kitRepository.deleteItem(existingItemA.id, "Cleanup", baseEpochMs + 200L).isFailure)
    assertTrue(
      commuteRepository.saveDailyCommute(
        SaveDailyCommuteRequest(
          workProfileId = profileA,
          travelDate = LocalDate.parse("2026-05-16"),
          outbound = CommuteJourneyInput(otta.id, office.id, bus.id),
          nowEpochMs = baseEpochMs + 200L
        )
      ).isFailure
    )
    assertTrue(commuteRepository.deleteDailyCommute(existingCommuteA.id, "Cleanup", baseEpochMs + 200L).isFailure)
    assertEquals(auditsBeforeA, auditRepository.observeForProfile(profileA).first().size)

    // Historical data under archived Profile A remains readable.
    assertEquals(1, kitRepository.getItemsForProfile(profileA).size)
    assertEquals(1, commuteRepository.getRecordsForProfile(profileA).size)

    // Profile B and shared lookups remain fully writable.
    assertTrue(
      kitRepository.addItem(
        AddKitItemRequest(profileB, "Laptop Charger", currentLocationId = bag.id, nowEpochMs = baseEpochMs + 300L)
      ).isSuccess
    )
    assertTrue(
      commuteRepository.saveDailyCommute(
        SaveDailyCommuteRequest(
          workProfileId = profileB,
          travelDate = LocalDate.parse("2026-05-16"),
          outbound = CommuteJourneyInput(otta.id, office.id, bus.id),
          nowEpochMs = baseEpochMs + 300L
        )
      ).isSuccess
    )
    assertTrue(kitRepository.addLocation("Car Trunk", baseEpochMs + 400L).isSuccess)
  }

  @Test
  fun `multi-profile isolation keeps Kit items and Daily Commute records strictly separated per Work Profile`() = runTest {
    val profileA = createProfile("Employer A")
    val profileB = createProfile("Employer B")
    val locker = kitRepository.getAllLocations().first { it.name == "Locker" }
    val otta = commuteRepository.getAllPlaces().first { it.name == "Ottakalmandapam" }
    val office = commuteRepository.getAllPlaces().first { it.name == "Office" }
    val bus = commuteRepository.getAllModes().first { it.name == "Bus" }
    val sameDate = LocalDate.parse("2026-05-20")

    kitRepository.addItem(AddKitItemRequest(profileA, "Helmet A", currentLocationId = locker.id, nowEpochMs = baseEpochMs)).getOrThrow()
    kitRepository.addItem(AddKitItemRequest(profileB, "Helmet B", currentLocationId = locker.id, nowEpochMs = baseEpochMs)).getOrThrow()

    commuteRepository.saveDailyCommute(
      SaveDailyCommuteRequest(
        workProfileId = profileA,
        travelDate = sameDate,
        outbound = CommuteJourneyInput(otta.id, office.id, bus.id),
        nowEpochMs = baseEpochMs
      )
    ).getOrThrow()
    commuteRepository.saveDailyCommute(
      SaveDailyCommuteRequest(
        workProfileId = profileB,
        travelDate = sameDate,
        outbound = CommuteJourneyInput(otta.id, office.id, bus.id),
        nowEpochMs = baseEpochMs
      )
    ).getOrThrow()

    assertEquals(listOf("Helmet A"), kitRepository.getItemsForProfile(profileA).map { it.name })
    assertEquals(listOf("Helmet B"), kitRepository.getItemsForProfile(profileB).map { it.name })
    assertEquals(1, commuteRepository.getRecordsForProfile(profileA).size)
    assertEquals(1, commuteRepository.getRecordsForProfile(profileB).size)
  }

  @Test
  fun `GlobalAuditRepository rejects profile-scoped entity types and blank reasons`() = runTest {
    var rejectedProfileEntity = false
    try {
      globalAuditRepository.append(
        GlobalAuditLogEntry(
          entityType = AuditEntityType.KIT_ITEM,
          entityId = 1L,
          action = AuditAction.CREATE,
          fieldChangesJson = "{}",
          reason = "Invalid routing test",
          createdAtEpochMs = baseEpochMs
        )
      )
    } catch (_: IllegalArgumentException) {
      rejectedProfileEntity = true
    }
    assertTrue(rejectedProfileEntity)

    var rejectedBlankReason = false
    try {
      globalAuditRepository.append(
        GlobalAuditLogEntry(
          entityType = AuditEntityType.KIT_LOCATION,
          entityId = 1L,
          action = AuditAction.CREATE,
          fieldChangesJson = "{}",
          reason = "   ",
          createdAtEpochMs = baseEpochMs
        )
      )
    } catch (_: IllegalArgumentException) {
      rejectedBlankReason = true
    }
    assertTrue(rejectedBlankReason)
    assertEquals(0, globalAuditRepository.observeAll().first().size)
  }
}

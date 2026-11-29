package com.example.data

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.WorkTrackDatabase
import com.example.data.local.db.WorkTrackMigrations
import com.example.data.local.db.entity.DailyCommuteRecordEntity
import com.example.data.local.db.entity.GlobalAuditLogEntryEntity
import com.example.data.local.db.entity.KitItemEntity
import com.example.data.local.db.entity.WorkProfileEntity
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkTrackMigration1To2Test {

  private lateinit var context: Context
  private val createdDbNames = mutableListOf<String>()
  private val openedDatabases = mutableListOf<WorkTrackDatabase>()

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
  }

  @After
  fun tearDown() {
    openedDatabases.forEach { db ->
      if (db.isOpen) {
        db.close()
      }
    }
    openedDatabases.clear()
    createdDbNames.forEach { dbName ->
      context.deleteDatabase(dbName)
    }
    createdDbNames.clear()
  }

  @Test
  fun `migration 1 to 2 preserves all existing v1 tables and rows untouched`() = runTest {
    val schemaV1 = readSchemaJson(version = 1)
    val dbMeta = schemaV1.getJSONObject("database")
    assertEquals(1, dbMeta.getInt("version"))
    assertEquals(EXPECTED_V1_IDENTITY_HASH, dbMeta.getString("identityHash"))

    val dbName = newDbName("mig_preserve")
    createRealV1DatabaseFromExport(dbName, schemaV1) { v1Db ->
      seedAllEightV1Tables(v1Db)
    }

    val migratedDb = openRoomV2(dbName)

    // Verify all 8 v1 tables kept their exact rows after Room's strict schema validation.
    val profiles = migratedDb.workProfileDao().getAllProfiles()
    assertEquals(1, profiles.size)
    assertEquals("Alpha Manufacturing", profiles.first().employerName)
    assertEquals("Asia/Kolkata", profiles.first().timeZoneId)
    assertEquals("2026-01-01", profiles.first().joinDate)

    val shifts = migratedDb.shiftTemplateDao().getAllForProfile(1L)
    assertEquals(1, shifts.size)
    assertEquals("General Shift", shifts.first().name)
    assertEquals(540, shifts.first().startMinutesFromMidnight)

    val policies = migratedDb.policyVersionDao().getPoliciesForProfile(1L)
    assertEquals(1, policies.size)
    assertEquals(1, policies.first().versionNumber)
    assertEquals(26, policies.first().payCycleStartDay)
    assertEquals(2_500_000L, policies.first().basicPaise)

    val attendance = migratedDb.attendanceDao().getSessionsForDate(1L, "2026-05-10")
    assertEquals(1, attendance.size)
    assertEquals("PRESENT", attendance.first().status)
    assertEquals(480, attendance.first().workedMinutes)
    assertEquals(30, attendance.first().overtimeMinutes)

    val leaves = migratedDb.leaveDao().getAllForProfile(1L)
    assertEquals(1, leaves.size)
    assertEquals("CASUAL", leaves.first().leaveType)
    assertEquals("2026-05-12", leaves.first().date)

    val salaries = migratedDb.salaryDao().getAllForProfile(1L)
    assertEquals(1, salaries.size)
    assertEquals("2026-03-26", salaries.first().cycleStartDate)
    assertEquals("FINALIZED", salaries.first().status)
    assertEquals(3_850_000L, salaries.first().estimatedNetPaise)

    val epfRecord = migratedDb.epfDao().getByPeriod(1L, "2026-03-26", "2026-04-25")
    assertNotNull(epfRecord)
    assertEquals("NOT_VERIFIED", epfRecord!!.passbookStatus)
    assertEquals(180_000L, epfRecord.estimatedEmployeePaise)

    val profileAudits = migratedDb.auditLogDao().observeForEntity(1L, "ATTENDANCE", 1L).first()
    assertEquals(1, profileAudits.size)
    assertEquals("Initial v1 attendance record", profileAudits.first().reason)
  }

  @Test
  fun `migration 1 to 2 creates all six Phase 4B tables with RESTRICT foreign keys and expected indices`() = runTest {
    val dbName = newDbName("mig_schema_fk")
    createRealV1DatabaseFromExport(dbName, readSchemaJson(version = 1)) { _ -> }

    val db = openRoomV2(dbName)
    val sqliteDb = db.openHelper.writableDatabase

    val tables = queryTableNames(sqliteDb)
    val expectedNewTables = setOf(
      "global_audit_log_entries",
      "kit_locations",
      "kit_items",
      "commute_places",
      "commute_modes",
      "daily_commute_records"
    )
    assertTrue("All 6 Phase 4B tables must exist", tables.containsAll(expectedNewTables))

    // global_audit_log_entries must NOT have a workProfileId column and must work with 0 work profiles.
    val globalAuditCols = queryColumns(sqliteDb, "global_audit_log_entries").map { it.name }.toSet()
    assertFalse(globalAuditCols.contains("workProfileId"))
    assertEquals(0, db.workProfileDao().getAllProfiles().size)

    val globalAuditId = db.globalAuditLogDao().insert(
      GlobalAuditLogEntryEntity(
        entityType = "KIT_LOCATION",
        entityId = 1L,
        action = "CREATE",
        fieldChangesJson = """{"after":{"name":"Desk Drawer"}}""",
        reason = "Added shared kit location with no active profile",
        createdAtEpochMs = BASE_TS
      )
    )
    assertTrue(globalAuditId > 0L)
    assertEquals(1, db.globalAuditLogDao().getForEntity("KIT_LOCATION", 1L).size)

    // Verify zero CASCADE foreign keys on new tables; every FK must use RESTRICT.
    val kitItemFks = queryForeignKeys(sqliteDb, "kit_items")
    assertEquals(2, kitItemFks.size)
    assertTrue(kitItemFks.all { it.onDelete == "RESTRICT" })

    val commuteRecordFks = queryForeignKeys(sqliteDb, "daily_commute_records")
    assertEquals(7, commuteRecordFks.size)
    assertTrue(commuteRecordFks.all { it.onDelete == "RESTRICT" })

    // Verify RESTRICT enforcement at runtime for referenced kit_location, commute_place, and commute_mode.
    val profileId = insertWorkProfile(db, "Constraint Corp")
    val locker = db.kitDao().getAllLocations().first { it.name == "Locker" }
    db.kitDao().insertItem(
      KitItemEntity(
        workProfileId = profileId,
        name = "Safety Glasses",
        currentLocationId = locker.id,
        createdAtEpochMs = BASE_TS,
        updatedAtEpochMs = BASE_TS
      )
    )
    assertThrowsConstraint {
      sqliteDb.execSQL("DELETE FROM `kit_locations` WHERE `id` = ?", arrayOf(locker.id))
    }

    val pickup = db.commuteDao().getAllPlaces().first { it.name == "Ottakalmandapam" }
    val drop = db.commuteDao().getAllPlaces().first { it.name == "Office" }
    val bus = db.commuteDao().getAllModes().first { it.name == "Bus" }
    db.commuteDao().insertRecord(
      DailyCommuteRecordEntity(
        workProfileId = profileId,
        travelDate = "2026-05-20",
        outboundPickupPlaceId = pickup.id,
        outboundPickupNameSnapshot = pickup.name,
        outboundDropPlaceId = drop.id,
        outboundDropNameSnapshot = drop.name,
        outboundModeId = bus.id,
        outboundModeNameSnapshot = bus.name,
        createdAtEpochMs = BASE_TS,
        updatedAtEpochMs = BASE_TS
      )
    )
    assertThrowsConstraint {
      sqliteDb.execSQL("DELETE FROM `commute_places` WHERE `id` = ?", arrayOf(pickup.id))
    }
    assertThrowsConstraint {
      sqliteDb.execSQL("DELETE FROM `commute_modes` WHERE `id` = ?", arrayOf(bus.id))
    }
  }

  @Test
  fun `migration 1 to 2 seeds default kit locations, commute places, and travel modes`() = runTest {
    val dbName = newDbName("mig_seeds")
    createRealV1DatabaseFromExport(dbName, readSchemaJson(version = 1)) { _ -> }

    val db = openRoomV2(dbName)

    val locations = db.kitDao().getAllLocations()
    assertEquals(listOf("Locker", "Bag", "Home", "Office"), locations.map { it.name })
    assertEquals(listOf("LOCKER", "BAG", "HOME", "OFFICE"), locations.map { it.seedKey })
    assertTrue(locations.all { !it.isArchived })

    val places = db.commuteDao().getAllPlaces()
    assertEquals(
      listOf("Ottakalmandapam", "Malumichampatti", "Karpagam", "Office"),
      places.map { it.name }
    )
    assertEquals(
      listOf("OTTAKALMANDAPAM", "MALUMICHAMPATTI", "KARPAGAM", "OFFICE"),
      places.map { it.seedKey }
    )
    assertTrue(places.all { !it.isArchived })

    val modes = db.commuteDao().getAllModes()
    assertEquals(listOf("Bus", "Lift", "Walk", "Rapido"), modes.map { it.name })
    assertEquals(listOf("BUS", "LIFT", "WALK", "RAPIDO"), modes.map { it.seedKey })
    assertTrue(modes.all { !it.isArchived })
  }

  @Test
  fun `fresh v2 database creation seeds defaults once and does not duplicate or resurrect archived defaults on reopen`() = runTest {
    val dbName = newDbName("fresh_v2_seeds")
    val firstOpen = openRoomV2(dbName)

    val initialLocations = firstOpen.kitDao().getAllLocations()
    assertEquals(listOf("Locker", "Bag", "Home", "Office"), initialLocations.map { it.name })
    assertEquals(4, firstOpen.commuteDao().getAllPlaces().size)
    assertEquals(4, firstOpen.commuteDao().getAllModes().size)

    // Archive one default location ("Locker") and close the DB.
    val locker = initialLocations.first { it.name == "Locker" }
    firstOpen.kitDao().updateLocation(
      locker.copy(isArchived = true, updatedAtEpochMs = BASE_TS + 1_000L)
    )
    // Even if seedDefaultLookups is invoked directly again, INSERT OR IGNORE must not duplicate or unarchive.
    WorkTrackMigrations.seedDefaultLookups(firstOpen.openHelper.writableDatabase, BASE_TS + 2_000L)
    firstOpen.close()

    // Reopen the exact same DB file.
    val reopened = openRoomV2(dbName)
    val locationsAfterReopen = reopened.kitDao().getAllLocations()
    assertEquals(4, locationsAfterReopen.size)
    val reopenedLocker = locationsAfterReopen.firstOrNull { it.seedKey == "LOCKER" }
    assertNotNull(reopenedLocker)
    assertTrue("Archived default must stay archived on reopen", reopenedLocker!!.isArchived)
    assertEquals(3, reopened.kitDao().countActiveLocations())
    assertEquals(4, reopened.commuteDao().getAllPlaces().size)
    assertEquals(4, reopened.commuteDao().getAllModes().size)
  }

  @Test
  fun `v2 unique index on daily_commute_records rejects duplicate workProfileId and travelDate at SQLite level`() = runTest {
    val dbName = newDbName("unique_commute")
    val db = openRoomV2(dbName)

    val profile1 = insertWorkProfile(db, "Employer One")
    val profile2 = insertWorkProfile(db, "Employer Two")
    val pickup = db.commuteDao().getAllPlaces().first { it.name == "Karpagam" }
    val drop = db.commuteDao().getAllPlaces().first { it.name == "Office" }
    val bus = db.commuteDao().getAllModes().first { it.name == "Bus" }

    val record1 = DailyCommuteRecordEntity(
      workProfileId = profile1,
      travelDate = "2026-05-20",
      outboundPickupPlaceId = pickup.id,
      outboundPickupNameSnapshot = pickup.name,
      outboundDropPlaceId = drop.id,
      outboundDropNameSnapshot = drop.name,
      outboundModeId = bus.id,
      outboundModeNameSnapshot = bus.name,
      createdAtEpochMs = BASE_TS,
      updatedAtEpochMs = BASE_TS
    )
    val firstId = db.commuteDao().insertRecord(record1)
    assertTrue(firstId > 0L)

    // Duplicate (profile1, "2026-05-20") must fail with SQLiteConstraintException.
    var duplicateBlocked = false
    try {
      db.commuteDao().insertRecord(record1.copy(id = 0L, updatedAtEpochMs = BASE_TS + 500L))
    } catch (_: SQLiteConstraintException) {
      duplicateBlocked = true
    }
    assertTrue("Duplicate (workProfileId, travelDate) must be rejected by UNIQUE index", duplicateBlocked)

    // Different profile on the same date is allowed.
    val secondProfileId = db.commuteDao().insertRecord(
      record1.copy(id = 0L, workProfileId = profile2)
    )
    assertTrue(secondProfileId > 0L)
  }

  @Test
  fun `v1 migrated database and fresh v2 database expose compatible Schema v2 table definitions`() = runTest {
    val schemaV2 = readSchemaJson(version = 2)
    val v2Meta = schemaV2.getJSONObject("database")
    assertEquals(2, v2Meta.getInt("version"))
    assertEquals(14, v2Meta.getJSONArray("entities").length())

    val migratedDbName = newDbName("compat_migrated")
    createRealV1DatabaseFromExport(migratedDbName, readSchemaJson(version = 1)) { _ -> }
    val migratedDb = openRoomV2(migratedDbName)

    val freshDbName = newDbName("compat_fresh")
    val freshDb = openRoomV2(freshDbName)

    val migratedSql = migratedDb.openHelper.readableDatabase
    val freshSql = freshDb.openHelper.readableDatabase

    val migratedTables = queryTableNames(migratedSql)
    val freshTables = queryTableNames(freshSql)
    assertEquals(14, freshTables.size)
    assertEquals(freshTables, migratedTables)

    freshTables.forEach { table ->
      assertEquals(
        "Columns must match for table $table",
        queryColumns(freshSql, table),
        queryColumns(migratedSql, table)
      )
      assertEquals(
        "Foreign keys must match for table $table",
        queryForeignKeys(freshSql, table),
        queryForeignKeys(migratedSql, table)
      )
      assertEquals(
        "Indices must match for table $table",
        queryIndices(freshSql, table),
        queryIndices(migratedSql, table)
      )
    }
  }

  private fun newDbName(prefix: String): String {
    val name = "${prefix}_${UUID.randomUUID()}.db"
    createdDbNames.add(name)
    return name
  }

  private fun openRoomV2(dbName: String): WorkTrackDatabase {
    val db = Room.databaseBuilder(context, WorkTrackDatabase::class.java, dbName)
      .addMigrations(WorkTrackMigrations.MIGRATION_1_2)
      .addCallback(WorkTrackMigrations.SEED_DEFAULTS_CALLBACK)
      .allowMainThreadQueries()
      .build()
    openedDatabases.add(db)
    return db
  }

  private suspend fun insertWorkProfile(db: WorkTrackDatabase, employerName: String): Long {
    return db.workProfileDao().insert(
      WorkProfileEntity(
        employerName = employerName,
        roleTitle = null,
        currencyCode = "INR",
        timeZoneId = "Asia/Kolkata",
        joinDate = "2026-01-01",
        exitDate = null,
        isActive = true,
        isArchived = false,
        notes = null,
        createdAtEpochMs = BASE_TS,
        updatedAtEpochMs = BASE_TS
      )
    )
  }

  private fun readSchemaJson(version: Int): JSONObject {
    val relativePath = "schemas/com.example.data.local.db.WorkTrackDatabase/$version.json"
    val candidates = listOf(
      File(relativePath),
      File("app/$relativePath")
    )
    val file = candidates.firstOrNull { it.exists() }
      ?: error("Exported Room schema $version.json not found in ${candidates.map { it.absolutePath }}")
    return JSONObject(file.readText())
  }

  private fun createRealV1DatabaseFromExport(
    dbName: String,
    schemaV1: JSONObject,
    onSeed: (SupportSQLiteDatabase) -> Unit
  ) {
    val dbObj = schemaV1.getJSONObject("database")
    val entities = dbObj.getJSONArray("entities")
    val setupQueries = dbObj.getJSONArray("setupQueries")

    val config = SupportSQLiteOpenHelper.Configuration.builder(context)
      .name(dbName)
      .callback(object : SupportSQLiteOpenHelper.Callback(1) {
        override fun onConfigure(db: SupportSQLiteDatabase) {
          super.onConfigure(db)
          db.setForeignKeyConstraintsEnabled(true)
        }

        override fun onCreate(db: SupportSQLiteDatabase) {
          for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val tableName = entity.getString("tableName")
            val createSql = entity.getString("createSql").replace("\${TABLE_NAME}", tableName)
            db.execSQL(createSql)

            if (entity.has("indices")) {
              val indices = entity.getJSONArray("indices")
              for (j in 0 until indices.length()) {
                val idxSql = indices.getJSONObject(j)
                  .getString("createSql")
                  .replace("\${TABLE_NAME}", tableName)
                db.execSQL(idxSql)
              }
            }
          }
          for (i in 0 until setupQueries.length()) {
            db.execSQL(setupQueries.getString(i))
          }
          onSeed(db)
        }

        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
      })
      .build()

    val helper = FrameworkSQLiteOpenHelperFactory().create(config)
    helper.writableDatabase.use { sqlite ->
      assertEquals(1, sqlite.version)
    }
    helper.close()
  }

  private fun seedAllEightV1Tables(db: SupportSQLiteDatabase) {
    db.execSQL(
      """
      INSERT INTO `work_profiles`
      (`id`, `employerName`, `roleTitle`, `currencyCode`, `timeZoneId`, `joinDate`, `exitDate`, `isActive`, `isArchived`, `notes`, `createdAtEpochMs`, `updatedAtEpochMs`)
      VALUES (1, 'Alpha Manufacturing', 'Technician', 'INR', 'Asia/Kolkata', '2026-01-01', NULL, 1, 0, 'v1 seed', ?, ?)
      """.trimIndent(),
      arrayOf(BASE_TS, BASE_TS)
    )

    db.execSQL(
      """
      INSERT INTO `shift_templates`
      (`id`, `workProfileId`, `name`, `startMinutesFromMidnight`, `durationMinutes`, `breakMinutes`, `graceLateMinutes`, `halfDayThresholdMinutes`, `overtimeEnabled`, `overtimeThresholdMinutes`, `overtimeMultiplierBps`, `isDefault`, `isArchived`, `createdAtEpochMs`, `updatedAtEpochMs`)
      VALUES (1, 1, 'General Shift', 540, 480, 30, 10, 240, 1, 480, 15000, 1, 0, ?, ?)
      """.trimIndent(),
      arrayOf(BASE_TS, BASE_TS)
    )

    db.execSQL(
      """
      INSERT INTO `policy_versions`
      (`id`, `workProfileId`, `versionNumber`, `effectiveFrom`, `effectiveTo`, `changeReason`, `payCycleStartDay`, `payDateDay`, `cycleLabelRule`, `salaryBasis`, `basicPaise`, `daPaise`, `hraPaise`, `specialAllowancePaise`, `otherFixedAllowancesJson`, `prorationMode`, `defaultShiftTemplateId`, `weeklyOffDaysMask`, `alternateSaturdayRule`, `defaultOvertimeThresholdMinutes`, `defaultOvertimeMultiplierBps`, `leaveQuotasJson`, `compOffEnabled`, `compOffExpiryDays`, `canteenChargeMode`, `canteenRatePaise`, `professionalTaxPaise`, `customDeductionsJson`, `epfEnabled`, `epfWageBasis`, `epfCustomWagePaise`, `epfCustomComponentKeysJson`, `epfWageCeilingPaise`, `capAppliesToEmployee`, `capAppliesToEmployerEpf`, `capAppliesToEmployerEps`, `employeeEpfRateBps`, `employerEpfRateBps`, `employerEpsRateBps`, `epsMonthlyCapPaise`, `vpfMode`, `vpfValue`, `epfRoundingMode`, `createdAtEpochMs`)
      VALUES (1, 1, 1, '2026-01-01', NULL, 'Initial policy', 26, 1, 'END_MONTH', 'MONTHLY_FIXED', 2500000, 0, 1000000, 500000, '[]', 'CALENDAR_DAYS', 1, 64, 'NONE', 480, 15000, '{"CASUAL":12,"SICK":6,"EARNED":15}', 1, 60, 'PER_DAY_PRESENT', 3000, 20000, '[]', 1, 'BASIC_PLUS_DA', NULL, NULL, 1500000, 1, 1, 1, 1200, 367, 833, 125000, 'NONE', 0, 'NEAREST_RUPEE', ?)
      """.trimIndent(),
      arrayOf(BASE_TS)
    )

    db.execSQL(
      """
      INSERT INTO `attendance_records`
      (`id`, `workProfileId`, `shiftTemplateId`, `policyVersionId`, `workDate`, `sessionSequence`, `profileTimeZoneId`, `status`, `clockInEpochMs`, `clockInOffsetSeconds`, `clockOutEpochMs`, `clockOutOffsetSeconds`, `workedMinutes`, `overtimeMinutes`, `overtimeOverridden`, `isLate`, `canteenUsedCount`, `isCorrected`, `notes`, `createdAtEpochMs`, `updatedAtEpochMs`)
      VALUES (1, 1, 1, 1, '2026-05-10', 1, 'Asia/Kolkata', 'PRESENT', ?, 19800, ?, 19800, 480, 30, 0, 0, 1, 0, 'Normal shift', ?, ?)
      """.trimIndent(),
      arrayOf(BASE_TS, BASE_TS + 8 * 3_600_000L, BASE_TS, BASE_TS + 8 * 3_600_000L)
    )

    db.execSQL(
      """
      INSERT INTO `leave_records`
      (`id`, `workProfileId`, `date`, `leaveType`, `customTypeName`, `dayFraction`, `linkedAttendanceId`, `expiresOn`, `reason`, `createdAtEpochMs`)
      VALUES (1, 1, '2026-05-12', 'CASUAL', NULL, 'FULL', NULL, NULL, 'Family errand', ?)
      """.trimIndent(),
      arrayOf(BASE_TS)
    )

    db.execSQL(
      """
      INSERT INTO `salary_records`
      (`id`, `workProfileId`, `cycleStartDate`, `cycleEndDate`, `cycleDisplayLabel`, `cycleYearMonth`, `policyVersionIdsUsedJson`, `payableDaysX100`, `lopDaysX100`, `grossEarnedPaise`, `overtimePayPaise`, `bonusOrArrearsPaise`, `estimatedEpfEmployeePaise`, `canteenDeductionPaise`, `otherDeductionsPaise`, `estimatedNetPaise`, `status`, `actualCreditedPaise`, `creditedDate`, `breakdownSnapshotJson`, `finalizedAtEpochMs`, `notes`, `updatedAtEpochMs`)
      VALUES (1, 1, '2026-03-26', '2026-04-25', 'Mar 26 - Apr 25, 2026', '2026-04', '[1]', 3100, 0, 4000000, 50000, 0, 180000, 0, 20000, 3850000, 'FINALIZED', 3850000, '2026-05-01', '{}', ?, 'Credited', ?)
      """.trimIndent(),
      arrayOf(BASE_TS, BASE_TS)
    )

    db.execSQL(
      """
      INSERT INTO `epf_records`
      (`id`, `workProfileId`, `linkedSalaryRecordId`, `periodStartDate`, `periodEndDate`, `wageMonthLabel`, `estimatedEpfWagesPaise`, `estimatedEmployeePaise`, `estimatedEmployerEpfPaise`, `estimatedEmployerEpsPaise`, `estimatedVpfPaise`, `assumptionsSnapshotJson`, `deductedEmployeePaise`, `deductedVpfPaise`, `payslipEmployerEpfPaise`, `payslipEmployerEpsPaise`, `passbookStatus`, `verifiedEmployeePaise`, `verifiedEmployerEpfPaise`, `verifiedEmployerEpsPaise`, `verifiedVpfPaise`, `passbookCreditDate`, `passbookCheckedAtEpochMs`, `verificationNotes`, `updatedAtEpochMs`)
      VALUES (1, 1, 1, '2026-03-26', '2026-04-25', 'Apr 2026', 1500000, 180000, 55100, 125000, 0, '{}', NULL, NULL, NULL, NULL, 'NOT_VERIFIED', NULL, NULL, NULL, NULL, NULL, NULL, NULL, ?)
      """.trimIndent(),
      arrayOf(BASE_TS)
    )

    db.execSQL(
      """
      INSERT INTO `audit_log_entries`
      (`id`, `workProfileId`, `entityType`, `entityId`, `action`, `fieldChangesJson`, `reason`, `createdAtEpochMs`)
      VALUES (1, 1, 'ATTENDANCE', 1, 'CREATE', '{"after":{"status":"PRESENT"}}', 'Initial v1 attendance record', ?)
      """.trimIndent(),
      arrayOf(BASE_TS)
    )
  }

  private fun assertThrowsConstraint(block: () -> Unit) {
    try {
      block()
      fail("Expected SQLiteConstraintException due to RESTRICT foreign key")
    } catch (_: SQLiteConstraintException) {
      // Expected.
    }
  }

  private fun queryTableNames(db: SupportSQLiteDatabase): Set<String> {
    val result = mutableSetOf<String>()
    db.query(
      "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' AND name != 'android_metadata' AND name != 'room_master_table'"
    ).use { cursor ->
      while (cursor.moveToNext()) {
        result.add(cursor.getString(0))
      }
    }
    return result
  }

  private data class ColumnSpec(val name: String, val type: String, val notNull: Int, val pk: Int)

  private fun queryColumns(db: SupportSQLiteDatabase, table: String): List<ColumnSpec> {
    val result = mutableListOf<ColumnSpec>()
    db.query("PRAGMA table_info(`$table`)").use { cursor ->
      while (cursor.moveToNext()) {
        result.add(
          ColumnSpec(
            name = cursor.getString(1),
            type = cursor.getString(2),
            notNull = cursor.getInt(3),
            pk = cursor.getInt(5)
          )
        )
      }
    }
    return result
  }

  private data class ForeignKeySpec(val table: String, val from: String, val to: String, val onDelete: String)

  private fun queryForeignKeys(db: SupportSQLiteDatabase, table: String): Set<ForeignKeySpec> {
    val result = mutableSetOf<ForeignKeySpec>()
    db.query("PRAGMA foreign_key_list(`$table`)").use { cursor ->
      while (cursor.moveToNext()) {
        result.add(
          ForeignKeySpec(
            table = cursor.getString(2),
            from = cursor.getString(3),
            to = cursor.getString(4),
            onDelete = cursor.getString(6)
          )
        )
      }
    }
    return result
  }

  private data class IndexSpec(val name: String, val unique: Int, val columns: List<String>)

  private fun queryIndices(db: SupportSQLiteDatabase, table: String): Set<IndexSpec> {
    val result = mutableSetOf<IndexSpec>()
    db.query("PRAGMA index_list(`$table`)").use { cursor ->
      while (cursor.moveToNext()) {
        val name = cursor.getString(1)
        val unique = cursor.getInt(2)
        val cols = mutableListOf<String>()
        db.query("PRAGMA index_info(`$name`)").use { infoCursor ->
          while (infoCursor.moveToNext()) {
            cols.add(infoCursor.getString(2))
          }
        }
        result.add(IndexSpec(name = name, unique = unique, columns = cols))
      }
    }
    return result
  }

  companion object {
    private const val EXPECTED_V1_IDENTITY_HASH = "1d942cf0592c684c9e5e63855f597843"
    private const val BASE_TS = 1_778_380_800_000L
  }
}

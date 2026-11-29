package com.example.data.local.db

import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.domain.commute.CommuteDefaultSeeds
import com.example.domain.kit.KitDefaultSeeds

/**
 * Lossless Room migrations and idempotent default-lookup seeding for WorkTrackDatabase.
 */
object WorkTrackMigrations {

  /**
   * Schema v1 -> v2 (Phase 4B):
   * Adds 6 new tables without altering or rebuilding any existing v1 table:
   * - global_audit_log_entries (app-wide lookup audits with no workProfileId)
   * - kit_locations, kit_items
   * - commute_places, commute_modes, daily_commute_records
   * Seeds initial default Kit Locations, Commute Places, and Travel Modes idempotently.
   */
  val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `global_audit_log_entries` (
          `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
          `entityType` TEXT NOT NULL,
          `entityId` INTEGER NOT NULL,
          `action` TEXT NOT NULL,
          `fieldChangesJson` TEXT NOT NULL,
          `reason` TEXT NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL
        )
        """.trimIndent()
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_global_audit_log_entries_entityType_entityId` ON `global_audit_log_entries` (`entityType`, `entityId`)"
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_global_audit_log_entries_createdAtEpochMs` ON `global_audit_log_entries` (`createdAtEpochMs`)"
      )

      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `kit_locations` (
          `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
          `name` TEXT NOT NULL,
          `seedKey` TEXT,
          `sortOrder` INTEGER NOT NULL,
          `isArchived` INTEGER NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL
        )
        """.trimIndent()
      )
      db.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_kit_locations_seedKey` ON `kit_locations` (`seedKey`)"
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_kit_locations_isArchived_sortOrder` ON `kit_locations` (`isArchived`, `sortOrder`)"
      )

      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `kit_items` (
          `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
          `workProfileId` INTEGER NOT NULL,
          `name` TEXT NOT NULL,
          `description` TEXT,
          `issuedBy` TEXT,
          `issueDate` TEXT,
          `currentLocationId` INTEGER NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL,
          FOREIGN KEY(`workProfileId`) REFERENCES `work_profiles`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`currentLocationId`) REFERENCES `kit_locations`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent()
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_kit_items_workProfileId_name` ON `kit_items` (`workProfileId`, `name`)"
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_kit_items_currentLocationId` ON `kit_items` (`currentLocationId`)"
      )

      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `commute_places` (
          `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
          `name` TEXT NOT NULL,
          `seedKey` TEXT,
          `sortOrder` INTEGER NOT NULL,
          `isArchived` INTEGER NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL
        )
        """.trimIndent()
      )
      db.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_commute_places_seedKey` ON `commute_places` (`seedKey`)"
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_commute_places_isArchived_sortOrder` ON `commute_places` (`isArchived`, `sortOrder`)"
      )

      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `commute_modes` (
          `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
          `name` TEXT NOT NULL,
          `seedKey` TEXT,
          `sortOrder` INTEGER NOT NULL,
          `isArchived` INTEGER NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL
        )
        """.trimIndent()
      )
      db.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_commute_modes_seedKey` ON `commute_modes` (`seedKey`)"
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_commute_modes_isArchived_sortOrder` ON `commute_modes` (`isArchived`, `sortOrder`)"
      )

      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `daily_commute_records` (
          `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
          `workProfileId` INTEGER NOT NULL,
          `travelDate` TEXT NOT NULL,
          `outboundPickupPlaceId` INTEGER,
          `outboundPickupNameSnapshot` TEXT,
          `outboundDropPlaceId` INTEGER,
          `outboundDropNameSnapshot` TEXT,
          `outboundModeId` INTEGER,
          `outboundModeNameSnapshot` TEXT,
          `outboundProviderOrPerson` TEXT,
          `outboundNotes` TEXT,
          `returnPickupPlaceId` INTEGER,
          `returnPickupNameSnapshot` TEXT,
          `returnDropPlaceId` INTEGER,
          `returnDropNameSnapshot` TEXT,
          `returnModeId` INTEGER,
          `returnModeNameSnapshot` TEXT,
          `returnProviderOrPerson` TEXT,
          `returnNotes` TEXT,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL,
          FOREIGN KEY(`workProfileId`) REFERENCES `work_profiles`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`outboundPickupPlaceId`) REFERENCES `commute_places`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`outboundDropPlaceId`) REFERENCES `commute_places`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`outboundModeId`) REFERENCES `commute_modes`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`returnPickupPlaceId`) REFERENCES `commute_places`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`returnDropPlaceId`) REFERENCES `commute_places`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`returnModeId`) REFERENCES `commute_modes`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent()
      )
      db.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_daily_commute_records_workProfileId_travelDate` ON `daily_commute_records` (`workProfileId`, `travelDate`)"
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_daily_commute_records_outboundPickupPlaceId` ON `daily_commute_records` (`outboundPickupPlaceId`)"
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_daily_commute_records_outboundDropPlaceId` ON `daily_commute_records` (`outboundDropPlaceId`)"
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_daily_commute_records_outboundModeId` ON `daily_commute_records` (`outboundModeId`)"
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_daily_commute_records_returnPickupPlaceId` ON `daily_commute_records` (`returnPickupPlaceId`)"
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_daily_commute_records_returnDropPlaceId` ON `daily_commute_records` (`returnDropPlaceId`)"
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_daily_commute_records_returnModeId` ON `daily_commute_records` (`returnModeId`)"
      )

      seedDefaultLookups(db)
    }
  }

  /**
   * Fresh-install Room callback that seeds the exact same default lookup rows as MIGRATION_1_2
   * once on database creation (never on reopen, so archived defaults stay archived).
   */
  val SEED_DEFAULTS_CALLBACK: RoomDatabase.Callback = object : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
      super.onCreate(db)
      seedDefaultLookups(db)
    }
  }

  fun seedDefaultLookups(db: SupportSQLiteDatabase, seedTimestampMs: Long = System.currentTimeMillis()) {
    KitDefaultSeeds.INITIAL_LOCATIONS.forEach { spec ->
      db.execSQL(
        """
        INSERT OR IGNORE INTO `kit_locations` (`name`, `seedKey`, `sortOrder`, `isArchived`, `createdAtEpochMs`, `updatedAtEpochMs`)
        VALUES (?, ?, ?, 0, ?, ?)
        """.trimIndent(),
        arrayOf<Any>(spec.name, spec.seedKey, spec.sortOrder, seedTimestampMs, seedTimestampMs)
      )
    }
    CommuteDefaultSeeds.INITIAL_PLACES.forEach { spec ->
      db.execSQL(
        """
        INSERT OR IGNORE INTO `commute_places` (`name`, `seedKey`, `sortOrder`, `isArchived`, `createdAtEpochMs`, `updatedAtEpochMs`)
        VALUES (?, ?, ?, 0, ?, ?)
        """.trimIndent(),
        arrayOf<Any>(spec.name, spec.seedKey, spec.sortOrder, seedTimestampMs, seedTimestampMs)
      )
    }
    CommuteDefaultSeeds.INITIAL_MODES.forEach { spec ->
      db.execSQL(
        """
        INSERT OR IGNORE INTO `commute_modes` (`name`, `seedKey`, `sortOrder`, `isArchived`, `createdAtEpochMs`, `updatedAtEpochMs`)
        VALUES (?, ?, ?, 0, ?, ?)
        """.trimIndent(),
        arrayOf<Any>(spec.name, spec.seedKey, spec.sortOrder, seedTimestampMs, seedTimestampMs)
      )
    }
  }
}

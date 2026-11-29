package com.example.domain.kit

import java.time.LocalDate

data class KitLocation(
  val id: Long = 0L,
  val name: String,
  val seedKey: String? = null,
  val sortOrder: Int = 0,
  val isArchived: Boolean = false,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long
)

data class KitItem(
  val id: Long = 0L,
  val workProfileId: Long,
  val name: String,
  val description: String? = null,
  val issuedBy: String? = null,
  val issueDate: LocalDate? = null,
  val currentLocationId: Long,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long
)

data class KitItemWithLocation(
  val item: KitItem,
  val location: KitLocation
)

data class KitSeedSpec(
  val seedKey: String,
  val name: String,
  val sortOrder: Int
)

object KitDefaultSeeds {
  val INITIAL_LOCATIONS: List<KitSeedSpec> = listOf(
    KitSeedSpec(seedKey = "LOCKER", name = "Locker", sortOrder = 1),
    KitSeedSpec(seedKey = "BAG", name = "Bag", sortOrder = 2),
    KitSeedSpec(seedKey = "HOME", name = "Home", sortOrder = 3),
    KitSeedSpec(seedKey = "OFFICE", name = "Office", sortOrder = 4)
  )
}

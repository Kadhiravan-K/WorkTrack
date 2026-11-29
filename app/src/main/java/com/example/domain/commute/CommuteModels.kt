package com.example.domain.commute

import java.time.LocalDate

data class CommutePlace(
  val id: Long = 0L,
  val name: String,
  val seedKey: String? = null,
  val sortOrder: Int = 0,
  val isArchived: Boolean = false,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long
)

data class CommuteMode(
  val id: Long = 0L,
  val name: String,
  val seedKey: String? = null,
  val sortOrder: Int = 0,
  val isArchived: Boolean = false,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long
)

/**
 * One leg (Outbound or Return) of a daily commute record.
 * Stores both stable lookup IDs and immutable display-name snapshots captured at save time.
 */
data class CommuteJourney(
  val pickupPlaceId: Long,
  val pickupNameSnapshot: String,
  val dropPlaceId: Long,
  val dropNameSnapshot: String,
  val modeId: Long,
  val modeNameSnapshot: String,
  val providerOrPerson: String? = null,
  val notes: String? = null
)

/**
 * One daily commute record per Work Profile per travel date, with independently optional
 * Outbound and Return journeys.
 */
data class DailyCommuteRecord(
  val id: Long = 0L,
  val workProfileId: Long,
  val travelDate: LocalDate,
  val outbound: CommuteJourney? = null,
  val returnJourney: CommuteJourney? = null,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long
)

data class CommuteSeedSpec(
  val seedKey: String,
  val name: String,
  val sortOrder: Int
)

object CommuteDefaultSeeds {
  val INITIAL_PLACES: List<CommuteSeedSpec> = listOf(
    CommuteSeedSpec(seedKey = "OTTAKALMANDAPAM", name = "Ottakalmandapam", sortOrder = 1),
    CommuteSeedSpec(seedKey = "MALUMICHAMPATTI", name = "Malumichampatti", sortOrder = 2),
    CommuteSeedSpec(seedKey = "KARPAGAM", name = "Karpagam", sortOrder = 3),
    CommuteSeedSpec(seedKey = "OFFICE", name = "Office", sortOrder = 4)
  )

  val INITIAL_MODES: List<CommuteSeedSpec> = listOf(
    CommuteSeedSpec(seedKey = "BUS", name = "Bus", sortOrder = 1),
    CommuteSeedSpec(seedKey = "LIFT", name = "Lift", sortOrder = 2),
    CommuteSeedSpec(seedKey = "WALK", name = "Walk", sortOrder = 3),
    CommuteSeedSpec(seedKey = "RAPIDO", name = "Rapido", sortOrder = 4)
  )
}

package com.example.data.repository

import com.example.core.time.DateTimeUtils
import com.example.data.repository.WorkProfileValidation.jsonNullable
import com.example.data.repository.WorkProfileValidation.jsonQuote
import com.example.domain.commute.CommuteJourney
import com.example.domain.commute.CommuteMode
import com.example.domain.commute.CommutePlace
import com.example.domain.commute.DailyCommuteRecord
import com.example.domain.kit.KitItem
import com.example.domain.kit.KitLocation

/**
 * Complete before/after JSON snapshot helpers for Kit & Commute audit records.
 */
internal object KitAndCommuteAuditHelper {

  fun kitLocationSnapshotJson(location: KitLocation): String = buildString {
    append('{')
    append("\"name\":${jsonQuote(location.name)},")
    append("\"seedKey\":${jsonNullable(location.seedKey)},")
    append("\"sortOrder\":${location.sortOrder},")
    append("\"isArchived\":${location.isArchived},")
    append("\"updatedAtEpochMs\":${location.updatedAtEpochMs}")
    append('}')
  }

  fun kitLocationCreateJson(after: KitLocation): String =
    """{"after":${kitLocationSnapshotJson(after)}}"""

  fun kitLocationChangeJson(before: KitLocation, after: KitLocation): String =
    """{"before":${kitLocationSnapshotJson(before)},"after":${kitLocationSnapshotJson(after)}}"""

  fun kitItemSnapshotJson(item: KitItem): String = buildString {
    append('{')
    append("\"name\":${jsonQuote(item.name)},")
    append("\"description\":${jsonNullable(item.description)},")
    append("\"issuedBy\":${jsonNullable(item.issuedBy)},")
    append("\"issueDate\":${jsonNullable(item.issueDate?.let(DateTimeUtils::formatIsoDate))},")
    append("\"currentLocationId\":${item.currentLocationId},")
    append("\"updatedAtEpochMs\":${item.updatedAtEpochMs}")
    append('}')
  }

  fun kitItemCreateJson(after: KitItem): String =
    """{"after":${kitItemSnapshotJson(after)}}"""

  fun kitItemChangeJson(before: KitItem, after: KitItem): String =
    """{"before":${kitItemSnapshotJson(before)},"after":${kitItemSnapshotJson(after)}}"""

  fun kitItemRemoveJson(before: KitItem): String =
    """{"removed":true,"before":${kitItemSnapshotJson(before)},"after":null}"""

  fun commutePlaceSnapshotJson(place: CommutePlace): String = buildString {
    append('{')
    append("\"name\":${jsonQuote(place.name)},")
    append("\"seedKey\":${jsonNullable(place.seedKey)},")
    append("\"sortOrder\":${place.sortOrder},")
    append("\"isArchived\":${place.isArchived},")
    append("\"updatedAtEpochMs\":${place.updatedAtEpochMs}")
    append('}')
  }

  fun commutePlaceCreateJson(after: CommutePlace): String =
    """{"after":${commutePlaceSnapshotJson(after)}}"""

  fun commutePlaceChangeJson(before: CommutePlace, after: CommutePlace): String =
    """{"before":${commutePlaceSnapshotJson(before)},"after":${commutePlaceSnapshotJson(after)}}"""

  fun commuteModeSnapshotJson(mode: CommuteMode): String = buildString {
    append('{')
    append("\"name\":${jsonQuote(mode.name)},")
    append("\"seedKey\":${jsonNullable(mode.seedKey)},")
    append("\"sortOrder\":${mode.sortOrder},")
    append("\"isArchived\":${mode.isArchived},")
    append("\"updatedAtEpochMs\":${mode.updatedAtEpochMs}")
    append('}')
  }

  fun commuteModeCreateJson(after: CommuteMode): String =
    """{"after":${commuteModeSnapshotJson(after)}}"""

  fun commuteModeChangeJson(before: CommuteMode, after: CommuteMode): String =
    """{"before":${commuteModeSnapshotJson(before)},"after":${commuteModeSnapshotJson(after)}}"""

  private fun commuteJourneySnapshotJson(journey: CommuteJourney?): String {
    if (journey == null) return "null"
    return buildString {
      append('{')
      append("\"pickupPlaceId\":${journey.pickupPlaceId},")
      append("\"pickupNameSnapshot\":${jsonQuote(journey.pickupNameSnapshot)},")
      append("\"dropPlaceId\":${journey.dropPlaceId},")
      append("\"dropNameSnapshot\":${jsonQuote(journey.dropNameSnapshot)},")
      append("\"modeId\":${journey.modeId},")
      append("\"modeNameSnapshot\":${jsonQuote(journey.modeNameSnapshot)},")
      append("\"providerOrPerson\":${jsonNullable(journey.providerOrPerson)},")
      append("\"notes\":${jsonNullable(journey.notes)}")
      append('}')
    }
  }

  fun dailyCommuteSnapshotJson(record: DailyCommuteRecord): String = buildString {
    append('{')
    append("\"travelDate\":${jsonQuote(DateTimeUtils.formatIsoDate(record.travelDate))},")
    append("\"outbound\":${commuteJourneySnapshotJson(record.outbound)},")
    append("\"returnJourney\":${commuteJourneySnapshotJson(record.returnJourney)},")
    append("\"updatedAtEpochMs\":${record.updatedAtEpochMs}")
    append('}')
  }

  fun dailyCommuteCreateJson(after: DailyCommuteRecord): String =
    """{"after":${dailyCommuteSnapshotJson(after)}}"""

  fun dailyCommuteChangeJson(before: DailyCommuteRecord, after: DailyCommuteRecord): String =
    """{"before":${dailyCommuteSnapshotJson(before)},"after":${dailyCommuteSnapshotJson(after)}}"""

  fun dailyCommuteRemoveJson(before: DailyCommuteRecord): String =
    """{"removed":true,"before":${dailyCommuteSnapshotJson(before)},"after":null}"""
}

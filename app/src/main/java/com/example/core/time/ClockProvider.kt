package com.example.core.time

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Abstraction over system wall-clock time so domain logic and attendance timestamping
 * remain deterministic and testable without relying on System.currentTimeMillis() directly.
 */
interface ClockProvider {
  fun nowEpochMs(): Long

  fun deviceZoneId(): ZoneId

  fun nowInstant(): Instant = Instant.ofEpochMilli(nowEpochMs())

  fun deviceOffsetSecondsAt(instant: Instant = nowInstant()): Int =
    deviceZoneId().rules.getOffset(instant).totalSeconds

  fun todayIn(zoneId: ZoneId): LocalDate = nowInstant().atZone(zoneId).toLocalDate()
}

class SystemClockProvider : ClockProvider {
  override fun nowEpochMs(): Long = System.currentTimeMillis()

  override fun deviceZoneId(): ZoneId = ZoneId.systemDefault()
}

object DateTimeUtils {
  private val isoDateFormatter: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

  fun parseIsoDate(value: String): LocalDate = LocalDate.parse(value, isoDateFormatter)

  fun formatIsoDate(date: LocalDate): String = date.format(isoDateFormatter)

  fun parseZoneIdOrDefault(zoneId: String, fallback: ZoneId = ZoneId.systemDefault()): ZoneId =
    runCatching { ZoneId.of(zoneId) }.getOrDefault(fallback)

  fun isValidZoneId(zoneId: String): Boolean =
    zoneId.isNotBlank() && runCatching { ZoneId.of(zoneId) }.isSuccess

  /**
   * Computes the anchored business workDate (YYYY-MM-DD) for a fixed punch instant
   * using the Work Profile's configured timezone rather than the phone's transient timezone.
   */
  fun workDateForInstant(epochMs: Long, profileTimeZoneId: String): LocalDate {
    val zone = ZoneId.of(profileTimeZoneId)
    return Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
  }

  fun formatOffset(offsetSeconds: Int): String = ZoneOffset.ofTotalSeconds(offsetSeconds).id
}

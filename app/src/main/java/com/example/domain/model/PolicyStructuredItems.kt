package com.example.domain.model

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import java.time.DayOfWeek

@JsonClass(generateAdapter = true)
data class NamedMoneyItem(
  val name: String,
  val amountPaise: Long
)

@JsonClass(generateAdapter = true)
data class LeaveQuotasConfig(
  val casualDays: Int = 0,
  val sickDays: Int = 0,
  val earnedDays: Int = 0
)

object PolicyJsonCodec {
  private val moshi: Moshi = Moshi.Builder().build()
  private val moneyListType = Types.newParameterizedType(List::class.java, NamedMoneyItem::class.java)
  private val moneyListAdapter = moshi.adapter<List<NamedMoneyItem>>(moneyListType)
  private val leaveQuotasAdapter = moshi.adapter(LeaveQuotasConfig::class.java)

  fun encodeMoneyItems(items: List<NamedMoneyItem>): String = moneyListAdapter.toJson(items)

  fun decodeMoneyItems(json: String): List<NamedMoneyItem> =
    runCatching { moneyListAdapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())

  fun encodeLeaveQuotas(config: LeaveQuotasConfig): String = leaveQuotasAdapter.toJson(config)

  fun decodeLeaveQuotas(json: String): LeaveQuotasConfig =
    runCatching { leaveQuotasAdapter.fromJson(json) ?: LeaveQuotasConfig() }
      .getOrDefault(LeaveQuotasConfig())
}

/**
 * Bitmask helpers for weekly off days (bit 0 = Monday .. bit 6 = Sunday).
 */
object WeeklyOffMask {
  fun bitFor(day: DayOfWeek): Int = 1 shl (day.value - 1)

  fun isOff(mask: Int, day: DayOfWeek): Boolean = (mask and bitFor(day)) != 0

  fun toggle(mask: Int, day: DayOfWeek): Int = mask xor bitFor(day)

  fun fromDays(days: Set<DayOfWeek>): Int = days.fold(0) { acc, day -> acc or bitFor(day) }

  fun toDays(mask: Int): Set<DayOfWeek> =
    DayOfWeek.entries.filter { isOff(mask, it) }.toSet()

  fun formatShort(mask: Int): String {
    val days = toDays(mask)
    if (days.isEmpty()) return "None"
    return days.joinToString(", ") { it.name.take(3).lowercase().replaceFirstChar(Char::uppercase) }
  }
}

object ShiftTimeUtils {
  fun isOvernight(startMinutesFromMidnight: Int, durationMinutes: Int): Boolean =
    startMinutesFromMidnight + durationMinutes >= 24 * 60

  fun formatMinutesAsClock(minutesFromMidnight: Int, use24Hour: Boolean = true): String {
    val normalized = ((minutesFromMidnight % (24 * 60)) + (24 * 60)) % (24 * 60)
    val hour = normalized / 60
    val minute = normalized % 60
    return if (use24Hour) {
      "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
    } else {
      val suffix = if (hour < 12) "AM" else "PM"
      val displayHour = when {
        hour == 0 -> 12
        hour > 12 -> hour - 12
        else -> hour
      }
      "$displayHour:${minute.toString().padStart(2, '0')} $suffix"
    }
  }

  fun parseClockMinutes(hhMm: String): Int? {
    val parts = hhMm.trim().split(":")
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return hour * 60 + minute
  }

  fun formatDuration(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
      h > 0 && m > 0 -> "${h}h ${m}m"
      h > 0 -> "${h}h"
      else -> "${m}m"
    }
  }
}

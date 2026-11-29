package com.example.ui.kit

import com.example.core.time.DateTimeUtils
import com.example.domain.kit.KitLocation
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONObject

/**
 * Consistent emoji indicators for Kit & Tools UI (zero custom SVGs or icon libraries).
 */
object KitEmojiHelper {

  const val KIT_HEADER_EMOJI = "🧰"
  const val LOCATION_LOCKER_EMOJI = "🔐"
  const val LOCATION_BAG_EMOJI = "🎒"
  const val LOCATION_HOME_EMOJI = "🏠"
  const val LOCATION_OFFICE_EMOJI = "🏢"
  const val LOCATION_CUSTOM_EMOJI = "📍"
  const val ARCHIVED_EMOJI = "🗄️"

  fun locationEmoji(location: KitLocation): String {
    if (location.isArchived) return ARCHIVED_EMOJI
    return when (location.seedKey?.uppercase(Locale.ROOT)) {
      "LOCKER" -> LOCATION_LOCKER_EMOJI
      "BAG" -> LOCATION_BAG_EMOJI
      "HOME" -> LOCATION_HOME_EMOJI
      "OFFICE" -> LOCATION_OFFICE_EMOJI
      else -> {
        val lower = location.name.trim().lowercase(Locale.ROOT)
        when {
          lower.contains("locker") -> LOCATION_LOCKER_EMOJI
          lower.contains("bag") || lower.contains("pack") -> LOCATION_BAG_EMOJI
          lower.contains("home") -> LOCATION_HOME_EMOJI
          lower.contains("office") || lower.contains("desk") -> LOCATION_OFFICE_EMOJI
          else -> LOCATION_CUSTOM_EMOJI
        }
      }
    }
  }

  fun formatLocationChipLabel(location: KitLocation, count: Int? = null): String {
    val emoji = locationEmoji(location)
    val suffix = if (location.isArchived) " (Archived)" else ""
    val countSuffix = if (count != null) " ($count)" else ""
    return "$emoji ${location.name}$suffix$countSuffix"
  }

  fun formatAuditTimestamp(
    epochMs: Long,
    timeZoneId: String,
    use24HourClock: Boolean
  ): String {
    val zone = DateTimeUtils.parseZoneIdOrDefault(timeZoneId, ZoneId.systemDefault())
    val pattern = if (use24HourClock) "yyyy-MM-dd HH:mm" else "yyyy-MM-dd hh:mm a"
    val formatter = DateTimeFormatter.ofPattern(pattern, Locale.US)
    return Instant.ofEpochMilli(epochMs).atZone(zone).format(formatter)
  }

  fun summarizeAuditJson(jsonText: String): String {
    return runCatching {
      val root = JSONObject(jsonText)
      val before = root.optJSONObject("before")
      val after = root.optJSONObject("after")
      val removed = root.optBoolean("removed", false)
      when {
        removed && before != null -> {
          val name = before.optString("name", "item")
          val locId = before.optString("currentLocationId", "?")
          "Removed snapshot: $name (location #$locId)"
        }
        before != null && after != null -> {
          val keys = linkedSetOf<String>()
          before.keys().forEach { keys.add(it) }
          after.keys().forEach { keys.add(it) }
          val diffs = keys.mapNotNull { key ->
            val b = if (before.isNull(key)) "none" else before.opt(key)?.toString() ?: "none"
            val a = if (after.isNull(key)) "none" else after.opt(key)?.toString() ?: "none"
            if (b != a) "$key: $b → $a" else null
          }
          if (diffs.isEmpty()) "No field values changed." else diffs.joinToString("\n")
        }
        after != null -> {
          val name = after.optString("name", "")
          if (name.isNotEmpty()) "Created: $name" else jsonText
        }
        else -> jsonText
      }
    }.getOrDefault(jsonText)
  }
}

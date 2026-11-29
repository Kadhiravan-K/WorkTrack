package com.example.ui.commute

import com.example.core.time.DateTimeUtils
import com.example.domain.commute.CommuteMode
import com.example.domain.commute.CommutePlace
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONObject

/**
 * Consistent emoji indicators and audit summary formatting for Daily Commute UI
 * (zero custom SVGs, image assets, or external icon libraries).
 */
object CommuteEmojiHelper {

  const val HEADER_EMOJI = "🚌"
  const val OUTBOUND_EMOJI = "➡️"
  const val RETURN_EMOJI = "⬅️"
  const val PLACE_DEFAULT_EMOJI = "📍"
  const val PLACE_OFFICE_EMOJI = "🏢"
  const val PLACE_HOME_EMOJI = "🏠"
  const val MODE_BUS_EMOJI = "🚌"
  const val MODE_LIFT_EMOJI = "🚗"
  const val MODE_WALK_EMOJI = "🚶"
  const val MODE_RAPIDO_EMOJI = "🛵"
  const val MODE_TRAIN_EMOJI = "🚆"
  const val MODE_CUSTOM_EMOJI = "🧭"
  const val ARCHIVED_EMOJI = "🗄️"

  fun placeEmoji(place: CommutePlace): String {
    if (place.isArchived) return ARCHIVED_EMOJI
    return placeEmojiByName(place.name, place.seedKey)
  }

  fun placeEmojiByName(name: String, seedKey: String? = null): String {
    if (seedKey?.uppercase(Locale.ROOT) == "OFFICE") return PLACE_OFFICE_EMOJI
    val lower = name.trim().lowercase(Locale.ROOT)
    return when {
      lower.contains("office") || lower.contains("plant") || lower.contains("work") -> PLACE_OFFICE_EMOJI
      lower.contains("home") || lower.contains("house") || lower.contains("pg") -> PLACE_HOME_EMOJI
      else -> PLACE_DEFAULT_EMOJI
    }
  }

  fun modeEmoji(mode: CommuteMode): String {
    if (mode.isArchived) return ARCHIVED_EMOJI
    return modeEmojiByName(mode.name, mode.seedKey)
  }

  fun modeEmojiByName(name: String, seedKey: String? = null): String {
    return when (seedKey?.uppercase(Locale.ROOT)) {
      "BUS" -> MODE_BUS_EMOJI
      "LIFT" -> MODE_LIFT_EMOJI
      "WALK" -> MODE_WALK_EMOJI
      "RAPIDO" -> MODE_RAPIDO_EMOJI
      else -> {
        val lower = name.trim().lowercase(Locale.ROOT)
        when {
          lower.contains("bus") || lower.contains("shuttle") -> MODE_BUS_EMOJI
          lower.contains("lift") || lower.contains("car") || lower.contains("cab") -> MODE_LIFT_EMOJI
          lower.contains("walk") -> MODE_WALK_EMOJI
          lower.contains("rapido") || lower.contains("bike") || lower.contains("auto") || lower.contains("scooter") -> MODE_RAPIDO_EMOJI
          lower.contains("train") || lower.contains("metro") -> MODE_TRAIN_EMOJI
          else -> MODE_CUSTOM_EMOJI
        }
      }
    }
  }

  fun formatPlaceLabel(place: CommutePlace): String {
    val suffix = if (place.isArchived) " (Archived)" else ""
    return "${placeEmoji(place)} ${place.name}$suffix"
  }

  fun formatModeLabel(mode: CommuteMode): String {
    val suffix = if (mode.isArchived) " (Archived)" else ""
    return "${modeEmoji(mode)} ${mode.name}$suffix"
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
          val date = before.optString("travelDate", "")
          if (date.isNotEmpty()) "Removed commute snapshot for $date" else "Removed snapshot"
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
          val date = after.optString("travelDate", "")
          val name = after.optString("name", "")
          when {
            date.isNotEmpty() -> "Created commute log for $date"
            name.isNotEmpty() -> "Created: $name"
            else -> jsonText
          }
        }
        else -> jsonText
      }
    }.getOrDefault(jsonText)
  }
}

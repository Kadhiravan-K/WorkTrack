package com.example.core.money

import com.example.domain.model.EpfRoundingMode
import kotlin.math.abs

/**
 * Money helpers operating strictly in minor units (Long paise, 100 paise = 1 major unit)
 * so salary, deduction, and EPF calculations avoid floating-point rounding drift.
 */
object MoneyMath {
  const val MINOR_UNITS_PER_MAJOR: Long = 100L
  const val BPS_DENOMINATOR: Long = 10_000L

  fun applyBasisPoints(amountPaise: Long, rateBps: Int, roundingMode: EpfRoundingMode): Long {
    if (amountPaise == 0L || rateBps == 0) return 0L
    val exactPaiseTimesDenominator = amountPaise * rateBps.toLong()
    val rawPaise = divideNearest(exactPaiseTimesDenominator, BPS_DENOMINATOR)
    return roundPaise(rawPaise, roundingMode)
  }

  fun roundPaise(paise: Long, mode: EpfRoundingMode): Long {
    return when (mode) {
      EpfRoundingMode.EXACT_PAISE -> paise
      EpfRoundingMode.NEAREST_RUPEE -> {
        val sign = if (paise < 0) -1L else 1L
        val absVal = abs(paise)
        val remainder = absVal % MINOR_UNITS_PER_MAJOR
        val roundedMajor =
          if (remainder >= 50L) {
            (absVal / MINOR_UNITS_PER_MAJOR) + 1L
          } else {
            absVal / MINOR_UNITS_PER_MAJOR
          }
        sign * roundedMajor * MINOR_UNITS_PER_MAJOR
      }
      EpfRoundingMode.FLOOR_RUPEE -> {
        val sign = if (paise < 0) -1L else 1L
        val absVal = abs(paise)
        sign * (absVal / MINOR_UNITS_PER_MAJOR) * MINOR_UNITS_PER_MAJOR
      }
      EpfRoundingMode.CEIL_RUPEE -> {
        val sign = if (paise < 0) -1L else 1L
        val absVal = abs(paise)
        val remainder = absVal % MINOR_UNITS_PER_MAJOR
        val major =
          if (remainder > 0L) (absVal / MINOR_UNITS_PER_MAJOR) + 1L
          else absVal / MINOR_UNITS_PER_MAJOR
        sign * major * MINOR_UNITS_PER_MAJOR
      }
    }
  }

  fun formatMinorUnits(paise: Long, currencySymbol: String = "₹"): String {
    val sign = if (paise < 0) "-" else ""
    val absVal = abs(paise)
    val major = absVal / MINOR_UNITS_PER_MAJOR
    val minor = absVal % MINOR_UNITS_PER_MAJOR
    return "$sign$currencySymbol$major.${minor.toString().padStart(2, '0')}"
  }

  private fun divideNearest(numerator: Long, denominator: Long): Long {
    val sign = if (numerator < 0) -1L else 1L
    val absNum = abs(numerator)
    val quotient = absNum / denominator
    val remainder = absNum % denominator
    val rounded = if (remainder * 2L >= denominator) quotient + 1L else quotient
    return sign * rounded
  }
}

package com.example.core

import com.example.core.money.MoneyMath
import com.example.core.time.DateTimeUtils
import com.example.domain.model.EpfRoundingMode
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyAndTimeTest {

  @Test
  fun `applies configurable EPF rounding modes accurately in paise`() {
    // 15,000.00 INR * 8.33% = 1,249.50 INR (124,950 paise)
    val wagePaise = 1_500_000L
    assertEquals(125_000L, MoneyMath.applyBasisPoints(wagePaise, 833, EpfRoundingMode.NEAREST_RUPEE))
    assertEquals(124_900L, MoneyMath.applyBasisPoints(wagePaise, 833, EpfRoundingMode.FLOOR_RUPEE))
    assertEquals(125_000L, MoneyMath.applyBasisPoints(wagePaise, 833, EpfRoundingMode.CEIL_RUPEE))
    assertEquals(124_950L, MoneyMath.applyBasisPoints(wagePaise, 833, EpfRoundingMode.EXACT_PAISE))
  }

  @Test
  fun `anchors workDate strictly in Work Profile timezone regardless of UTC date`() {
    // 2026-04-01T20:00:00Z is 2026-04-02 01:30 in Asia/Kolkata (+05:30) and 2026-04-01 16:00 in America/New_York (-04:00)
    val instantMs = Instant.parse("2026-04-01T20:00:00Z").toEpochMilli()

    assertEquals(
      LocalDate.parse("2026-04-02"),
      DateTimeUtils.workDateForInstant(instantMs, "Asia/Kolkata")
    )
    assertEquals(
      LocalDate.parse("2026-04-01"),
      DateTimeUtils.workDateForInstant(instantMs, "America/New_York")
    )
  }

  @Test
  fun `formats paise minor units cleanly`() {
    assertEquals("₹25000.50", MoneyMath.formatMinorUnits(2_500_050L))
    assertEquals("-₹125.05", MoneyMath.formatMinorUnits(-12_505L))
  }
}

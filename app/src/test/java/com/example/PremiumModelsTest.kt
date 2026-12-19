package com.example

import com.example.data.GuideLanguage
import com.example.data.PremiumPlans
import com.example.data.PremiumState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PremiumModelsTest {
  @Test
  fun guideLanguageFromCodeFallsBackToBengali() {
    assertEquals(GuideLanguage.EN, GuideLanguage.fromCode("en"))
    assertEquals(GuideLanguage.BN, GuideLanguage.fromCode("bn"))
    assertEquals(GuideLanguage.HI, GuideLanguage.fromCode("HI"))
    assertEquals(GuideLanguage.BN, GuideLanguage.fromCode("unknown"))
    assertEquals(GuideLanguage.BN, GuideLanguage.fromCode(null))
  }

  @Test
  fun premiumPlansCover6hTo7dWithPositiveCosts() {
    val ids = PremiumPlans.ALL.map { it.id }
    assertEquals(listOf("6h", "12h", "1d", "2d", "3d", "7d"), ids)
    assertTrue(PremiumPlans.ALL.all { it.costPoints > 0 && it.durationMs > 0L })
    assertEquals(60L, PremiumPlans.REQUIRED_TASK_SECONDS)
    assertEquals(1, PremiumPlans.POINTS_PER_TASK)
  }

  @Test
  fun premiumStateActiveAndFormatting() {
    val now = 1_000_000L
    val inactive = PremiumState(points = 3, premiumUntilMs = now - 1L)
    assertFalse(inactive.isActive(now))
    assertEquals(0L, inactive.remainingMs(now))
    assertEquals("Expired", inactive.formatRemaining(now))

    val twoHours = PremiumState(points = 1, premiumUntilMs = now + 2L * 3_600_000L + 15L * 60_000L)
    assertTrue(twoHours.isActive(now))
    assertEquals("2h 15m left", twoHours.formatRemaining(now))

    val threeDays = PremiumState(points = 0, premiumUntilMs = now + 3L * 86_400_000L + 4L * 3_600_000L)
    assertTrue(threeDays.isActive(now))
    assertEquals("3d 4h left", threeDays.formatRemaining(now))
  }
}

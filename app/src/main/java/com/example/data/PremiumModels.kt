package com.example.data

import androidx.compose.runtime.Immutable
import com.example.R

enum class GuideLanguage(val code: String, val label: String) {
  EN("en", "English"),
  BN("bn", "বাংলা"),
  HI("hi", "हिन्दी");

  companion object {
    fun fromCode(code: String?): GuideLanguage =
        entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: BN
  }
}

@Immutable
data class PremiumPlan(
    val id: String,
    val labelRes: Int,
    val shortDuration: String,
    val durationMs: Long,
    val costPoints: Int,
)

object PremiumPlans {
  const val REQUIRED_TASK_SECONDS: Long = 60L
  const val POINTS_PER_TASK: Int = 1

  val ALL: List<PremiumPlan> =
      listOf(
          PremiumPlan(
              id = "6h",
              labelRes = R.string.premium_plan_6h,
              shortDuration = "6h",
              durationMs = 6L * 60L * 60L * 1000L,
              costPoints = 2,
          ),
          PremiumPlan(
              id = "12h",
              labelRes = R.string.premium_plan_12h,
              shortDuration = "12h",
              durationMs = 12L * 60L * 60L * 1000L,
              costPoints = 3,
          ),
          PremiumPlan(
              id = "1d",
              labelRes = R.string.premium_plan_1d,
              shortDuration = "1d",
              durationMs = 24L * 60L * 60L * 1000L,
              costPoints = 5,
          ),
          PremiumPlan(
              id = "2d",
              labelRes = R.string.premium_plan_2d,
              shortDuration = "2d",
              durationMs = 2L * 24L * 60L * 60L * 1000L,
              costPoints = 9,
          ),
          PremiumPlan(
              id = "3d",
              labelRes = R.string.premium_plan_3d,
              shortDuration = "3d",
              durationMs = 3L * 24L * 60L * 60L * 1000L,
              costPoints = 12,
          ),
          PremiumPlan(
              id = "7d",
              labelRes = R.string.premium_plan_7d,
              shortDuration = "7d",
              durationMs = 7L * 24L * 60L * 60L * 1000L,
              costPoints = 25,
          ),
      )
}

sealed interface PointTaskResult {
  data object None : PointTaskResult
  data object Completed : PointTaskResult
  data class FailedTooEarly(val elapsedSeconds: Long) : PointTaskResult
}

@Immutable
data class PremiumState(
    val points: Int = 0,
    val premiumUntilMs: Long = 0L,
    val pendingTaskStartMs: Long = 0L,
    val guideLanguage: GuideLanguage = GuideLanguage.BN,
    val lastTaskResult: PointTaskResult = PointTaskResult.None,
) {
  fun isActive(nowMs: Long = System.currentTimeMillis()): Boolean = premiumUntilMs > nowMs

  fun remainingMs(nowMs: Long = System.currentTimeMillis()): Long =
      (premiumUntilMs - nowMs).coerceAtLeast(0L)

  fun formatRemaining(nowMs: Long = System.currentTimeMillis()): String {
    val remSec = remainingMs(nowMs) / 1000L
    if (remSec <= 0L) return "Expired"
    val days = remSec / 86_400L
    val hours = (remSec % 86_400L) / 3_600L
    val mins = (remSec % 3_600L) / 60L
    return when {
      days > 0L -> "${days}d ${hours}h left"
      hours > 0L -> "${hours}h ${mins}m left"
      else -> "${mins.coerceAtLeast(1L)}m left"
    }
  }
}

package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

val AppShapes =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(14.dp),
        large = RoundedCornerShape(16.dp),
        extraLarge = RoundedCornerShape(24.dp),
    )

fun parseHexColor(hex: String, fallback: Color = DefaultNeonAccent): Color {
  val clean = hex.trim().removePrefix("#")
  val normalized =
      when (clean.length) {
        3 -> clean.map { "$it$it" }.joinToString("")
        6 -> clean
        8 -> clean
        else -> return fallback
      }
  return try {
    val value = normalized.toLong(16)
    if (normalized.length == 6) Color((0xFF000000L or value).toInt())
    else Color(value.toInt())
  } catch (_: Exception) {
    fallback
  }
}

@Composable
fun AnimeNeonTheme(
    accentHex: String = "#d946ef",
    content: @Composable () -> Unit,
) {
  val colorScheme =
      remember(accentHex) {
        val accent = parseHexColor(accentHex, DefaultNeonAccent)
        val onAccent = if (accent.luminance() > 0.45f) Color(0xFF0B0B12) else Color(0xFFFFFFFF)
        val accentContainer = lerp(ObsidianBg, accent, 0.24f)
        val onAccentContainer = lerp(accent, Color.White, 0.72f)
        val secondaryContainer = lerp(ObsidianBg, SecondaryViolet, 0.22f)
        val onSecondaryContainer = lerp(SecondaryViolet, Color.White, 0.78f)
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accentContainer,
            onPrimaryContainer = onAccentContainer,
            secondary = SecondaryViolet,
            onSecondary = Color.White,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = StarGold,
            onTertiary = Color(0xFF0B0B12),
            background = ObsidianBg,
            onBackground = TextPrimary,
            surface = ObsidianSurface,
            onSurface = TextPrimary,
            surfaceVariant = ObsidianContainer,
            onSurfaceVariant = TextSecondary,
            surfaceContainerLowest = ObsidianBg,
            surfaceContainerLow = ObsidianContainerLow,
            surfaceContainer = ObsidianContainer,
            surfaceContainerHigh = ObsidianContainerHigh,
            surfaceContainerHighest = ObsidianContainerHighest,
            outline = ObsidianOutline,
            outlineVariant = ObsidianOutlineVariant,
            error = StatusError,
            onError = OnStatusError,
            errorContainer = ErrorContainerDark,
            onErrorContainer = Color(0xFFFCA5A5),
        )
      }

  MaterialTheme(
      colorScheme = colorScheme,
      typography = AppTypography,
      shapes = AppShapes,
      content = content,
  )
}

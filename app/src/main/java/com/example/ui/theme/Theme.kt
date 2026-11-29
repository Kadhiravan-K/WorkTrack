package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.example.domain.model.ThemeMode

private val LightColorScheme = lightColorScheme(
  primary = EmeraldPrimaryLight,
  onPrimary = OnEmeraldPrimaryLight,
  primaryContainer = EmeraldContainerLight,
  onPrimaryContainer = OnEmeraldContainerLight,
  secondary = SlateSecondaryLight,
  onSecondary = OnSlateSecondaryLight,
  secondaryContainer = SlateContainerLight,
  onSecondaryContainer = OnSlateSecondaryContainerLight,
  tertiary = AmberTertiaryLight,
  onTertiary = OnAmberTertiaryLight,
  tertiaryContainer = AmberContainerLight,
  onTertiaryContainer = OnAmberContainerLight,
  background = PaperBackgroundLight,
  onBackground = InkOnSurfaceLight,
  surface = PaperSurfaceLight,
  onSurface = InkOnSurfaceLight,
  surfaceVariant = CardSurfaceContainerHighLight,
  onSurfaceVariant = InkMutedLight,
  surfaceContainer = CardSurfaceContainerLight,
  surfaceContainerHigh = CardSurfaceContainerHighLight,
  outline = HairlineOutlineLight,
  outlineVariant = HairlineOutlineVariantLight,
  error = ErrorLight,
  onError = OnErrorLight,
  errorContainer = ErrorContainerLight,
  onErrorContainer = OnErrorContainerLight
)

private val DarkColorScheme = darkColorScheme(
  primary = EmeraldPrimaryDark,
  onPrimary = OnEmeraldPrimaryDark,
  primaryContainer = EmeraldContainerDark,
  onPrimaryContainer = OnEmeraldContainerDark,
  secondary = SlateSecondaryDark,
  onSecondary = OnSlateSecondaryDark,
  secondaryContainer = SlateContainerDark,
  onSecondaryContainer = OnSlateSecondaryContainerDark,
  tertiary = AmberTertiaryDark,
  onTertiary = OnAmberTertiaryDark,
  tertiaryContainer = AmberContainerDark,
  onTertiaryContainer = OnAmberContainerDark,
  background = ObsidianBackgroundDark,
  onBackground = InkOnSurfaceDark,
  surface = ObsidianSurfaceDark,
  onSurface = InkOnSurfaceDark,
  surfaceVariant = CardSurfaceContainerHighDark,
  onSurfaceVariant = InkMutedDark,
  surfaceContainer = CardSurfaceContainerDark,
  surfaceContainerHigh = CardSurfaceContainerHighDark,
  outline = HairlineOutlineDark,
  outlineVariant = HairlineOutlineVariantDark,
  error = ErrorDark,
  onError = OnErrorDark,
  errorContainer = ErrorContainerDark,
  onErrorContainer = OnErrorContainerDark
)

val WorkTrackShapes = Shapes(
  extraSmall = RoundedCornerShape(8.dp),
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(22.dp),
  extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun WorkTrackTheme(
  themeMode: ThemeMode = ThemeMode.SYSTEM,
  content: @Composable () -> Unit
) {
  val useDark = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
  }

  MaterialTheme(
    colorScheme = if (useDark) DarkColorScheme else LightColorScheme,
    typography = WorkTrackTypography,
    shapes = WorkTrackShapes,
    content = content
  )
}

package com.opentube.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
  primary = CrimsonRed,
  onPrimary = Color.White,
  primaryContainer = Color(0xFF5C111B),
  onPrimaryContainer = Color(0xFFFFDAD9),
  secondary = EmeraldAccent,
  onSecondary = Color(0xFF002112),
  background = CharcoalBg,
  onBackground = TextPrimaryDark,
  surface = CharcoalSurface,
  onSurface = TextPrimaryDark,
  surfaceVariant = CharcoalSurfaceVariant,
  onSurfaceVariant = TextSecondaryDark,
  outline = CharcoalOutline,
  error = Color(0xFFFF6B6B),
)

private val LightColorScheme = lightColorScheme(
  primary = CrimsonRedDark,
  onPrimary = Color.White,
  primaryContainer = Color(0xFFFFDAD9),
  onPrimaryContainer = Color(0xFF410008),
  secondary = Color(0xFF0D8A53),
  onSecondary = Color.White,
  background = LightBg,
  onBackground = TextPrimaryLight,
  surface = LightSurface,
  onSurface = TextPrimaryLight,
  surfaceVariant = LightSurfaceVariant,
  onSurfaceVariant = TextSecondaryLight,
  outline = LightOutline,
  error = Color(0xFFBA1A1A),
)

val OpenTubeTypography = Typography(
  titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, lineHeight = 26.sp),
  titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
  titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 19.sp),
  bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal, lineHeight = 21.sp),
  bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, lineHeight = 18.sp),
  bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal, lineHeight = 16.sp),
  labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp),
  labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 14.sp),
)

@Composable
fun OpenTubeTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
  val view = LocalView.current
  if (!view.isInEditMode) {
    // Keyed on the theme (not a SideEffect) so unrelated recompositions don't undo screens that
    // temporarily override the bar icons, like the player's black status bar area.
    DisposableEffect(view, darkTheme) {
      val window = (view.context as? Activity)?.window
      if (window != null) {
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
      }
      onDispose { }
    }
  }
  MaterialTheme(
    colorScheme = colorScheme,
    typography = OpenTubeTypography,
    content = content,
  )
}

package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColorScheme =
  lightColorScheme(
    primary = NeonGreen,
    secondary = CyberCyan,
    tertiary = BrightPink,
    background = DarkBackground,
    surface = TerminalDarkGray,
    onPrimary = TerminalBlack,
    onSecondary = TerminalBlack,
    onTertiary = TerminalBlack,
    onBackground = PureWhite,
    onSurface = PureWhite,
    surfaceVariant = TerminalLightGray,
    onSurfaceVariant = MutedText
  )

private val DarkColorScheme =
  darkColorScheme(
    primary = Color(0xFF38BDF8),
    secondary = Color(0xFF4ADE80),
    tertiary = Color(0xFFF472B6),
    background = Color(0xFF0B1120),
    surface = Color(0xFF1E293B),
    onPrimary = Color(0xFF0B1120),
    onSecondary = Color(0xFF0B1120),
    onTertiary = Color(0xFF0B1120),
    onBackground = Color(0xFFF1F5F9),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF334155),
    onSurfaceVariant = Color(0xFF94A3B8)
  )

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean? = null,
  content: @Composable () -> Unit,
) {
  val prefDark by ThemePreferences.isDarkTheme.collectAsState()
  val useDark = darkTheme ?: prefDark
  val colorScheme = if (useDark) DarkColorScheme else LightColorScheme
  val view = LocalView.current

  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as Activity).window
      val insetsController = WindowCompat.getInsetsController(window, view)
      insetsController.isAppearanceLightStatusBars = !useDark
      insetsController.isAppearanceLightNavigationBars = !useDark
    }
  }

  MaterialTheme(
    colorScheme = colorScheme,
    typography = Typography,
    content = content
  )
}

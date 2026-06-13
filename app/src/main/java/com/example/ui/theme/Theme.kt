package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme =
  darkColorScheme(
    primary = Color(0xFFD0BCFF),        // #D0BCFF
    onPrimary = Color(0xFF381E72),      // #381E72
    primaryContainer = Color(0xFF49454F), // #49454F
    onPrimaryContainer = Color(0xFFE6E1E5),
    secondary = Color(0xFFCCC2DC),
    onSecondary = Color(0xFF332D41),
    secondaryContainer = Color(0xFF2B2930), // #2B2930
    onSecondaryContainer = Color(0xFFE6DFF3),
    tertiary = Color(0xFF4ADE80),       // Path green
    onTertiary = Color(0xFF003816),
    background = Color(0xFF1C1B1F),     // #1C1B1F
    onBackground = Color(0xFFE6E1E5),   // #E6E1E5
    surface = Color(0xFF141218),        // Map base / surface
    onSurface = Color(0xFFE6E1E5),
    surfaceVariant = Color(0xFF211F26),  // Stats backgrounds / setting containers
    onSurfaceVariant = Color(0xFFCAC4D0), // #CAC4D0
    outline = Color(0xFF49454F),         // #49454F
    error = Color(0xFFFFB4AB),          // #FFB4AB
    onError = Color(0xFF690005)          // #690005
  )

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = true, // Force dark theme for the immersive dark visual identity
  dynamicColor: Boolean = false, // Disable dynamic developer wallpaper override to preserve custom brand colors
  content: @Composable () -> Unit,
) {
  val colorScheme = DarkColorScheme

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}

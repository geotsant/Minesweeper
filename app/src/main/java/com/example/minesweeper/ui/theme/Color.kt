package com.example.minesweeper.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Fallback HCT tonal palettes used ONLY on Android < 12 (API < 31) where
 * dynamic wallpaper colors are unavailable.
 * Source seed: Neutral-sage hue (~115°, primary chroma 36, tertiary hue+60° chroma 24).
 */
val FallbackDarkColorScheme = darkColorScheme(
    primary = Color(0xFFB7D09B),
    onPrimary = Color(0xFF233610),
    primaryContainer = Color(0xFF394D24),
    onPrimaryContainer = Color(0xFFD3EDB6),
    secondary = Color(0xFFC1CAB4),
    onSecondary = Color(0xFF2B3324),
    secondaryContainer = Color(0xFF414939),
    onSecondaryContainer = Color(0xFFDDE6CF),
    tertiary = Color(0xFFA0CFD0),
    onTertiary = Color(0xFF003738),
    tertiaryContainer = Color(0xFF1E4E4F),
    onTertiaryContainer = Color(0xFFBBEBEC),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF11140E),
    onBackground = Color(0xFFE1E4D9),
    surface = Color(0xFF11140E),
    onSurface = Color(0xFFE1E4D9),
    surfaceVariant = Color(0xFF44483D),
    onSurfaceVariant = Color(0xFFC4C8BA),
    surfaceContainerLowest = Color(0xFF0C0F0A),
    surfaceContainerLow = Color(0xFF191D16),
    surfaceContainer = Color(0xFF1D211A),
    surfaceContainerHigh = Color(0xFF282B24),
    surfaceContainerHighest = Color(0xFF32362E),
    outline = Color(0xFF8E9285),
    outlineVariant = Color(0xFF44483D)
)

val FallbackLightColorScheme = lightColorScheme(
    primary = Color(0xFF50663A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3EDB6),
    onPrimaryContainer = Color(0xFF0F2001),
    secondary = Color(0xFF59624E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDDE6CF),
    onSecondaryContainer = Color(0xFF171E0F),
    tertiary = Color(0xFF386667),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFBBEBEC),
    onTertiaryContainer = Color(0xFF002021),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF9FAF0),
    onBackground = Color(0xFF1A1C17),
    surface = Color(0xFFF9FAF0),
    onSurface = Color(0xFF1A1C17),
    surfaceVariant = Color(0xFFE0E4D5),
    onSurfaceVariant = Color(0xFF44483D),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F5EB),
    surfaceContainer = Color(0xFFEEF0E5),
    surfaceContainerHigh = Color(0xFFE8EAE0),
    surfaceContainerHighest = Color(0xFFE2E4DA),
    outline = Color(0xFF74786C),
    outlineVariant = Color(0xFFC4C8BA)
)

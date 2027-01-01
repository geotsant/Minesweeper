package com.example.minesweeper.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * Blends all Material color roles between the light and dark palettes from a single
 * animated fraction. One animation drives the whole theme instead of ~30 separate
 * color animations, which keeps the Settings dark/light switch responsive.
 */
private fun lerpColorScheme(light: ColorScheme, dark: ColorScheme, fraction: Float): ColorScheme {
    val f = fraction.coerceIn(0f, 1f)
    fun mix(lightColor: Color, darkColor: Color): Color = lerp(lightColor, darkColor, f)

    return light.copy(
        primary = mix(light.primary, dark.primary),
        onPrimary = mix(light.onPrimary, dark.onPrimary),
        primaryContainer = mix(light.primaryContainer, dark.primaryContainer),
        onPrimaryContainer = mix(light.onPrimaryContainer, dark.onPrimaryContainer),
        inversePrimary = mix(light.inversePrimary, dark.inversePrimary),
        secondary = mix(light.secondary, dark.secondary),
        onSecondary = mix(light.onSecondary, dark.onSecondary),
        secondaryContainer = mix(light.secondaryContainer, dark.secondaryContainer),
        onSecondaryContainer = mix(light.onSecondaryContainer, dark.onSecondaryContainer),
        tertiary = mix(light.tertiary, dark.tertiary),
        onTertiary = mix(light.onTertiary, dark.onTertiary),
        tertiaryContainer = mix(light.tertiaryContainer, dark.tertiaryContainer),
        onTertiaryContainer = mix(light.onTertiaryContainer, dark.onTertiaryContainer),
        background = mix(light.background, dark.background),
        onBackground = mix(light.onBackground, dark.onBackground),
        surface = mix(light.surface, dark.surface),
        onSurface = mix(light.onSurface, dark.onSurface),
        surfaceVariant = mix(light.surfaceVariant, dark.surfaceVariant),
        onSurfaceVariant = mix(light.onSurfaceVariant, dark.onSurfaceVariant),
        surfaceTint = mix(light.surfaceTint, dark.surfaceTint),
        inverseSurface = mix(light.inverseSurface, dark.inverseSurface),
        inverseOnSurface = mix(light.inverseOnSurface, dark.inverseOnSurface),
        error = mix(light.error, dark.error),
        onError = mix(light.onError, dark.onError),
        errorContainer = mix(light.errorContainer, dark.errorContainer),
        onErrorContainer = mix(light.onErrorContainer, dark.onErrorContainer),
        outline = mix(light.outline, dark.outline),
        outlineVariant = mix(light.outlineVariant, dark.outlineVariant),
        scrim = mix(light.scrim, dark.scrim),
        surfaceBright = mix(light.surfaceBright, dark.surfaceBright),
        surfaceContainer = mix(light.surfaceContainer, dark.surfaceContainer),
        surfaceContainerHigh = mix(light.surfaceContainerHigh, dark.surfaceContainerHigh),
        surfaceContainerHighest = mix(light.surfaceContainerHighest, dark.surfaceContainerHighest),
        surfaceContainerLow = mix(light.surfaceContainerLow, dark.surfaceContainerLow),
        surfaceContainerLowest = mix(light.surfaceContainerLowest, dark.surfaceContainerLowest),
        surfaceDim = mix(light.surfaceDim, dark.surfaceDim),
        primaryFixed = mix(light.primaryFixed, dark.primaryFixed),
        primaryFixedDim = mix(light.primaryFixedDim, dark.primaryFixedDim),
        onPrimaryFixed = mix(light.onPrimaryFixed, dark.onPrimaryFixed),
        onPrimaryFixedVariant = mix(light.onPrimaryFixedVariant, dark.onPrimaryFixedVariant),
        secondaryFixed = mix(light.secondaryFixed, dark.secondaryFixed),
        secondaryFixedDim = mix(light.secondaryFixedDim, dark.secondaryFixedDim),
        onSecondaryFixed = mix(light.onSecondaryFixed, dark.onSecondaryFixed),
        onSecondaryFixedVariant = mix(light.onSecondaryFixedVariant, dark.onSecondaryFixedVariant),
        tertiaryFixed = mix(light.tertiaryFixed, dark.tertiaryFixed),
        tertiaryFixedDim = mix(light.tertiaryFixedDim, dark.tertiaryFixedDim),
        onTertiaryFixed = mix(light.onTertiaryFixed, dark.onTertiaryFixed),
        onTertiaryFixedVariant = mix(light.onTertiaryFixedVariant, dark.onTertiaryFixedVariant)
    )
}

/**
 * Root Minesweeper theme: resolves the dynamic wallpaper palette on Android 12+ (or the
 * sage fallback palette on older devices), animates color transitions, updates system bar
 * icon contrast, and applies the expressive typography, shape scales and motion scheme.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MinesweeperTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val reducedMotion = rememberReducedMotion()

    // Resolve both palettes once so switching themes only interpolates colors.
    val lightScheme = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dynamicLightColorScheme(context)
        } else {
            FallbackLightColorScheme
        }
    }
    val darkScheme = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dynamicDarkColorScheme(context)
        } else {
            FallbackDarkColorScheme
        }
    }

    val colorFraction by animateFloatAsState(
        targetValue = if (darkTheme) 1f else 0f,
        animationSpec = M3EMotion.fastEffectsFloatSpring(reducedMotion),
        label = "themeColorFraction"
    )
    val animatedScheme = remember(colorFraction, lightScheme, darkScheme) {
        lerpColorScheme(lightScheme, darkScheme, colorFraction)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    val motionScheme = remember(reducedMotion) { expressiveMotionScheme(reducedMotion) }

    MaterialExpressiveTheme(
        colorScheme = animatedScheme,
        motionScheme = motionScheme,
        typography = ChunkyTypography,
        shapes = M3EShapes,
        content = content
    )
}

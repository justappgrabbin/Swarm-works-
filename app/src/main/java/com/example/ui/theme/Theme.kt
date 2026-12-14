package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DualWorldColorScheme = darkColorScheme(
    primary = ResonanceCyan,
    onPrimary = ObsidianBg,
    primaryContainer = ResonanceCyanDeep,
    onPrimaryContainer = ResonanceCyan,
    secondary = DodecaAmber,
    onSecondary = ObsidianBg,
    secondaryContainer = DodecaAmberDeep,
    onSecondaryContainer = DodecaAmber,
    tertiary = MorphoViolet,
    onTertiary = ObsidianBg,
    tertiaryContainer = MorphoVioletDeep,
    onTertiaryContainer = MorphoViolet,
    background = ObsidianBg,
    onBackground = InkPrimary,
    surface = ObsidianSurface,
    onSurface = InkPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
    error = DissonanceRed,
    onError = ObsidianBg
)

@Composable
fun DualWorldTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = false
        }
    }

    MaterialTheme(
        colorScheme = DualWorldColorScheme,
        typography = AppTypography,
        content = content
    )
}

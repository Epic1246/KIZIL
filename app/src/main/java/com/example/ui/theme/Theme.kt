package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DuskColorScheme = darkColorScheme(
    primary = SunsetEmberOrange,
    onPrimary = DuskDeepVoid,
    primaryContainer = SunsetCrimsonDark,
    onPrimaryContainer = SunsetPaleGold,
    secondary = SunsetGold,
    onSecondary = DuskDeepVoid,
    secondaryContainer = DuskSurfaceElevated,
    onSecondaryContainer = SunsetCreamText,
    tertiary = ArcaneViolet,
    onTertiary = DuskDeepVoid,
    background = DuskDeepVoid,
    onBackground = SunsetCreamText,
    surface = DuskSurfaceDark,
    onSurface = SunsetCreamText,
    surfaceVariant = DuskSurfaceElevated,
    onSurfaceVariant = SunsetMutedText,
    error = UnblockableRed,
    onError = DuskDeepVoid
)

@Composable
fun KizilKilicTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DuskColorScheme,
        typography = AppTypography,
        content = content
    )
}

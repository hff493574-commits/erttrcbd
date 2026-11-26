package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val ChartPulseDarkColorScheme = darkColorScheme(
    primary = TvTextPrimary,
    onPrimary = TvBlack,
    primaryContainer = TvPillSurface,
    onPrimaryContainer = TvTextPrimary,
    secondary = TvBullGreen,
    onSecondary = TvTextPrimary,
    secondaryContainer = TvSurfaceElevated,
    onSecondaryContainer = TvTextPrimary,
    tertiary = TvAccentBlue,
    onTertiary = TvTextPrimary,
    background = TvBlack,
    onBackground = TvTextPrimary,
    surface = TvBlack,
    onSurface = TvTextPrimary,
    surfaceVariant = TvSurfaceElevated,
    onSurfaceVariant = TvTextSecondary,
    outline = TvBorderSubtle,
    outlineVariant = TvDivider,
    error = TvBearRed,
    onError = TvTextPrimary,
)

@Composable
fun ChartPulseTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = ChartPulseDarkColorScheme,
        typography = ChartPulseTypography,
        content = content,
    )
}

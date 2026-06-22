package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Forces athletic dark theme throughout the app for premium workout aesthetics
private val DarkColorScheme = darkColorScheme(
    primary = ElectricLime,
    onPrimary = ObsidianBg,
    secondary = HyperCyan,
    onSecondary = ObsidianBg,
    tertiary = CharcoalGray,
    background = ObsidianBg,
    onBackground = TextWhite,
    surface = CarbonSurface,
    onSurface = TextWhite,
    surfaceVariant = CharcoalGray,
    onSurfaceVariant = TextGray,
    error = NeonRuby,
    onError = Color.White
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true, // Force dark mode for athletic premium styling
    dynamicColor: Boolean = false, // Use our handcrafted cohesive color scheme
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography,
        content = content
    )
}

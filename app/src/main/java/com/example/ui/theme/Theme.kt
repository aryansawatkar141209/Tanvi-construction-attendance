package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = BrandDarkPrimary,
    onPrimary = BrandNavy,
    primaryContainer = BrandDarkPrimaryContainer,
    onPrimaryContainer = BrandSkyContainer,
    secondary = BrandDarkSecondary,
    onSecondary = BrandNavy,
    tertiary = BrandSky,
    background = BrandDarkSurface,
    onBackground = BrandDarkOnSurface,
    surface = BrandDarkSurface,
    onSurface = BrandDarkOnSurface,
    surfaceVariant = BrandDarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFB5C4D6)
)

private val LightColorScheme = lightColorScheme(
    primary = BrandNavy,
    onPrimary = Color.White,
    primaryContainer = BrandSkyContainer,
    onPrimaryContainer = BrandNavy,
    secondary = BrandBlue,
    onSecondary = Color.White,
    tertiary = BrandSky,
    background = BrandSurface,
    onBackground = BrandOnSurface,
    surface = Color.White,
    onSurface = BrandOnSurface,
    surfaceVariant = BrandSurfaceVariant,
    onSurfaceVariant = BrandOnSurfaceVariant
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}

package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val BoldTypographyColorScheme = lightColorScheme(
    primary = ShieldBlue,
    secondary = NeonCyan,
    tertiary = GlowGreen,
    background = CosmicDark,
    surface = SurfaceDark,
    onPrimary = TextPrimary,
    onSecondary = DarkPurpleText,
    onBackground = TextPrimary,
    onSurface = TextPrimary
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = false, // Always enforce our custom Bold Typography theme
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = BoldTypographyColorScheme,
        typography = Typography,
        content = content
    )
}

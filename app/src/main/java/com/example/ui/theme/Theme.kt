package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.data.AppThemeMode

private val TelemetryColorScheme = darkColorScheme(
    primary = CyberCyan,
    onPrimary = DeepSpaceNavy,
    primaryContainer = ElevatedSlate,
    onPrimaryContainer = CyberCyan,
    secondary = ElectricCoral,
    onSecondary = DeepSpaceNavy,
    secondaryContainer = ElevatedSlate,
    onSecondaryContainer = ElectricCoral,
    tertiary = EmeraldLive,
    onTertiary = DeepSpaceNavy,
    background = DeepSpaceNavy,
    onBackground = IceWhite,
    surface = MidnightSurface,
    onSurface = IceWhite,
    surfaceVariant = ElevatedSlate,
    onSurfaceVariant = MutedSteel,
    outline = CardBorderBlue,
    outlineVariant = SubtleDivider
)

private val ProLightColorScheme = lightColorScheme(
    primary = Color(0xFF0E7490),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFFAFE),
    onPrimaryContainer = Color(0xFF083344),
    secondary = Color(0xFFBE123C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE4E6),
    onSecondaryContainer = Color(0xFF4C0519),
    tertiary = Color(0xFF047857),
    onTertiary = Color.White,
    background = Color(0xFFF1F5F9),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0)
)

@Composable
fun RotaNetTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (useDark) TelemetryColorScheme else ProLightColorScheme,
        typography = Typography,
        content = content
    )
}

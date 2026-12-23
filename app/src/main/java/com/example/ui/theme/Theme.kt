package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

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

@Composable
fun RotaNetTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TelemetryColorScheme,
        typography = Typography,
        content = content
    )
}

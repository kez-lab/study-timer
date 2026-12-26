package io.github.kezlab.studytimer

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun TimerTheme(mode: Mode, content: @Composable () -> Unit) {
    val focus = mode == Mode.Focus
    val palette = if (isSystemInDarkTheme()) {
        darkColorScheme(
            primary = if (focus) Color(0xFF99B8FF) else Color(0xFF6EE2C7),
            onPrimary = Color(0xFF0C1C32),
            primaryContainer = if (focus) Color(0xFF253E70) else Color(0xFF134A45),
            onPrimaryContainer = if (focus) Color(0xFFCDDEFF) else Color(0xFFB2F9E8),
            background = Color(0xFF101621),
            surface = Color(0xFF1B2434),
            surfaceContainerHigh = Color(0xFF1B2434),
            onSurface = Color(0xFFF3F6FF),
            surfaceVariant = Color(0xFF252F42),
            onSurfaceVariant = Color(0xFFAEBBD3),
            outlineVariant = Color(0xFF37445B),
            error = Color(0xFFFFB685),
        )
    } else {
        lightColorScheme(
            primary = if (focus) Color(0xFF2556DC) else Color(0xFF007D70),
            onPrimary = Color.White,
            primaryContainer = if (focus) Color(0xFFE5EDFF) else Color(0xFFD6F5EC),
            onPrimaryContainer = if (focus) Color(0xFF1845BD) else Color(0xFF006F63),
            background = Color(0xFFF7F9FD),
            surface = Color.White,
            surfaceContainerHigh = Color.White,
            onSurface = Color(0xFF152440),
            surfaceVariant = Color(0xFFEAF0F8),
            onSurfaceVariant = Color(0xFF54627C),
            outlineVariant = Color(0xFFD8E0ED),
            error = Color(0xFFAC460D),
        )
    }
    MaterialTheme(colorScheme = palette.copy(
        secondaryContainer = palette.primaryContainer,
        onSecondaryContainer = palette.onPrimaryContainer,
    ), content = content)
}

val colors: ColorScheme @Composable get() = MaterialTheme.colorScheme

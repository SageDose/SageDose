package com.example.wear.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

private val SageWearColorScheme = ColorScheme(
    primary = Color(0xFF86B89B),
    primaryDim = Color(0xFF6FA385),
    primaryContainer = Color(0xFF254836),
    onPrimary = Color(0xFF0E291A),
    onPrimaryContainer = Color(0xFFD5E8DC),
    secondary = Color(0xFFA8C9B5),
    secondaryDim = Color(0xFF8DB39C),
    secondaryContainer = Color(0xFF2B3F33),
    onSecondary = Color(0xFF162E20),
    onSecondaryContainer = Color(0xFFDCEEE2),
    tertiary = Color(0xFFE08E73),
    tertiaryDim = Color(0xFFC9785E),
    tertiaryContainer = Color(0xFF5B2A1B),
    onTertiary = Color(0xFF43170A),
    onTertiaryContainer = Color(0xFFFFDBCF),
    surfaceContainerLow = Color(0xFF141A17),
    surfaceContainer = Color(0xFF1D2521),
    surfaceContainerHigh = Color(0xFF28322D),
    onSurface = Color(0xFFECEAE3),
    onSurfaceVariant = Color(0xFFAEB9B1),
    outline = Color(0xFF6B7970),
    outlineVariant = Color(0xFF313B35),
    background = Color.Black,
    onBackground = Color(0xFFECEAE3),
    error = Color(0xFFF29C8E),
    onError = Color(0xFF4A120A),
    errorContainer = Color(0xFF682217),
    onErrorContainer = Color(0xFFFFDAD4)
)

@Composable
fun SageDoseWearTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SageWearColorScheme,
        content = content
    )
}

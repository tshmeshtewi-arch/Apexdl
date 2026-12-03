package com.apexdl.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object ApexColors {
    val Bg = Color(0xFF060911)
    val Card = Color(0xFF0D1322)
    val CardHigh = Color(0xFF131C31)
    val Border = Color(0xFF1E293B)

    val Blue = Color(0xFF2563EB)
    val BlueLight = Color(0xFF3B82F6)
    val Cyan = Color(0xFF06B6D4)
    val Sky = Color(0xFF38BDF8)

    val TextHi = Color(0xFFF8FAFC)
    val TextLo = Color(0xFF94A3B8)

    /** Only used for failed downloads / error messages. */
    val Danger = Color(0xFFF87171)
}

private val ApexScheme = darkColorScheme(
    primary = ApexColors.Blue,
    onPrimary = Color.White,
    secondary = ApexColors.Cyan,
    onSecondary = Color.White,
    tertiary = ApexColors.Sky,
    background = ApexColors.Bg,
    onBackground = ApexColors.TextHi,
    surface = ApexColors.Card,
    onSurface = ApexColors.TextHi,
    surfaceVariant = ApexColors.CardHigh,
    onSurfaceVariant = ApexColors.TextLo,
    outline = ApexColors.Border,
    error = ApexColors.Danger
)

@Composable
fun ApexTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ApexScheme,
        typography = Typography(),
        content = content
    )
}

package com.example.dermax.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DermaXColorScheme = lightColorScheme(
    primary = MintPrimary,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = MintLight,
    secondary = CoralAccent,
    onSecondary = androidx.compose.ui.graphics.Color.White,
    secondaryContainer = CoralSoft,
    background = BgCream,
    onBackground = TextDark,
    surface = androidx.compose.ui.graphics.Color.White,
    onSurface = TextDark
)

@Composable
fun DermaXTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DermaXColorScheme,
        typography = Typography,
        content = content
    )
}

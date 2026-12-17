package com.miiptv.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Bg = Color(0xFF12141A)
val Panel = Color(0xFF171A22)
val Accent = Color(0xFF5B8CFF)
val CardBg = Color(0xFFECEEF4)
val Muted = Color(0xFF8B92A6)
val TextMain = Color(0xFFE6E8EE)

@Composable
fun MiIptvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = Color.White,
            background = Bg,
            onBackground = TextMain,
            surface = Panel,
            onSurface = TextMain,
            secondaryContainer = Color(0xFF2B3550),
            onSecondaryContainer = Color.White
        ),
        content = content
    )
}

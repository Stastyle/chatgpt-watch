package com.stastyle.chatgptwatch.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.MaterialTheme

/**
 * Palette: near-black face (AMOLED-friendly, reads as part of the watch face), one mint accent
 * for "live", coral only for a failure. Same family as Stas's other watch app, so the two feel
 * like one product on the wrist.
 */
object Palette {
    val Face = Color(0xFF05080D)
    val Text = Color(0xFFE8EEF4)
    val TextMuted = Color(0x9EE8EEF4)
    val Mint = Color(0xFF2FD4A4)
    val MintInk = Color(0xFF07201A)
    val Coral = Color(0xFFFF7A6B)
    val Track = Color(0x24E8EEF4)
}

private val WatchColors = Colors(
    primary = Palette.Mint,
    primaryVariant = Palette.Mint,
    secondary = Palette.Mint,
    secondaryVariant = Palette.Mint,
    background = Palette.Face,
    surface = Palette.Face,
    error = Palette.Coral,
    onPrimary = Palette.MintInk,
    onSecondary = Palette.MintInk,
    onBackground = Palette.Text,
    onSurface = Palette.Text,
    onError = Palette.MintInk,
)

/** Dark Wear theme, forced right-to-left: the UI is Hebrew whatever the watch locale is. */
@Composable
fun ChatGptWatchTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(colors = WatchColors, content = content)
    }
}

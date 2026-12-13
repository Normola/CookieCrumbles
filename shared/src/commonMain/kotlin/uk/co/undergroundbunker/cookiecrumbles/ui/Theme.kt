package uk.co.undergroundbunker.cookiecrumbles.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

/** Cast-iron kitchen palette, matching the prototype. */
val Iron = Color(0xFF1C1916)
val Iron2 = Color(0xFF28231F)
val Track = Color(0xFF15120F)
val Header = Color(0xFF1F1B18)
val Grid = Color(0xFF2C2622)
val Tick = Color(0xFF221D1A)
val Cream = Color(0xFFF4EDE2)
val Muted = Color(0xFFB9AE9F)
val Yolk = Color(0xFFFFC93C)
val Tomato = Color(0xFFE2412F)

val CookieColors = darkColorScheme(
    primary = Yolk, onPrimary = Iron,
    background = Iron, onBackground = Cream,
    surface = Iron2, onSurface = Cream,
)

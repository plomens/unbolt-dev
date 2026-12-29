package com.unbolt.dev

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object DevColors {
    private val p: DevPalette get() = DevAppearance.effective
    val BgVoid: Color get() = p.bg            // Tier 0: deepest backdrop
    val CardSurface: Color get() = p.surface  // Tier 1: section cards
    val CardElevated: Color get() = p.surfaceAlt
    val DockGlass: Color get() = p.surfaceAlt
    val BorderSubtle: Color get() = p.line
    val ForgeEmerald: Color get() = p.accent3
    val BuilderAmber: Color get() = Color(0xFFFBBF24)
    val TelemetryCyan: Color get() = p.accent2
    val SignalPurple: Color get() = p.accent
    val BorderIndigo: Color get() = p.accent
    val AlertRose: Color get() = Color(0xFFFB7185)
    val TextPrimary: Color get() = p.text
    val TextSecondary: Color get() = p.dim
    val TextMuted: Color get() = p.dim.copy(alpha = 0.75f)
}

object UnboltType {
    val AppTitle = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp)
    val AppSubtitle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal, lineHeight = 16.sp)
    val Badge = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
    val TabSelected = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
    val TabUnselected = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
    val SectionHeading = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold)
    val SubHeading = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
    val Body = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Normal, lineHeight = 18.sp)
    val Button = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold)
    val Mono = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Normal, fontFamily = FontFamily.Monospace, lineHeight = 16.sp)
}

val LocalUnboltDark = compositionLocalOf { true }

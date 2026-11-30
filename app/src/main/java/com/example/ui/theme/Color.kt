package com.example.ui.theme

import androidx.compose.ui.graphics.Color

val ObsidianVoid = Color(0xFF0E0A08)
val GlassSurface = Color(0xFF1E1410)
val GlassSurfaceElevated = Color(0xFF2A1B14)
val GlassBorder = Color(0x24FFFFFF)
val GlassHighlight = Color(0x18FFFFFF)
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFFC4B2A5)
val CoupangBrown = Color(0xFF915028)
val CoupangBrownLight = Color(0xFFC87946)
val CoupangRed = Color(0xFFF4542C)
val CoupangYellow = Color(0xFFFCC000)
val CoupangGreen = Color(0xFF88CC2C)
val CoupangBlue = Color(0xFF30B4DC)
val CoupangLogoColors = listOf(CoupangBrownLight, CoupangRed, CoupangYellow, CoupangGreen, CoupangBlue)
val CoupangLogoBrandColors = listOf(CoupangBrown, CoupangRed, CoupangYellow, CoupangGreen, CoupangBlue)
val EqCrimson = CoupangRed
val AppleBlue = CoupangRed
val TrafficRed = CoupangRed
val TrafficYellow = CoupangYellow
val TrafficGreen = CoupangGreen

fun parseHexColor(hex: String, fallback: Color = AppleBlue): Color {
  return runCatching {
    val clean = hex.removePrefix("#")
    val value = clean.toLong(16)
    when (clean.length) {
      6 -> Color(0xFF000000L or value)
      8 -> Color(value)
      else -> fallback
    }
  }.getOrDefault(fallback)
}

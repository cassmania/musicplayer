package com.example.ui.theme

import androidx.compose.ui.graphics.Color

val ObsidianVoid = Color(0xFF0B0C10)
val GlassSurface = Color(0xFF161922)
val GlassSurfaceElevated = Color(0xFF1F2432)
val GlassBorder = Color(0x24FFFFFF)
val GlassHighlight = Color(0x18FFFFFF)
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)
val CoupangBrown = Color(0xFF915028)
val CoupangRed = Color(0xFFF4542C)
val CoupangYellow = Color(0xFFFCC000)
val CoupangGreen = Color(0xFF88CC2C)
val CoupangBlue = Color(0xFF30B4DC)
val CoupangLogoColors = listOf(CoupangBrown, CoupangRed, CoupangYellow, CoupangGreen, CoupangBlue)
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

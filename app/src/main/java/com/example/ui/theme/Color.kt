package com.example.ui.theme

import androidx.compose.ui.graphics.Color

val ObsidianVoid = Color(0xFF0B0C10)
val GlassSurface = Color(0xFF161922)
val GlassSurfaceElevated = Color(0xFF1F2432)
val GlassBorder = Color(0x24FFFFFF)
val GlassHighlight = Color(0x18FFFFFF)
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)
val EqCrimson = Color(0xFFE52521)
val AppleBlue = Color(0xFF0A84FF)
val TrafficRed = Color(0xFFFF5F57)
val TrafficYellow = Color(0xFFFEBC2E)
val TrafficGreen = Color(0xFF28C840)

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

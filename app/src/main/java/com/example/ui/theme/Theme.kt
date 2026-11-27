package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.model.BuiltinCatalog
import com.example.model.SkinThemeModel

data class MacAmpSkinColors(
  val topGradient: Color,
  val bottomGradient: Color,
  val accent: Color,
  val eqAccent: Color = EqCrimson,
  val glassSurface: Color = GlassSurface,
  val glassElevated: Color = GlassSurfaceElevated,
  val glassBorder: Color = GlassBorder,
)

val LocalMacAmpSkin =
  staticCompositionLocalOf {
    MacAmpSkinColors(
      topGradient = Color(0xFF0F2F63),
      bottomGradient = Color(0xFF090D16),
      accent = AppleBlue,
    )
  }

@Composable
fun MacAmpTheme(
  activeSkin: SkinThemeModel = BuiltinCatalog.defaultSkins[1],
  content: @Composable () -> Unit,
) {
  val top = parseHexColor(activeSkin.topGradientHex, Color(0xFF0F2F63))
  val bottom = parseHexColor(activeSkin.bottomGradientHex, ObsidianVoid)
  val accent = parseHexColor(activeSkin.accentHex, AppleBlue)

  val skinColors =
    MacAmpSkinColors(
      topGradient = top,
      bottomGradient = bottom,
      accent = accent,
      eqAccent = if (activeSkin.id == "crimson") EqCrimson else accent,
    )

  val colorScheme =
    darkColorScheme(
      primary = accent,
      onPrimary = Color.White,
      secondary = accent.copy(alpha = 0.8f),
      background = bottom,
      onBackground = TextPrimary,
      surface = GlassSurface,
      onSurface = TextPrimary,
      surfaceVariant = GlassSurfaceElevated,
      onSurfaceVariant = TextSecondary,
      outline = GlassBorder,
    )

  CompositionLocalProvider(LocalMacAmpSkin provides skinColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = MacAmpTypography,
      content = content,
    )
  }
}

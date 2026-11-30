package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.BuiltinCatalog
import com.example.model.GlassBlurIntensity
import com.example.model.SkinThemeModel

data class MacAmpSkinColors(
  val topGradient: Color,
  val bottomGradient: Color,
  val accent: Color,
  val eqAccent: Color = EqCrimson,
  val glassSurface: Color = GlassSurface,
  val glassElevated: Color = GlassSurfaceElevated,
  val glassBorder: Color = GlassBorder,
  val blurIntensity: GlassBlurIntensity = GlassBlurIntensity.FROSTED,
  val blurRadiusDp: Dp = 18.dp,
  val backdropGlowAlpha: Float = 0.34f,
  val sheetContainerColor: Color = Color(0xE01C120D),
  val photoPath: String? = null,
)

@Stable
class MacAmpThemeController(
  val activeSkin: SkinThemeModel,
  val availableSkins: List<SkinThemeModel>,
  val blurIntensity: GlassBlurIntensity,
  val onSelectSkin: (String) -> Unit,
  val onSelectBlurIntensity: (GlassBlurIntensity) -> Unit,
) {
  fun cyclePalette() {
    if (availableSkins.isEmpty()) return
    val idx = availableSkins.indexOfFirst { it.id == activeSkin.id }
    val next = availableSkins[(idx + 1) % availableSkins.size]
    onSelectSkin(next.id)
  }

  fun cycleBlurIntensity() {
    val values = GlassBlurIntensity.entries
    val idx = values.indexOf(blurIntensity)
    val next = values[(idx + 1) % values.size]
    onSelectBlurIntensity(next)
  }
}

val LocalMacAmpSkin =
  staticCompositionLocalOf {
    MacAmpSkinColors(
      topGradient = Color(0xFF3D2312),
      bottomGradient = Color(0xFF090D16),
      accent = AppleBlue,
    )
  }

val LocalMacAmpThemeController =
  staticCompositionLocalOf {
    MacAmpThemeController(
      activeSkin = BuiltinCatalog.defaultSkins[0],
      availableSkins = BuiltinCatalog.defaultSkins,
      blurIntensity = GlassBlurIntensity.FROSTED,
      onSelectSkin = {},
      onSelectBlurIntensity = {},
    )
  }

@Composable
fun MacAmpDynamicThemeProvider(
  activeSkin: SkinThemeModel = BuiltinCatalog.defaultSkins[0],
  availableSkins: List<SkinThemeModel> = BuiltinCatalog.defaultSkins,
  blurIntensity: GlassBlurIntensity = GlassBlurIntensity.FROSTED,
  onSelectSkin: (String) -> Unit = {},
  onSelectBlurIntensity: (GlassBlurIntensity) -> Unit = {},
  content: @Composable () -> Unit,
) {
  val targetTop = parseHexColor(activeSkin.topGradientHex, Color(0xFF3D2312))
  val targetBottom = parseHexColor(activeSkin.bottomGradientHex, ObsidianVoid)
  val targetAccent = parseHexColor(activeSkin.accentHex, AppleBlue)
  val targetEqAccent = if (activeSkin.id == "crimson" || activeSkin.id == "coupang") EqCrimson else targetAccent

  val animSpecColor = tween<Color>(durationMillis = 360)
  val animSpecFloat = tween<Float>(durationMillis = 320)
  val animSpecDp = tween<Dp>(durationMillis = 320)

  val top by animateColorAsState(targetValue = targetTop, animationSpec = animSpecColor, label = "skin_top")
  val bottom by animateColorAsState(targetValue = targetBottom, animationSpec = animSpecColor, label = "skin_bottom")
  val accent by animateColorAsState(targetValue = targetAccent, animationSpec = animSpecColor, label = "skin_accent")
  val eqAccent by animateColorAsState(targetValue = targetEqAccent, animationSpec = animSpecColor, label = "skin_eq_accent")

  val blurRadiusDp by animateDpAsState(targetValue = blurIntensity.blurRadiusDp.dp, animationSpec = animSpecDp, label = "glass_blur")
  val backdropGlowAlpha by animateFloatAsState(targetValue = blurIntensity.backdropGlowAlpha, animationSpec = animSpecFloat, label = "glass_glow")
  val surfaceTintAlpha by animateFloatAsState(targetValue = blurIntensity.surfaceAlpha, animationSpec = animSpecFloat, label = "glass_surface_alpha")
  val elevatedTintAlpha by animateFloatAsState(targetValue = blurIntensity.elevatedAlpha, animationSpec = animSpecFloat, label = "glass_elevated_alpha")
  val borderAlpha by animateFloatAsState(targetValue = blurIntensity.borderAlpha, animationSpec = animSpecFloat, label = "glass_border_alpha")
  val sheetAlpha by animateFloatAsState(targetValue = blurIntensity.sheetAlpha, animationSpec = animSpecFloat, label = "glass_sheet_alpha")

  val glassSurface = lerp(Color(0xFF18100C), top, 0.25f).copy(alpha = (0.68f + surfaceTintAlpha).coerceIn(0.68f, 0.94f))
  val glassElevated = lerp(Color(0xFF261811), accent, 0.14f).copy(alpha = (0.72f + elevatedTintAlpha).coerceIn(0.72f, 0.96f))
  val glassBorder = lerp(Color.White, accent, 0.22f).copy(alpha = borderAlpha.coerceIn(0.08f, 0.40f))
  val sheetContainerColor = lerp(Color(0xFF140D09), bottom, 0.45f).copy(alpha = sheetAlpha)

  val skinColors =
    MacAmpSkinColors(
      topGradient = top,
      bottomGradient = bottom,
      accent = accent,
      eqAccent = eqAccent,
      glassSurface = glassSurface,
      glassElevated = glassElevated,
      glassBorder = glassBorder,
      blurIntensity = blurIntensity,
      blurRadiusDp = blurRadiusDp,
      backdropGlowAlpha = backdropGlowAlpha,
      sheetContainerColor = sheetContainerColor,
      photoPath = activeSkin.photoPath,
    )

  val controller =
    remember(activeSkin, availableSkins, blurIntensity, onSelectSkin, onSelectBlurIntensity) {
      MacAmpThemeController(
        activeSkin = activeSkin,
        availableSkins = availableSkins,
        blurIntensity = blurIntensity,
        onSelectSkin = onSelectSkin,
        onSelectBlurIntensity = onSelectBlurIntensity,
      )
    }

  val colorScheme =
    darkColorScheme(
      primary = accent,
      onPrimary = Color.White,
      secondary = accent.copy(alpha = 0.8f),
      background = bottom,
      onBackground = TextPrimary,
      surface = glassSurface,
      onSurface = TextPrimary,
      surfaceVariant = glassElevated,
      onSurfaceVariant = TextSecondary,
      outline = glassBorder,
    )

  CompositionLocalProvider(
    LocalMacAmpSkin provides skinColors,
    LocalMacAmpThemeController provides controller,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = MacAmpTypography,
      content = content,
    )
  }
}

@Composable
fun MacAmpTheme(
  activeSkin: SkinThemeModel = BuiltinCatalog.defaultSkins[0],
  availableSkins: List<SkinThemeModel> = BuiltinCatalog.defaultSkins,
  blurIntensity: GlassBlurIntensity = GlassBlurIntensity.FROSTED,
  onSelectSkin: (String) -> Unit = {},
  onSelectBlurIntensity: (GlassBlurIntensity) -> Unit = {},
  content: @Composable () -> Unit,
) {
  MacAmpDynamicThemeProvider(
    activeSkin = activeSkin,
    availableSkins = availableSkins,
    blurIntensity = blurIntensity,
    onSelectSkin = onSelectSkin,
    onSelectBlurIntensity = onSelectBlurIntensity,
    content = content,
  )
}
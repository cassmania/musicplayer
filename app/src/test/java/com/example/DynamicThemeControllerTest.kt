package com.example

import com.example.model.BuiltinCatalog
import com.example.model.GlassBlurIntensity
import com.example.ui.theme.MacAmpThemeController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicThemeControllerTest {
  @Test
  fun cyclePalette_advancesThroughAllPalettesAndWraps() {
    val skins = BuiltinCatalog.defaultSkins
    val selected = mutableListOf<String>()
    var current = skins.first()
    val controller =
      MacAmpThemeController(
        activeSkin = current,
        availableSkins = skins,
        blurIntensity = GlassBlurIntensity.FROSTED,
        onSelectSkin = { id ->
          selected.add(id)
          current = skins.first { it.id == id }
        },
        onSelectBlurIntensity = {},
      )

    controller.cyclePalette()
    assertEquals(skins[1].id, selected.last())

    val wrapController =
      MacAmpThemeController(
        activeSkin = skins.last(),
        availableSkins = skins,
        blurIntensity = GlassBlurIntensity.FROSTED,
        onSelectSkin = { selected.add(it) },
        onSelectBlurIntensity = {},
      )
    wrapController.cyclePalette()
    assertEquals(skins.first().id, selected.last())
  }

  @Test
  fun cycleBlurIntensity_advancesAndWrapsCleanly() {
    val selected = mutableListOf<GlassBlurIntensity>()
    GlassBlurIntensity.entries.forEach { current ->
      val controller =
        MacAmpThemeController(
          activeSkin = BuiltinCatalog.defaultSkins.first(),
          availableSkins = BuiltinCatalog.defaultSkins,
          blurIntensity = current,
          onSelectSkin = {},
          onSelectBlurIntensity = { selected.add(it) },
        )
      controller.cycleBlurIntensity()
    }
    assertEquals(
      listOf(
        GlassBlurIntensity.SUBTLE,
        GlassBlurIntensity.FROSTED,
        GlassBlurIntensity.DEEP,
        GlassBlurIntensity.CLEAR,
      ),
      selected,
    )
  }

  @Test
  fun blurIntensityTokens_scaleMonotonically() {
    val entries = GlassBlurIntensity.entries
    for (i in 0 until entries.lastIndex) {
      assertTrue(entries[i].blurRadiusDp < entries[i + 1].blurRadiusDp)
      assertTrue(entries[i].backdropGlowAlpha < entries[i + 1].backdropGlowAlpha)
      assertTrue(entries[i].surfaceAlpha < entries[i + 1].surfaceAlpha)
      assertTrue(entries[i].borderAlpha < entries[i + 1].borderAlpha)
      assertTrue(entries[i].sheetAlpha > entries[i + 1].sheetAlpha)
    }
  }
}

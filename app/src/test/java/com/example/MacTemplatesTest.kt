package com.example

import com.example.model.BuiltinCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MacTemplatesTest {
  private val hex = Regex("^#[0-9A-Fa-f]{6}$")

  @Test
  fun fortyOneTemplates_withUniqueIds() {
    val skins = BuiltinCatalog.defaultSkins
    assertEquals(41, skins.size)
    assertEquals(skins.size, skins.map { it.id }.toSet().size)
    assertEquals(skins.size, skins.map { it.nameKo }.toSet().size)
    assertEquals(20, BuiltinCatalog.macTemplates.size)
    assertEquals("coupang", skins.first().id)
  }

  @Test
  fun everyTemplateHasValidColors_andMacTemplatesHaveBlur() {
    BuiltinCatalog.defaultSkins.forEach { s ->
      listOf(s.topGradientHex, s.bottomGradientHex, s.swatchStartHex, s.swatchEndHex, s.accentHex).forEach {
        assertTrue("${s.id} $it", hex.matches(it))
      }
    }
    BuiltinCatalog.macTemplates.forEach { assertTrue(it.id, BuiltinCatalog.templateBlur.containsKey(it.id)) }
    assertEquals(BuiltinCatalog.macTemplates.map { it.id }.toSet(), BuiltinCatalog.templateBlur.keys)
  }
}

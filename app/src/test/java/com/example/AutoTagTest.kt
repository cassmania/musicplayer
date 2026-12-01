package com.example

import com.example.data.AutoTag
import com.example.data.AutoTag.Candidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoTagTest {
  @Test
  fun cleansFilenameTitles() {
    assertEquals("Sam Ryder" to "Tiny Riot", AutoTag.cleanTitle("Sam Ryder - Tiny Riot (Official Lyric Video)(MP3_320K)"))
    assertEquals("KPop Demon Hunters Cast , HUNTR X , Saja Boys" to "Golden", AutoTag.cleanTitle("006 KPop Demon Hunters Cast , HUNTR X , Saja Boys-04- Golden"))
    assertEquals(null to "GODS", AutoTag.cleanTitle("GODS"))
    assertEquals("golden", AutoTag.norm("Golden (From KPop)"))
  }

  @Test
  fun picksOnlyMatchingSong() {
    val r =
      listOf(
        Candidate("Golden Hour", "JVKE", "x", "Pop", "a/100x100bb.jpg"),
        Candidate("Golden", "HUNTR/X", "KPop Demon Hunters", "Soundtrack", "b/100x100bb.jpg"),
      )
    val f = AutoTag.pick(r, "Golden", "HUNTR X")!!
    assertEquals("KPop Demon Hunters", f.album)
    assertEquals("b/600x600bb.jpg", f.artworkUrl)
    assertNull(AutoTag.pick(r, "Soda Pop", null))
    assertNull(AutoTag.pick(r, "Golden", "BTS"))
  }

  @Test
  fun rejectsVariantsAndPrefersExact() {
    assertNull(AutoTag.pick(listOf(Candidate("Too Bad (K-POPS! Version)", "G-Dragon", "x", "", "")), "TOO BAD", "G-DRAGON"))
    val r =
      listOf(
        Candidate("Supernova (Remix)", "aespa", "r", "", ""),
        Candidate("Supernova Love", "aespa", "x", "", ""),
        Candidate("Supernova", "aespa", "Armageddon", "K-Pop", ""),
      )
    assertEquals("Armageddon", AutoTag.pick(r, "Supernova", "aespa")!!.album)
  }

  @Test
  fun hangulArtistAlias() {
    assertEquals("Whee In", AutoTag.latinAlias("휘인 (Whee In)"))
    assertNull(AutoTag.latinAlias("(여자)아이들"))
    assertTrue(AutoTag.hasHangul("아일릿") && !AutoTag.hasHangul("ILLIT"))
  }
}

package com.example

import com.example.lyrics.LrcParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsParserTest {
  @Test
  fun parseLrc_parsesSyncedLinesAndSortsMultiTags() {
    val raw =
      """
      [ti:Test Song]
      [ar:Test Artist]
      [00:10.50]First line
      [00:25.120][01:05.00]Repeated chorus
      [00:15]Second line without fraction
      """.trimIndent()

    val lines = LrcParser.parseLrc(raw)
    assertEquals(4, lines.size)
    assertEquals(10_500L, lines[0].timestampMs)
    assertEquals("First line", lines[0].text)
    assertEquals(15_000L, lines[1].timestampMs)
    assertEquals("Second line without fraction", lines[1].text)
    assertEquals(25_120L, lines[2].timestampMs)
    assertEquals("Repeated chorus", lines[2].text)
    assertEquals(65_000L, lines[3].timestampMs)
    assertEquals("Repeated chorus", lines[3].text)
  }

  @Test
  fun findActiveLineIndex_tracksPlaybackPosition() {
    val lines =
      LrcParser.parseLrc(
        """
        [00:05.00]Intro
        [00:12.00]Verse one
        [00:20.00]Chorus
        """.trimIndent(),
      )

    assertEquals(-1, LrcParser.findActiveLineIndex(lines, 1_000L))
    assertEquals(0, LrcParser.findActiveLineIndex(lines, 5_000L))
    assertEquals(1, LrcParser.findActiveLineIndex(lines, 14_500L))
    assertEquals(2, LrcParser.findActiveLineIndex(lines, 25_000L))
  }

  @Test
  fun parsePlain_ignoresBlankLinesAndHasNullTimestamps() {
    val lines = LrcParser.parsePlain("Line one\n\n  Line two  \n")
    assertEquals(2, lines.size)
    assertNull(lines[0].timestampMs)
    assertEquals("Line one", lines[0].text)
    assertEquals("Line two", lines[1].text)
  }

  @Test
  fun parseLrc_extractsMetadataAndAppliesOffsetTag() {
    val raw =
      """
      [ti:Midnight Echo]
      [ar:Sonata Ensemble]
      [offset:500]
      [00:10.00]Synced line
      """.trimIndent()
    val (title, artist) = LrcParser.extractMetadata(raw)
    assertEquals("Midnight Echo", title)
    assertEquals("Sonata Ensemble", artist)

    val parsed = LrcParser.parseLrc(raw)
    assertEquals(1, parsed.size)
    assertEquals(9_500L, parsed[0].timestampMs)
    assertEquals("Synced line", parsed[0].text)
  }

  @Test
  fun lineProgressFraction_tracksProgressBetweenTimestamps() {
    val lines =
      LrcParser.parseLrc(
        """
        [00:10.00]Line A
        [00:20.00]Line B
        """.trimIndent(),
      )
    assertEquals(0f, LrcParser.lineProgressFraction(lines, 0, 10_000L), 0.001f)
    assertEquals(0.5f, LrcParser.lineProgressFraction(lines, 0, 15_000L), 0.001f)
    assertEquals(1f, LrcParser.lineProgressFraction(lines, 0, 20_000L), 0.001f)
    assertEquals(0f, LrcParser.lineProgressFraction(lines, -1, 10_000L), 0.001f)
  }
}

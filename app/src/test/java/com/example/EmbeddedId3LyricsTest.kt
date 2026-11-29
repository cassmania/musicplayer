package com.example

import com.example.lyrics.EmbeddedId3LyricsExtractor
import com.example.lyrics.LrcParser
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbeddedId3LyricsTest {

  @Test
  fun id3v23_usltUtf8PlainText_isExtractedAsPlainLyrics() {
    val usltPayload =
      ByteArrayOutputStream().apply {
        write(3) // UTF-8
        write("kor".toByteArray(StandardCharsets.ISO_8859_1))
        write(0) // empty descriptor null-terminated
        write("첫 번째 가사\n두 번째 가사".toByteArray(StandardCharsets.UTF_8))
      }.toByteArray()

    val mp3Bytes = buildId3v2Tag(version = 3, frames = listOf("USLT" to usltPayload))
    val extracted = EmbeddedId3LyricsExtractor.extractFromBytes(mp3Bytes)
    assertNotNull(extracted)
    assertFalse(extracted!!.isSynced)
    assertEquals("ID3 USLT", extracted.sourceLabel)
    assertEquals("첫 번째 가사\n두 번째 가사", extracted.plainText)
  }

  @Test
  fun id3v23_usltWithLrcTimestamps_andUtf16Bom_isDetectedAsSynced() {
    val text = "[00:05.00]Sunrise\n[00:12.50]Moonlight"
    val utf16Bytes = text.toByteArray(StandardCharsets.UTF_16LE)
    val usltPayload =
      ByteArrayOutputStream().apply {
        write(1) // UTF-16 with BOM
        write("eng".toByteArray(StandardCharsets.ISO_8859_1))
        write(0xFF); write(0xFE); write(0x00); write(0x00) // empty UTF-16 descriptor
        write(0xFF); write(0xFE) // UTF-16LE BOM
        write(utf16Bytes)
      }.toByteArray()

    val mp3Bytes = buildId3v2Tag(version = 3, frames = listOf("USLT" to usltPayload))
    val extracted = EmbeddedId3LyricsExtractor.extractFromBytes(mp3Bytes)
    assertNotNull(extracted)
    assertTrue(extracted!!.isSynced)
    assertEquals("ID3 USLT · LRC", extracted.sourceLabel)

    val parsed = LrcParser.parseLrc(extracted.syncedLrc!!)
    assertEquals(2, parsed.size)
    assertEquals(5_000L, parsed[0].timestampMs)
    assertEquals("Sunrise", parsed[0].text)
    assertEquals(12_500L, parsed[1].timestampMs)
    assertEquals("Moonlight", parsed[1].text)
  }

  @Test
  fun id3v24_syltSyllableEvents_areMergedPerLineAndPreferredOverUslt() {
    val usltPayload =
      ByteArrayOutputStream().apply {
        write(3)
        write("eng".toByteArray(StandardCharsets.ISO_8859_1))
        write(0)
        write("Fallback plain lyrics".toByteArray(StandardCharsets.UTF_8))
      }.toByteArray()

    val syltPayload =
      ByteArrayOutputStream().apply {
        write(3) // UTF-8
        write("eng".toByteArray(StandardCharsets.ISO_8859_1))
        write(2) // timestamp format: milliseconds
        write(1) // content type: lyrics
        write(0) // empty descriptor

        fun writeEvent(text: String, ms: Int) {
          write(text.toByteArray(StandardCharsets.UTF_8))
          write(0)
          write((ms ushr 24) and 0xFF)
          write((ms ushr 16) and 0xFF)
          write((ms ushr 8) and 0xFF)
          write(ms and 0xFF)
        }

        writeEvent("Hel", 1200)
        writeEvent("lo ", 1500)
        writeEvent("world\n", 1800)
        writeEvent("Next line", 4250)
      }.toByteArray()

    val mp3Bytes =
      buildId3v2Tag(
        version = 4,
        frames = listOf("USLT" to usltPayload, "SYLT" to syltPayload),
      )
    val extracted = EmbeddedId3LyricsExtractor.extractFromBytes(mp3Bytes)
    assertNotNull(extracted)
    assertTrue(extracted!!.isSynced)
    assertEquals("ID3 SYLT", extracted.sourceLabel)

    val lines = LrcParser.parseLrc(extracted.syncedLrc!!)
    assertEquals(2, lines.size)
    assertEquals(1_200L, lines[0].timestampMs)
    assertEquals("Hello world", lines[0].text)
    assertEquals(4_250L, lines[1].timestampMs)
    assertEquals("Next line", lines[1].text)
  }

  @Test
  fun id3v23_txxxLyricsFrame_extractsOnlyLyricsDescriptors() {
    val unrelatedTxxx =
      ByteArrayOutputStream().apply {
        write(3)
        write("ENCODER".toByteArray(StandardCharsets.UTF_8)); write(0)
        write("LAME 3.100".toByteArray(StandardCharsets.UTF_8))
      }.toByteArray()
    val lyricsTxxx =
      ByteArrayOutputStream().apply {
        write(3)
        write("SYNCEDLYRICS".toByteArray(StandardCharsets.UTF_8)); write(0)
        write("[00:08.00]From TXXX tag".toByteArray(StandardCharsets.UTF_8))
      }.toByteArray()

    val bytes =
      buildId3v2Tag(
        version = 3,
        frames = listOf("TXXX" to unrelatedTxxx, "TXXX" to lyricsTxxx),
      )
    val extracted = EmbeddedId3LyricsExtractor.extractFromBytes(bytes)
    assertNotNull(extracted)
    assertTrue(extracted!!.isSynced)
    assertEquals("ID3 TXXX · LRC", extracted.sourceLabel)
    assertEquals(1, LrcParser.parseLrc(extracted.syncedLrc!!).size)
  }

  @Test
  fun flacVorbisComment_extractsSyncedLyrics() {
    val vendor = "reference libFLAC".toByteArray(StandardCharsets.UTF_8)
    val comments = listOf("TITLE=Echo", "LYRICS=[00:03.20]FLAC synced lyric")
    val block =
      ByteArrayOutputStream().apply {
        writeLittleEndianInt(vendor.size)
        write(vendor)
        writeLittleEndianInt(comments.size)
        comments.forEach { c ->
          val b = c.toByteArray(StandardCharsets.UTF_8)
          writeLittleEndianInt(b.size)
          write(b)
        }
      }.toByteArray()

    val flacBytes =
      ByteArrayOutputStream().apply {
        write("fLaC".toByteArray(StandardCharsets.ISO_8859_1))
        // Metadata block header: last=true (0x80) | type=4 (VORBIS_COMMENT) -> 0x84 + 24-bit length
        write(0x84)
        write((block.size ushr 16) and 0xFF)
        write((block.size ushr 8) and 0xFF)
        write(block.size and 0xFF)
        write(block)
      }.toByteArray()

    val extracted = EmbeddedId3LyricsExtractor.extractFromBytes(flacBytes)
    assertNotNull(extracted)
    assertTrue(extracted!!.isSynced)
    assertEquals("FLAC Tag · LRC", extracted.sourceLabel)
    val parsed = LrcParser.parseLrc(extracted.syncedLrc!!)
    assertEquals("FLAC synced lyric", parsed.single().text)
    assertEquals(3_200L, parsed.single().timestampMs)
  }

  @Test
  fun mp4LyrAtom_extractsEmbeddedLyrics() {
    val lyricText = "MP4 plain lyric line"
    val dataPayload =
      ByteArrayOutputStream().apply {
        writeBigEndianInt(8 + 8 + lyricText.toByteArray(StandardCharsets.UTF_8).size)
        write("data".toByteArray(StandardCharsets.ISO_8859_1))
        write(ByteArray(8)) // type + locale
        write(lyricText.toByteArray(StandardCharsets.UTF_8))
      }.toByteArray()
    val lyrBox = wrapMp4Box("\u00A9lyr", dataPayload)
    val ilstBox = wrapMp4Box("ilst", lyrBox)
    val metaPayload = ByteArray(4) + ilstBox // fullbox version/flags + ilst
    val metaBox = wrapMp4Box("meta", metaPayload)
    val udtaBox = wrapMp4Box("udta", metaBox)
    val moovBox = wrapMp4Box("moov", udtaBox)
    val ftypBox = wrapMp4Box("ftyp", "M4A ".toByteArray(StandardCharsets.ISO_8859_1))

    val mp4Bytes = ftypBox + moovBox
    val extracted = EmbeddedId3LyricsExtractor.extractFromBytes(mp4Bytes)
    assertNotNull(extracted)
    assertFalse(extracted!!.isSynced)
    assertEquals("M4A Tag", extracted.sourceLabel)
    assertEquals(lyricText, extracted.plainText)
  }

  @Test
  fun nonAudioOrMissingTagBytes_returnsNullSafely() {
    assertNull(EmbeddedId3LyricsExtractor.extractFromBytes(byteArrayOf(1, 2, 3)))
    assertNull(EmbeddedId3LyricsExtractor.extractFromBytes("NOT_AN_AUDIO_FILE".toByteArray()))
  }

  private fun buildId3v2Tag(version: Int, frames: List<Pair<String, ByteArray>>): ByteArray {
    val body = ByteArrayOutputStream()
    frames.forEach { (id, payload) ->
      body.write(id.toByteArray(StandardCharsets.ISO_8859_1))
      if (version == 4) {
        body.writeSyncSafeInt(payload.size)
      } else {
        body.writeBigEndianInt(payload.size)
      }
      body.write(0)
      body.write(0)
      body.write(payload)
    }
    val bodyBytes = body.toByteArray()
    return ByteArrayOutputStream().apply {
      write("ID3".toByteArray(StandardCharsets.ISO_8859_1))
      write(version)
      write(0)
      write(0)
      writeSyncSafeInt(bodyBytes.size)
      write(bodyBytes)
    }.toByteArray()
  }

  private fun wrapMp4Box(type: String, payload: ByteArray): ByteArray =
    ByteArrayOutputStream().apply {
      writeBigEndianInt(8 + payload.size)
      write(type.toByteArray(StandardCharsets.ISO_8859_1))
      write(payload)
    }.toByteArray()

  private fun ByteArrayOutputStream.writeSyncSafeInt(value: Int) {
    write((value ushr 21) and 0x7F)
    write((value ushr 14) and 0x7F)
    write((value ushr 7) and 0x7F)
    write(value and 0x7F)
  }

  private fun ByteArrayOutputStream.writeBigEndianInt(value: Int) {
    write((value ushr 24) and 0xFF)
    write((value ushr 16) and 0xFF)
    write((value ushr 8) and 0xFF)
    write(value and 0xFF)
  }

  private fun ByteArrayOutputStream.writeLittleEndianInt(value: Int) {
    write(value and 0xFF)
    write((value ushr 8) and 0xFF)
    write((value ushr 16) and 0xFF)
    write((value ushr 24) and 0xFF)
  }
}

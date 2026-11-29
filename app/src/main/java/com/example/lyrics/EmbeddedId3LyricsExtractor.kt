package com.example.lyrics

import android.content.Context
import android.net.Uri
import com.example.model.LyricLine
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.net.URI
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.Locale

data class EmbeddedLyricsResult(
  val syncedLrc: String? = null,
  val plainText: String? = null,
  val sourceLabel: String,
) {
  val isSynced: Boolean
    get() = !syncedLrc.isNullOrBlank()
}

/**
 * Extracts embedded lyrics from audio containers without network calls:
 * - ID3v2.2 (`SLT`, `ULT`, `TXX`), ID3v2.3 & ID3v2.4 (`SYLT`, `USLT`, `TXXX:LYRICS`)
 * - FLAC (`VORBIS_COMMENT` `LYRICS` / `SYNCEDLYRICS` / `UNSYNCEDLYRICS` / `LRC`)
 * - MP4 / M4A (`©lyr` atom inside `moov.udta.meta.ilst`)
 */
object EmbeddedId3LyricsExtractor {
  private const val MAX_ID3_TAG_BYTES = 8 * 1024 * 1024
  private const val MAX_METADATA_BLOCK_BYTES = 2 * 1024 * 1024
  private const val MAX_MP4_TRAVERSAL_BYTES = 16 * 1024 * 1024L

  private val LYRICS_DESCRIPTORS =
    setOf("lyrics", "lyric", "unsyncedlyrics", "syncedlyrics", "lrc", "unsynced lyrics", "synced lyrics")

  fun extractFromUri(context: Context?, uriString: String): EmbeddedLyricsResult? {
    if (uriString.isBlank()) return null
    return runCatching {
      openStream(context, uriString)?.use { stream ->
        extractFromStream(stream)
      }
    }.getOrNull()
  }

  private fun openStream(context: Context?, uriString: String): InputStream? {
    return when {
      uriString.startsWith("file://", ignoreCase = true) -> {
        val file = File(URI(uriString))
        if (file.exists() && file.isFile && file.canRead()) FileInputStream(file) else null
      }
      uriString.startsWith("content://", ignoreCase = true) -> {
        context?.contentResolver?.openInputStream(Uri.parse(uriString))
      }
      else -> {
        val file = File(uriString)
        if (file.exists() && file.isFile && file.canRead()) FileInputStream(file) else null
      }
    }
  }

  fun extractFromBytes(bytes: ByteArray): EmbeddedLyricsResult? {
    if (bytes.size < 8) return null
    return bytes.inputStream().use { extractFromStream(it) }
  }

  fun extractFromStream(input: InputStream): EmbeddedLyricsResult? {
    val buffered = if (input.markSupported()) input else input.buffered(16 * 1024)
    val header = ByteArray(12)
    val headerRead = readUpTo(buffered, header, 12)
    if (headerRead < 8) return null

    // 1) ID3v2 header at start of file (MP3, WAV/AIFF wrapped, etc.)
    if (header[0] == 'I'.code.toByte() &&
      header[1] == 'D'.code.toByte() &&
      header[2] == '3'.code.toByte() &&
      headerRead >= 10
    ) {
      val version = header[3].toInt() and 0xFF
      val flags = header[5].toInt() and 0xFF
      val tagSize = readSyncSafeInt(header, 6)
      if (version in 2..4 && tagSize in 1..MAX_ID3_TAG_BYTES) {
        val tagPayload = ByteArray(tagSize)
        val firstChunk = (headerRead - 10).coerceAtLeast(0).coerceAtMost(tagSize)
        if (firstChunk > 0) {
          System.arraycopy(header, 10, tagPayload, 0, firstChunk)
        }
        val remaining = readFully(buffered, tagPayload, firstChunk, tagSize - firstChunk)
        if (firstChunk + remaining > 0) {
          return parseId3v2Tag(
            version = version,
            flags = flags,
            rawTag = tagPayload.copyOf(firstChunk + remaining),
          )
        }
      }
      return null
    }

    // 2) FLAC Vorbis Comments (`fLaC`)
    if (header[0] == 'f'.code.toByte() &&
      header[1] == 'L'.code.toByte() &&
      header[2] == 'a'.code.toByte() &&
      header[3] == 'C'.code.toByte()
    ) {
      val prefix = header.copyOfRange(4, headerRead)
      return parseFlacStream(prefix, buffered)
    }

    // 3) ISO BMFF MP4 / M4A (`....ftyp`)
    if (headerRead >= 8 &&
      header[4] == 'f'.code.toByte() &&
      header[5] == 't'.code.toByte() &&
      header[6] == 'y'.code.toByte() &&
      header[7] == 'p'.code.toByte()
    ) {
      val prefix = header.copyOfRange(0, headerRead)
      return parseMp4Stream(prefix, buffered)
    }

    return null
  }

  internal fun parseId3v2Tag(version: Int, flags: Int, rawTag: ByteArray): EmbeddedLyricsResult? {
    val hasGlobalUnsync = (flags and 0x80) != 0 && version <= 3
    val tagData = if (hasGlobalUnsync) deUnsynchronise(rawTag) else rawTag
    var offset = 0

    // Skip extended header (v2.3 or v2.4)
    if ((flags and 0x40) != 0 && version >= 3 && offset + 4 <= tagData.size) {
      if (version == 3) {
        val extSize = readBigEndianInt(tagData, offset)
        if (extSize >= 0 && offset + 4 + extSize <= tagData.size) {
          offset += 4 + extSize
        }
      } else {
        val extSize = readSyncSafeInt(tagData, offset)
        if (extSize >= 4 && offset + extSize <= tagData.size) {
          offset += extSize
        }
      }
    }

    var bestSyncedLrc: String? = null
    var syncedSource: String? = null
    var bestPlain: String? = null
    var plainSource: String? = null

    val headerSize = if (version == 2) 6 else 10
    while (offset + headerSize <= tagData.size) {
      if (tagData[offset].toInt() == 0) break // padding reached

      val frameId: String
      val frameSize: Int
      var frameFlags2 = 0
      if (version == 2) {
        frameId = String(tagData, offset, 3, StandardCharsets.ISO_8859_1)
        frameSize = read24BitInt(tagData, offset + 3)
      } else {
        frameId = String(tagData, offset, 4, StandardCharsets.ISO_8859_1)
        frameSize =
          if (version == 4) readSyncSafeInt(tagData, offset + 4)
          else readBigEndianInt(tagData, offset + 4)
        frameFlags2 = tagData[offset + 9].toInt() and 0xFF
      }

      if (frameSize <= 0 || offset + headerSize + frameSize > tagData.size) break
      var frameData = tagData.copyOfRange(offset + headerSize, offset + headerSize + frameSize)
      offset += headerSize + frameSize

      if (version == 4) {
        if ((frameFlags2 and 0x02) != 0) {
          frameData = deUnsynchronise(frameData)
        }
        if ((frameFlags2 and 0x01) != 0 && frameData.size > 4) {
          frameData = frameData.copyOfRange(4, frameData.size)
        }
      }

      when (frameId) {
        "SYLT", "SLT" -> {
          val lrc = parseSyltFrame(frameData)
          if (!lrc.isNullOrBlank() && bestSyncedLrc == null) {
            bestSyncedLrc = lrc
            syncedSource = "ID3 SYLT"
          }
        }
        "USLT", "ULT" -> {
          val text = parseUsltFrame(frameData)
          if (!text.isNullOrBlank()) {
            if (LrcParser.parseLrc(text).isNotEmpty()) {
              if (bestSyncedLrc == null) {
                bestSyncedLrc = text.trim()
                syncedSource = "ID3 USLT · LRC"
              }
            } else if (bestPlain == null) {
              bestPlain = text.trim()
              plainSource = "ID3 USLT"
            }
          }
        }
        "TXXX", "TXX" -> {
          val (desc, value) = parseTxxxFrame(frameData) ?: continue
          if (desc.trim().lowercase(Locale.ROOT) in LYRICS_DESCRIPTORS && value.isNotBlank()) {
            if (LrcParser.parseLrc(value).isNotEmpty()) {
              if (bestSyncedLrc == null) {
                bestSyncedLrc = value.trim()
                syncedSource = "ID3 TXXX · LRC"
              }
            } else if (bestPlain == null) {
              bestPlain = value.trim()
              plainSource = "ID3 TXXX"
            }
          }
        }
      }
    }

    if (bestSyncedLrc == null && bestPlain == null) return null
    return EmbeddedLyricsResult(
      syncedLrc = bestSyncedLrc,
      plainText = bestPlain,
      sourceLabel = syncedSource ?: plainSource ?: "Embedded ID3",
    )
  }

  private fun parseUsltFrame(data: ByteArray): String? {
    // encoding (1) + language (3) + content descriptor (null-terminated) + lyrics text
    if (data.size <= 4) return null
    val encoding = data[0].toInt() and 0xFF
    var cursor = 4
    val terminator = findNullTerminator(data, cursor, encoding)
    cursor =
      if (terminator >= 0) terminator + terminatorWidth(encoding)
      else return null
    if (cursor >= data.size) return null
    return decodeText(data, cursor, data.size - cursor, encoding)
      ?.replace("\r\n", "\n")
      ?.replace('\r', '\n')
      ?.trim()
      ?.takeIf { it.isNotEmpty() }
  }

  private fun parseSyltFrame(data: ByteArray): String? {
    // encoding (1) + language (3) + timestamp format (1) + content type (1) + descriptor (null-term) + entries
    if (data.size <= 6) return null
    val encoding = data[0].toInt() and 0xFF
    val timestampFormat = data[4].toInt() and 0xFF
    val contentType = data[5].toInt() and 0xFF
    // contentType 0=other, 1=lyrics, 2=text transcription; ignore non-lyric timestamps like chords(3)/trivia(4)
    if (contentType !in listOf(0, 1, 2)) return null
    // timestampFormat 2 = milliseconds; format 1 = MPEG frames (cannot reliably map without frame table)
    if (timestampFormat != 2) return null

    var cursor = 6
    val descEnd = findNullTerminator(data, cursor, encoding)
    cursor =
      if (descEnd >= 0) descEnd + terminatorWidth(encoding)
      else return null

    val termW = terminatorWidth(encoding)
    val rawEvents = mutableListOf<Pair<Long, String>>()
    while (cursor < data.size) {
      val textEnd = findNullTerminator(data, cursor, encoding)
      if (textEnd < 0) break
      val textPart = decodeText(data, cursor, textEnd - cursor, encoding).orEmpty()
      cursor = textEnd + termW
      if (cursor + 4 > data.size) break
      val timestampMs = readUnsignedInt(data, cursor)
      cursor += 4
      rawEvents += timestampMs to textPart
    }

    if (rawEvents.isEmpty()) return null
    val lines = assembleSyltLines(rawEvents)
    if (lines.isEmpty()) return null
    return formatLinesAsLrc(lines)
  }

  /**
   * Converts raw SYLT (timestampMs, segmentText) events into clean whole-line [LyricLine] entries.
   * Handles both line-per-entry SYLT and syllable-per-entry SYLT with `\n` / `\r` line breaks.
   */
  internal fun assembleSyltLines(events: List<Pair<Long, String>>): List<LyricLine> {
    val normalized =
      events.map { (ts, txt) ->
        ts.coerceAtLeast(0L) to txt.replace("\r\n", "\n").replace('\r', '\n')
      }
    val hasNewlines = normalized.any { it.second.contains('\n') }
    if (!hasNewlines) {
      return normalized
        .mapNotNull { (ts, txt) ->
          val clean = txt.trim()
          if (clean.isEmpty()) null else LyricLine(timestampMs = ts, text = clean)
        }
        .sortedBy { it.timestampMs ?: Long.MAX_VALUE }
    }

    val result = mutableListOf<LyricLine>()
    var currentLineTimestamp: Long? = null
    val currentLineText = StringBuilder()

    fun flushCurrentLine() {
      val text = currentLineText.toString().trim()
      val ts = currentLineTimestamp
      if (text.isNotEmpty() && ts != null) {
        result += LyricLine(timestampMs = ts, text = text)
      }
      currentLineTimestamp = null
      currentLineText.clear()
    }

    for ((ts, segment) in normalized) {
      val parts = segment.split('\n')
      for (i in parts.indices) {
        val part = parts[i]
        if (i > 0) {
          flushCurrentLine()
        }
        if (part.isNotEmpty()) {
          if (currentLineTimestamp == null) {
            currentLineTimestamp = ts
          }
          currentLineText.append(part)
        }
      }
    }
    flushCurrentLine()

    return result.sortedBy { it.timestampMs ?: Long.MAX_VALUE }
  }

  private fun parseTxxxFrame(data: ByteArray): Pair<String, String>? {
    if (data.size <= 1) return null
    val encoding = data[0].toInt() and 0xFF
    val descStart = 1
    val descEnd = findNullTerminator(data, descStart, encoding)
    if (descEnd < 0) return null
    val description = decodeText(data, descStart, descEnd - descStart, encoding).orEmpty()
    val valStart = descEnd + terminatorWidth(encoding)
    if (valStart >= data.size) return null
    val value =
      decodeText(data, valStart, data.size - valStart, encoding)
        ?.replace("\r\n", "\n")
        ?.replace('\r', '\n')
        .orEmpty()
    return description to value
  }

  private fun parseFlacStream(prefix: ByteArray, tail: InputStream): EmbeddedLyricsResult? {
    val stream = PrefixInputStream(prefix, tail)
    val blockHeader = ByteArray(4)
    while (readFully(stream, blockHeader, 0, 4) == 4) {
      val isLast = (blockHeader[0].toInt() and 0x80) != 0
      val blockType = blockHeader[0].toInt() and 0x7F
      val blockLength = read24BitInt(blockHeader, 1)
      if (blockLength < 0) break

      if (blockType == 4 && blockLength <= MAX_METADATA_BLOCK_BYTES) {
        val commentData = ByteArray(blockLength)
        if (readFully(stream, commentData, 0, blockLength) != blockLength) break
        return parseVorbisCommentBlock(commentData)
      } else {
        if (!skipExact(stream, blockLength.toLong())) break
      }
      if (isLast) break
    }
    return null
  }

  internal fun parseVorbisCommentBlock(data: ByteArray): EmbeddedLyricsResult? {
    if (data.size < 8) return null
    var cursor = 0
    val vendorLen = readLittleEndianInt(data, cursor)
    cursor += 4
    if (vendorLen < 0 || cursor + vendorLen + 4 > data.size) return null
    cursor += vendorLen

    val count = readLittleEndianInt(data, cursor)
    cursor += 4
    if (count <= 0) return null

    var synced: String? = null
    var plain: String? = null
    for (i in 0 until count.coerceAtMost(512)) {
      if (cursor + 4 > data.size) break
      val len = readLittleEndianInt(data, cursor)
      cursor += 4
      if (len < 0 || cursor + len > data.size) break
      val entry = String(data, cursor, len, StandardCharsets.UTF_8)
      cursor += len

      val eq = entry.indexOf('=')
      if (eq <= 0) continue
      val key = entry.substring(0, eq).trim().lowercase(Locale.ROOT)
      val value = entry.substring(eq + 1).replace("\r\n", "\n").replace('\r', '\n').trim()
      if (key in LYRICS_DESCRIPTORS && value.isNotEmpty()) {
        if (LrcParser.parseLrc(value).isNotEmpty()) {
          if (synced == null) synced = value
        } else if (plain == null) {
          plain = value
        }
      }
    }

    if (synced == null && plain == null) return null
    return EmbeddedLyricsResult(
      syncedLrc = synced,
      plainText = plain,
      sourceLabel = if (synced != null) "FLAC Tag · LRC" else "FLAC Tag",
    )
  }

  private fun parseMp4Stream(prefix: ByteArray, tail: InputStream): EmbeddedLyricsResult? {
    val stream = PrefixInputStream(prefix, tail)
    return scanMp4Containers(stream, remainingBudget = MAX_MP4_TRAVERSAL_BYTES)
  }

  private fun scanMp4Containers(stream: InputStream, remainingBudget: Long): EmbeddedLyricsResult? {
    var remaining = remainingBudget
    val boxHdr = ByteArray(8)
    while (remaining >= 8) {
      if (readFully(stream, boxHdr, 0, 8) != 8) return null
      var boxSize = readUnsignedInt(boxHdr, 0)
      val boxType = String(boxHdr, 4, 4, StandardCharsets.ISO_8859_1)
      var headerBytes = 8L
      if (boxSize == 1L) {
        val ext = ByteArray(8)
        if (readFully(stream, ext, 0, 8) != 8) return null
        boxSize = readLongBigEndian(ext, 0)
        headerBytes = 16L
      } else if (boxSize == 0L) {
        boxSize = remaining
      }
      if (boxSize < headerBytes) return null
      val payloadSize = (boxSize - headerBytes).coerceAtMost(remaining - headerBytes)
      remaining -= boxSize.coerceAtMost(remaining)

      when (boxType) {
        "moov", "udta", "ilst" -> {
          val nested = scanMp4Containers(stream, payloadSize)
          if (nested != null) return nested
        }
        "meta" -> {
          if (payloadSize >= 4) {
            if (!skipExact(stream, 4L)) return null
            val nested = scanMp4Containers(stream, payloadSize - 4L)
            if (nested != null) return nested
          } else {
            if (!skipExact(stream, payloadSize)) return null
          }
        }
        "\u00A9lyr" -> {
          if (payloadSize in 1..MAX_METADATA_BLOCK_BYTES.toLong()) {
            val bytes = ByteArray(payloadSize.toInt())
            if (readFully(stream, bytes, 0, bytes.size) == bytes.size) {
              extractMp4LyrData(bytes)?.let { return it }
            }
          } else {
            if (!skipExact(stream, payloadSize)) return null
          }
        }
        else -> {
          if (!skipExact(stream, payloadSize)) return null
        }
      }
    }
    return null
  }

  private fun extractMp4LyrData(atomPayload: ByteArray): EmbeddedLyricsResult? {
    var cursor = 0
    while (cursor + 16 <= atomPayload.size) {
      val size = readBigEndianInt(atomPayload, cursor)
      val type = String(atomPayload, cursor + 4, 4, StandardCharsets.ISO_8859_1)
      if (size < 16 || cursor + size > atomPayload.size) break
      if (type == "data") {
        val raw =
          String(atomPayload, cursor + 16, size - 16, StandardCharsets.UTF_8)
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .trim()
        if (raw.isNotEmpty()) {
          val isSynced = LrcParser.parseLrc(raw).isNotEmpty()
          return EmbeddedLyricsResult(
            syncedLrc = if (isSynced) raw else null,
            plainText = if (!isSynced) raw else null,
            sourceLabel = if (isSynced) "M4A Tag · LRC" else "M4A Tag",
          )
        }
      }
      cursor += size
    }
    return null
  }

  fun formatLinesAsLrc(lines: List<LyricLine>): String {
    return lines
      .filter { it.timestampMs != null && it.text.isNotBlank() }
      .joinToString("\n") { line ->
        val ts = line.timestampMs!!
        val totalSeconds = ts / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        val centis = (ts % 1000L) / 10L
        String.format(Locale.US, "[%02d:%02d.%02d]%s", minutes, seconds, centis, line.text)
      }
  }

  private fun terminatorWidth(encoding: Int): Int = if (encoding == 1 || encoding == 2) 2 else 1

  private fun findNullTerminator(data: ByteArray, start: Int, encoding: Int): Int {
    if (start >= data.size) return -1
    return if (encoding == 1 || encoding == 2) {
      var i = start
      while (i + 1 < data.size) {
        if (data[i].toInt() == 0 && data[i + 1].toInt() == 0) return i
        i += 2
      }
      -1
    } else {
      for (i in start until data.size) {
        if (data[i].toInt() == 0) return i
      }
      -1
    }
  }

  private fun decodeText(data: ByteArray, offset: Int, length: Int, encoding: Int): String? {
    if (length <= 0 || offset < 0 || offset + length > data.size) return ""
    var actualOffset = offset
    var actualLength = length
    val charset: Charset =
      when (encoding) {
        0 -> StandardCharsets.ISO_8859_1
        1 -> {
          if (actualLength >= 2) {
            val b0 = data[actualOffset].toInt() and 0xFF
            val b1 = data[actualOffset + 1].toInt() and 0xFF
            when {
              b0 == 0xFF && b1 == 0xFE -> {
                actualOffset += 2
                actualLength -= 2
                StandardCharsets.UTF_16LE
              }
              b0 == 0xFE && b1 == 0xFF -> {
                actualOffset += 2
                actualLength -= 2
                StandardCharsets.UTF_16BE
              }
              else -> StandardCharsets.UTF_16
            }
          } else {
            StandardCharsets.UTF_16
          }
        }
        2 -> StandardCharsets.UTF_16BE
        else -> StandardCharsets.UTF_8
      }
    if (actualLength <= 0) return ""
    return String(data, actualOffset, actualLength, charset).trimEnd('\u0000')
  }

  private fun deUnsynchronise(input: ByteArray): ByteArray {
    val out = ByteArrayOutputStream(input.size)
    var i = 0
    while (i < input.size) {
      val b = input[i]
      out.write(b.toInt() and 0xFF)
      if ((b.toInt() and 0xFF) == 0xFF && i + 1 < input.size && input[i + 1].toInt() == 0x00) {
        i += 2
      } else {
        i++
      }
    }
    return out.toByteArray()
  }

  private fun readSyncSafeInt(b: ByteArray, offset: Int): Int =
    ((b[offset].toInt() and 0x7F) shl 21) or
      ((b[offset + 1].toInt() and 0x7F) shl 14) or
      ((b[offset + 2].toInt() and 0x7F) shl 7) or
      (b[offset + 3].toInt() and 0x7F)

  private fun readBigEndianInt(b: ByteArray, offset: Int): Int =
    ((b[offset].toInt() and 0xFF) shl 24) or
      ((b[offset + 1].toInt() and 0xFF) shl 16) or
      ((b[offset + 2].toInt() and 0xFF) shl 8) or
      (b[offset + 3].toInt() and 0xFF)

  private fun readUnsignedInt(b: ByteArray, offset: Int): Long =
    ((b[offset].toLong() and 0xFFL) shl 24) or
      ((b[offset + 1].toLong() and 0xFFL) shl 16) or
      ((b[offset + 2].toLong() and 0xFFL) shl 8) or
      (b[offset + 3].toLong() and 0xFFL)

  private fun readLongBigEndian(b: ByteArray, offset: Int): Long =
    ((b[offset].toLong() and 0xFFL) shl 56) or
      ((b[offset + 1].toLong() and 0xFFL) shl 48) or
      ((b[offset + 2].toLong() and 0xFFL) shl 40) or
      ((b[offset + 3].toLong() and 0xFFL) shl 32) or
      ((b[offset + 4].toLong() and 0xFFL) shl 24) or
      ((b[offset + 5].toLong() and 0xFFL) shl 16) or
      ((b[offset + 6].toLong() and 0xFFL) shl 8) or
      (b[offset + 7].toLong() and 0xFFL)

  private fun read24BitInt(b: ByteArray, offset: Int): Int =
    ((b[offset].toInt() and 0xFF) shl 16) or
      ((b[offset + 1].toInt() and 0xFF) shl 8) or
      (b[offset + 2].toInt() and 0xFF)

  private fun readLittleEndianInt(b: ByteArray, offset: Int): Int =
    (b[offset].toInt() and 0xFF) or
      ((b[offset + 1].toInt() and 0xFF) shl 8) or
      ((b[offset + 2].toInt() and 0xFF) shl 16) or
      ((b[offset + 3].toInt() and 0xFF) shl 24)

  private fun readUpTo(input: InputStream, buffer: ByteArray, maxLen: Int): Int {
    var total = 0
    while (total < maxLen) {
      val n = input.read(buffer, total, maxLen - total)
      if (n <= 0) break
      total += n
    }
    return total
  }

  private fun readFully(input: InputStream, buffer: ByteArray, offset: Int, len: Int): Int {
    var total = 0
    while (total < len) {
      val n = input.read(buffer, offset + total, len - total)
      if (n <= 0) break
      total += n
    }
    return total
  }

  private fun skipExact(input: InputStream, bytesToSkip: Long): Boolean {
    var remaining = bytesToSkip
    val scratch = ByteArray(4096)
    while (remaining > 0L) {
      val skipped = input.skip(remaining)
      if (skipped > 0L) {
        remaining -= skipped
      } else {
        val read = input.read(scratch, 0, remaining.coerceAtMost(scratch.size.toLong()).toInt())
        if (read <= 0) return false
        remaining -= read.toLong()
      }
    }
    return true
  }

  private class PrefixInputStream(
    private val prefix: ByteArray,
    private val tail: InputStream,
  ) : InputStream() {
    private var idx = 0

    override fun read(): Int {
      return if (idx < prefix.size) {
        prefix[idx++].toInt() and 0xFF
      } else {
        tail.read()
      }
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
      if (idx < prefix.size) {
        val avail = (prefix.size - idx).coerceAtMost(len)
        System.arraycopy(prefix, idx, b, off, avail)
        idx += avail
        return avail
      }
      return tail.read(b, off, len)
    }
  }
}

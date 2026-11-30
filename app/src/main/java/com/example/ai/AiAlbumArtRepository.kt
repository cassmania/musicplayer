package com.example.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.model.TrackItem
import kotlin.math.absoluteValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

enum class AlbumArtStylePreset(
  val id: String,
  val labelEn: String,
  val labelKo: String,
  val promptDirective: String,
) {
  AUTO(
    id = "auto",
    labelEn = "Auto Match",
    labelKo = "자동 매칭",
    promptDirective = "curated editorial album cover matching the track's genre and mood",
  ),
  VINYL_MINIMAL(
    id = "vinyl_minimal",
    labelEn = "Vinyl Minimal",
    labelKo = "미니멀 바이닐",
    promptDirective = "Swiss modernist geometric vinyl sleeve with bold balanced shapes and tactile paper grain",
  ),
  NEON_SYNTH(
    id = "neon_synth",
    labelEn = "Neon Synth",
    labelKo = "네온 신스",
    promptDirective = "retro-futuristic synthwave horizon, luminous analog glow, deep cobalt and magenta reflections",
  ),
  LIQUID_GLASS(
    id = "liquid_glass",
    labelEn = "Liquid Glass",
    labelKo = "리퀴드 글래스",
    promptDirective = "translucent iridescent frosted glass sculptures refracting studio light over obsidian",
  ),
  ANALOG_FILM(
    id = "analog_film",
    labelEn = "Analog Film",
    labelKo = "아날로그 필름",
    promptDirective = "35mm cinematic night photography, warm halation, shallow depth of field, timeless mood",
  ),
  DREAMSCAPE(
    id = "dreamscape",
    labelEn = "Dreamscape",
    labelKo = "드림스케이프",
    promptDirective = "surreal painterly atmosphere, floating celestial forms, soft mist and expressive brushwork",
  ),
}

enum class MissingMetadataIssue(
  val labelEn: String,
  val labelKo: String,
) {
  MISSING_ARTWORK("No Cover Art", "앨범 아트 없음"),
  UNKNOWN_ARTIST("Missing Artist", "아티스트 태그 없음"),
  UNKNOWN_ALBUM("Missing Album", "앨범 태그 없음"),
  UNKNOWN_GENRE("Missing Genre", "장르 태그 없음"),
  GENERIC_TITLE("Generic Title", "제목 태그 불완전"),
}

data class AlbumArtGenerationRequest(
  val trackId: String,
  val title: String,
  val artist: String,
  val album: String,
  val genre: String,
  val style: AlbumArtStylePreset = AlbumArtStylePreset.AUTO,
  val missingIssues: List<MissingMetadataIssue> = emptyList(),
)

data class GeneratedAlbumArtResult(
  val bitmap: Bitmap,
  val prompt: String,
  val isPlaceholder: Boolean,
  val noticeEn: String,
  val noticeKo: String,
)

interface AiAlbumArtRepository {
  val requiresFirebaseSetup: Boolean
  suspend fun generateAlbumArt(request: AlbumArtGenerationRequest): GeneratedAlbumArtResult
}

object TrackMetadataInspector {
  private val unknownMarkers = setOf(
    "",
    "unknown",
    "unknown artist",
    "unknown album",
    "unknown track",
    "<unknown>",
    "알 수 없음",
    "알 수 없는 아티스트",
    "알 수 없는 앨범",
  )

  fun isPlaceholderTag(value: String?): Boolean {
    val normalized = value?.trim()?.lowercase().orEmpty()
    return normalized in unknownMarkers
  }

  fun inspectMissingMetadata(track: TrackItem): List<MissingMetadataIssue> {
    val issues = mutableListOf<MissingMetadataIssue>()
    if (track.artworkUri.isNullOrBlank()) {
      issues.add(MissingMetadataIssue.MISSING_ARTWORK)
    }
    if (isPlaceholderTag(track.artist)) {
      issues.add(MissingMetadataIssue.UNKNOWN_ARTIST)
    }
    if (isPlaceholderTag(track.album)) {
      issues.add(MissingMetadataIssue.UNKNOWN_ALBUM)
    }
    if (isPlaceholderTag(track.genre)) {
      issues.add(MissingMetadataIssue.UNKNOWN_GENRE)
    }
    val normalizedTitle = track.title.trim().lowercase()
    if (
      normalizedTitle.isBlank() ||
        normalizedTitle in unknownMarkers ||
        normalizedTitle.startsWith("audio track") ||
        normalizedTitle.startsWith("track_")
    ) {
      issues.add(MissingMetadataIssue.GENERIC_TITLE)
    }
    return issues
  }

  fun needsAiArtwork(track: TrackItem): Boolean {
    return track.artworkUri.isNullOrBlank() ||
      isPlaceholderTag(track.artist) ||
      isPlaceholderTag(track.album) ||
      isPlaceholderTag(track.genre)
  }

  fun buildAlbumArtPrompt(
    title: String,
    artist: String,
    album: String,
    genre: String,
    style: AlbumArtStylePreset = AlbumArtStylePreset.AUTO,
  ): String {
    val cleanTitle =
      title.trim().takeIf { it.isNotBlank() && !isPlaceholderTag(it) } ?: "Untitled Instrumental"
    val hasArtist = !isPlaceholderTag(artist)
    val hasAlbum = !isPlaceholderTag(album)
    val hasGenre = !isPlaceholderTag(genre)

    val artistClause =
      if (hasArtist) "inspired by the musical identity of artist \"${artist.trim()}\""
      else "with an evocative, anonymous studio artist aesthetic"
    val albumClause =
      if (hasAlbum) "for the release \"${album.trim()}\""
      else "designed as a standalone single sleeve"
    val genreClause =
      if (hasGenre) "${genre.trim()} music atmosphere"
      else "atmospheric contemporary sound"

    return buildString {
      append("Square 1:1 bespoke album cover artwork for the song \"$cleanTitle\", ")
      append("$artistClause, $albumClause. ")
      append("Visual direction: ${style.promptDirective}, reflecting a $genreClause. ")
      append("Rich cohesive color palette, museum-grade composition, no embedded text, no watermarks, no borders.")
    }
  }
}

/**
 * Placeholder AI Album Art implementation used when Firebase setup was declined.
 * Renders a deterministic, clearly labeled sample cover preview derived from track title & artist
 * tags and exposes an explicit notice that real Gemini generation requires Firebase AI Logic.
 */
class PlaceholderAiAlbumArtRepository : AiAlbumArtRepository {
  override val requiresFirebaseSetup: Boolean = true

  override suspend fun generateAlbumArt(request: AlbumArtGenerationRequest): GeneratedAlbumArtResult =
    withContext(Dispatchers.Default) {
      delay(450L)
      val prompt =
        TrackMetadataInspector.buildAlbumArtPrompt(
          title = request.title,
          artist = request.artist,
          album = request.album,
          genre = request.genre,
          style = request.style,
        )
      val bitmap = renderSampleCoverBitmap(request)
      GeneratedAlbumArtResult(
        bitmap = bitmap,
        prompt = prompt,
        isPlaceholder = true,
        noticeEn =
          "Sample placeholder cover shown. AI image generation with Gemini requires Firebase AI Logic.",
        noticeKo =
          "샘플 플레이스홀더 아트워크가 표시됩니다. 실제 Gemini AI 이미지 생성은 Firebase 설정이 필요합니다.",
      )
    }

  private fun renderSampleCoverBitmap(request: AlbumArtGenerationRequest): Bitmap {
    val size = 512
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val (deepColor, midColor, glowColor) =
      selectPalette(request.title, request.artist, request.style.id)
    val seedInput = "${request.title.trim()}|${request.artist.trim()}|${request.style.id}"
    val hash = seedInput.hashCode().absoluteValue
    canvas.drawColor(deepColor)

    val bgPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          LinearGradient(
            0f,
            0f,
            size.toFloat(),
            size.toFloat(),
            intArrayOf(deepColor, midColor, 0xFF0A0D14.toInt()),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

    val orbX = 140f + (hash % 230)
    val orbY = 140f + ((hash / 7) % 190)
    val orbPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          RadialGradient(
            orbX,
            orbY,
            230f,
            intArrayOf(glowColor, Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawCircle(orbX, orbY, 230f, orbPaint)

    // Stylized vinyl disc & waveform accents seeded by title & artist tags
    val ringPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        color = Color.argb(90, 255, 255, 255)
      }
    canvas.drawCircle(256f, 232f, 128f, ringPaint)
    canvas.drawCircle(256f, 232f, 92f, ringPaint)
    canvas.drawCircle(256f, 232f, 52f, ringPaint)

    val discFillPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(145, 11, 14, 22)
      }
    canvas.drawCircle(256f, 232f, 34f, discFillPaint)

    // Clearly labeled SAMPLE badge so placeholder state is unmistakable
    val badgeRect = RectF(28f, 28f, 316f, 68f)
    val badgeBg =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(200, 12, 16, 26)
      }
    val badgeBorder =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = glowColor
      }
    canvas.drawRoundRect(badgeRect, 20f, 20f, badgeBg)
    canvas.drawRoundRect(badgeRect, 20f, 20f, badgeBorder)

    val badgeTextPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 18f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    canvas.drawText("SAMPLE · FIREBASE AI NEEDED", 44f, 54f, badgeTextPaint)

    // Bottom glass label with Title & Artist tags
    val footerRect = RectF(24f, 366f, 488f, 488f)
    val footerPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(175, 10, 12, 19)
      }
    canvas.drawRoundRect(footerRect, 24f, 24f, footerPaint)

    val safeTitle =
      request.title.trim().ifBlank { "Untitled Track" }.take(24)
    val safeArtist =
      if (TrackMetadataInspector.isPlaceholderTag(request.artist)) "Artist Tag Missing"
      else request.artist.trim().take(28)

    val titlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 28f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    val artistPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = glowColor
        textSize = 20f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
      }
    val stylePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(190, 226, 232, 240)
        textSize = 15f
      }
    canvas.drawText(safeTitle, 44f, 412f, titlePaint)
    canvas.drawText(safeArtist, 44f, 444f, artistPaint)
    canvas.drawText("Style: ${request.style.labelEn}", 44f, 470f, stylePaint)

    return bitmap
  }

  companion object {
    private val samplePalettes =
      listOf(
        Triple(0xFF3D2312.toInt(), 0xFFF4542C.toInt(), 0xFFFFB4A0.toInt()),
        Triple(0xFF3B0E49.toInt(), 0xFFC026D3.toInt(), 0xFFF0ABFC.toInt()),
        Triple(0xFF0A3A3D.toInt(), 0xFF14B8A6.toInt(), 0xFF99F6E4.toInt()),
        Triple(0xFF4C1124.toInt(), 0xFFF43F5E.toInt(), 0xFFFDA4AF.toInt()),
        Triple(0xFF42210B.toInt(), 0xFFF59E0B.toInt(), 0xFFFDE68A.toInt()),
        Triple(0xFF0B3A4D.toInt(), 0xFF30B4DC.toInt(), 0xFFBDEAF7.toInt()),
      )

    fun selectPalette(title: String, artist: String, styleId: String): Triple<Int, Int, Int> {
      val seedInput = "${title.trim()}|${artist.trim()}|$styleId"
      val hash = seedInput.hashCode().absoluteValue
      return samplePalettes[hash % samplePalettes.size]
    }
  }
}

package com.example.lyrics

import android.content.Context
import com.example.data.LyricsCacheEntity
import com.example.data.MacAmpDatabase
import com.example.model.LyricLine
import com.example.model.LyricsState
import com.example.model.TrackItem
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
data class LrcLibTrackDto(
  val id: Long = 0,
  val trackName: String = "",
  val artistName: String = "",
  val albumName: String = "",
  val duration: Double = 0.0,
  val instrumental: Boolean = false,
  val plainLyrics: String? = null,
  val syncedLyrics: String? = null,
)

object LrcParser {
  private val timestampRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
  private val offsetRegex = Regex("""\[offset:([+-]?\d+)]""", RegexOption.IGNORE_CASE)

  fun parseLrc(rawLrc: String): List<LyricLine> {
    if (rawLrc.isBlank()) return emptyList()
    var offsetMs = 0L
    offsetRegex.find(rawLrc)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let {
      offsetMs = it
    }

    val parsed = mutableListOf<LyricLine>()
    rawLrc.lineSequence().forEach { rawLine ->
      val line = rawLine.trim()
      if (line.isEmpty()) return@forEach

      val matches = timestampRegex.findAll(line).toList()
      if (matches.isEmpty()) return@forEach

      val lyricText = timestampRegex.replace(line, "").trim()
      if (lyricText.isEmpty()) return@forEach

      matches.forEach { match ->
        val min = match.groupValues[1].toLongOrNull() ?: 0L
        val sec = match.groupValues[2].toLongOrNull() ?: 0L
        val fracRaw = match.groupValues.getOrNull(3).orEmpty()
        val millis =
          when (fracRaw.length) {
            0 -> 0L
            1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
            2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
            else -> fracRaw.take(3).toLongOrNull() ?: 0L
          }
        val ts = ((min * 60L + sec) * 1000L + millis - offsetMs).coerceAtLeast(0L)
        parsed += LyricLine(timestampMs = ts, text = lyricText)
      }
    }
    return parsed.sortedBy { it.timestampMs ?: Long.MAX_VALUE }
  }

  fun parsePlain(rawPlain: String): List<LyricLine> {
    if (rawPlain.isBlank()) return emptyList()
    return rawPlain
      .lineSequence()
      .map { it.trim() }
      .filter { it.isNotEmpty() }
      .map { LyricLine(timestampMs = null, text = it) }
      .toList()
  }

  fun extractMetadata(rawLrc: String): Pair<String?, String?> {
    val titleMatch = Regex("""\[ti:([^\]\r\n]+)]""", RegexOption.IGNORE_CASE).find(rawLrc)
    val artistMatch = Regex("""\[ar:([^\]\r\n]+)]""", RegexOption.IGNORE_CASE).find(rawLrc)
    return titleMatch?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() } to
      artistMatch?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
  }

  fun findSiblingLrcFile(audioUriString: String): File? {
    if (!audioUriString.startsWith("file://", ignoreCase = true)) return null
    return runCatching {
      val audioFile = File(URI(audioUriString))
      val parent = audioFile.parentFile ?: return null
      val baseName = audioFile.nameWithoutExtension
      val candidate = File(parent, "$baseName.lrc")
      candidate.takeIf { it.exists() && it.isFile && it.canRead() }
    }.getOrNull()
  }

  fun findActiveLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
    if (lines.isEmpty()) return -1
    var active = -1
    for (i in lines.indices) {
      val ts = lines[i].timestampMs ?: continue
      if (ts <= positionMs + 180L) {
        active = i
      } else {
        break
      }
    }
    return active
  }

  fun lineProgressFraction(
    lines: List<LyricLine>,
    activeIndex: Int,
    positionMs: Long,
  ): Float {
    if (activeIndex !in lines.indices) return 0f
    val startMs = lines[activeIndex].timestampMs ?: return 0f
    val nextStartMs =
      lines
        .drop(activeIndex + 1)
        .firstOrNull { it.timestampMs != null && it.timestampMs > startMs }
        ?.timestampMs
        ?: (startMs + 4500L)
    val span = (nextStartMs - startMs).coerceAtLeast(300L)
    return ((positionMs - startMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
  }
}

class LyricsRepository(
  private val db: MacAmpDatabase,
  private val context: Context? = null,
) {
  private val json = Json { ignoreUnknownKeys = true }
  private val httpClient =
    OkHttpClient.Builder()
      .connectTimeout(7, TimeUnit.SECONDS)
      .readTimeout(10, TimeUnit.SECONDS)
      .build()

  suspend fun fetchLyrics(
    track: TrackItem,
    customTitle: String? = null,
    customArtist: String? = null,
    forceRefresh: Boolean = false,
  ): LyricsState =
    withContext(Dispatchers.IO) {
      val queryTitle = customTitle?.trim()?.takeIf { it.isNotEmpty() } ?: track.title.trim()
      val queryArtist = customArtist?.trim() ?: track.artist.trim()
      val isCustomQuery = !customTitle.isNullOrBlank() || customArtist != null

      if (queryTitle.isBlank()) {
        return@withContext LyricsState.NotFound(
          trackId = track.id,
          queryTitle = track.title,
          queryArtist = track.artist,
        )
      }

      if (!forceRefresh && !isCustomQuery) {
        val cached = db.lyricsDao().getLyricsForTrack(track.id)
        if (cached != null) {
          return@withContext cached.toLoadedState(track.id)
        }
        loadLocalOrEmbeddedLyrics(track)?.let { return@withContext it }
      }

      try {
        val matched =
          queryLrcLibGet(
            title = queryTitle,
            artist = queryArtist,
            album = if (isCustomQuery) null else track.album,
            durationMs = if (isCustomQuery) 0L else track.durationMs,
          ) ?: queryLrcLibSearch(title = queryTitle, artist = queryArtist)

        if (matched == null) {
          if (!isCustomQuery) {
            loadLocalOrEmbeddedLyrics(track)?.let { return@withContext it }
          }
          return@withContext LyricsState.NotFound(
            trackId = track.id,
            queryTitle = queryTitle,
            queryArtist = queryArtist,
          )
        }

        val hasSynced = !matched.syncedLyrics.isNullOrBlank()
        val hasPlain = !matched.plainLyrics.isNullOrBlank()
        if (!hasSynced && !hasPlain && !matched.instrumental) {
          if (!isCustomQuery) {
            loadLocalOrEmbeddedLyrics(track)?.let { return@withContext it }
          }
          return@withContext LyricsState.NotFound(
            trackId = track.id,
            queryTitle = queryTitle,
            queryArtist = queryArtist,
          )
        }

        val entity =
          LyricsCacheEntity(
            trackId = track.id,
            matchedTitle = matched.trackName.ifBlank { queryTitle },
            matchedArtist = matched.artistName.ifBlank { queryArtist },
            syncedLyrics = matched.syncedLyrics?.takeIf { it.isNotBlank() },
            plainLyrics = matched.plainLyrics?.takeIf { it.isNotBlank() },
            isInstrumental = matched.instrumental,
            sourceLabel = "LRCLIB",
            fetchedAt = System.currentTimeMillis(),
          )
        db.lyricsDao().upsertLyrics(entity)
        entity.toLoadedState(track.id, fromCache = false)
      } catch (ce: CancellationException) {
        throw ce
      } catch (io: IOException) {
        if (!isCustomQuery) {
          loadLocalOrEmbeddedLyrics(track)?.let { return@withContext it }
        }
        LyricsState.Error(
          trackId = track.id,
          message = io.localizedMessage ?: "Network error while fetching lyrics",
          queryTitle = queryTitle,
          queryArtist = queryArtist,
        )
      } catch (e: Exception) {
        if (!isCustomQuery) {
          loadLocalOrEmbeddedLyrics(track)?.let { return@withContext it }
        }
        LyricsState.Error(
          trackId = track.id,
          message = e.localizedMessage ?: "Failed to load lyrics",
          queryTitle = queryTitle,
          queryArtist = queryArtist,
        )
      }
    }

  private suspend fun loadLocalOrEmbeddedLyrics(track: TrackItem): LyricsState.Loaded? {
    val sidecar = LrcParser.findSiblingLrcFile(track.uriString)
    if (sidecar != null) {
      val rawSidecar = runCatching { sidecar.readText() }.getOrNull().orEmpty()
      if (rawSidecar.isNotBlank()) {
        val imported =
          importLocalLrcText(
            track = track,
            rawContent = rawSidecar,
            sourceLabel = "Local .lrc",
          )
        if (imported is LyricsState.Loaded) return imported
      }
    }

    val embedded = EmbeddedId3LyricsExtractor.extractFromUri(context, track.uriString) ?: return null
    val entity =
      LyricsCacheEntity(
        trackId = track.id,
        matchedTitle = track.title.ifBlank { track.id },
        matchedArtist = track.artist.ifBlank { "Unknown Artist" },
        syncedLyrics = embedded.syncedLrc?.takeIf { it.isNotBlank() },
        plainLyrics = embedded.plainText?.takeIf { it.isNotBlank() },
        isInstrumental = false,
        sourceLabel = embedded.sourceLabel,
        fetchedAt = System.currentTimeMillis(),
      )
    db.lyricsDao().upsertLyrics(entity)
    return entity.toLoadedState(trackId = track.id, fromCache = false)
  }

  suspend fun importLocalLrcText(
    track: TrackItem,
    rawContent: String,
    sourceLabel: String = "Local .lrc",
  ): LyricsState =
    withContext(Dispatchers.IO) {
      val trimmed = rawContent.trim()
      if (trimmed.isEmpty()) {
        return@withContext LyricsState.Error(
          trackId = track.id,
          message = "Selected LRC file is empty",
          queryTitle = track.title,
          queryArtist = track.artist,
        )
      }
      val (metaTitle, metaArtist) = LrcParser.extractMetadata(trimmed)
      val synced = LrcParser.parseLrc(trimmed)
      val plain = if (synced.isEmpty()) trimmed else null
      val entity =
        LyricsCacheEntity(
          trackId = track.id,
          matchedTitle = metaTitle ?: track.title,
          matchedArtist = metaArtist ?: track.artist,
          syncedLyrics = if (synced.isNotEmpty()) trimmed else null,
          plainLyrics = plain,
          isInstrumental = false,
          sourceLabel = sourceLabel,
          fetchedAt = System.currentTimeMillis(),
        )
      db.lyricsDao().upsertLyrics(entity)
      entity.toLoadedState(trackId = track.id, fromCache = false)
    }

  private fun queryLrcLibGet(
    title: String,
    artist: String,
    album: String?,
    durationMs: Long,
  ): LrcLibTrackDto? {
    if (artist.isBlank() || artist.equals("Unknown Artist", ignoreCase = true)) {
      return null
    }
    val urlBuilder =
      "https://lrclib.net/api/get"
        .toHttpUrl()
        .newBuilder()
        .addQueryParameter("track_name", title)
        .addQueryParameter("artist_name", artist)
    if (!album.isNullOrBlank()) {
      urlBuilder.addQueryParameter("album_name", album)
    }
    if (durationMs > 1000L) {
      urlBuilder.addQueryParameter("duration", (durationMs / 1000L).toString())
    }

    val request =
      Request.Builder()
        .url(urlBuilder.build())
        .header("User-Agent", "CoupangMusicPlayer/1.2.0 (Android Music Player)")
        .build()

    httpClient.newCall(request).execute().use { response ->
      if (response.code == 404) return null
      if (!response.isSuccessful) {
        throw IOException("LRCLIB HTTP ${response.code}")
      }
      val body = response.body?.string().orEmpty()
      if (body.isBlank()) return null
      val dto = json.decodeFromString<LrcLibTrackDto>(body)
      return if (dto.hasUsableContent()) dto else null
    }
  }

  private fun queryLrcLibSearch(title: String, artist: String): LrcLibTrackDto? {
    val urlBuilder =
      "https://lrclib.net/api/search"
        .toHttpUrl()
        .newBuilder()
    if (artist.isNotBlank() && !artist.equals("Unknown Artist", ignoreCase = true)) {
      urlBuilder
        .addQueryParameter("track_name", title)
        .addQueryParameter("artist_name", artist)
    } else {
      urlBuilder.addQueryParameter("q", title)
    }

    val request =
      Request.Builder()
        .url(urlBuilder.build())
        .header("User-Agent", "CoupangMusicPlayer/1.2.0 (Android Music Player)")
        .build()

    httpClient.newCall(request).execute().use { response ->
      if (response.code == 404) return null
      if (!response.isSuccessful) {
        throw IOException("LRCLIB Search HTTP ${response.code}")
      }
      val body = response.body?.string().orEmpty()
      if (body.isBlank()) return null
      val results = json.decodeFromString<List<LrcLibTrackDto>>(body)
      return results.firstOrNull { !it.syncedLyrics.isNullOrBlank() }
        ?: results.firstOrNull { !it.plainLyrics.isNullOrBlank() }
        ?: results.firstOrNull { it.instrumental }
    }
  }

  private fun LrcLibTrackDto.hasUsableContent(): Boolean =
    !syncedLyrics.isNullOrBlank() || !plainLyrics.isNullOrBlank() || instrumental

  private fun LyricsCacheEntity.toLoadedState(
    trackId: String,
    fromCache: Boolean = true,
  ): LyricsState.Loaded {
    val synced = syncedLyrics?.let { LrcParser.parseLrc(it) }.orEmpty()
    val lines =
      if (synced.isNotEmpty()) synced
      else plainLyrics?.let { LrcParser.parsePlain(it) }.orEmpty()
    val source = if (fromCache) "$sourceLabel · Cached" else sourceLabel
    return LyricsState.Loaded(
      trackId = trackId,
      lines = lines,
      isSynced = synced.isNotEmpty(),
      isInstrumental = isInstrumental && lines.isEmpty(),
      sourceLabel = source,
      matchedTitle = matchedTitle,
      matchedArtist = matchedArtist,
    )
  }
}

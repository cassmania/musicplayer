package com.example.data

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.R
import com.example.model.BackupSnapshot
import com.example.model.EqPresetModel
import com.example.model.PlayerSettings
import com.example.model.PlaylistItem
import com.example.model.SkinThemeModel
import com.example.model.SmartPlaylistItem
import com.example.model.SmartPlaylistRuleType
import com.example.model.TrackItem
import com.example.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MusicRepository(
  private val context: Context,
  private val db: MacAmpDatabase,
  private val settingsStore: SettingsStore,
) {
  private val trackDao = db.trackDao()
  private val libraryDao = db.libraryDao()
  private val lyricsDao = db.lyricsDao()
  private val eqPresetDao = db.eqPresetDao()
  private val json = Json {
    ignoreUnknownKeys = true
    prettyPrint = true
  }

  val tracksFlow: Flow<List<TrackItem>> =
    trackDao.observeAllTracks().map { list -> list.map { it.toModel() } }

  val playlistsFlow: Flow<List<PlaylistItem>> =
    combine(libraryDao.observePlaylists(), libraryDao.observePlaylistRefs()) { lists, refs ->
      val orderedLists =
        lists.sortedWith(
          compareBy<PlaylistEntity> {
            when (it.name) {
              SYSTEM_FOLDER_FAVORITES -> 0
              SYSTEM_FOLDER_BELOVED -> 1
              else -> 2
            }
          }.thenByDescending { it.createdAt },
        )
      orderedLists.map { pl ->
        PlaylistItem(
          id = pl.id,
          name = pl.name,
          trackIds =
            refs
              .filter { it.playlistId == pl.id }
              .sortedBy { it.sortOrder }
              .map { it.trackId },
        )
      }
    }

  val smartPlaylistsFlow: Flow<List<SmartPlaylistItem>> =
    combine(libraryDao.observeSmartPlaylists(), trackDao.observeAllTracks()) { rules, _ ->
      withContext(Dispatchers.IO) {
        rules.map { entity ->
          val ruleType =
            runCatching { SmartPlaylistRuleType.valueOf(entity.ruleType) }
              .getOrDefault(SmartPlaylistRuleType.PLAY_FREQUENCY)
          val matchedEntities =
            when (ruleType) {
              SmartPlaylistRuleType.GENRE -> {
                val targetGenre = entity.filterValue?.trim().orEmpty()
                if (targetGenre.isEmpty()) emptyList()
                else trackDao.queryTracksByGenre(targetGenre, entity.maxTracks.coerceAtLeast(1))
              }
              SmartPlaylistRuleType.PLAY_FREQUENCY ->
                trackDao.queryTracksByPlayFrequency(
                  entity.minPlayCount.coerceAtLeast(0),
                  entity.maxTracks.coerceAtLeast(1),
                )
              SmartPlaylistRuleType.ARTIST_POPULARITY ->
                trackDao.queryTracksByArtistPopularity(entity.maxTracks.coerceAtLeast(1))
              SmartPlaylistRuleType.MOST_PLAYED ->
                trackDao.queryMostPlayedTracks(entity.maxTracks.coerceAtLeast(1))
              SmartPlaylistRuleType.RECENTLY_ADDED ->
                trackDao.queryRecentlyAddedTracks(entity.maxTracks.coerceAtLeast(1))
            }
          val tracks = matchedEntities.map { it.toModel() }
          SmartPlaylistItem(
            id = entity.id,
            titleKo = entity.titleKo,
            titleEn = entity.titleEn,
            ruleType = ruleType,
            filterValue = entity.filterValue,
            minPlayCount = entity.minPlayCount,
            maxTracks = entity.maxTracks,
            isSystemPreset = entity.isSystemPreset,
            tracks = tracks,
            subtitleKo =
              SmartPlaylistEngine.formatSubtitle(
                ruleType = ruleType,
                filterValue = entity.filterValue,
                minPlayCount = entity.minPlayCount,
                trackCount = tracks.size,
                isEn = false,
              ),
            subtitleEn =
              SmartPlaylistEngine.formatSubtitle(
                ruleType = ruleType,
                filterValue = entity.filterValue,
                minPlayCount = entity.minPlayCount,
                trackCount = tracks.size,
                isEn = true,
              ),
          )
        }
      }
    }

  val otaThemesFlow: Flow<List<SkinThemeModel>> =
    libraryDao.observeOtaThemes().map { list ->
      list.map {
        SkinThemeModel(
          id = it.id,
          nameKo = it.nameKo,
          nameEn = it.nameEn,
          topGradientHex = it.topGradientHex,
          bottomGradientHex = it.bottomGradientHex,
          swatchStartHex = it.swatchStartHex,
          swatchEndHex = it.swatchEndHex,
          accentHex = it.accentHex,
          isOta = true,
        )
      }
    }

  val otaPresetsFlow: Flow<List<EqPresetModel>> =
    libraryDao.observeOtaPresets().map { list ->
      list.map { entity ->
        val bands = runCatching { json.decodeFromString<List<Float>>(entity.bands10Json) }
          .getOrDefault(List(10) { 0f })
        EqPresetModel(
          id = entity.id,
          nameKo = entity.nameKo,
          nameEn = entity.nameEn,
          bands10 = bands,
          bassBoost = entity.bassBoost,
          virtualizer = entity.virtualizer,
          reverbIndex = entity.reverbIndex,
          isOta = true,
        )
      }
    }

  val userEqPresetsFlow: Flow<List<EqPresetModel>> =
    eqPresetDao.observeUserPresets().map { list ->
      list.map { entity -> entity.toModel() }
    }

  val videosFlow: Flow<List<VideoItem>> =
    libraryDao.observeVideos().map { list ->
      list.map { VideoItem(it.id, it.title, it.uriString, it.addedAt) }
    }

  suspend fun initializeLibraryWithoutDemoTracks() = withContext(Dispatchers.IO) {
    val demoIds = BUILT_IN_DEMO_TRACK_IDS
    trackDao.deleteBuiltInDemoTracks(
      trackIds = demoIds,
      rawUriPattern = "%/raw/sample_%",
    )
    libraryDao.deleteDemoPlaylistRefs(demoIds)
    libraryDao.deleteEmptyStarterPlaylist(DEFAULT_DEMO_PLAYLIST_NAME)
    lyricsDao.deleteLyricsForTracks(demoIds)
    ensureSystemFolders()
    ensureDefaultSmartPlaylists()
  }

  // 사용자가 지운 즐겨찾기/애청곡은 시작할 때 다시 만들지 않는다.
  private val folderPrefs by lazy { context.getSharedPreferences("system_folders", Context.MODE_PRIVATE) }

  private fun removedSystemFolders(): Set<String> = folderPrefs.getStringSet("removed", emptySet()) ?: emptySet()

  private fun setFolderRemoved(name: String, removed: Boolean) {
    val next = removedSystemFolders().toMutableSet()
    if (removed) next.add(name) else next.remove(name)
    folderPrefs.edit().putStringSet("removed", next).apply()
  }

  suspend fun ensureSystemFolders() = withContext(Dispatchers.IO) {
    val baseTime = System.currentTimeMillis()
    val removed = removedSystemFolders()
    SYSTEM_FOLDER_NAMES.forEachIndexed { idx, name ->
      if (name !in removed && libraryDao.getPlaylistByName(name) == null) {
        libraryDao.insertPlaylist(
          PlaylistEntity(
            name = name,
            createdAt = baseTime + idx,
          ),
        )
      }
    }
  }

  companion object {
    const val SYSTEM_FOLDER_FAVORITES = "즐겨찾기"
    const val SYSTEM_FOLDER_BELOVED = "애청곡"
    val SYSTEM_FOLDER_NAMES = listOf(SYSTEM_FOLDER_FAVORITES, SYSTEM_FOLDER_BELOVED)

    fun isSystemFolderName(name: String): Boolean = name.trim() in SYSTEM_FOLDER_NAMES

    private const val DEFAULT_DEMO_PLAYLIST_NAME = "macOS Chill Mix"
    private val BUILT_IN_DEMO_TRACK_IDS =
      listOf(
        "demo_midnight_pulse",
        "demo_crimson_echo",
        "demo_aurora_drift",
        "demo_sequoia_breeze",
        "demo_cupertino_night",
        "demo_velvet_vinyl",
        "demo_neon_dock",
        "demo_glass_horizon",
      )
  }

  private suspend fun ensureDefaultSmartPlaylists() {
    if (libraryDao.countSmartPlaylists() > 0) return
    val defaults =
      listOf(
        SmartPlaylistEntity(
          id = "smart_heavy_rotation",
          titleKo = "헤비 로테이션",
          titleEn = "Heavy Rotation",
          ruleType = SmartPlaylistRuleType.PLAY_FREQUENCY.name,
          filterValue = null,
          minPlayCount = 200,
          maxTracks = 15,
          isSystemPreset = true,
        ),
        SmartPlaylistEntity(
          id = "smart_top_artists",
          titleKo = "인기 아티스트 셀렉션",
          titleEn = "Top Artists Mix",
          ruleType = SmartPlaylistRuleType.ARTIST_POPULARITY.name,
          filterValue = null,
          minPlayCount = 0,
          maxTracks = 15,
          isSystemPreset = true,
        ),
        SmartPlaylistEntity(
          id = "smart_genre_synthwave",
          titleKo = "Synthwave 믹스",
          titleEn = "Synthwave Mix",
          ruleType = SmartPlaylistRuleType.GENRE.name,
          filterValue = "Synthwave",
          minPlayCount = 0,
          maxTracks = 20,
          isSystemPreset = true,
        ),
        SmartPlaylistEntity(
          id = "smart_genre_ambient",
          titleKo = "Ambient 포커스",
          titleEn = "Ambient Focus",
          ruleType = SmartPlaylistRuleType.GENRE.name,
          filterValue = "Ambient",
          minPlayCount = 0,
          maxTracks = 20,
          isSystemPreset = true,
        ),
      )
    libraryDao.insertSmartPlaylistsIgnore(defaults)
  }

  suspend fun createSmartPlaylist(
    title: String,
    ruleType: SmartPlaylistRuleType,
    filterValue: String? = null,
    minPlayCount: Int = 0,
    maxTracks: Int = 25,
  ) = withContext(Dispatchers.IO) {
    val cleanTitle = title.trim()
    val cleanFilter = filterValue?.trim()?.takeIf { it.isNotEmpty() }
    val resolvedTitle =
      cleanTitle.ifEmpty {
        when (ruleType) {
          SmartPlaylistRuleType.GENRE -> "${cleanFilter ?: "Genre"} Smart Mix"
          SmartPlaylistRuleType.ARTIST_POPULARITY -> "Top Artists Mix"
          SmartPlaylistRuleType.PLAY_FREQUENCY ->
            if (minPlayCount > 0) "Played ${minPlayCount}+ Times" else "Most Played Mix"
          SmartPlaylistRuleType.MOST_PLAYED -> "Most Played Mix"
          SmartPlaylistRuleType.RECENTLY_ADDED -> "Recently Added Mix"
        }
      }
    val id = "smart_custom_${System.currentTimeMillis()}"
    libraryDao.upsertSmartPlaylist(
      SmartPlaylistEntity(
        id = id,
        titleKo = resolvedTitle,
        titleEn = resolvedTitle,
        ruleType = ruleType.name,
        filterValue = cleanFilter,
        minPlayCount = minPlayCount.coerceAtLeast(0),
        maxTracks = maxTracks.coerceIn(1, 100),
        isSystemPreset = false,
      ),
    )
  }

  suspend fun autoGenerateSmartPlaylistsFromLibrary(): Int =
    withContext(Dispatchers.IO) {
      val existing = libraryDao.observeSmartPlaylists().first()
      val tracks = trackDao.getAllTracksSnapshot().map { it.toModel() }
      val candidates = mutableListOf<SmartPlaylistEntity>()

      if (existing.none { it.ruleType == SmartPlaylistRuleType.MOST_PLAYED.name }) {
        candidates +=
          SmartPlaylistEntity(
            id = "smart_most_played",
            titleKo = "최다 재생",
            titleEn = "Most Played",
            ruleType = SmartPlaylistRuleType.MOST_PLAYED.name,
            filterValue = null,
            minPlayCount = 1,
            maxTracks = 25,
            isSystemPreset = true,
          )
      }
      if (existing.none { it.ruleType == SmartPlaylistRuleType.RECENTLY_ADDED.name }) {
        candidates +=
          SmartPlaylistEntity(
            id = "smart_recently_added",
            titleKo = "최근 추가",
            titleEn = "Recently Added",
            ruleType = SmartPlaylistRuleType.RECENTLY_ADDED.name,
            filterValue = null,
            minPlayCount = 0,
            maxTracks = 25,
            isSystemPreset = true,
          )
      }
      if (existing.none { it.ruleType == SmartPlaylistRuleType.PLAY_FREQUENCY.name }) {
        candidates +=
          SmartPlaylistEntity(
            id = "smart_heavy_rotation",
            titleKo = "헤비 로테이션",
            titleEn = "Heavy Rotation",
            ruleType = SmartPlaylistRuleType.PLAY_FREQUENCY.name,
            filterValue = null,
            minPlayCount = 1,
            maxTracks = 20,
            isSystemPreset = true,
          )
      }
      if (existing.none { it.ruleType == SmartPlaylistRuleType.ARTIST_POPULARITY.name }) {
        candidates +=
          SmartPlaylistEntity(
            id = "smart_top_artists",
            titleKo = "인기 아티스트 셀렉션",
            titleEn = "Top Artists Mix",
            ruleType = SmartPlaylistRuleType.ARTIST_POPULARITY.name,
            filterValue = null,
            minPlayCount = 0,
            maxTracks = 20,
            isSystemPreset = true,
          )
      }

      val topGenres = SmartPlaylistEngine.discoverTopGenres(tracks, limit = 4)
      topGenres.forEach { genre ->
        val alreadyExists =
          existing.any {
            it.ruleType == SmartPlaylistRuleType.GENRE.name &&
              it.filterValue.equals(genre, ignoreCase = true)
          }
        if (!alreadyExists) {
          val slug = genre.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
          candidates +=
            SmartPlaylistEntity(
              id = "smart_genre_${slug.ifEmpty { genre.hashCode().toString() }}",
              titleKo = "$genre 스마트 믹스",
              titleEn = "$genre Smart Mix",
              ruleType = SmartPlaylistRuleType.GENRE.name,
              filterValue = genre,
              minPlayCount = 0,
              maxTracks = 25,
              isSystemPreset = false,
            )
        }
      }

      if (candidates.isNotEmpty()) {
        libraryDao.insertSmartPlaylistsIgnore(candidates)
      }
      candidates.size
    }

  suspend fun deleteSmartPlaylist(id: String) =
    withContext(Dispatchers.IO) {
      libraryDao.deleteSmartPlaylist(id)
    }

  suspend fun saveGeneratedAlbumArt(trackId: String, bitmap: Bitmap): String =
    withContext(Dispatchers.IO) {
      val coversDir = File(context.filesDir, "ai_covers").apply { if (!exists()) mkdirs() }
      val safeId = trackId.replace(Regex("[^A-Za-z0-9_-]"), "_")
      coversDir.listFiles { file -> file.name.startsWith("${safeId}_") }?.forEach { it.delete() }
      val outFile = File(coversDir, "${safeId}_${System.currentTimeMillis()}.png")
      FileOutputStream(outFile).use { stream ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
      }
      val uriString = Uri.fromFile(outFile).toString()
      trackDao.updateTrackArtwork(trackId = trackId, artworkUri = uriString, isAiGenerated = true)
      uriString
    }

  suspend fun clearGeneratedAlbumArt(trackId: String) =
    withContext(Dispatchers.IO) {
      val coversDir = File(context.filesDir, "ai_covers")
      if (coversDir.exists()) {
        val safeId = trackId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        coversDir.listFiles { file -> file.name.startsWith("${safeId}_") }?.forEach { it.delete() }
      }
      val track = trackDao.getAllTracksSnapshot().firstOrNull { it.id == trackId }
      trackDao.updateTrackArtwork(
        trackId = trackId,
        artworkUri = track?.let { originalArtworkUri(it.id, Uri.parse(it.uriString)) },
        isAiGenerated = false,
      )
    }

  /** 원본 앨범 커버: files/track-artwork/<hash>.jpg, 없으면 음악 파일에 박힌 그림을 꺼내 저장한다. */
  private fun originalArtworkUri(trackId: String, audioUri: Uri, extracted: ByteArray? = null): String? {
    val dir = File(context.filesDir, "track-artwork").apply { if (!exists()) mkdirs() }
    val key = trackId.removePrefix("uri_")
    val jpg = File(dir, "$key.jpg")
    if (jpg.length() > 0L) return Uri.fromFile(jpg).toString()
    val none = File(dir, "$key.none")
    if (extracted == null && none.exists()) return null
    val bytes =
      extracted ?: run {
        val r = MediaMetadataRetriever()
        try {
          r.setDataSource(context, audioUri)
          r.embeddedPicture
        } catch (_: Throwable) {
          null
        } finally {
          runCatching { r.release() }
        }
      }
    if (bytes == null || bytes.isEmpty()) {
      runCatching { none.createNewFile() }
      return null
    }
    jpg.writeBytes(bytes)
    return Uri.fromFile(jpg).toString()
  }

  /** 커버가 비었거나 AI 샘플인 곡을 원본 커버로 되돌린다. 바뀐 곡 수를 돌려준다. */
  suspend fun restoreOriginalArtwork(): Int =
    withContext(Dispatchers.IO) {
      var restored = 0
      trackDao.getAllTracksSnapshot()
        .filter { it.artworkUri.isNullOrBlank() || it.isAiGeneratedArt }
        .forEach { t ->
          if (!t.uriString.startsWith("content://") && !t.uriString.startsWith("file://")) return@forEach
          val original = originalArtworkUri(t.id, Uri.parse(t.uriString))
          if (original != null || t.isAiGeneratedArt) {
            trackDao.updateTrackArtwork(t.id, original, isAiGenerated = false)
            restored++
          }
        }
      File(context.filesDir, "ai_covers").deleteRecursively()
      restored
    }

  suspend fun updateTrackTags(
    trackId: String,
    title: String,
    artist: String,
    album: String,
    genre: String,
  ) =
    withContext(Dispatchers.IO) {
      trackDao.updateTrackMetadata(
        trackId = trackId,
        title = title.trim().ifBlank { "Unknown Track" },
        artist = artist.trim().ifBlank { "Unknown Artist" },
        album = album.trim().ifBlank { "Unknown Album" },
        genre = genre.trim().ifBlank { "Unknown" },
      )
    }

  suspend fun toggleFavorite(trackId: String) = withContext(Dispatchers.IO) {
    val snapshot = trackDao.getAllTracksSnapshot().firstOrNull { it.id == trackId } ?: return@withContext
    val nextFav = !snapshot.isFavorite
    trackDao.setFavorite(trackId, nextFav)
    val favPlaylist = libraryDao.getPlaylistByName(SYSTEM_FOLDER_FAVORITES) ?: return@withContext
    if (nextFav) {
      val existingRefs = libraryDao.getPlaylistRefsSnapshot(favPlaylist.id)
      if (existingRefs.none { it.trackId == trackId }) {
        // 즐겨찾기도 새 곡은 맨 위에
        val nextSortOrder = (existingRefs.minOfOrNull { it.sortOrder } ?: 0) - 1
        libraryDao.insertPlaylistTrack(PlaylistTrackCrossRef(favPlaylist.id, trackId, nextSortOrder))
      }
    } else {
      libraryDao.removeTrackFromPlaylist(favPlaylist.id, trackId)
    }
  }

  suspend fun recordTrackPlayed(trackId: String) {
    trackDao.recordPlay(trackId, System.currentTimeMillis())
  }

  suspend fun createPlaylist(name: String, initialTrackIds: List<String> = emptyList()) =
    withContext(Dispatchers.IO) {
      val clean = name.trim()
      if (clean.isEmpty()) return@withContext
      val existing = libraryDao.getPlaylistByName(clean)
      val id = existing?.id ?: libraryDao.insertPlaylist(PlaylistEntity(name = clean))
      if (isSystemFolderName(clean)) setFolderRemoved(clean, false)
      if (initialTrackIds.isNotEmpty()) {
        addTracksToPlaylist(id, initialTrackIds)
      }
    }

  /** 재생목록을 주어진 곡·순서와 똑같이 만든다(없으면 새로 만든다). 목록에서만 빠지고 곡 파일은 그대로. */
  suspend fun setPlaylistExactly(name: String, orderedTrackIds: List<String>) =
    withContext(Dispatchers.IO) {
      val clean = name.trim()
      if (clean.isEmpty()) return@withContext
      val existing = libraryDao.getPlaylistByName(clean)
      val id = existing?.id ?: libraryDao.insertPlaylist(PlaylistEntity(name = clean))
      if (isSystemFolderName(clean)) setFolderRemoved(clean, false)
      val refs = orderedTrackIds.distinct().mapIndexed { index, trackId -> PlaylistTrackCrossRef(playlistId = id, trackId = trackId, sortOrder = index) }
      libraryDao.replacePlaylistTracks(id, refs)
    }

  suspend fun addTrackToPlaylist(playlistId: Long, trackId: String) {
    addTracksToPlaylist(playlistId, listOf(trackId))
  }

  suspend fun addTracksToPlaylist(playlistId: Long, trackIds: List<String>): Int =
    withContext(Dispatchers.IO) {
      if (trackIds.isEmpty()) return@withContext 0
      val playlist = libraryDao.getPlaylistById(playlistId) ?: return@withContext 0
      val existingRefs = libraryDao.getPlaylistRefsSnapshot(playlistId)
      val existingIds = existingRefs.mapTo(mutableSetOf()) { it.trackId }
      val dupe = DuplicateGuard(trackDao.getAllTracksSnapshot())
      existingIds.forEach(dupe::seen)
      val toAddIds = trackIds.distinct().filter { it !in existingIds && dupe.accept(it) }
      // 이미 들어 있는 곡을 다시 넣으면 맨 위로 올린다(전엔 아무 변화가 없어 '추가가 안 된다'로 보였음)
      val toTop = trackIds.distinct().filter { it in existingIds || it in toAddIds }
      // 새로 넣는 곡은 맨 위에(넣은 순서 그대로) 온다: 지금 가장 작은 순번보다 앞 번호를 준다
      var nextSortOrder = (existingRefs.minOfOrNull { it.sortOrder } ?: 0) - toTop.size
      if (toTop.isNotEmpty()) {
        val refs =
          toTop.map { trackId ->
            PlaylistTrackCrossRef(
              playlistId = playlistId,
              trackId = trackId,
              sortOrder = nextSortOrder++,
            )
          }
        libraryDao.insertPlaylistTracks(refs)
      }
      if (playlist.name == SYSTEM_FOLDER_FAVORITES && trackIds.isNotEmpty()) {
        trackDao.setTracksFavorite(trackIds.distinct(), true)
      }
      toAddIds.size
    }

  suspend fun removeTracksFromPlaylist(playlistId: Long, trackIds: List<String>) =
    withContext(Dispatchers.IO) {
      val cleanIds = trackIds.distinct()
      if (cleanIds.isEmpty()) return@withContext
      val playlist = libraryDao.getPlaylistById(playlistId)
      libraryDao.removeTracksFromPlaylist(playlistId, cleanIds)
      val remaining = libraryDao.getPlaylistRefsSnapshot(playlistId)
      val reindexed =
        remaining.mapIndexed { idx, ref ->
          ref.copy(sortOrder = idx)
        }
      libraryDao.replacePlaylistTracks(playlistId, reindexed)
      if (playlist?.name == SYSTEM_FOLDER_FAVORITES) {
        trackDao.setTracksFavorite(cleanIds, false)
      }
    }

  /** 재생목록에 지금 저장된 곡 id(순서대로). */
  suspend fun playlistTrackIdsSnapshot(playlistId: Long): List<String> =
    withContext(Dispatchers.IO) {
      libraryDao.getPlaylistRefsSnapshot(playlistId).sortedBy { it.sortOrder }.map { it.trackId }
    }

  suspend fun reorderPlaylistTracks(playlistId: Long, orderedTrackIds: List<String>) =
    withContext(Dispatchers.IO) {
      val cleanIds = orderedTrackIds.distinct()
      // 순서를 정한 뒤에 들어온 곡(순서 목록에 없는 곡)은 지우지 않고 맨 위에 남긴다
      val missing = libraryDao.getPlaylistRefsSnapshot(playlistId).sortedBy { it.sortOrder }.map { it.trackId }.filter { it !in cleanIds }
      val refs =
        (missing + cleanIds).mapIndexed { index, trackId ->
          PlaylistTrackCrossRef(
            playlistId = playlistId,
            trackId = trackId,
            sortOrder = index,
          )
        }
      libraryDao.replacePlaylistTracks(playlistId, refs)
    }

  suspend fun deleteLibraryTracks(trackIds: List<String>) =
    withContext(Dispatchers.IO) {
      val cleanIds = trackIds.distinct()
      if (cleanIds.isEmpty()) return@withContext
      libraryDao.removeTracksFromAllPlaylists(cleanIds)
      lyricsDao.deleteLyricsForTracks(cleanIds)
      trackDao.deleteTracksByIds(cleanIds)
    }

  suspend fun deletePlaylist(playlistId: Long) =
    withContext(Dispatchers.IO) {
      val playlist = libraryDao.getPlaylistById(playlistId) ?: return@withContext
      if (isSystemFolderName(playlist.name)) setFolderRemoved(playlist.name, true)
      libraryDao.clearPlaylistTracks(playlistId)
      libraryDao.deletePlaylist(playlistId)
    }

  suspend fun importAudioUris(uris: List<Uri>, folderLabel: String = "Picked Files"): Int =
    withContext(Dispatchers.IO) {
      val entities = extractEntitiesFromUris(uris, folderLabel)
      if (entities.isNotEmpty()) {
        trackDao.insertTracksIgnore(entities)
      }
      entities.size
    }

  suspend fun importAudioUrisToPlaylist(uris: List<Uri>, playlistId: Long): Int =
    withContext(Dispatchers.IO) {
      if (uris.isEmpty()) return@withContext 0
      val playlist = libraryDao.getPlaylistById(playlistId)
      val folderLabel = playlist?.name ?: "Picked Files"
      val entities = extractEntitiesFromUris(uris, folderLabel)
      if (entities.isEmpty()) return@withContext 0
      val markedEntities =
        if (playlist?.name == SYSTEM_FOLDER_FAVORITES) {
          entities.map { it.copy(isFavorite = true) }
        } else {
          entities
        }
      trackDao.insertTracksIgnore(markedEntities)
      addTracksToPlaylist(playlistId, markedEntities.map { it.id })
    }

  private fun extractEntitiesFromUris(uris: List<Uri>, folderLabel: String): List<TrackEntity> {
    val entities = mutableListOf<TrackEntity>()
    val trees = heldTreeUris()
    uris.forEach { picked ->
      // 이미 허용된 폴더 안의 파일이면 폴더 기준 주소를 쓴다. 파일마다 권한을 잡으면 앱당 512개 한도를
      // 넘어 오래된 폴더 권한이 지워지고, 그 폴더의 곡이 모두 재생되지 않는다.
      val uri =
        toTreeUri(picked, trees) ?: picked.also {
          runCatching {
            context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
          }
        }
      extractAudioMetadata(uri, folderLabel)?.let { entities.add(it) }
    }
    return entities
  }

  private fun heldTreeUris(): List<Uri> =
    context.contentResolver.persistedUriPermissions
      .filter { it.isReadPermission && DocumentsContract.isTreeUri(it.uri) }
      .map { it.uri }

  private fun toTreeUri(uri: Uri, trees: List<Uri>): Uri? {
    if (uri.scheme != "content" || DocumentsContract.isTreeUri(uri)) return null
    val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null
    val tree =
      trees.firstOrNull { t ->
        val root = DocumentsContract.getTreeDocumentId(t)
        t.authority == uri.authority && (docId == root || docId.startsWith("$root/"))
      } ?: return null
    return DocumentsContract.buildDocumentUriUsingTree(tree, docId)
  }

  /**
   * 저장소 권한 정리: 허용된 폴더 안의 낱개 파일 주소를 폴더 기준으로 바꾸고 낱개 권한을 돌려준다.
   * 권한이 없어 재생할 수 없는 폴더가 있으면 그 폴더 주소를 돌려준다(다시 허용받을 곳).
   */
  suspend fun repairStorageAccess(): Uri? =
    withContext(Dispatchers.IO) {
      val resolver = context.contentResolver
      val trees = heldTreeUris()
      val heldStrings = resolver.persistedUriPermissions.mapTo(mutableSetOf()) { it.uri.toString() }
      val tracks = trackDao.getAllTracksSnapshot()
      tracks.forEach { t ->
        val u = Uri.parse(t.uriString)
        val converted = toTreeUri(u, trees) ?: return@forEach
        trackDao.updateTrackUri(t.id, converted.toString())
        if (t.uriString in heldStrings) {
          runCatching { resolver.releasePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
      }
      val treeStrings = trees.mapTo(mutableSetOf()) { it.toString() }
      tracks.asSequence()
        .map { Uri.parse(it.uriString) }
        .filter { it.scheme == "content" && DocumentsContract.isTreeUri(it) }
        .mapNotNull { u ->
          runCatching { DocumentsContract.buildTreeDocumentUri(u.authority, DocumentsContract.getTreeDocumentId(u)) }
            .getOrNull()
        }
        .filter { it.toString() !in treeStrings }
        .groupingBy { it }
        .eachCount()
        .maxByOrNull { it.value } // 곡이 가장 많은 폴더부터 다시 허용받는다
        ?.key
    }

  /**
   * 보관함의 중복 곡 정리: 같은 파일이거나 제목·가수가 같고 길이 차가 3초 미만이면 하나만 남긴다.
   * 남길 곡은 즐겨찾기 → 재생 횟수 → 먼저 들어온 순. 재생목록·즐겨찾기는 남긴 곡으로 옮긴다.
   * 음악 파일은 지우지 않는다(앱 보관함에서만 뺀다). 뺀 곡 수를 돌려준다.
   */
  suspend fun removeDuplicateTracks(): Int =
    withContext(Dispatchers.IO) {
      val all =
        trackDao.getAllTracksSnapshot()
          .sortedWith(compareByDescending<TrackEntity> { it.isFavorite }.thenByDescending { it.playCount }.thenBy { it.dateAdded })
      val byDoc = mutableMapOf<String, String>()
      val bySong = mutableMapOf<String, MutableList<Pair<Long, String>>>()
      val keeperOf = mutableMapOf<String, String>() // 뺄 곡 → 남길 곡
      all.forEach { t ->
        val doc = runCatching { DocumentsContract.getDocumentId(Uri.parse(t.uriString)) }.getOrNull() ?: t.uriString
        val song = t.title.trim().lowercase() + "|" + t.artist.trim().lowercase()
        val keeper =
          byDoc[doc] ?: bySong[song]?.firstOrNull { kotlin.math.abs(it.first - t.durationMs) < 3_000L }?.second
        if (keeper != null) {
          keeperOf[t.id] = keeper
        } else {
          byDoc[doc] = t.id
          bySong.getOrPut(song) { mutableListOf() }.add(t.durationMs to t.id)
        }
      }
      if (keeperOf.isEmpty()) return@withContext 0
      val favDupes = all.filter { it.isFavorite && it.id in keeperOf }.map { keeperOf.getValue(it.id) }
      if (favDupes.isNotEmpty()) trackDao.setTracksFavorite(favDupes.distinct(), true)
      libraryDao.getPlaylistIds().forEach { pid ->
        val refs = libraryDao.getPlaylistRefsSnapshot(pid).sortedBy { it.sortOrder }
        if (refs.none { it.trackId in keeperOf }) return@forEach
        val ids = refs.map { keeperOf[it.trackId] ?: it.trackId }.distinct()
        libraryDao.replacePlaylistTracks(
          pid,
          ids.mapIndexed { i, id -> PlaylistTrackCrossRef(playlistId = pid, trackId = id, sortOrder = i) },
        )
      }
      trackDao.deleteTracksByIds(keeperOf.keys.toList())
      keeperOf.size
    }

  /** 플레이리스트마다 먼저 들어간 곡만 남기고 중복 곡을 뺀다. 뺀 곡 수를 돌려준다. */
  suspend fun removeDuplicatePlaylistTracks(): Int =
    withContext(Dispatchers.IO) {
      val all = trackDao.getAllTracksSnapshot()
      var removed = 0
      libraryDao.getPlaylistIds().forEach { pid ->
        val guard = DuplicateGuard(all)
        val dupes =
          libraryDao.getPlaylistRefsSnapshot(pid)
            .sortedBy { it.sortOrder }
            .map { it.trackId }
            .filterNot(guard::accept)
        if (dupes.isNotEmpty()) {
          removeTracksFromPlaylist(pid, dupes)
          removed += dupes.size
        }
      }
      removed
    }

  /** 폴더 권한을 읽기+쓰기로 잡는다(저장공간에서 파일 지우기에 쓰기 권한이 필요). 쓰기를 못 받은 폴더면 읽기만. */
  private fun takeTreeGrant(treeUri: Uri) {
    val rw = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    runCatching { context.contentResolver.takePersistableUriPermission(treeUri, rw) }
      .onFailure { runCatching { context.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
  }

  /** 저장공간에서 지운 결과: 바로 지운 곡, 사용자 확인 창이 필요한 곡(MediaStore 주소), 못 지운 곡 수 */
  data class FileDeleteResult(val deleted: List<String>, val needConfirm: List<Pair<String, Uri>>, val failed: Int)

  /** 음악 파일을 저장공간에서 지운다. 지운 곡은 보관함·모든 재생목록에서도 뺀다. */
  suspend fun deleteTrackFiles(trackIds: List<String>): FileDeleteResult =
    withContext(Dispatchers.IO) {
      val all = trackDao.getAllTracksSnapshot().associateBy { it.id }
      val deleted = mutableListOf<String>()
      val confirm = mutableListOf<Pair<String, Uri>>()
      var failed = 0
      for (id in trackIds.distinct()) {
        val t = all[id] ?: continue
        val uri = Uri.parse(t.uriString)
        val ok =
          runCatching {
            when {
              uri.scheme == null || uri.scheme == "file" ->
                java.io.File(uri.path ?: t.uriString).let { !it.exists() || it.delete() }
              DocumentsContract.isDocumentUri(context, uri) ->
                DocumentsContract.deleteDocument(context.contentResolver, uri)
              else -> context.contentResolver.delete(uri, null, null) > 0
            }
          }.getOrElse { it is java.io.FileNotFoundException || isGone(uri) }   // 이미 없는 파일은 지운 것으로 본다(보관함에서 빠지게)
        if (ok) {
          deleted += id
          continue
        }
        // 폴더 쓰기 권한이 없으면 같은 파일을 MediaStore 에서 찾아 시스템 확인 창으로 지운다
        val media = if (uri.authority == MediaStore.AUTHORITY) uri else findMediaStoreUri(uri)
        if (media != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) confirm += id to media else failed++
      }
      if (deleted.isNotEmpty()) deleteLibraryTracks(deleted)
      FileDeleteResult(deleted, confirm, failed)
    }

  /** 파일이 저장공간에서 이미 사라졌는지(다른 앱·PC에서 지움). 권한 문제로 못 읽는 것과 구분한다. */
  private fun isGone(uri: Uri): Boolean =
    runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { !it.moveToFirst() } ?: true
    }.getOrElse { it is java.io.FileNotFoundException || it is IllegalArgumentException }

  private fun findMediaStoreUri(doc: Uri): Uri? =
    runCatching {
      val name =
        context.contentResolver.query(doc, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
          if (it.moveToFirst()) it.getString(0) else null
        } ?: return null
      for (base in listOf(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)) {
        context.contentResolver.query(base, arrayOf(MediaStore.MediaColumns._ID), "${MediaStore.MediaColumns.DISPLAY_NAME}=?", arrayOf(name), null)?.use { c ->
          if (c.moveToFirst()) return ContentUris.withAppendedId(base, c.getLong(0))
        }
      }
      null
    }.getOrNull()

  suspend fun scanVaultTree(treeUri: Uri): Int =
    withContext(Dispatchers.IO) {
      takeTreeGrant(treeUri)
      val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
      val folderName = rootDocId.substringAfterLast('/').substringAfterLast(':').ifBlank { "음악" }
      val found = mutableListOf<TrackEntity>()
      scanDocumentTreeRecursive(treeUri, rootDocId, folderName, found, depth = 0)
      if (found.isNotEmpty()) {
        trackDao.insertTracksIgnore(found)
      }
      found.size
    }

  /** 고른 폴더(하위 폴더 포함)의 음악을 보관함과 플레이리스트에 함께 넣는다. */
  suspend fun importTreeToPlaylist(treeUri: Uri, playlistId: Long): Int =
    withContext(Dispatchers.IO) {
      takeTreeGrant(treeUri)
      val playlist = libraryDao.getPlaylistById(playlistId) ?: return@withContext 0
      val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
      val folderName = rootDocId.substringAfterLast('/').substringAfterLast(':').ifBlank { playlist.name }
      val found = mutableListOf<TrackEntity>()
      scanDocumentTreeRecursive(treeUri, rootDocId, folderName, found, depth = 0)
      if (found.isEmpty()) return@withContext 0
      val ids = found.map { it.id }
      trackDao.insertTracksIgnore(found)
      addTracksToPlaylist(playlistId, ids)
    }

  private fun scanDocumentTreeRecursive(
    treeUri: Uri,
    parentDocId: String,
    folderName: String,
    out: MutableList<TrackEntity>,
    depth: Int,
  ) {
    if (depth > 4) return
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
    val projection =
      arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
      )
    context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
      val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
      val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
      val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
      while (cursor.moveToNext()) {
        val docId = cursor.getString(idCol)
        val name = cursor.getString(nameCol) ?: continue
        val mime = cursor.getString(mimeCol) ?: ""
        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
          scanDocumentTreeRecursive(treeUri, docId, name, out, depth + 1)
        } else if (
          mime.startsWith("audio/") ||
            AUDIO_EXTENSIONS.any { name.endsWith(it, ignoreCase = true) }
        ) {
          val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
          extractAudioMetadata(docUri, folderName, name)?.let { out.add(it) }
        }
      }
    }
  }

  suspend fun scanMediaStoreAudio(): Int =
    withContext(Dispatchers.IO) {
      val imported = mutableListOf<TrackEntity>()
      val projection =
        buildList {
          add(MediaStore.Audio.Media._ID)
          add(MediaStore.Audio.Media.TITLE)
          add(MediaStore.Audio.Media.ARTIST)
          add(MediaStore.Audio.Media.ALBUM)
          add(MediaStore.Audio.Media.DURATION)
          add(MediaStore.Audio.Media.ALBUM_ID)
          add(MediaStore.Audio.Media.RELATIVE_PATH)
          add(MediaStore.Audio.Media.DATE_ADDED)
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            add(MediaStore.Audio.Media.GENRE)
          }
        }.toTypedArray()
      val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
      context.contentResolver.query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        projection,
        selection,
        null,
        "${MediaStore.Audio.Media.TITLE} ASC",
      )?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
        val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
        val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
        val pathCol = cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
        val dateAddedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
        val genreCol =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
          } else {
            -1
          }
        val nowMs = System.currentTimeMillis()

        while (cursor.moveToNext()) {
          val mediaId = cursor.getLong(idCol)
          val contentUri =
            ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, mediaId)
          val albumId = cursor.getLong(albumIdCol)
          val artUri =
            ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)
          val relPath = if (pathCol >= 0) cursor.getString(pathCol) ?: "Music" else "Music"
          val folder = relPath.trimEnd('/').substringAfterLast('/').ifBlank { "Music" }
          val dateAddedSec = if (dateAddedCol >= 0) cursor.getLong(dateAddedCol) else 0L
          val dateAddedMs = if (dateAddedSec > 0L) dateAddedSec * 1000L else nowMs
          val genre =
            if (genreCol >= 0) {
              cursor.getString(genreCol)?.trim()?.takeIf { it.isNotBlank() && it != "<unknown>" }
                ?: "Unknown"
            } else {
              "Unknown"
            }
          val idx = imported.size % 3
          val fallback =
            when (idx) {
              0 -> R.drawable.img_album_midnight
              1 -> R.drawable.img_album_crimson
              else -> R.drawable.img_album_aurora
            }
          imported.add(
            TrackEntity(
              id = "ms_$mediaId",
              title = cursor.getString(titleCol) ?: "Unknown Track",
              artist = cursor.getString(artistCol)?.takeIf { it != "<unknown>" } ?: "Unknown Artist",
              album = cursor.getString(albumCol) ?: "Unknown Album",
              folderName = folder,
              genre = genre,
              uriString = contentUri.toString(),
              durationMs = cursor.getLong(durCol).coerceAtLeast(1000L),
              dateAdded = dateAddedMs,
              fallbackArtRes = fallback,
              artworkUri = artUri.toString(),
            ),
          )
        }
      }
      if (imported.isNotEmpty()) {
        trackDao.insertTracksIgnore(imported)
      }
      imported.size
    }

  suspend fun addVideoUri(uri: Uri) =
    withContext(Dispatchers.IO) {
      val name = queryDisplayName(uri) ?: "Music Video"
      libraryDao.upsertVideos(
        listOf(
          VideoEntity(
            id = "vid_${uri.toString().hashCode()}",
            title = name.substringBeforeLast('.'),
            uriString = uri.toString(),
          ),
        ),
      )
    }

  suspend fun saveUserEqPreset(
    name: String,
    bands10: List<Float>,
    bassBoost: Int,
    virtualizer: Int,
    reverbIndex: Int,
    is10BandMode: Boolean,
    existingId: String? = null,
  ): EqPresetModel =
    withContext(Dispatchers.IO) {
      val cleanName = name.trim().ifBlank { "Custom EQ" }.take(40)
      val sanitizedBands = List(10) { idx -> bands10.getOrElse(idx) { 0f }.coerceIn(-15f, 15f) }
      val id =
        existingId?.takeIf { it.isNotBlank() }
          ?: "user_eq_${java.util.UUID.randomUUID().toString().replace("-", "").take(12)}"
      val now = System.currentTimeMillis()
      val entity =
        UserEqPresetEntity(
          id = id,
          name = cleanName,
          bands10Json = json.encodeToString(sanitizedBands),
          bassBoost = bassBoost.coerceIn(0, 1000),
          virtualizer = virtualizer.coerceIn(0, 1000),
          reverbIndex = reverbIndex.coerceIn(0, 6),
          is10BandMode = is10BandMode,
          updatedAt = now,
        )
      eqPresetDao.upsertUserPreset(entity)
      entity.toModel()
    }

  suspend fun renameUserEqPreset(presetId: String, newName: String): Boolean =
    withContext(Dispatchers.IO) {
      val cleanName = newName.trim().take(40)
      if (cleanName.isBlank()) return@withContext false
      val existing = eqPresetDao.getUserPresetById(presetId) ?: return@withContext false
      eqPresetDao.renameUserPreset(
        id = existing.id,
        name = cleanName,
        updatedAt = System.currentTimeMillis(),
      )
      true
    }

  suspend fun deleteUserEqPreset(presetId: String) =
    withContext(Dispatchers.IO) {
      eqPresetDao.deleteUserPreset(presetId)
    }

  /** 백업 내용 만들기: 설정·즐겨찾기·재생 횟수·재생목록(순서 그대로)·직접 만든 테마. */
  private suspend fun buildBackup(settings: PlayerSettings): Pair<String, String> {
    val tracks = trackDao.getAllTracksSnapshot()
    val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
    val playlists =
      libraryDao.getPlaylistIds().mapNotNull { pid ->
        val p = libraryDao.getPlaylistById(pid) ?: return@mapNotNull null
        p.name to libraryDao.getPlaylistRefsSnapshot(pid).sortedBy { it.sortOrder }.map { it.trackId }
      }
    val customThemes = libraryDao.observeOtaThemes().first().filter { it.id.startsWith(CUSTOM_THEME_PREFIX) }.map { it.toSkin() }
    val snapshot =
      BackupSnapshot(
        exportedAt = now,
        appVersion = "1.3.0",
        activeSkinId = settings.activeSkinId,
        activeEqPresetId = settings.activeEqPresetId,
        eqEnabled = settings.eqEnabled,
        is10BandMode = settings.is10BandMode,
        customBands10 = settings.customBands10,
        reverbIndex = settings.reverbIndex,
        bassBoost = settings.bassBoost,
        virtualizer = settings.virtualizer,
        favoriteTrackIds = tracks.filter { it.isFavorite }.map { it.id },
        playCounts = tracks.filter { it.playCount > 0 }.associate { it.id to it.playCount },
        playlists = playlists.toMap(),
        customThemes = customThemes,
        playlistOrder = playlists.map { it.first },
      )
    return now to json.encodeToString(snapshot)
  }

  /** 이메일·PC로 보낼 백업 파일을 앱 캐시에 만든다(공유 후 다음 백업 때 덮어씀). */
  suspend fun writeBackupForShare(settings: PlayerSettings): File =
    withContext(Dispatchers.IO) {
      val (now, text) = buildBackup(settings)
      val dir = File(context.cacheDir, "backup").apply { mkdirs() }
      dir.listFiles()?.forEach { it.delete() }
      val stamp = now.replace(":", "").replace(" ", "_")
      val file = File(dir, "hera_music_backup_$stamp.json")
      file.writeText(text, Charsets.UTF_8)
      settingsStore.setLastBackupTimestamp(now)
      file
    }

  // 내 사진 테마의 사진 경로: DB 칸을 늘리지 않으려고 테마 id 별로 따로 적어 둔다
  private val themePhotos by lazy { context.getSharedPreferences("theme_photos", Context.MODE_PRIVATE) }

  // 사진 경로는 앱 전용 theme-photos 폴더 안일 때만 믿는다(백업 파일로 다른 파일을 지우게 하는 것 방지)
  private fun themePhotoOrNull(path: String?): String? =
    path?.takeIf {
      runCatching {
        java.io.File(it).canonicalFile.startsWith(java.io.File(context.filesDir, "theme-photos").canonicalFile)
      }.getOrDefault(false)
    }

  private fun OtaThemeEntity.toSkin() =
    SkinThemeModel(
      id, nameKo, nameEn, topGradientHex, bottomGradientHex, swatchStartHex, swatchEndHex, accentHex, isOta = true,
      photoPath = themePhotoOrNull(themePhotos.getString(id, null))?.takeIf { java.io.File(it).exists() },
    )

  suspend fun saveCustomTheme(skin: SkinThemeModel) =
    withContext(Dispatchers.IO) {
      val photo = themePhotoOrNull(skin.photoPath)
      val old = themePhotoOrNull(themePhotos.getString(skin.id, null))
      if (old != null && old != photo) java.io.File(old).delete()
      themePhotos.edit().apply { if (photo != null) putString(skin.id, photo) else remove(skin.id) }.commit()
      libraryDao.upsertOtaThemes(
        listOf(
          OtaThemeEntity(
            id = skin.id,
            nameKo = skin.nameKo,
            nameEn = skin.nameEn,
            topGradientHex = skin.topGradientHex,
            bottomGradientHex = skin.bottomGradientHex,
            swatchStartHex = skin.swatchStartHex,
            swatchEndHex = skin.swatchEndHex,
            accentHex = skin.accentHex,
          ),
        ),
      )
    }

  /** 결과: 0=그대로, 1=고침, 2=못 찾음(제목만 정리), 3=실패 */
  suspend fun autoTagTrack(trackId: String, replaceCover: Boolean): Int =
    withContext(Dispatchers.IO) {
      val t = trackDao.getAllTracksSnapshot().firstOrNull { it.id == trackId } ?: return@withContext 3
      val (guessArtist, title) = AutoTag.cleanTitle(t.title)
      val known = t.artist.takeIf { it.isNotBlank() && !TrackMetadataInspectorShim.isPlaceholder(it) }
      val artist = known ?: guessArtist
      // 이미 깔끔한 곡(정리할 제목 없음·가수·앨범·장르·커버 다 있음)은 검색하지 않는다
      val clean = title == t.title && known != null && t.album.isNotBlank() && t.genre.isNotBlank() &&
        !t.artworkUri.isNullOrBlank() && !t.isAiGeneratedArt
      if (clean && !replaceCover) return@withContext 0
      val found =
        try {
          AutoTag.lookup(title, artist)
        } catch (e: AutoTag.RateLimited) {
          kotlinx.coroutines.delay(60_000)
          runCatching { AutoTag.lookup(title, artist) }.getOrNull()
        } catch (e: Exception) {
          return@withContext 3
        }
      val newTitle = found?.title ?: title
      val newArtist = found?.artist ?: (artist ?: t.artist)
      val newAlbum = found?.album?.takeIf { it.isNotBlank() } ?: t.album
      val newGenre = found?.genre?.takeIf { it.isNotBlank() } ?: t.genre
      var changed = false
      if (newTitle != t.title || newArtist != t.artist || newAlbum != t.album || newGenre != t.genre) {
        trackDao.updateTrackMetadata(t.id, newTitle, newArtist, newAlbum, newGenre)
        changed = true
      }
      if (found != null && (replaceCover || t.artworkUri.isNullOrBlank() || t.isAiGeneratedArt)) {
        AutoTag.download(found.artworkUrl)?.let { bytes ->
          val dir = File(context.filesDir, "track-artwork").apply { mkdirs() }
          val f = File(dir, t.id.removePrefix("uri_") + ".jpg")
          f.writeBytes(bytes)
          // 같은 경로라 화면이 새 그림을 다시 읽게 주소 끝에 버전 표시
          trackDao.updateTrackArtwork(t.id, Uri.fromFile(f).toString() + "?v=" + System.currentTimeMillis(), isAiGenerated = false)
          changed = true
        }
      }
      when {
        found == null && changed -> 2
        found == null -> 2
        changed -> 1
        else -> 0
      }
    }

  suspend fun deleteCustomTheme(id: String) =
    withContext(Dispatchers.IO) {
      themePhotoOrNull(themePhotos.getString(id, null))?.let { java.io.File(it).delete() }
      themePhotos.edit().remove(id).commit()
      libraryDao.deleteOtaTheme(id)
    }

  suspend fun exportBackupToUri(uri: Uri, settings: PlayerSettings): String =
    withContext(Dispatchers.IO) {
      val (now, text) = buildBackup(settings)
      context.contentResolver.openOutputStream(uri)?.use { stream ->
        stream.write(text.toByteArray(Charsets.UTF_8))
      }
      settingsStore.setLastBackupTimestamp(now)
      now
    }

  suspend fun importBackupFromUri(uri: Uri): Boolean =
    withContext(Dispatchers.IO) {
      val raw =
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
          ?: return@withContext false
      val snapshot = runCatching { json.decodeFromString<BackupSnapshot>(raw) }.getOrNull()
        ?: return@withContext false

      settingsStore.updateSkin(snapshot.activeSkinId)
      settingsStore.updateEqState(
        enabled = snapshot.eqEnabled,
        presetId = snapshot.activeEqPresetId,
        is10Band = snapshot.is10BandMode,
        bands10 = snapshot.customBands10,
        reverbIndex = snapshot.reverbIndex,
        bassBoost = snapshot.bassBoost,
        virtualizer = snapshot.virtualizer,
      )
      snapshot.favoriteTrackIds.forEach { trackDao.setFavorite(it, true) }
      snapshot.playCounts.forEach { (id, count) -> trackDao.setPlayCount(id, count) }
      // 재생목록: 이름이 같으면 그 목록을 백업 순서로 바꾸고, 없으면 만든다(이 폰에 있는 곡만)
      val known = trackDao.getAllTracksSnapshot().mapTo(mutableSetOf()) { it.id }
      val names = snapshot.playlistOrder.ifEmpty { snapshot.playlists.keys.toList() }
      names.forEach { name ->
        val ids = snapshot.playlists[name].orEmpty().filter { it in known }.distinct()
        val pid = libraryDao.getPlaylistByName(name)?.id ?: libraryDao.insertPlaylist(PlaylistEntity(name = name))
        libraryDao.replacePlaylistTracks(pid, ids.mapIndexed { i, id -> PlaylistTrackCrossRef(playlistId = pid, trackId = id, sortOrder = i) })
      }
      snapshot.customThemes.forEach { saveCustomTheme(it) }
      settingsStore.setLastBackupTimestamp(snapshot.exportedAt)
      true
    }

  private fun extractAudioMetadata(
    uri: Uri,
    folderName: String,
    knownDisplayName: String? = null,
  ): TrackEntity? {
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(context, uri)
      val fileName = knownDisplayName ?: queryDisplayName(uri) ?: "Audio Track"
      val title =
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
          ?.takeIf { it.isNotBlank() } ?: fileName.substringBeforeLast('.')
      val artist =
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
          ?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
      val album =
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
          ?.takeIf { it.isNotBlank() } ?: folderName
      val genre =
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
          ?.trim()
          ?.takeIf { it.isNotBlank() } ?: "Unknown"
      val duration =
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
          ?: 180_000L
      val id = "uri_${uri.toString().hashCode()}"
      val artwork = originalArtworkUri(id, uri, retriever.embeddedPicture)
      val artChoice =
        when (kotlin.math.abs(id.hashCode()) % 3) {
          0 -> R.drawable.img_album_midnight
          1 -> R.drawable.img_album_crimson
          else -> R.drawable.img_album_aurora
        }
      TrackEntity(
        id = id,
        title = title,
        artist = artist,
        album = album,
        folderName = folderName,
        genre = genre,
        uriString = uri.toString(),
        durationMs = duration,
        dateAdded = System.currentTimeMillis(),
        fallbackArtRes = artChoice,
        artworkUri = artwork,
      )
    } catch (_: Throwable) {
      null
    } finally {
      runCatching { retriever.release() }
    }
  }

  private fun queryDisplayName(uri: Uri): String? {
    var cursor: Cursor? = null
    return try {
      cursor = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
      if (cursor != null && cursor.moveToFirst()) {
        cursor.getString(0)
      } else {
        null
      }
    } catch (_: Throwable) {
      null
    } finally {
      cursor?.close()
    }
  }

  private fun TrackEntity.toModel(): TrackItem =
    TrackItem(
      id = id,
      title = title,
      artist = artist,
      album = album,
      folderName = folderName,
      genre = genre,
      uriString = uriString,
      durationMs = durationMs,
      playCount = playCount,
      isFavorite = isFavorite,
      lastPlayedAt = lastPlayedAt,
      dateAdded = dateAdded,
      fallbackArtRes = fallbackArtRes,
      artworkUri = artworkUri,
      isAiGeneratedArt = isAiGeneratedArt,
    )

  private fun UserEqPresetEntity.toModel(): EqPresetModel {
    val decodedBands =
      runCatching { json.decodeFromString<List<Float>>(bands10Json) }
        .getOrDefault(List(10) { 0f })
    val sanitizedBands = List(10) { idx -> decodedBands.getOrElse(idx) { 0f }.coerceIn(-15f, 15f) }
    return EqPresetModel(
      id = id,
      nameKo = name,
      nameEn = name,
      bands10 = sanitizedBands,
      bassBoost = bassBoost.coerceIn(0, 1000),
      virtualizer = virtualizer.coerceIn(0, 1000),
      reverbIndex = reverbIndex.coerceIn(0, 6),
      isOta = false,
      isUserCustom = true,
      is10BandPreferred = is10BandMode,
      updatedAt = updatedAt,
    )
  }
}

/**
 * 같은 곡 판정: 같은 문서(파일 주소 형식이 달라도 같은 파일)이거나, 제목·가수가 같고 길이 차이가 3초 미만.
 */
internal class DuplicateGuard(tracks: List<TrackEntity>) {
  private val byId = tracks.associateBy { it.id }
  private val docs = mutableSetOf<String>()
  private val songs = mutableMapOf<String, MutableList<Long>>()

  private fun docKey(t: TrackEntity): String? =
    runCatching { DocumentsContract.getDocumentId(Uri.parse(t.uriString)) }.getOrNull()
      ?: t.uriString.takeIf { it.isNotBlank() }

  private fun songKey(t: TrackEntity) = t.title.trim().lowercase() + "|" + t.artist.trim().lowercase()

  fun seen(id: String) {
    val t = byId[id] ?: return
    docKey(t)?.let(docs::add)
    songs.getOrPut(songKey(t)) { mutableListOf() }.add(t.durationMs)
  }

  /** 처음 보는 곡이면 기억하고 true, 중복이면 false. */
  fun accept(id: String): Boolean {
    val t = byId[id] ?: return true
    val doc = docKey(t)
    if (doc != null && doc in docs) return false
    if (songs[songKey(t)]?.any { kotlin.math.abs(it - t.durationMs) < 3_000L } == true) return false
    seen(id)
    return true
  }
}

/** 사용자가 만든 테마 ID 앞머리(OTA 테마와 구분) */
const val CUSTOM_THEME_PREFIX = "custom_"

/** 가수 이름이 '모름' 표시인지(태그 자동 수정용) */
internal object TrackMetadataInspectorShim {
  fun isPlaceholder(v: String): Boolean = com.example.ai.TrackMetadataInspector.isPlaceholderTag(v) || v == "알 수 없는 가수"
}

/** 폴더 스캔에서 음악으로 받아들이는 확장자(ExoPlayer + FFmpeg 해독기로 재생되는 것) */
val AUDIO_EXTENSIONS = listOf(
  ".mp3", ".flac", ".m4a", ".m4b", ".mp4", ".aac", ".wav", ".ogg", ".oga", ".opus", ".webm", ".mka", ".3gp", ".amr", ".ac3", ".mp2",
)

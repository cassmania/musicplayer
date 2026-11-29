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

  suspend fun ensureSystemFolders() = withContext(Dispatchers.IO) {
    val baseTime = System.currentTimeMillis()
    SYSTEM_FOLDER_NAMES.forEachIndexed { idx, name ->
      if (libraryDao.getPlaylistByName(name) == null) {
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
      trackDao.updateTrackArtwork(trackId = trackId, artworkUri = null, isAiGenerated = false)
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
        val nextSortOrder = (existingRefs.maxOfOrNull { it.sortOrder } ?: -1) + 1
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
      if (initialTrackIds.isNotEmpty()) {
        addTracksToPlaylist(id, initialTrackIds)
      }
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
      var nextSortOrder = (existingRefs.maxOfOrNull { it.sortOrder } ?: -1) + 1
      val toAddIds = trackIds.distinct().filter { it !in existingIds }
      if (toAddIds.isNotEmpty()) {
        val refs =
          toAddIds.map { trackId ->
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

  suspend fun reorderPlaylistTracks(playlistId: Long, orderedTrackIds: List<String>) =
    withContext(Dispatchers.IO) {
      val cleanIds = orderedTrackIds.distinct()
      val refs =
        cleanIds.mapIndexed { index, trackId ->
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
      if (isSystemFolderName(playlist.name)) return@withContext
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
      markedEntities.size
    }

  private fun extractEntitiesFromUris(uris: List<Uri>, folderLabel: String): List<TrackEntity> {
    val entities = mutableListOf<TrackEntity>()
    uris.forEach { uri ->
      runCatching {
        context.contentResolver.takePersistableUriPermission(
          uri,
          Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
      }
      extractAudioMetadata(uri, folderLabel)?.let { entities.add(it) }
    }
    return entities
  }

  suspend fun scanVaultTree(treeUri: Uri): Int =
    withContext(Dispatchers.IO) {
      runCatching {
        context.contentResolver.takePersistableUriPermission(
          treeUri,
          Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
      }
      val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
      val folderName = rootDocId.substringAfterLast('/').substringAfterLast(':').ifBlank { "Music Vault" }
      val found = mutableListOf<TrackEntity>()
      scanDocumentTreeRecursive(treeUri, rootDocId, folderName, found, depth = 0)
      if (found.isNotEmpty()) {
        trackDao.insertTracksIgnore(found)
      }
      found.size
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
            name.endsWith(".mp3", ignoreCase = true) ||
            name.endsWith(".flac", ignoreCase = true) ||
            name.endsWith(".m4a", ignoreCase = true) ||
            name.endsWith(".wav", ignoreCase = true) ||
            name.endsWith(".ogg", ignoreCase = true)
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

  suspend fun exportBackupToUri(uri: Uri, settings: PlayerSettings): String =
    withContext(Dispatchers.IO) {
      val tracks = trackDao.getAllTracksSnapshot()
      val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
      val snapshot =
        BackupSnapshot(
          exportedAt = now,
          appVersion = "1.2.0",
          activeSkinId = settings.activeSkinId,
          activeEqPresetId = settings.activeEqPresetId,
          eqEnabled = settings.eqEnabled,
          is10BandMode = settings.is10BandMode,
          customBands10 = settings.customBands10,
          reverbIndex = settings.reverbIndex,
          bassBoost = settings.bassBoost,
          virtualizer = settings.virtualizer,
          favoriteTrackIds = tracks.filter { it.isFavorite }.map { it.id },
          playCounts = tracks.associate { it.id to it.playCount },
          playlists = emptyMap(),
        )
      context.contentResolver.openOutputStream(uri)?.use { stream ->
        stream.write(json.encodeToString(snapshot).toByteArray(Charsets.UTF_8))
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

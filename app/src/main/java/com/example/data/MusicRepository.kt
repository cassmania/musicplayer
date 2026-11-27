package com.example.data

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.R
import com.example.model.BackupSnapshot
import com.example.model.EqPresetModel
import com.example.model.PlayerSettings
import com.example.model.PlaylistItem
import com.example.model.SkinThemeModel
import com.example.model.TrackItem
import com.example.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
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
  private val json = Json {
    ignoreUnknownKeys = true
    prettyPrint = true
  }

  val tracksFlow: Flow<List<TrackItem>> =
    trackDao.observeAllTracks().map { list -> list.map { it.toModel() } }

  val playlistsFlow: Flow<List<PlaylistItem>> =
    combine(libraryDao.observePlaylists(), libraryDao.observePlaylistRefs()) { lists, refs ->
      lists.map { pl ->
        PlaylistItem(
          id = pl.id,
          name = pl.name,
          trackIds = refs.filter { it.playlistId == pl.id }.map { it.trackId },
        )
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

  val videosFlow: Flow<List<VideoItem>> =
    libraryDao.observeVideos().map { list ->
      list.map { VideoItem(it.id, it.title, it.uriString, it.addedAt) }
    }

  suspend fun seedDemoLibraryIfEmpty() = withContext(Dispatchers.IO) {
    val pkg = context.packageName
    val now = System.currentTimeMillis()
    val dayMs = 86_400_000L
    val demos =
      listOf(
        TrackEntity(
          id = "demo_midnight_pulse",
          title = "Midnight Pulse",
          artist = "Sonata Core Lab",
          album = "macOS Glass Sessions",
          folderName = "Studio Vault",
          uriString = "android.resource://$pkg/${R.raw.sample_midnight_pulse}",
          durationMs = 15_000L,
          playCount = 479,
          isFavorite = true,
          lastPlayedAt = now - 60_000L,
          dateAdded = now - 2 * 3_600_000L,
          fallbackArtRes = R.drawable.img_album_midnight,
        ),
        TrackEntity(
          id = "demo_crimson_echo",
          title = "Crimson Echo",
          artist = "Cupertino Waves",
          album = "Acrylic Harmonics",
          folderName = "Studio Vault",
          uriString = "android.resource://$pkg/${R.raw.sample_crimson_echo}",
          durationMs = 15_000L,
          playCount = 467,
          isFavorite = true,
          lastPlayedAt = now - 180_000L,
          dateAdded = now - 1 * dayMs,
          fallbackArtRes = R.drawable.img_album_crimson,
        ),
        TrackEntity(
          id = "demo_aurora_drift",
          title = "Aurora Drift",
          artist = "Sequoia Ensemble",
          album = "Obsidian Tape",
          folderName = "Ambient Vault",
          uriString = "android.resource://$pkg/${R.raw.sample_aurora_drift}",
          durationMs = 15_000L,
          playCount = 430,
          isFavorite = true,
          lastPlayedAt = now - 300_000L,
          dateAdded = now - 2 * dayMs,
          fallbackArtRes = R.drawable.img_album_aurora,
        ),
        TrackEntity(
          id = "demo_sequoia_breeze",
          title = "Sequoia Breeze",
          artist = "MacAmp Acoustic",
          album = "macOS Glass Sessions",
          folderName = "Studio Vault",
          uriString = "android.resource://$pkg/${R.raw.sample_sequoia_breeze}",
          durationMs = 15_000L,
          playCount = 359,
          isFavorite = true,
          lastPlayedAt = now - 480_000L,
          dateAdded = now - 4 * dayMs,
          fallbackArtRes = R.drawable.img_album_crimson,
        ),
        TrackEntity(
          id = "demo_cupertino_night",
          title = "Cupertino Night Drive",
          artist = "Silicon Synth",
          album = "Midnight Dock",
          folderName = "Synth Vault",
          uriString = "android.resource://$pkg/${R.raw.sample_cupertino_night}",
          durationMs = 15_000L,
          playCount = 312,
          isFavorite = false,
          lastPlayedAt = now - 640_000L,
          dateAdded = now - 6 * dayMs,
          fallbackArtRes = R.drawable.img_album_midnight,
        ),
        TrackEntity(
          id = "demo_velvet_vinyl",
          title = "Velvet Vinyl Lounge",
          artist = "Sonata Core Lab",
          album = "Obsidian Tape",
          folderName = "Ambient Vault",
          uriString = "android.resource://$pkg/${R.raw.sample_velvet_vinyl}",
          durationMs = 15_000L,
          playCount = 248,
          isFavorite = true,
          lastPlayedAt = now - 820_000L,
          dateAdded = now - 8 * dayMs,
          fallbackArtRes = R.drawable.img_album_aurora,
        ),
        TrackEntity(
          id = "demo_neon_dock",
          title = "Neon Squircle Dock",
          artist = "Cupertino Waves",
          album = "Midnight Dock",
          folderName = "Synth Vault",
          uriString = "android.resource://$pkg/${R.raw.sample_neon_dock}",
          durationMs = 15_000L,
          playCount = 195,
          isFavorite = false,
          lastPlayedAt = now - 1_000_000L,
          dateAdded = now - 11 * dayMs,
          fallbackArtRes = R.drawable.img_album_midnight,
        ),
        TrackEntity(
          id = "demo_glass_horizon",
          title = "Glass Horizon",
          artist = "Sequoia Ensemble",
          album = "Acrylic Harmonics",
          folderName = "Ambient Vault",
          uriString = "android.resource://$pkg/${R.raw.sample_glass_horizon}",
          durationMs = 15_000L,
          playCount = 142,
          isFavorite = false,
          lastPlayedAt = now - 1_200_000L,
          dateAdded = now - 14 * dayMs,
          fallbackArtRes = R.drawable.img_album_aurora,
        ),
      )
    val hadTracksBefore = trackDao.countTracks() > 0
    trackDao.insertTracksIgnore(demos)
    if (!hadTracksBefore) {
      val plId = libraryDao.insertPlaylist(PlaylistEntity(name = "macOS Chill Mix"))
      demos.forEachIndexed { idx, track ->
        libraryDao.insertPlaylistTrack(PlaylistTrackCrossRef(plId, track.id, idx))
      }
    }
  }

  suspend fun toggleFavorite(trackId: String) = trackDao.toggleFavorite(trackId)

  suspend fun recordTrackPlayed(trackId: String) {
    trackDao.recordPlay(trackId, System.currentTimeMillis())
  }

  suspend fun createPlaylist(name: String, initialTrackIds: List<String> = emptyList()) {
    val clean = name.trim()
    if (clean.isEmpty()) return
    val id = libraryDao.insertPlaylist(PlaylistEntity(name = clean))
    initialTrackIds.forEachIndexed { index, trackId ->
      libraryDao.insertPlaylistTrack(PlaylistTrackCrossRef(id, trackId, index))
    }
  }

  suspend fun addTrackToPlaylist(playlistId: Long, trackId: String) {
    libraryDao.insertPlaylistTrack(PlaylistTrackCrossRef(playlistId, trackId, 0))
  }

  suspend fun deletePlaylist(playlistId: Long) {
    libraryDao.deletePlaylist(playlistId)
  }

  suspend fun importAudioUris(uris: List<Uri>, folderLabel: String = "Picked Files"): Int =
    withContext(Dispatchers.IO) {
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
      if (entities.isNotEmpty()) {
        trackDao.insertTracksIgnore(entities)
      }
      entities.size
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
        arrayOf(
          MediaStore.Audio.Media._ID,
          MediaStore.Audio.Media.TITLE,
          MediaStore.Audio.Media.ARTIST,
          MediaStore.Audio.Media.ALBUM,
          MediaStore.Audio.Media.DURATION,
          MediaStore.Audio.Media.ALBUM_ID,
          MediaStore.Audio.Media.RELATIVE_PATH,
          MediaStore.Audio.Media.DATE_ADDED,
        )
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
      uriString = uriString,
      durationMs = durationMs,
      playCount = playCount,
      isFavorite = isFavorite,
      lastPlayedAt = lastPlayedAt,
      dateAdded = dateAdded,
      fallbackArtRes = fallbackArtRes,
      artworkUri = artworkUri,
    )
}

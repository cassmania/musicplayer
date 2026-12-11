package com.example.wifisync

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.example.data.AUDIO_EXTENSIONS
import com.example.model.TrackItem

/**
 * 보관함에 없는 폰 파일·폴더를 골라 헤라로 보낼 때 쓰는 도구(시스템 파일 고르기 창으로 받은 주소).
 * 보관함에는 넣지 않고, 보낼 곡 정보(TrackItem)만 만든다.
 */
object DeviceAudio {
  /** 한 번에 읽을 최대 파일 수(폴더가 너무 클 때 멈추지 않게) */
  const val MAX_FILES = 5000

  fun fromDocuments(context: Context, uris: List<Uri>): List<TrackItem> =
    uris.distinct().take(MAX_FILES).mapNotNull { uri ->
      val name = displayName(context, uri) ?: uri.lastPathSegment ?: return@mapNotNull null
      if (!isAudioName(name)) return@mapNotNull null
      read(context, uri, name, folder = "")
    }

  /** 고른 폴더(하위 폴더 포함)의 음악 파일. 결과: 폴더 이름과 곡들 */
  fun fromTree(context: Context, treeUri: Uri): Pair<String, List<TrackItem>> {
    val rootId = DocumentsContract.getTreeDocumentId(treeUri)
    val folder = rootId.substringAfterLast('/').substringAfterLast(':').ifBlank { "음악" }
    val out = mutableListOf<TrackItem>()
    walk(context, treeUri, rootId, folder, out, 0)
    return folder to out
  }

  private fun walk(context: Context, treeUri: Uri, parentId: String, folder: String, out: MutableList<TrackItem>, depth: Int) {
    if (depth > 6 || out.size >= MAX_FILES) return
    val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
    val cols = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE)
    val dirs = mutableListOf<String>()
    val files = mutableListOf<Pair<String, String>>()
    runCatching {
      context.contentResolver.query(children, cols, null, null, null)?.use { c ->
        while (c.moveToNext()) {
          val id = c.getString(0) ?: continue
          val name = c.getString(1) ?: continue
          val mime = c.getString(2).orEmpty()
          if (mime == DocumentsContract.Document.MIME_TYPE_DIR) dirs.add(id)
          else if (mime.startsWith("audio/") || isAudioName(name)) files.add(id to name)
        }
      }
    }
    // 파일 이름 순서로(폴더 안 곡 순서를 사람이 보는 순서와 맞춤)
    files.sortedBy { it.second.lowercase() }.forEach { (id, name) ->
      if (out.size >= MAX_FILES) return
      read(context, DocumentsContract.buildDocumentUriUsingTree(treeUri, id), name, folder)?.let(out::add)
    }
    dirs.forEach { walk(context, treeUri, it, folder, out, depth + 1) }
  }

  private fun isAudioName(name: String) = AUDIO_EXTENSIONS.any { name.endsWith(it, ignoreCase = true) }

  private fun read(context: Context, uri: Uri, fileName: String, folder: String): TrackItem? {
    val (guessTitle, guessArtist) = SongMatcher.guessFromFileName(fileName)
    var title = ""
    var artist = ""
    var album = ""
    var genre = ""
    var duration = 0L
    val r = MediaMetadataRetriever()
    try {
      r.setDataSource(context, uri)
      title = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim().orEmpty()
      artist = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim().orEmpty()
      album = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim().orEmpty()
      genre = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)?.trim().orEmpty()
      duration = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
    } catch (_: Throwable) {
      // 태그를 못 읽어도 파일 이름으로 보낸다
    } finally {
      runCatching { r.release() }
    }
    if (title.isBlank()) {
      title = guessTitle
      if (artist.isBlank()) artist = guessArtist
    }
    return TrackItem(
      id = "dev_${uri.toString().hashCode()}",
      title = title.ifBlank { fileName.substringBeforeLast('.') },
      artist = artist,
      album = album.ifBlank { folder },
      folderName = folder,
      genre = genre.ifBlank { "Unknown" },
      uriString = uri.toString(),
      durationMs = duration,
    )
  }

  private fun displayName(context: Context, uri: Uri): String? =
    runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
      }
    }.getOrNull()
}

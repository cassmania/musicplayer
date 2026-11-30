package com.example.ui.screens

import android.media.AudioManager
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Slider
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import kotlin.math.roundToInt
import android.content.res.Configuration
import android.view.View
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalConfiguration
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.example.model.LanguageMode
import com.example.ui.components.SquircleShapeLarge
import com.example.ui.components.SquircleShapeMedium
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MacAmpUiState
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 비디오 재생 목록 한 줄. subtitle 은 앱 안에 UTF-8 로 옮겨 둔 자막 파일(file://). */
@Serializable
data class VideoEntry(val id: String, val title: String, val uri: String, val subtitle: String? = null)

/** 재생 목록은 files/video_list.json 에 순서대로 저장한다(임시 파일에 쓰고 바꿔 끼움). */
internal object VideoStore {
  private val json = Json { ignoreUnknownKeys = true }
  private fun file(ctx: Context) = File(ctx.filesDir, "video_list.json")

  fun load(ctx: Context): List<VideoEntry> =
    runCatching { json.decodeFromString<List<VideoEntry>>(file(ctx).readText()) }.getOrDefault(emptyList())

  fun save(ctx: Context, list: List<VideoEntry>) {
    val tmp = File(ctx.filesDir, "video_list.json.tmp")
    runCatching {
      tmp.writeText(json.encodeToString(list))
      tmp.renameTo(file(ctx))
    }
  }

  /** 예전 화면(DB)에 넣어 둔 영상은 처음 한 번만 옮긴다. */
  fun migratedFromDb(ctx: Context): Boolean = File(ctx.filesDir, "video_list.migrated").exists()

  fun markMigrated(ctx: Context) {
    runCatching { File(ctx.filesDir, "video_list.migrated").writeText("1") }
  }
}

private val VIDEO_EXT = setOf("mp4", "m4v", "mkv", "webm", "mov", "3gp", "3g2", "ts", "m2ts", "mts", "avi", "flv", "mpg", "mpeg", "ogv")
private val SUB_EXT = setOf("srt", "vtt", "ass", "ssa", "smi", "sami", "ttml", "dfxp")
private val BOM = Char(0xFEFF)

private fun extOf(name: String) = name.substringAfterLast('.', "").lowercase()

private fun displayName(ctx: Context, uri: Uri): String =
  runCatching {
    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
      if (c.moveToFirst()) c.getString(0) else null
    }
  }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "video"

private fun persist(ctx: Context, uri: Uri) {
  runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
}

/** 자막 바이트를 글자로: UTF-8(BOM 포함)·UTF-16 이 아니면 한국 자막에 흔한 CP949 로 읽는다. */
internal fun decodeSubtitle(bytes: ByteArray): String {
  if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
    return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
  }
  if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) return String(bytes, Charsets.UTF_16LE).trimStart(BOM)
  if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) return String(bytes, Charsets.UTF_16BE).trimStart(BOM)
  val utf8 =
    runCatching {
      Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(bytes))
        .toString()
    }.getOrNull()
  return utf8 ?: String(bytes, charset("MS949"))
}

/** SAMI(.smi) → SRT. 여러 언어가 섞여 있으면 첫 언어(첫 <P>)만 쓴다. */
internal fun smiToSrt(text: String): String {
  val sync = Regex("<SYNC[^>]*?Start\\s*=\\s*\"?(\\d+)\"?[^>]*>", RegexOption.IGNORE_CASE)
  val marks = sync.findAll(text).toList()
  val cues = ArrayList<Pair<Long, String>>(marks.size)
  marks.forEachIndexed { i, m ->
    val end = if (i + 1 < marks.size) marks[i + 1].range.first else text.length
    var body = text.substring(m.range.last + 1, end)
    val ps = Regex("<P[^>]*>", RegexOption.IGNORE_CASE).findAll(body).toList()
    if (ps.size > 1) body = body.substring(ps[0].range.last + 1, ps[1].range.first)
    body =
      body.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ", ignoreCase = true)
        .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
        .lines().joinToString("\n") { it.trim() }.trim()
    cues += m.groupValues[1].toLong() to body
  }
  fun ts(ms: Long) = "%02d:%02d:%02d,%03d".format(ms / 3_600_000, ms / 60_000 % 60, ms / 1000 % 60, ms % 1000)
  val sb = StringBuilder()
  var n = 1
  cues.forEachIndexed { i, (start, body) ->
    if (body.isBlank()) return@forEachIndexed
    val end = cues.getOrNull(i + 1)?.first?.takeIf { it > start } ?: (start + 4000)
    sb.append(n++).append('\n').append(ts(start)).append(" --> ").append(ts(end)).append('\n').append(body).append("\n\n")
  }
  return sb.toString()
}

/** 자막을 앱 안 files/subs/<id>.<ext> 에 UTF-8 로 옮긴다(.smi 는 .srt 로 바꿈). */
private fun importSubtitle(ctx: Context, id: String, uri: Uri, name: String): String? =
  runCatching {
    val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
    val ext = extOf(name)
    val text = decodeSubtitle(bytes)
    val (outExt, body) = if (ext == "smi" || ext == "sami") "srt" to smiToSrt(text) else ext to text
    val dir = File(ctx.filesDir, "subs").apply { mkdirs() }
    dir.listFiles()?.filter { it.name.startsWith("$id.") }?.forEach { it.delete() }
    val out = File(dir, "$id.$outExt")
    val tmp = File(dir, "$id.$outExt.tmp")
    tmp.writeText(body)
    tmp.renameTo(out)
    Uri.fromFile(out).toString()
  }.getOrNull()

private fun subtitleMime(path: String): String? =
  when (extOf(path)) {
    "srt" -> MimeTypes.APPLICATION_SUBRIP
    "vtt" -> MimeTypes.TEXT_VTT
    "ass", "ssa" -> MimeTypes.TEXT_SSA
    "ttml", "dfxp" -> MimeTypes.APPLICATION_TTML
    else -> null
  }

private fun idFor(uri: String) = "v" + uri.hashCode().toUInt().toString(16)

/** 폴더(하위 폴더 포함)에서 영상과 같은 이름의 자막을 찾는다. */
private fun scanTree(ctx: Context, tree: Uri): List<VideoEntry> {
  val cr = ctx.contentResolver
  val out = ArrayList<VideoEntry>()
  fun walk(docId: String, depth: Int) {
    if (depth > 8 || out.size > 3000) return
    val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
    val vids = ArrayList<Pair<String, String>>()
    val subs = HashMap<String, Pair<String, String>>()
    val dirs = ArrayList<String>()
    runCatching {
      cr.query(
        children,
        arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
        null, null, null,
      )?.use { c ->
        while (c.moveToNext()) {
          val id = c.getString(0)
          val name = c.getString(1) ?: continue
          val mime = c.getString(2) ?: ""
          val ext = extOf(name)
          when {
            mime == DocumentsContract.Document.MIME_TYPE_DIR -> dirs += id
            ext in VIDEO_EXT -> vids += id to name
            ext in SUB_EXT -> subs.putIfAbsent(name.substringBeforeLast('.').removeSuffix(".ko").removeSuffix(".kor").lowercase(), id to name)
          }
        }
      }
    }
    vids.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.second }).forEach { (id, name) ->
      val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id).toString()
      val vid = idFor(uri)
      val sub =
        subs[name.substringBeforeLast('.').lowercase()]?.let { (sid, sname) ->
          importSubtitle(ctx, vid, DocumentsContract.buildDocumentUriUsingTree(tree, sid), sname)
        }
      out += VideoEntry(vid, name.substringBeforeLast('.'), uri, sub)
    }
    dirs.forEach { walk(it, depth + 1) }
  }
  walk(DocumentsContract.getTreeDocumentId(tree), 0)
  return out
}

private fun VideoEntry.toMediaItem(): MediaItem {
  val b =
    MediaItem.Builder()
      .setMediaId(id)
      .setUri(uri)
      .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
  subtitle?.let { s ->
    b.setSubtitleConfigurations(
      listOf(
        MediaItem.SubtitleConfiguration.Builder(Uri.parse(s))
          .setMimeType(subtitleMime(s))
          .setLanguage("ko")
          .setLabel("자막 파일")
          .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
          .build(),
      ),
    )
  }
  return b.build()
}

private fun codecName(mime: String?): String =
  when (mime) {
    MimeTypes.VIDEO_H264 -> "H.264"
    MimeTypes.VIDEO_H265 -> "H.265(HEVC)"
    MimeTypes.VIDEO_VP9 -> "VP9"
    MimeTypes.VIDEO_VP8 -> "VP8"
    MimeTypes.VIDEO_AV1 -> "AV1"
    MimeTypes.VIDEO_MP4V -> "MPEG-4"
    MimeTypes.VIDEO_MPEG2 -> "MPEG-2"
    MimeTypes.AUDIO_AAC -> "AAC"
    MimeTypes.AUDIO_AC3 -> "AC3"
    MimeTypes.AUDIO_E_AC3 -> "E-AC3"
    MimeTypes.AUDIO_DTS -> "DTS"
    MimeTypes.AUDIO_TRUEHD -> "TrueHD"
    MimeTypes.AUDIO_OPUS -> "Opus"
    MimeTypes.AUDIO_VORBIS -> "Vorbis"
    MimeTypes.AUDIO_FLAC -> "FLAC"
    MimeTypes.AUDIO_MPEG -> "MP3"
    else -> mime?.substringAfter('/')?.uppercase() ?: "?"
  }

private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
  state: MacAmpUiState,
  onBack: () -> Unit,
  onGoHome: () -> Unit,
  @Suppress("UNUSED_PARAMETER") onPickVideo: () -> Unit,
  modifier: Modifier = Modifier,
  // 전체 화면일 때 앱 바깥 틀(상태줄 여백·최대 폭)을 풀어 달라고 알린다
  onImmersiveChange: (Boolean) -> Unit = {},
) {
  val ctx = LocalContext.current
  val activity = remember(ctx) { ctx.findActivity() }
  val isEn = state.settings.language == LanguageMode.EN
  val skin = LocalMacAmpSkin.current
  val scope = rememberCoroutineScope()

  var videos by remember { mutableStateOf(VideoStore.load(ctx)) }
  fun update(list: List<VideoEntry>) {
    videos = list
    VideoStore.save(ctx, list)
  }
  fun addAll(list: List<VideoEntry>) {
    val known = videos.mapTo(HashSet()) { it.uri }
    val fresh = list.filter { it.uri !in known }.distinctBy { it.uri }
    update(videos + fresh)
    Toast.makeText(ctx, if (isEn) "Added ${fresh.size} video(s)" else "영상 ${fresh.size}개를 추가했습니다", Toast.LENGTH_SHORT).show()
  }
  LaunchedEffect(state.videos) {
    if (!VideoStore.migratedFromDb(ctx)) {
      val known = videos.mapTo(HashSet()) { it.uri }
      val old = state.videos.filter { it.uriString !in known }.map { VideoEntry(idFor(it.uriString), it.title, it.uriString) }
      if (old.isNotEmpty()) update(videos + old)
      VideoStore.markMigrated(ctx)
    }
  }

  // ExoPlayer: 기기 하드웨어 코덱 먼저, 안 되면 FFmpeg(AC3·E-AC3·DTS·TrueHD 등 소리) 로 넘어간다
  val player =
    remember {
      val renderers =
        DefaultRenderersFactory(ctx)
          .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
          .setEnableDecoderFallback(true)
      val selector =
        DefaultTrackSelector(ctx).apply {
          setParameters(
            buildUponParameters()
              .setPreferredTextLanguages("ko", "kor", "en")
              .setPreferredAudioLanguages("ko", "kor")
              .setSelectUndeterminedTextLanguage(true),
          )
        }
      ExoPlayer.Builder(ctx, renderers)
        .setTrackSelector(selector)
        .setAudioAttributes(
          AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
          true,
        )
        .setHandleAudioBecomingNoisy(true)
        .build()
    }

  var currentId by remember { mutableStateOf<String?>(null) }
  var isPlaying by remember { mutableStateOf(false) }
  var videoSize by remember { mutableStateOf(VideoSize.UNKNOWN) }
  var codecInfo by remember { mutableStateOf("") }
  var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
  var speed by remember { mutableFloatStateOf(1f) }
  var repeat by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }
  var shuffle by remember { mutableStateOf(false) }
  var subScale by remember { mutableFloatStateOf(1f) }
  var fullscreen by remember { mutableStateOf(false) }
  var inPip by remember { mutableStateOf(false) }
  var speedMenu by remember { mutableStateOf(false) }
  // 사용자가 회전 단추를 눌렀으면 영상 방향에 맞춘 자동 회전을 하지 않는다
  var manualRotate by remember { mutableStateOf(false) }
  var controlsVisible by remember { mutableStateOf(true) }
  val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
  // 가로로 돌리면 자동으로 전체 화면(세로용 배치가 남아 영상이 잘리지 않게)
  val immersive = inPip || fullscreen || (landscape && currentId != null)
  var showInfo by remember { mutableStateOf(false) }
  var subtitleTarget by remember { mutableStateOf<String?>(null) }

  DisposableEffect(player) {
    val l =
      object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
          currentId = mediaItem?.mediaId
        }
        override fun onIsPlayingChanged(playing: Boolean) {
          isPlaying = playing
          refreshCodec()
        }
        override fun onVideoSizeChanged(size: VideoSize) {
          videoSize = size
          refreshCodec()
        }
        override fun onTracksChanged(tracks: Tracks) {
          refreshCodec()
        }
        fun refreshCodec() {
          val v = player.videoFormat
          val a = player.audioFormat
          codecInfo =
            listOfNotNull(
              v?.let { "${codecName(it.sampleMimeType)} ${it.width}×${it.height}" },
              a?.let { f -> codecName(f.sampleMimeType) + (if (f.channelCount != Format.NO_VALUE) " ${f.channelCount}ch" else "") },
            ).joinToString(" · ")
        }
        override fun onPlayerError(error: PlaybackException) {
          // 읽기 권한이 사라진 영상(예: 예전에 갤러리에서 넣고 권한을 못 남긴 것): 목록에서 빼고 다시 넣으라고 알린다
          var cause: Throwable? = error
          while (cause != null && cause !is SecurityException) cause = cause.cause
          if (cause is SecurityException) {
            val badId = player.currentMediaItem?.mediaId
            Toast.makeText(
              ctx,
              if (isEn) "Access to this video was lost. Removed from the list; please add it again." else "이 영상을 읽을 권한이 없어졌습니다. 목록에서 뺐으니 다시 추가해 주세요.",
              Toast.LENGTH_LONG,
            ).show()
            if (badId != null) {
              videos = videos.filterNot { it.id == badId }
              VideoStore.save(ctx, videos)
            }
            player.stop()
            player.clearMediaItems()
            currentId = null
            return
          }
          Toast.makeText(
            ctx,
            if (isEn) "Can't play this file (${error.errorCodeName})" else "이 파일은 재생할 수 없습니다 (${error.errorCodeName}). 다음 영상으로 넘어갑니다.",
            Toast.LENGTH_LONG,
          ).show()
          if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
            player.prepare()
            player.play()
          }
        }
      }
    player.addListener(l)
    onDispose {
      player.removeListener(l)
      player.release()
    }
  }

  fun playAt(index: Int) {
    if (videos.isEmpty()) return
    player.setMediaItems(videos.map { it.toMediaItem() }, index.coerceIn(0, videos.size - 1), 0L)
    player.prepare()
    player.play()
  }

  // 목록 순서를 바꾸거나 빼도 지금 보던 영상은 이어서, 다음 영상은 바뀐 순서대로
  fun resync(list: List<VideoEntry>) {
    val cur = currentId ?: return
    val idx = list.indexOfFirst { it.id == cur }
    if (idx < 0) return
    val pos = player.currentPosition
    val playing = player.playWhenReady
    player.setMediaItems(list.map { it.toMediaItem() }, idx, pos)
    player.prepare()
    player.playWhenReady = playing
  }

  // 화면 밖으로 나가면 멈춤(작은 화면 모드일 때는 계속)
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  DisposableEffect(lifecycle) {
    val obs =
      LifecycleEventObserver { _, e ->
        if (e == Lifecycle.Event.ON_STOP && activity?.isInPictureInPictureMode != true) player.pause()
      }
    lifecycle.addObserver(obs)
    onDispose { lifecycle.removeObserver(obs) }
  }

  // 작은 화면(PIP)
  val comp = activity as? ComponentActivity
  DisposableEffect(comp) {
    val l = Consumer<PictureInPictureModeChangedInfo> { inPip = it.isInPictureInPictureMode }
    comp?.addOnPictureInPictureModeChangedListener(l)
    onDispose { comp?.removeOnPictureInPictureModeChangedListener(l) }
  }
  fun pipParams(): PictureInPictureParams? {
    if (Build.VERSION.SDK_INT < 26) return null
    val w = videoSize.width.takeIf { it > 0 } ?: 16
    val h = videoSize.height.takeIf { it > 0 } ?: 9
    val r = (w.toFloat() / h).coerceIn(0.42f, 2.38f)
    return PictureInPictureParams.Builder()
      .setAspectRatio(Rational((r * 1000).toInt(), 1000))
      .apply { if (Build.VERSION.SDK_INT >= 31) setAutoEnterEnabled(isPlaying) }
      .build()
  }
  LaunchedEffect(isPlaying, videoSize) {
    if (Build.VERSION.SDK_INT >= 26) pipParams()?.let { p -> runCatching { activity?.setPictureInPictureParams(p) } }
  }
  fun enterPip() {
    if (Build.VERSION.SDK_INT < 26) return
    pipParams()?.let { p -> runCatching { activity?.enterPictureInPictureMode(p) } }
  }

  // 전체 화면: 영상이 가로면 가로로, 세로면 세로로 돌린다(회전 단추를 누른 뒤에는 그대로 둔다)
  fun orientForVideo() {
    val portrait = videoSize.height > videoSize.width && videoSize.width > 0
    activity?.requestedOrientation =
      if (portrait) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
  }
  fun setFull(on: Boolean) {
    fullscreen = on
    manualRotate = false
    if (on) {
      orientForVideo()
    } else {
      activity?.requestedOrientation =
        if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
  }
  // 회전 단추: 가로 ↔ 세로. 휴대폰 자동 회전이 꺼져 있어도 돌아간다
  fun rotate() {
    if (immersive) fullscreen = true
    manualRotate = true
    activity?.requestedOrientation =
      if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
  }
  // 플레이어 안의 전체 화면 단추. 상태를 맞출 때도 불리므로 지금 상태와 같으면 아무것도 하지 않는다
  val onFullscreenButton by rememberUpdatedState<(Boolean) -> Unit> { want -> if (want != immersive) setFull(want) }
  LaunchedEffect(videoSize) { if (fullscreen && !manualRotate) orientForVideo() }
  LaunchedEffect(immersive) {
    onImmersiveChange(immersive)
    val act = activity ?: return@LaunchedEffect
    val ctl = WindowCompat.getInsetsController(act.window, act.window.decorView)
    if (immersive) {
      ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      ctl.hide(WindowInsetsCompat.Type.systemBars())
    } else {
      ctl.show(WindowInsetsCompat.Type.systemBars())
    }
  }
  DisposableEffect(Unit) {
    onDispose {
      onImmersiveChange(false)
      activity?.let { act ->
        act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        WindowCompat.getInsetsController(act.window, act.window.decorView).show(WindowInsetsCompat.Type.systemBars())
        if (Build.VERSION.SDK_INT >= 31) {
          runCatching { act.setPictureInPictureParams(PictureInPictureParams.Builder().setAutoEnterEnabled(false).build()) }
        }
      }
    }
  }
  BackHandler(enabled = immersive && !inPip) { setFull(false) }

  // 파일 고르기
  val pickFiles =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
      if (uris.isEmpty()) return@rememberLauncherForActivityResult
      scope.launch {
        val list =
          withContext(Dispatchers.IO) {
            uris.map { u ->
              persist(ctx, u)
              VideoEntry(idFor(u.toString()), displayName(ctx, u).substringBeforeLast('.'), u.toString())
            }
          }
        addAll(list)
      }
    }
  val pickFolder =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
      if (tree == null) return@rememberLauncherForActivityResult
      persist(ctx, tree)
      Toast.makeText(ctx, if (isEn) "Scanning folder…" else "폴더에서 영상·자막을 찾는 중…", Toast.LENGTH_SHORT).show()
      scope.launch { addAll(withContext(Dispatchers.IO) { scanTree(ctx, tree) }) }
    }
  val pickGallery =
    rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
      if (uris.isEmpty()) return@rememberLauncherForActivityResult
      scope.launch {
        val list =
          withContext(Dispatchers.IO) {
            uris.map { u ->
              persist(ctx, u)
              VideoEntry(idFor(u.toString()), displayName(ctx, u).substringBeforeLast('.'), u.toString())
            }
          }
        addAll(list)
      }
    }
  val pickSubtitle =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
      val target = subtitleTarget
      subtitleTarget = null
      if (u == null || target == null) return@rememberLauncherForActivityResult
      scope.launch {
        val name = withContext(Dispatchers.IO) { displayName(ctx, u) }
        if (extOf(name) !in SUB_EXT) {
          Toast.makeText(ctx, if (isEn) "Pick a subtitle file (srt, smi, vtt, ass)" else "자막 파일(srt·smi·vtt·ass)을 골라 주세요", Toast.LENGTH_LONG).show()
          return@launch
        }
        val saved = withContext(Dispatchers.IO) { importSubtitle(ctx, target, u, name) }
        if (saved == null) {
          Toast.makeText(ctx, if (isEn) "Couldn't read the subtitle" else "자막을 읽지 못했습니다", Toast.LENGTH_SHORT).show()
          return@launch
        }
        val list = videos.map { if (it.id == target) it.copy(subtitle = saved) else it }
        update(list)
        if (currentId == target) resync(list)
        Toast.makeText(ctx, if (isEn) "Subtitle attached" else "자막을 붙였습니다", Toast.LENGTH_SHORT).show()
      }
    }
  fun askSubtitle(id: String) {
    subtitleTarget = id
    pickSubtitle.launch(arrayOf("*/*"))
  }

  if (showInfo) {
    AlertDialog(
      onDismissRequest = { showInfo = false },
      title = { Text(if (isEn) "Formats & licenses" else "지원 형식 · 라이선스") },
      text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(if (isEn) "Containers: MP4, MKV, WebM, MOV, TS, AVI, FLV, 3GP, MPEG" else "파일: MP4 · MKV · WebM · MOV · TS · AVI · FLV · 3GP · MPEG")
          Text(if (isEn) "Video: H.264, H.265, VP9, AV1 (as the phone supports)" else "영상 코덱: H.264 · H.265(HEVC) · VP9 · AV1 (휴대폰 칩이 지원하는 만큼)")
          Text(if (isEn) "Audio: AAC, MP3, Opus, Vorbis, FLAC + AC3, E-AC3, DTS, TrueHD via FFmpeg" else "소리 코덱: AAC · MP3 · Opus · Vorbis · FLAC, 그리고 FFmpeg 로 AC3 · E-AC3 · DTS · TrueHD")
          Text(if (isEn) "Subtitles: SRT, SMI, VTT, ASS/SSA, TTML (side files and embedded)" else "자막: SRT · SMI · VTT · ASS/SSA · TTML (같은 이름 자막 자동, 영상 안 자막 포함)")
          Text(if (isEn) "Not supported: WMV/ASF, DRM-protected files" else "안 되는 것: WMV/ASF, 저작권 보호(DRM) 파일", color = TextSecondary)
          Text(
            "FFmpeg audio decoders (org.jellyfin.media3:media3-ffmpeg-decoder) — LGPL-3.0. Source: https://github.com/jellyfin/jellyfin-androidx-media · https://ffmpeg.org\nAndroidX Media3 — Apache-2.0.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
        }
      },
      confirmButton = { TextButton(onClick = { showInfo = false }) { Text(if (isEn) "Close" else "닫기") } },
    )
  }

  // 화면 밝기(이 화면에서만)와 미디어 음량
  val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
  val maxVolume = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
  fun systemVolume() = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume
  var volume by remember { mutableFloatStateOf(systemVolume()) }
  var brightness by remember {
    mutableFloatStateOf(
      activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f }
        ?: (Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f).coerceIn(0.05f, 1f),
    )
  }
  fun applyBrightness(v: Float) {
    brightness = v.coerceIn(0.01f, 1f)
    activity?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = brightness } }
  }
  fun applyVolume(v: Float) {
    volume = v.coerceIn(0f, 1f)
    // 방해 금지 모드에서는 음량 변경이 거절될 수 있다
    runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, (volume * maxVolume).roundToInt(), 0) }
  }
  DisposableEffect(Unit) {
    onDispose {
      activity?.window?.let { w ->
        w.attributes = w.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
      }
    }
  }
  var showSliders by remember { mutableStateOf(false) }
  // 밀어서 조절 중인 것: true = 밝기, false = 음량, null = 조절 안 함
  var swipingBrightness by remember { mutableStateOf<Boolean?>(null) }
  var swipeStart by remember { mutableFloatStateOf(0f) }
  // 가로로 밀어 옮길 재생 위치(밀고 있는 동안만 값이 있음)
  var seekPreviewMs by remember { mutableStateOf<Long?>(null) }
  var seekBaseMs by remember { mutableLongStateOf(0L) }

  val videoArea: @Composable (Modifier) -> Unit = { m ->
   Box(
    m.swipeAdjust(
      enabled = !inPip,
      onStart = { left ->
        swipingBrightness = left
        swipeStart = if (left) brightness else systemVolume()
      },
      onDrag = { delta -> if (swipingBrightness == true) applyBrightness(swipeStart + delta) else applyVolume(swipeStart + delta) },
      onEnd = { swipingBrightness = null },
      onSeekDrag = { f ->
        val dur = player.duration
        if (dur > 0) {
          if (seekPreviewMs == null) seekBaseMs = player.currentPosition
          seekPreviewMs = (seekBaseMs + (f * 90_000f).toLong()).coerceIn(0L, dur)
        }
      },
      onSeekEnd = {
        seekPreviewMs?.let { player.seekTo(it) }
        seekPreviewMs = null
      },
    ),
   ) {
    AndroidView(
      factory = { c ->
        PlayerView(c).apply {
          this.player = player
          keepScreenOn = true
          setShowSubtitleButton(true)
          setShowNextButton(true)
          setShowPreviousButton(true)
          setShowShuffleButton(true)
          setFullscreenButtonClickListener { want -> onFullscreenButton(want) }
          setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v -> controlsVisible = v == View.VISIBLE })
        }
      },
      onRelease = { pv -> pv.player = null },
      update = { pv ->
        pv.resizeMode = resizeMode
        pv.useController = !inPip
        pv.setFullscreenButtonState(immersive)
        pv.subtitleView?.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * subScale)
      },
      modifier = Modifier.fillMaxSize().background(Color.Black).testTag("video_player_view"),
    )
    seekPreviewMs?.let { to ->
      fun mmss(ms: Long) = "%d:%02d".format(ms / 60_000, ms / 1000 % 60)
      val diff = (to - seekBaseMs) / 1000
      Text(
        "${mmss(to)} / ${mmss(player.duration.coerceAtLeast(0L))}  (${if (diff >= 0) "+" else "−"}${abs(diff)}${if (isEn) "s" else "초"})",
        color = Color.White,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.align(Alignment.Center).clip(CircleShape).background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 18.dp, vertical = 10.dp),
      )
    }
    swipingBrightness?.let { isB ->
      val v = if (isB) brightness else volume
      Row(
        modifier = Modifier.align(Alignment.Center).clip(CircleShape).background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(if (isB) Icons.Rounded.BrightnessMedium else Icons.Rounded.VolumeUp, contentDescription = null, tint = Color.White)
        Spacer(Modifier.width(8.dp))
        Text(
          (if (isB) (if (isEn) "Brightness " else "밝기 ") else (if (isEn) "Volume " else "음량 ")) + "${(v * 100).roundToInt()}%",
          color = Color.White,
          style = MaterialTheme.typography.titleMedium,
        )
      }
    }
   }
  }
  val sliders: @Composable (Modifier) -> Unit = { m ->
    Column(m.padding(horizontal = 16.dp, vertical = 4.dp)) {
      listOf(true, false).forEach { isB ->
        val v = if (isB) brightness else volume
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            if (isB) Icons.Rounded.BrightnessMedium else Icons.Rounded.VolumeUp,
            contentDescription = if (isB) (if (isEn) "Brightness" else "화면 밝기") else (if (isEn) "Volume" else "음량"),
            tint = Color.White,
          )
          Spacer(Modifier.width(10.dp))
          Slider(
            value = v,
            onValueChange = { if (isB) applyBrightness(it) else applyVolume(it) },
            modifier = Modifier.weight(1f).testTag(if (isB) "video_brightness" else "video_volume"),
          )
          Spacer(Modifier.width(10.dp))
          Text("${(v * 100).roundToInt()}%", color = Color.White, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(44.dp))
        }
      }
    }
  }
  fun toggleSliders() {
    volume = systemVolume()
    showSliders = !showSliders
  }

  fun nextResize() {
    resizeMode =
      when (resizeMode) {
        AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
      }
  }
  val resizeLabel =
    when (resizeMode) {
      AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> if (isEn) "Size: Zoom" else "화면: 꽉 채우기"
      AspectRatioFrameLayout.RESIZE_MODE_FILL -> if (isEn) "Size: Stretch" else "화면: 늘리기"
      else -> if (isEn) "Size: Fit" else "화면: 맞춤"
    }

  if (immersive) {
    Box(modifier.fillMaxSize().background(Color.Black)) {
      videoArea(Modifier.fillMaxSize())
      if (!inPip && controlsVisible) {
        Row(
          modifier = Modifier.align(Alignment.TopEnd).displayCutoutPadding().padding(12.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          VideoChip(Icons.Rounded.ScreenRotation, if (isEn) "Rotate" else "화면 회전", onVideo = true) { rotate() }
          VideoChip(Icons.Rounded.AspectRatio, resizeLabel, onVideo = true) { nextResize() }
          VideoChip(Icons.Rounded.BrightnessMedium, if (isEn) "Light·Sound" else "밝기·음량", active = showSliders, onVideo = true) { toggleSliders() }
        }
        if (showSliders) {
          sliders(
            Modifier.align(Alignment.TopCenter).displayCutoutPadding().padding(top = 68.dp).widthIn(max = 460.dp)
              .clip(SquircleShapeLarge).background(Color.Black.copy(alpha = 0.7f)),
          )
        }
      }
    }
    return
  }

  Column(modifier = modifier.fillMaxSize().navigationBarsPadding()) {
    SubScreenTopBar(
      title = if (isEn) "Video Player" else "비디오 플레이어",
      onBack = onBack,
      onGoHome = onGoHome,
      trailingContent = {
        IconButton(onClick = { showInfo = true }) {
          Icon(Icons.Rounded.Info, contentDescription = if (isEn) "Formats & licenses" else "지원 형식 · 라이선스", tint = TextPrimary)
        }
      },
    )

    if (currentId != null) {
      videoArea(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
      if (codecInfo.isNotBlank()) {
        Text(codecInfo, style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.padding(start = 16.dp, top = 6.dp))
      }
      // 조절 단추 줄(옆으로 밀면 더 있음)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        VideoChip(Icons.Rounded.Fullscreen, if (isEn) "Full screen" else "전체 화면") { setFull(true) }
        VideoChip(Icons.Rounded.ScreenRotation, if (isEn) "Rotate" else "화면 회전") { rotate() }
        if (Build.VERSION.SDK_INT >= 26) VideoChip(Icons.Rounded.PictureInPictureAlt, if (isEn) "Mini (PiP)" else "작은 화면") { enterPip() }
        VideoChip(Icons.Rounded.AspectRatio, resizeLabel) { nextResize() }
        VideoChip(Icons.Rounded.BrightnessMedium, if (isEn) "Light·Sound" else "밝기·음량", active = showSliders) { toggleSliders() }
        Box {
          VideoChip(Icons.Rounded.Speed, (if (isEn) "Speed " else "속도 ") + "${speed}x") { speedMenu = true }
          DropdownMenu(expanded = speedMenu, onDismissRequest = { speedMenu = false }) {
            SPEEDS.forEach { s ->
              DropdownMenuItem(
                text = { Text("${s}x", fontWeight = if (s == speed) FontWeight.Bold else FontWeight.Normal) },
                onClick = {
                  speed = s
                  player.setPlaybackSpeed(s)
                  speedMenu = false
                },
              )
            }
          }
        }
        VideoChip(Icons.Rounded.ClosedCaption, if (isEn) "Load subtitle" else "자막 불러오기") { currentId?.let(::askSubtitle) }
        VideoChip(Icons.Rounded.TextFields, (if (isEn) "Subtitle size " else "자막 크기 ") + "${(subScale * 100).toInt()}%") {
          subScale = if (subScale >= 2f) 0.75f else subScale + 0.25f
        }
        VideoChip(
          if (repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
          when (repeat) {
            Player.REPEAT_MODE_ALL -> if (isEn) "Repeat all" else "전체 반복"
            Player.REPEAT_MODE_ONE -> if (isEn) "Repeat one" else "한 개 반복"
            else -> if (isEn) "Play in order" else "순서대로 한 번"
          },
          active = repeat != Player.REPEAT_MODE_OFF,
        ) {
          repeat =
            when (repeat) {
              Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
              Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
              else -> Player.REPEAT_MODE_OFF
            }
          player.repeatMode = repeat
        }
        VideoChip(Icons.Rounded.Shuffle, if (isEn) "Shuffle" else "섞어 재생", active = shuffle) {
          shuffle = !shuffle
          player.shuffleModeEnabled = shuffle
        }
      }
      if (showSliders) sliders(Modifier.fillMaxWidth())
    } else {
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .then(if (landscape) Modifier.height(150.dp) else Modifier.aspectRatio(16f / 9f))
            .padding(16.dp)
            .clip(SquircleShapeLarge)
            .background(Color.White.copy(alpha = 0.06f))
            .clickable { if (videos.isNotEmpty()) playAt(0) else pickFiles.launch(arrayOf("video/*", "application/x-matroska")) },
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = skin.accent, modifier = Modifier.size(40.dp))
          Text(
            text =
              if (videos.isNotEmpty()) (if (isEn) "Tap to play the list in order" else "눌러서 목록을 순서대로 재생")
              else (if (isEn) "Add video files or a folder" else "영상 파일이나 폴더를 추가하세요"),
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      VideoChip(Icons.Rounded.Add, if (isEn) "Add files" else "파일 추가", active = true) {
        pickFiles.launch(arrayOf("video/*", "application/x-matroska", "application/mp4"))
      }
      VideoChip(Icons.Rounded.CreateNewFolder, if (isEn) "Add folder" else "폴더 추가") { pickFolder.launch(null) }
      VideoChip(Icons.Rounded.VideoLibrary, if (isEn) "From gallery" else "갤러리에서") {
        pickGallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
      }
    }

    Text(
      text = if (isEn) "Playlist (${videos.size}) · plays in this order" else "재생 목록 (${videos.size}개) · 이 순서대로 재생",
      style = MaterialTheme.typography.labelLarge,
      color = TextPrimary,
      modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 4.dp),
    )

    LazyColumn(
      contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.weight(1f),
    ) {
      itemsIndexed(videos, key = { _, v -> v.id }) { idx, vid ->
        val active = vid.id == currentId
        var menu by remember { mutableStateOf(false) }
        fun move(to: Int) {
          val l = videos.toMutableList()
          val item = l.removeAt(idx)
          l.add(to.coerceIn(0, l.size), item)
          update(l)
          resync(l)
        }
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(SquircleShapeMedium)
              .background(if (active) skin.accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.07f))
              .border(0.8.dp, if (active) skin.accent.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.08f), SquircleShapeMedium)
              .clickable { playAt(idx) }
              .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 2.dp)
              .testTag("video_row_$idx"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("${idx + 1}", style = MaterialTheme.typography.labelMedium, color = TextSecondary, modifier = Modifier.width(26.dp))
          Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = skin.accent)
          Spacer(Modifier.width(10.dp))
          Column(Modifier.weight(1f)) {
            Text(vid.title, style = MaterialTheme.typography.titleSmall, color = if (active) skin.accent else TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (vid.subtitle != null) Text(if (isEn) "Subtitle" else "자막 있음", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
          }
          Box {
            IconButton(onClick = { menu = true }) {
              Icon(Icons.Rounded.DragIndicator, contentDescription = if (isEn) "Menu" else "메뉴", tint = TextSecondary)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
              @Composable
              fun entry(label: String, icon: ImageVector, color: Color = TextPrimary, action: () -> Unit) =
                DropdownMenuItem(
                  text = { Text(label, color = color) },
                  leadingIcon = { Icon(icon, contentDescription = null, tint = color) },
                  onClick = {
                    menu = false
                    action()
                  },
                )
              entry(if (isEn) "Load subtitle" else "자막 불러오기", Icons.Rounded.ClosedCaption) { askSubtitle(vid.id) }
              if (vid.subtitle != null) {
                entry(if (isEn) "Remove subtitle" else "자막 빼기", Icons.Rounded.ClosedCaption) {
                  val l = videos.map { if (it.id == vid.id) it.copy(subtitle = null) else it }
                  update(l)
                  if (active) resync(l)
                }
              }
              if (idx > 0) {
                entry(if (isEn) "Move to top" else "맨 위로", Icons.Rounded.VerticalAlignTop) { move(0) }
                entry(if (isEn) "Move up" else "위로", Icons.Rounded.KeyboardArrowUp) { move(idx - 1) }
              }
              if (idx < videos.size - 1) {
                entry(if (isEn) "Move down" else "아래로", Icons.Rounded.KeyboardArrowDown) { move(idx + 1) }
                entry(if (isEn) "Move to bottom" else "맨 아래로", Icons.Rounded.VerticalAlignBottom) { move(videos.size - 1) }
              }
              entry(if (isEn) "Remove from list" else "목록에서 빼기", Icons.Rounded.DeleteOutline, Color(0xFFFF5A5F)) {
                val l = videos.filterNot { it.id == vid.id }
                update(l)
                if (active) {
                  player.stop()
                  player.clearMediaItems()
                  currentId = null
                } else {
                  resync(l)
                }
              }
            }
          }
        }
      }
    }
  }
}

/** 영상 위 밀기: 위아래는 왼쪽 절반 = 밝기, 오른쪽 절반 = 음량. 가로 = 재생 위치 이동. 누르기는 플레이어로 넘긴다. */
private fun Modifier.swipeAdjust(
  enabled: Boolean,
  onStart: (left: Boolean) -> Unit,
  onDrag: (fraction: Float) -> Unit,
  onEnd: () -> Unit,
  onSeekDrag: (fraction: Float) -> Unit,
  onSeekEnd: () -> Unit,
): Modifier =
  if (!enabled) {
    this
  } else {
    pointerInput(Unit) {
      awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        // 위·아래 가장자리는 시스템 막대를 꺼내는 밀기라서 건드리지 않는다
        val edge = 32.dp.toPx()
        if (down.position.y < edge || down.position.y > size.height - edge) return@awaitEachGesture
        var active = false
        var seeking = false
        var startX = 0f
        var startY = 0f
        while (true) {
          val event = awaitPointerEvent(PointerEventPass.Initial)
          val change = event.changes.firstOrNull { it.id == down.id } ?: break
          if (!change.pressed) {
            if (active) change.consume()
            break
          }
          val dx = change.position.x - down.position.x
          val dy = change.position.y - down.position.y
          if (!active) {
            if (event.changes.size > 1) break
            if (abs(dx) > viewConfiguration.touchSlop && abs(dx) >= abs(dy)) {
              active = true
              seeking = true
              startX = change.position.x
            } else if (abs(dy) > viewConfiguration.touchSlop) {
              active = true
              startY = change.position.y
              onStart(down.position.x < size.width / 2f)
            }
          }
          if (active) {
            if (seeking) {
              // 가로 밀기 = 재생 위치 이동(화면 너비만큼 밀면 90초)
              onSeekDrag((change.position.x - startX) / size.width)
            } else {
              // 화면 높이의 80%를 밀면 0 → 100%
              onDrag((startY - change.position.y) / (size.height * 0.8f))
            }
            change.consume()
          }
        }
        if (active) { if (seeking) onSeekEnd() else onEnd() }
      }
    }
  }

@Composable
private fun VideoChip(icon: ImageVector, label: String, active: Boolean = false, onVideo: Boolean = false, onClick: () -> Unit) {
  val skin = LocalMacAmpSkin.current
  Row(
    modifier =
      Modifier
        .heightIn(min = 40.dp)
        .clip(CircleShape)
        // 영상 위에 겹칠 때는 밝은 장면에서도 보이게 어두운 바탕
        .background(if (active) skin.accent else if (onVideo) Color.Black.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.1f))
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(6.dp))
    Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1)
  }
}

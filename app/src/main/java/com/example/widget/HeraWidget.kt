package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.RemoteViews
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.MainActivity
import com.example.R
import com.example.playback.MacAmpPlaybackService
import com.google.common.util.concurrent.MoreExecutors

/** 홈 화면 위젯: 앨범 커버·제목·가수와 이전/재생·일시정지/다음 버튼. */
class HeraWidget : AppWidgetProvider() {

  override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
    render(context, lastState(context), null)
  }

  override fun onReceive(context: Context, intent: Intent) {
    val action = intent.action
    if (action !in COMMANDS) {
      super.onReceive(context, intent)
      return
    }
    // 서비스에 붙어 명령 하나만 보내고 끊는다
    val pending = goAsync()
    val app = context.applicationContext
    val token = SessionToken(app, ComponentName(app, MacAmpPlaybackService::class.java))
    val future = MediaController.Builder(app, token).buildAsync()
    val main = android.os.Handler(android.os.Looper.getMainLooper())
    future.addListener(
      {
        val controller = runCatching { future.get() }.getOrNull()
        fun done() {
          controller?.release()
          pending.finish()
        }
        fun run(c: MediaController) {
          when (action) {
            ACTION_PREV -> c.seekToPrevious()
            ACTION_NEXT -> c.seekToNext()
            else -> if (c.isPlaying) { c.pause(); return }
          }
          c.play()
        }
        when {
          controller == null -> done()
          controller.mediaItemCount > 0 -> { run(controller); done() }
          else -> {
            // 앱이 꺼져 있으면 서비스의 재생 목록이 비어 있다: 마지막 목록(없으면 최근 곡)을 되살린다
            Thread {
              val saved = runCatching { loadSaved(app) }.getOrNull()
              main.post {
                try {
                  if (saved != null && saved.items.isNotEmpty()) {
                    controller.setMediaItems(saved.items, saved.index, saved.positionMs)
                    controller.prepare()
                    run(controller)
                  }
                } finally {
                  done()
                }
              }
            }.start()
          }
        }
      },
      MoreExecutors.directExecutor(),
    )
  }

  data class State(val title: String?, val artist: String?, val art: String?, val playing: Boolean)

  companion object {
    private const val ACTION_PREV = "com.example.widget.PREV"
    private const val ACTION_TOGGLE = "com.example.widget.TOGGLE"
    private const val ACTION_NEXT = "com.example.widget.NEXT"
    private val COMMANDS = setOf(ACTION_PREV, ACTION_TOGGLE, ACTION_NEXT)
    private const val PREFS = "hera_widget"
    private const val QUEUE_FILE = "widget_queue.json"

    private var cachedArtKey: String? = null
    private var cachedArt: Bitmap? = null

    data class Saved(val items: List<androidx.media3.common.MediaItem>, val index: Int, val positionMs: Long)

    /** 재생 목록 사진 찍기: 플레이어 스레드에서 부른다. */
    fun snapshot(player: Player): Saved {
      val n = minOf(player.mediaItemCount, 3000)
      return Saved((0 until n).map { player.getMediaItemAt(it) }, player.currentMediaItemIndex, player.currentPosition)
    }

    /** 마지막 재생 목록을 파일로 남긴다(IO 스레드). */
    @Synchronized
    fun saveQueue(context: Context, s: Saved) {
      val arr = org.json.JSONArray()
      s.items.forEach { m ->
        val uri = m.localConfiguration?.uri ?: return@forEach
        arr.put(
          org.json.JSONObject()
            .put("id", m.mediaId)
            .put("uri", uri.toString())
            .put("t", m.mediaMetadata.title?.toString() ?: "")
            .put("a", m.mediaMetadata.artist?.toString() ?: "")
            .put("al", m.mediaMetadata.albumTitle?.toString() ?: "")
            .put("art", m.mediaMetadata.artworkUri?.toString() ?: ""),
        )
      }
      val json = org.json.JSONObject().put("index", s.index).put("pos", s.positionMs).put("items", arr)
      val f = java.io.File(context.filesDir, QUEUE_FILE)
      val tmp = java.io.File(context.filesDir, "$QUEUE_FILE.tmp")
      runCatching {
        tmp.writeText(json.toString())
        tmp.renameTo(f)
      }
    }

    /** 저장한 재생 목록, 없으면 최근에 들은 곡 순서(보관함 DB). 백그라운드 스레드에서 부른다. */
    private fun loadSaved(context: Context): Saved? {
      val f = java.io.File(context.filesDir, QUEUE_FILE)
      if (f.exists()) {
        val json = org.json.JSONObject(f.readText())
        val arr = json.optJSONArray("items")
        if (arr != null && arr.length() > 0) {
          val items =
            (0 until arr.length()).map { i ->
              val o = arr.getJSONObject(i)
              item(o.optString("id"), o.optString("uri"), o.optString("t"), o.optString("a"), o.optString("al"), o.optString("art"))
            }
          return Saved(items, json.optInt("index", 0).coerceIn(0, items.size - 1), json.optLong("pos", 0L).coerceAtLeast(0L))
        }
      }
      val tracks =
        kotlinx.coroutines.runBlocking { com.example.data.MacAmpDatabase.getInstance(context).trackDao().getAllTracksSnapshot() }
          .sortedWith(compareByDescending<com.example.data.TrackEntity> { it.lastPlayedAt }.thenBy { it.title })
          .take(500)
      if (tracks.isEmpty()) return null
      return Saved(tracks.map { item(it.id, it.uriString, it.title, it.artist, it.album, it.artworkUri ?: "") }, 0, 0L)
    }

    private fun item(id: String, uri: String, title: String, artist: String, album: String, art: String) =
      androidx.media3.common.MediaItem.Builder()
        .setMediaId(id)
        .setUri(uri)
        .setMediaMetadata(
          androidx.media3.common.MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(art.takeIf { it.isNotBlank() }?.let(Uri::parse))
            .build(),
        )
        .build()

    /** 플레이어 상태 읽기: 플레이어 스레드(메인)에서 부른다. */
    fun stateOf(player: Player): State {
      val md = player.mediaMetadata
      return State(
        title = md.title?.toString(),
        artist = md.artist?.toString(),
        art = md.artworkUri?.toString(),
        playing = player.isPlaying || (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING),
      )
    }

    /** 위젯 다시 그리기: 커버를 읽으므로 IO 스레드에서 부른다. */
    @Synchronized
    fun publish(context: Context, state: State) {
      context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        .putString("title", state.title)
        .putString("artist", state.artist)
        .putString("art", state.art)
        .putBoolean("playing", state.playing)
        .apply()
      render(context, state, loadArt(context, state.art))
    }

    private fun lastState(context: Context): State {
      val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      return State(p.getString("title", null), p.getString("artist", null), p.getString("art", null), false)
    }

    private fun loadArt(context: Context, uri: String?): Bitmap? {
      if (uri == null) return null
      if (uri == cachedArtKey) return cachedArt
      // 위젯은 다른 프로세스(런처)가 그리므로 작게 줄인 그림을 넘긴다(바인더 한도)
      val bmp =
        runCatching {
          val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
          context.contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it, null, opts) }
          var sample = 1
          while (maxOf(opts.outWidth, opts.outHeight) / (sample * 2) >= 192) sample *= 2
          val real = BitmapFactory.Options().apply { inSampleSize = sample }
          context.contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it, null, real) }
        }.getOrNull()
      cachedArtKey = uri
      cachedArt = bmp
      return bmp
    }

    private fun command(context: Context, action: String, code: Int): PendingIntent =
      PendingIntent.getBroadcast(
        context,
        code,
        Intent(context, HeraWidget::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    private fun render(context: Context, state: State, art: Bitmap?) {
      val manager = AppWidgetManager.getInstance(context)
      val ids = manager.getAppWidgetIds(ComponentName(context, HeraWidget::class.java))
      if (ids.isEmpty()) return
      val views = RemoteViews(context.packageName, R.layout.widget_hera)
      views.setTextViewText(R.id.w_title, state.title ?: context.getString(R.string.widget_idle_title))
      views.setTextViewText(R.id.w_artist, state.artist ?: context.getString(R.string.widget_idle_artist))
      if (art != null) views.setImageViewBitmap(R.id.w_art, art) else views.setImageViewResource(R.id.w_art, R.drawable.ic_macamp_logo)
      views.setImageViewResource(R.id.w_toggle, if (state.playing) R.drawable.ic_w_pause else R.drawable.ic_w_play)
      views.setContentDescription(
        R.id.w_toggle,
        context.getString(if (state.playing) R.string.widget_pause else R.string.widget_toggle),
      )
      val open =
        PendingIntent.getActivity(
          context,
          0,
          Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
      views.setOnClickPendingIntent(R.id.w_art, open)
      views.setOnClickPendingIntent(R.id.w_text, open)
      views.setOnClickPendingIntent(R.id.w_prev, command(context, ACTION_PREV, 1))
      views.setOnClickPendingIntent(R.id.w_toggle, command(context, ACTION_TOGGLE, 2))
      views.setOnClickPendingIntent(R.id.w_next, command(context, ACTION_NEXT, 3))
      manager.updateAppWidget(ids, views)
    }
  }
}
package com.example.download

import android.content.Context
import android.net.Uri
import app.instastyle.Dl
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

data class DlItem(
  val url: String,
  val title: String,
  val channel: String,
  val thumb: String,
  val duration: Long,
  val isPlaylist: Boolean,
  val count: Long,
  val src: String = "", // ytm 음원 · yt 영상 · sc 사운드클라우드 (검색할 때의 출처)
)

/** 재생목록·앨범을 펼친 곡 목록. */
data class DlExpand(
  val loading: Boolean = true,
  val tracks: List<DlItem> = emptyList(),
  val error: String = "",
)

/** 받을 형식 이름. mp3 는 소리만, mp4·mp4hi 는 영상. */
fun dlModeLabel(mode: String) = when (mode) { "mp4" -> "MP4 영상"; "mp4hi" -> "4K 영상"; else -> "MP3 음원" }
fun dlModeIsVideo(mode: String) = mode == "mp4" || mode == "mp4hi"

data class DlJob(
  val id: String,
  val url: String,
  val title: String,
  val thumb: String,
  val mode: String,
  val st: String, // wait run done error stop
  val msg: String,
  val p: Float,
)

data class DlState(
  val query: String = "",
  val src: String = "ytm", // ytm 음원 · yt 영상 · sc 사운드클라우드
  val mode: String = "mp3", // mp3 · mp4 · mp4hi
  val items: List<DlItem> = emptyList(),
  val next: String? = null,
  val busy: Boolean = false,
  val error: String = "",
  val jobs: List<DlJob> = emptyList(),
  val folderLabel: String = "",
  val folderSet: Boolean = false,
  val expanded: Map<String, DlExpand> = emptyMap(), // 펼친 재생목록 주소 → 곡 목록
)

/** 받기 상태를 앱이 켜져 있는 동안 들고 있는다(화면을 나갔다 와도 진행이 보이게). 엔진은 app.instastyle. */
object DlHub {
  private const val MAX_JOBS = 60
  private const val MAX_ITEMS = 200
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val _state = MutableStateFlow(DlState())
  val state: StateFlow<DlState> = _state
  private val gen = AtomicInteger()
  private var scanJob: Job? = null
  @Volatile private var appCtx: Context? = null

  /** 받기가 끝나 보관함 폴더를 다시 읽어야 할 때 불린다(MainActivity 가 연결). */
  @Volatile var onFolderChanged: ((Uri) -> Unit)? = null

  fun init(ctx: Context) {
    if (appCtx != null) return
    appCtx = ctx.applicationContext
    Dl.setListener { json -> onJob(json) }
    refreshFolder()
  }

  fun refreshFolder() {
    val c = appCtx ?: return
    val tree = c.getSharedPreferences("store", 0).getString("tree", null)
    _state.update { it.copy(folderSet = tree != null, folderLabel = if (tree != null) Dl.label(c) else "") }
  }

  fun setFolder(tree: Uri) {
    val c = appCtx ?: return
    Dl.setTree(c, tree.toString())
    refreshFolder()
  }

  fun setSrc(src: String) = _state.update { it.copy(src = src) }
  fun setMode(mode: String) = _state.update { it.copy(mode = mode) }

  fun search(q: String) {
    val query = q.trim()
    if (query.isEmpty()) return
    val my = gen.incrementAndGet()
    val src = _state.value.src
    _state.update { it.copy(query = query, items = emptyList(), next = null, busy = true, error = "", expanded = emptyMap()) }
    scope.launch {
      runCatching { parse(Dl.search(src, query)).let { (list, next) -> list.map { if (it.src.isEmpty()) it.copy(src = src) else it } to next } }
        .onSuccess { (items, next) ->
          if (gen.get() == my) _state.update { it.copy(items = items, next = next, busy = false, error = if (items.isEmpty()) "결과가 없습니다" else "") }
        }
        .onFailure { e ->
          if (gen.get() == my) _state.update { it.copy(busy = false, error = e.message ?: e.javaClass.simpleName) }
        }
    }
  }

  fun more() {
    val s = _state.value
    val token = s.next ?: return
    if (s.busy) return
    val my = gen.get()
    _state.update { it.copy(busy = true, next = null) }
    scope.launch {
      runCatching { parse(Dl.more(token)) }
        .onSuccess { (items, next) ->
          if (gen.get() == my) _state.update { st ->
            val merged = (st.items + items).distinctBy { it.url }.take(MAX_ITEMS)
            st.copy(items = merged, next = if (merged.size >= MAX_ITEMS) null else next, busy = false)
          }
        }
        .onFailure { e -> if (gen.get() == my) _state.update { it.copy(busy = false, error = e.message ?: "") } }
    }
  }

  /** 곡 하나 받기. 같은 주소·같은 형식이 이미 받는 중이거나 받았으면 건너뛴다. */
  fun get(item: DlItem, mode: String = _state.value.mode) {
    val c = appCtx ?: return
    if (item.src == "sc" && mode != "mp3") { get(item, "mp3"); return }   // 사운드클라우드는 영상이 없다
    if (item.isPlaylist) { getAll(item, mode); return }
    if (_state.value.jobs.any { it.url == item.url && it.mode == mode && it.st != "error" && it.st != "stop" }) return
    val id = "j" + System.currentTimeMillis().toString(36) + (0..9999).random().toString(36)
    val (m, q) = when (mode) { "mp4" -> "mp4" to 1080; "mp4hi" -> "mp4" to 2160; else -> "mp3" to 320 }
    val job = JSONObject().put("id", id).put("url", item.url).put("title", item.title).put("channel", item.channel)
      .put("thumb", item.thumb).put("duration", item.duration).put("mode", m).put("q", q)
    _state.update { s ->
      s.copy(jobs = (listOf(DlJob(id, item.url, item.title, item.thumb, mode, "wait", "기다리는 중", 0f)) + s.jobs).take(MAX_JOBS))
    }
    Dl.enqueue(c, job.toString())
  }

  /** 앨범·재생목록 전체 받기: 펼쳐 둔 곡이 있으면 그것을, 없으면 새로 풀어서 곡마다 대기열에 넣는다. */
  fun getAll(item: DlItem, mode: String = _state.value.mode) {
    val loaded = _state.value.expanded[item.url]?.takeIf { !it.loading && it.tracks.isNotEmpty() }?.tracks
    if (loaded != null) { loaded.forEach { get(it, mode) }; return }
    scope.launch {
      runCatching { tracksOf(item) }
        .onSuccess { list -> list.forEach { get(it, mode) } }
        .onFailure { e -> _state.update { it.copy(error = e.message ?: "") } }
    }
  }

  /** 재생목록·앨범을 눌렀을 때: 안에 든 곡을 펼치거나(처음이면 불러와서) 다시 접는다. */
  fun toggleExpand(item: DlItem) {
    if (!item.isPlaylist) return
    if (_state.value.expanded.containsKey(item.url)) {
      _state.update { it.copy(expanded = it.expanded - item.url) }
      return
    }
    val my = gen.get()
    _state.update { it.copy(expanded = it.expanded + (item.url to DlExpand())) }
    scope.launch {
      runCatching { tracksOf(item) }
        .onSuccess { list ->
          if (gen.get() == my) _state.update { s ->
            if (!s.expanded.containsKey(item.url)) s
            else s.copy(expanded = s.expanded + (item.url to DlExpand(false, list, if (list.isEmpty()) "곡이 없습니다" else "")))
          }
        }
        .onFailure { e ->
          if (gen.get() == my) _state.update { s ->
            if (!s.expanded.containsKey(item.url)) s
            else s.copy(expanded = s.expanded + (item.url to DlExpand(false, emptyList(), e.message ?: "불러오지 못했습니다")))
          }
        }
    }
  }

  /** 재생목록 주소를 풀어 곡 목록으로. 곡은 부모의 출처(음원/영상)를 물려받는다. */
  private fun tracksOf(item: DlItem): List<DlItem> {
    val src = item.src.ifEmpty { _state.value.src }
    return parse(Dl.search(src, item.url)).first.filter { !it.isPlaylist }.distinctBy { it.url }.map { it.copy(src = src) }
  }

  fun cancel(id: String) = Dl.cancel(id)

  fun clearFinished() = _state.update { s -> s.copy(jobs = s.jobs.filter { it.st == "wait" || it.st == "run" }) }

  private fun onJob(json: String) {
    val o = JSONObject(json)
    val id = o.getString("id")
    val st = o.getString("st")
    _state.update { s ->
      s.copy(jobs = s.jobs.map { j ->
        if (j.id == id) j.copy(st = st, msg = o.optString("msg"), p = o.optDouble("p", 0.0).toFloat()) else j
      })
    }
    if (st == "done") scheduleScan()
  }

  /** 마지막 완료 뒤 2초 조용하면 보관함 폴더를 한 번만 다시 읽는다. */
  private fun scheduleScan() {
    scanJob?.cancel()
    scanJob = scope.launch {
      delay(2000)
      val c = appCtx ?: return@launch
      val tree = c.getSharedPreferences("store", 0).getString("tree", null) ?: return@launch
      onFolderChanged?.invoke(Uri.parse(tree))
    }
  }

  private fun parse(json: String): Pair<List<DlItem>, String?> {
    val o = JSONObject(json)
    val arr = o.optJSONArray("items")
    val items = buildList {
      if (arr != null) for (i in 0 until arr.length()) {
        val x = arr.getJSONObject(i)
        add(
          DlItem(
            url = x.getString("url"),
            title = x.optString("title"),
            channel = x.optString("channel"),
            thumb = x.optString("thumb"),
            duration = x.optLong("duration", 0),
            isPlaylist = x.optString("kind") == "playlist",
            count = x.optLong("count", 0),
            src = x.optString("src"),
          ),
        )
      }
    }
    val next = if (o.isNull("next")) null else o.optString("next").ifEmpty { null }
    return items to next
  }
}

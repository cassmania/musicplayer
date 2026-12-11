package com.example.wifisync

import android.content.Context
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.provider.OpenableColumns
import com.example.data.MusicRepository
import com.example.model.PlaylistItem
import com.example.model.TrackItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.net.Inet4Address
import java.util.concurrent.Executors

/** 같은 와이파이에서 찾은 헤라 */
data class HeraDevice(val name: String, val host: String, val port: Int)

/**
 * 폰연결 방식: 같은 와이파이의 헤라를 자동으로 찾는다(안드로이드 NSD, 추가 권한 필요 없음).
 */
class HeraDiscovery(context: Context) {
  private val nsd = context.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
  private val executor = Executors.newSingleThreadExecutor()
  private val _devices = MutableStateFlow<List<HeraDevice>>(emptyList())
  val devices: StateFlow<List<HeraDevice>> = _devices
  private var discovery: NsdManager.DiscoveryListener? = null
  private val infoCallbacks = mutableMapOf<String, NsdManager.ServiceInfoCallback>()

  fun start() {
    if (discovery != null) return
    val l =
      object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(serviceType: String) {}
        override fun onDiscoveryStopped(serviceType: String) {}
        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}

        override fun onServiceFound(service: NsdServiceInfo) {
          val name = service.serviceName
          synchronized(infoCallbacks) { if (name in infoCallbacks) return }
          val cb =
            object : NsdManager.ServiceInfoCallback {
              override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {}
              override fun onServiceInfoCallbackUnregistered() {}
              override fun onServiceLost() {
                _devices.value = _devices.value.filterNot { it.name == name }
              }
              override fun onServiceUpdated(info: NsdServiceInfo) {
                val host =
                  info.hostAddresses.firstOrNull { it is Inet4Address }?.hostAddress
                    ?: info.hostAddresses.firstOrNull()?.hostAddress
                    ?: return
                val d = HeraDevice(name, host, info.port)
                _devices.value = (_devices.value.filterNot { it.name == name } + d).sortedBy { it.name }
              }
            }
          synchronized(infoCallbacks) { infoCallbacks[name] = cb }
          runCatching { nsd.registerServiceInfoCallback(service, executor, cb) }
        }

        override fun onServiceLost(service: NsdServiceInfo) {
          _devices.value = _devices.value.filterNot { it.name == service.serviceName }
        }
      }
    discovery = l
    runCatching { nsd.discoverServices(HeraWifi.NSD_TYPE, NsdManager.PROTOCOL_DNS_SD, l) }
  }

  fun stop() {
    discovery?.let { runCatching { nsd.stopServiceDiscovery(it) } }
    discovery = null
    synchronized(infoCallbacks) {
      infoCallbacks.values.forEach { runCatching { nsd.unregisterServiceInfoCallback(it) } }
      infoCallbacks.clear()
    }
  }
}

/** 마지막으로 연결한 헤라(이름·주소·PIN)를 기억한다. 같은 이름의 헤라를 다시 찾으면 PC 의 바뀐 IP 를 따라간다 */
object HeraWifiPrefs {
  private const val FILE = "hera_wifi"

  data class Saved(val name: String = "", val address: String = "", val pin: String = "")

  fun load(context: Context): Saved {
    val p = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    return Saved(p.getString("name", "").orEmpty(), p.getString("address", "").orEmpty(), p.getString("pin", "").orEmpty())
  }

  fun save(context: Context, saved: Saved) {
    context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
      .putString("name", saved.name)
      .putString("address", saved.address)
      .putString("pin", saved.pin)
      .apply()
  }

  /** 찾은 헤라 가운데 기억한 헤라(이름이 같은 것). 기억한 이름이 없고 헤라가 하나뿐이면 그 헤라 */
  fun pick(devices: List<HeraDevice>, savedName: String): HeraDevice? =
    if (savedName.isNotBlank()) devices.firstOrNull { it.name == savedName }
    else devices.singleOrNull()
}

/** 무엇을 보낼지 */
data class SendPlan(
  val includeFavorites: Boolean,
  val playlistNames: List<String>,
  val extraTracks: List<TrackItem> = emptyList(),
  /** false 면 즐겨찾기·재생목록 곡은 파일을 안 보내고 목록만 맞춘다(골라 보낸 곡·폴더는 늘 파일을 보냄) */
  val sendFiles: Boolean = true,
  /** 헤라에서도 곡·재생 순서를 똑같이 맞출 재생목록 이름(예: 애청곡) */
  val exactPlaylists: List<String> = emptyList(),
  /** 폴더 단위로 고른 곡: 곡 ID → 헤라에서 저장할 하위 폴더 이름 */
  val folderOf: Map<String, String> = emptyMap(),
)

data class SendProgress(
  val stage: String = "",
  val done: Int = 0,
  val total: Int = 0,
  val currentTitle: String = "",
  val fileBytes: Long = 0,
  val fileTotal: Long = 0,
  val finished: Boolean = false,
  val error: String? = null,
  val summary: String = "",
  val failedSongs: List<String> = emptyList(),
)

/** 쿠팡 뮤직 플레이어 → 헤라 보내기 */
class HeraWifiSender(context: Context) {
  private val app = context.applicationContext
  private val _progress = MutableStateFlow(SendProgress())
  val progress: StateFlow<SendProgress> = _progress

  fun reset() {
    _progress.value = SendProgress()
  }

  suspend fun send(
    host: String,
    port: Int,
    pin: String,
    plan: SendPlan,
    allTracks: List<TrackItem>,
    playlists: List<PlaylistItem>,
  ) = withContext(Dispatchers.IO) {
    val client = HeraWifiClient(host.trim(), port, pin.trim())
    try {
      _progress.value = SendProgress(stage = "헤라에 연결하는 중")
      val hello = client.hello()
      if (hello.app != "hera-music") throw IllegalStateException("이 주소는 헤라 뮤직 플레이어가 아니에요")
      client.checkPin()

      val byId = allTracks.associateBy { it.id }
      val favorites = if (plan.includeFavorites) allTracks.filter { it.isFavorite }.let { favs ->
        // 즐겨찾기 폴더 순서가 있으면 그 순서대로
        val order = playlists.firstOrNull { it.name == MusicRepository.SYSTEM_FOLDER_FAVORITES }?.trackIds.orEmpty()
        val ordered = order.mapNotNull { byId[it] }.filter { it.isFavorite }
        (ordered + favs).distinctBy { it.id }
      } else emptyList()
      val chosenLists = plan.playlistNames.mapNotNull { n -> playlists.firstOrNull { it.name == n } }
      val listTracks = chosenLists.associate { pl -> pl.name to pl.trackIds.mapNotNull { byId[it] } }
      val everything = (favorites + listTracks.values.flatten() + plan.extraTracks).distinctBy { it.id }
      if (everything.isEmpty()) throw IllegalStateException("보낼 곡이 없어요")
      val extraIds = plan.extraTracks.mapTo(HashSet()) { it.id }

      _progress.value = SendProgress(stage = "헤라에 이미 있는 곡 확인 중", total = everything.size)
      val infos = everything.associate { it.id to toSongInfo(it).copy(folder = SongMatcher.safeFolderName(plan.folderOf[it.id].orEmpty())) }
      val need = client.check(infos.values.toList()).need.toSet()
      val toSend = everything.filter { it.id in need && (plan.sendFiles || it.id in extraIds) }

      val failed = mutableListOf<String>()
      var sentCount = 0
      // 헤라가 '이미 있는 곡'이라며 저장하지 않은 곡(보냈다고 세지 않는다)
      val skipped = mutableListOf<String>()
      toSend.forEachIndexed { i, t ->
        currentCoroutineContext().ensureActive()
        val info = infos.getValue(t.id)
        _progress.value =
          SendProgress(stage = "파일 보내는 중", done = i, total = toSend.size, currentTitle = "${t.artist} - ${t.title}")
        val result =
          runCatching {
            val size = fileSize(t.uriString)
            if (size <= 0) throw IllegalStateException("파일을 찾을 수 없어요")
            client.upload(info.copy(size = size), size, { openTrack(t.uriString) }) { sent, total ->
              _progress.value = _progress.value.copy(fileBytes = sent, fileTotal = total)
            }
          }
        result.exceptionOrNull()?.let { if (it is HeraWifiClient.HeraHttpException && (it.code == 401 || it.code == 429)) throw it }
        val r = result.getOrNull()
        if (r?.ok == true && r.duplicate) skipped.add("${t.artist} - ${t.title}")
        else if (r?.ok == true) sentCount++
        else failed.add("${t.artist} - ${t.title} (${r?.message ?: result.exceptionOrNull()?.message ?: "실패"})")
      }

      // 즐겨찾기·재생목록을 고르지 않고 곡·폴더만 보냈으면 목록 맞추기는 건너뛴다
      val doSync = plan.includeFavorites || chosenLists.isNotEmpty()
      val sync =
        if (!doSync) SyncResult()
        else {
          _progress.value = SendProgress(stage = "애청곡·즐겨찾기 맞추는 중", done = toSend.size, total = toSend.size)
          client.sync(
            SyncRequest(
              favorites = favorites.map { infos.getValue(it.id) },
              playlists = listTracks.mapValues { (_, ts) -> ts.map { infos.getValue(it.id) } },
              playlistOrder = chosenLists.map { it.name },
              exactPlaylists = plan.exactPlaylists.filter { n -> chosenLists.any { it.name == n } },
            ),
          )
        }
      val exactSet = plan.exactPlaylists.toSet()
      val listsText = sync.playlistMatched.entries.joinToString(" · ") { "${it.key} ${it.value}곡" + if (it.key in exactSet) "(순서까지)" else "" }
      val summary = buildString {
        append("헤라에 새로 저장 ${sentCount}곡\n")
        val already = everything.size - need.size + skipped.size
        if (already > 0) append("헤라에 이미 있어 저장 안 함 ${already}곡\n")
        if (plan.includeFavorites) append("즐겨찾기 ${sync.favoritesMatched}곡 맞춤\n")
        if (listsText.isNotBlank()) append("$listsText 맞춤\n")
        if (sync.missingSongs.isNotEmpty()) append("헤라에 없어 빠진 곡 ${sync.missingSongs.size}곡\n")
        if (failed.isNotEmpty()) append("보내기 실패 ${failed.size}곡")
      }.trim()
      _progress.value =
        SendProgress(
          stage = "끝",
          done = toSend.size,
          total = toSend.size,
          finished = true,
          summary = summary,
          failedSongs = failed + sync.missingSongs.map { "$it (헤라에 파일 없음)" } + skipped.map { "$it (헤라에 이미 있음)" },
        )
    } catch (e: CancellationException) {
      _progress.value = _progress.value.copy(finished = true, error = "멈췄어요")
      throw e
    } catch (e: Exception) {
      val msg =
        when {
          e is java.net.ConnectException || e is java.net.SocketTimeoutException ->
            "헤라에 연결하지 못했어요. 두 폰이 같은 와이파이인지, 헤라의 '와이파이로 받기' 화면이 켜져 있는지 확인해 주세요"
          else -> e.message ?: "알 수 없는 오류"
        }
      _progress.value = _progress.value.copy(finished = true, error = msg)
    }
  }

  private fun toSongInfo(t: TrackItem): SongInfo {
    val ext =
      (Uri.parse(t.uriString).lastPathSegment ?: t.uriString).substringAfterLast('.', "").lowercase().takeIf { it.length in 2..4 }
        ?: displayName(t.uriString)?.substringAfterLast('.', "")?.lowercase()?.takeIf { it.length in 2..4 }
        ?: "mp3"
    val artistKnown = t.artist.isNotBlank() && !SongMatcher.isUnknownArtist(t.artist)
    val base = (if (artistKnown) "${t.artist} - ${t.title}" else t.title.ifBlank { "music" }).replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(120)
    return SongInfo(
      key = t.id,
      title = t.title,
      artist = t.artist,
      album = t.album,
      genre = t.genre,
      durationMs = t.durationMs,
      fileName = "$base.$ext",
    )
  }

  private fun isFilePath(s: String) = s.startsWith("/") || s.startsWith("file:")

  private fun openTrack(uriString: String): InputStream =
    if (isFilePath(uriString)) FileInputStream(uriString.removePrefix("file://"))
    else app.contentResolver.openInputStream(Uri.parse(uriString)) ?: throw IllegalStateException("파일을 열지 못했어요")

  private fun fileSize(uriString: String): Long {
    if (isFilePath(uriString)) return File(uriString.removePrefix("file://")).length()
    val uri = Uri.parse(uriString)
    runCatching {
      app.contentResolver.openFileDescriptor(uri, "r")?.use { if (it.statSize > 0) return it.statSize }
    }
    runCatching {
      app.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst() && !c.isNull(0)) return c.getLong(0)
      }
    }
    return -1L
  }

  private fun displayName(uriString: String): String? =
    runCatching {
      app.contentResolver.query(Uri.parse(uriString), arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
      }
    }.getOrNull()
}

package com.example.wifisync

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import com.example.data.MacAmpDatabase
import com.example.data.MusicRepository
import com.example.data.SettingsStore
import com.example.model.TrackItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.InputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap

/**
 * 헤라 쪽 '와이파이로 받기'.
 *  - 받은 파일은 폰의 Music/HeraTransfer 폴더에 저장되고(파일 관리자에서도 보임) 헤라 라이브러리에 바로 들어간다.
 *  - 애청곡·즐겨찾기는 곡 제목·가수·길이로 짝을 찾아 맞춘다(헤라에 있던 곡·목록은 지우지 않음).
 */
class HeraReceiverAndroid(context: Context) : HeraReceiverBackend {
  private val app = context.applicationContext
  private val repo = MusicRepository(app, MacAmpDatabase.getInstance(app), SettingsStore(app))

  /** 이번에 받은 곡: 보내는 쪽 곡 ID → 헤라 곡 ID */
  private val received = ConcurrentHashMap<String, String>()
  private val logs = ArrayDeque<ReceiveLog>()
  private val _logFlow = MutableStateFlow<List<ReceiveLog>>(emptyList())
  val logFlow: StateFlow<List<ReceiveLog>> = _logFlow

  val deviceName: String by lazy {
    runCatching { Settings.Global.getString(app.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull()
      ?.takeIf { it.isNotBlank() }
      ?: "${Build.MANUFACTURER} ${Build.MODEL}"
  }

  private fun log(text: String, ok: Boolean = true) {
    synchronized(logs) {
      logs.addLast(ReceiveLog(System.currentTimeMillis(), text, ok))
      while (logs.size > 60) logs.removeFirst()
      _logFlow.value = logs.toList()
    }
  }

  private fun tracks(): List<TrackItem> = runBlocking(Dispatchers.IO) { repo.tracksFlow.first() }

  private fun index(list: List<TrackItem>) =
    SongIndex(list, { it.id }, { it.title }, { it.artist }, { it.durationMs })

  override fun hello() = HelloInfo(device = deviceName, trackCount = tracks().size)

  override fun status() = StatusInfo(deviceName, tracks().size, synchronized(logs) { logs.toList() })

  override fun check(request: CheckRequest): CheckResponse {
    val idx = index(tracks())
    val need = mutableListOf<String>()
    var have = 0
    request.songs.forEach { song ->
      val id = idx.findId(song)
      if (id != null) {
        received[song.key] = id
        have++
      } else {
        need.add(song.key)
      }
    }
    log("확인: ${request.songs.size}곡 중 ${have}곡은 이미 있음, ${need.size}곡 받기 예정")
    return CheckResponse(need, have)
  }

  override fun receiveFile(info: SongInfo, input: InputStream, length: Long): UploadResult {
    // 이미 있는 곡이면 파일을 저장하지 않는다(웹에서 같은 파일을 또 올린 경우)
    if (info.title.isNotBlank()) {
      index(tracks()).findId(info)?.let { existing ->
        if (info.key.isNotBlank()) received[info.key] = existing
        log("이미 있음: ${info.title}")
        return UploadResult(true, "이미 있는 곡", existing, duplicate = true)
      }
    }
    val name = HeraWifiServer.safeFileName(info.fileName.ifBlank { "${info.artist} - ${info.title}.mp3" })
    val ext = name.substringAfterLast('.', "").lowercase()
    if (".$ext" !in com.example.data.AUDIO_EXTENSIONS) {
      log("음악 파일이 아니라 건너뜀: $name", ok = false)
      return UploadResult(false, "음악 파일(mp3·flac·m4a 등)만 받을 수 있어요")
    }
    // 폴더 단위로 보낸 곡은 Music/HeraTransfer/폴더이름 에 둔다
    val sub = SongMatcher.safeFolderName(info.folder)
    val relPath = Environment.DIRECTORY_MUSIC + "/" + HeraWifi.TRANSFER_FOLDER + (if (sub.isNotEmpty()) "/$sub" else "")
    val resolver = app.contentResolver
    val values =
      ContentValues().apply {
        put(MediaStore.Audio.Media.DISPLAY_NAME, name)
        put(MediaStore.Audio.Media.MIME_TYPE, mimeOf(ext))
        put(MediaStore.Audio.Media.RELATIVE_PATH, relPath)
        put(MediaStore.Audio.Media.IS_PENDING, 1)
      }
    val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val uri: Uri = resolver.insert(collection, values) ?: return UploadResult(false, "폰 저장 공간에 파일을 만들지 못했어요").also {
      log("저장 실패: $name", ok = false)
    }
    try {
      var copied = 0L
      resolver.openOutputStream(uri)?.use { out ->
        val buf = ByteArray(128 * 1024)
        while (true) {
          val n = input.read(buf)
          if (n < 0) break
          out.write(buf, 0, n)
          copied += n
        }
      } ?: throw IllegalStateException("저장 공간을 열지 못했어요")
      if (copied != length) throw IllegalStateException("파일이 중간에 끊겼어요(${copied}/${length})")
      resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
    } catch (e: Exception) {
      runCatching { resolver.delete(uri, null, null) }
      log("받기 실패: $name (${e.message})", ok = false)
      return UploadResult(false, e.message ?: "받기 실패")
    }

    // 헤라 라이브러리에 넣기(앱의 '파일 골라 넣기'와 같은 방법 → 곡 ID = uri_주소해시)
    val added = runBlocking(Dispatchers.IO) { repo.importAudioUris(listOf(uri), sub.ifEmpty { HeraWifi.TRANSFER_FOLDER }) }
    val trackId = "uri_${uri.toString().hashCode()}"
    if (added == 0) {
      runCatching { resolver.delete(uri, null, null) }
      log("재생할 수 없는 파일이라 지움: $name", ok = false)
      return UploadResult(false, "재생할 수 없는 파일이에요")
    }
    // 쿠팡 쪽에서 고친 제목·가수를 그대로 쓴다(파일 태그와 다를 수 있어서)
    if (info.title.isNotBlank()) {
      runBlocking(Dispatchers.IO) {
        repo.updateTrackTags(
          trackId = trackId,
          title = info.title,
          artist = info.artist,
          album = info.album.ifBlank { HeraWifi.TRANSFER_FOLDER },
          genre = info.genre.ifBlank { "Unknown" },
        )
      }
    }
    if (info.key.isNotBlank()) received[info.key] = trackId
    log("받음: ${info.title.ifBlank { name }}")
    return UploadResult(true, "받음", trackId)
  }

  override fun sync(request: SyncRequest): SyncResult {
    val list = tracks()
    val byId = list.associateBy { it.id }
    val idx = index(list)
    fun resolve(song: SongInfo): String? = received[song.key]?.takeIf { it in byId } ?: idx.findId(song)

    val missing = linkedSetOf<String>()
    // 1) 즐겨찾기(하트)
    val favIds = mutableListOf<String>()
    request.favorites.forEach { s ->
      val id = resolve(s)
      if (id == null) missing.add(label(s)) else if (id !in favIds) favIds.add(id)
    }
    runBlocking(Dispatchers.IO) {
      favIds.forEach { id -> if (byId[id]?.isFavorite == false) repo.toggleFavorite(id) }
      // 즐겨찾기 폴더 순서를 쿠팡과 같게
      if (favIds.isNotEmpty()) repo.createPlaylist(MusicRepository.SYSTEM_FOLDER_FAVORITES, favIds)
    }
    // 2) 재생목록(애청곡 등). 같은 이름이 있으면 거기에 더하고, 없으면 만든다
    val matched = linkedMapOf<String, Int>()
    val names = request.playlistOrder.ifEmpty { request.playlists.keys.toList() }
    runBlocking(Dispatchers.IO) {
      names.forEach { name ->
        if (name == MusicRepository.SYSTEM_FOLDER_FAVORITES) return@forEach // 위에서 처리
        val songs = request.playlists[name].orEmpty()
        val ids = mutableListOf<String>()
        songs.forEach { s ->
          val id = resolve(s)
          if (id == null) missing.add(label(s)) else if (id !in ids) ids.add(id)
        }
        // 하나도 못 찾았으면(파일이 아직 없을 때) 헤라 목록을 비우지 않는다
        if (ids.isNotEmpty() || songs.isEmpty()) {
          if (name in request.exactPlaylists) repo.setPlaylistExactly(name, ids) // 곡·순서를 보낸 그대로
          else repo.createPlaylist(name, ids)
        }
        matched[name] = ids.size
      }
    }
    val result =
      SyncResult(
        ok = true,
        favoritesMatched = favIds.size,
        favoritesMissing = request.favorites.size - favIds.size,
        playlistMatched = matched,
        missingSongs = missing.take(200),
        message = if (missing.isEmpty()) "모두 맞췄어요" else "${missing.size}곡은 헤라에 파일이 없어 빠졌어요",
      )
    log("맞춤 완료: 즐겨찾기 ${favIds.size}곡, " + matched.entries.joinToString { "${it.key} ${it.value}곡" })
    return result
  }

  private fun label(s: SongInfo) = if (s.artist.isBlank()) s.title.ifBlank { s.fileName } else "${s.artist} - ${s.title}"

  private fun mimeOf(ext: String) =
    when (ext) {
      "mp3" -> "audio/mpeg"
      "flac" -> "audio/flac"
      "m4a", "m4b", "mp4", "aac" -> "audio/mp4"
      "wav" -> "audio/x-wav"
      "ogg", "oga" -> "audio/ogg"
      "opus" -> "audio/opus"
      "webm" -> "audio/webm"
      "mka" -> "audio/x-matroska"
      "3gp" -> "audio/3gpp"
      "amr" -> "audio/amr"
      else -> "audio/*"
    }

  companion object {
    /** 이 폰의 와이파이 주소(핫스팟을 켠 폰이면 핫스팟 주소). 와이파이(wlan)를 먼저 고른다. */
    fun localIpAddresses(): List<String> =
      runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
          .filter { it.isUp && !it.isLoopback && !it.isVirtual }
          .sortedBy { if (it.name.startsWith("wlan") || it.name.startsWith("ap") || it.name.startsWith("swlan")) 0 else 1 }
          .flatMap { ni -> ni.inetAddresses.toList().filterIsInstance<Inet4Address>().filter { it.isSiteLocalAddress }.map { it.hostAddress ?: "" } }
          .filter { it.isNotBlank() }
          .distinct()
      }.getOrDefault(emptyList())
  }
}

/** 받기를 켜고 끄는 묶음: 서버 + 같은 와이파이 기기에게 '여기 헤라 있어요' 알리기(NSD) */
class HeraReceiveSession(context: Context) {
  private val app = context.applicationContext
  val backend = HeraReceiverAndroid(app)
  val pin: String = HeraWifiServer.newPin()
  private val server = HeraWifiServer(backend, pin)
  private val nsd = app.getSystemService(Context.NSD_SERVICE) as NsdManager
  private var regListener: NsdManager.RegistrationListener? = null
  var port: Int = HeraWifi.PORT
    private set

  fun start(): Result<Int> =
    runCatching {
      port = server.start()
      val info =
        NsdServiceInfo().apply {
          serviceName = "Hera · " + backend.deviceName
          serviceType = HeraWifi.NSD_TYPE
          setPort(port)
        }
      val l =
        object : NsdManager.RegistrationListener {
          override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {}
          override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
          override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
          override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
      runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, l) }.onSuccess { regListener = l }
      port
    }

  fun stop() {
    regListener?.let { runCatching { nsd.unregisterService(it) } }
    regListener = null
    server.stop()
  }
}

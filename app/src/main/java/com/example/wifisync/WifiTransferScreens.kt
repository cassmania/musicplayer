package com.example.wifisync

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.data.MusicRepository
import com.example.model.PlaylistItem
import com.example.model.TrackItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

/**
 * 설정 > 음악 전송 을 누르면 나오는 첫 화면.
 *  1) 카카오톡 등으로 보내기(원래 기능)
 *  2) 와이파이로 헤라에 보내기(쿠팡 뮤직 플레이어에서 사용)
 *  3) 와이파이로 받기(헤라 뮤직 플레이어에서 사용)
 */
@Composable
fun WifiTransferHubDialog(
  tracks: List<TrackItem>,
  playlists: List<PlaylistItem>,
  initialId: String?,
  onDismiss: () -> Unit,
  onShareFiles: (List<TrackItem>) -> Unit,
) {
  var mode by remember { mutableStateOf(0) }
  when (mode) {
    1 -> com.example.ui.screens.TransferMusicDialog(tracks = tracks, initialId = initialId, onDismiss = onDismiss, onSend = onShareFiles)
    2 -> HeraSendDialog(tracks = tracks, playlists = playlists, onDismiss = onDismiss)
    3 -> HeraReceiveDialog(onDismiss = onDismiss)
    else ->
      AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("음악 전송") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            HubRow(Icons.Rounded.Share, "카카오톡 등으로 보내기", "곡을 골라 파일을 공유합니다") { mode = 1 }
            HubRow(Icons.Rounded.Wifi, "와이파이로 헤라에 보내기", "애청곡 순서 맞추기, 곡·폴더 골라 보내기 (헤라 PC판·폰판)") { mode = 2 }
            HubRow(Icons.Rounded.Download, "와이파이로 받기 (헤라)", "이 폰이 받는 쪽일 때. 다른 폰이나 PC 인터넷 창에서 음악을 넣을 수 있어요") { mode = 3 }
          }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
      )
  }
}

@Composable
private fun HubRow(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
  Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(26.dp))
    Column(Modifier.padding(start = 14.dp)) {
      Text(title, fontWeight = FontWeight.SemiBold)
      Text(sub, style = MaterialTheme.typography.bodySmall)
    }
  }
}

// ---------------------------------------------------------------- 보내기(쿠팡 쪽)

@Composable
fun HeraSendDialog(
  tracks: List<TrackItem>,
  playlists: List<PlaylistItem>,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val sender = remember { HeraWifiSender(context) }
  val discovery = remember { HeraDiscovery(context) }
  DisposableEffect(Unit) {
    discovery.start()
    onDispose { discovery.stop() }
  }
  val devices by discovery.devices.collectAsState()
  val progress by sender.progress.collectAsState()

  val favCount = remember(tracks) { tracks.count { it.isFavorite } }
  // 즐겨찾기 폴더는 '즐겨찾기' 칸에서 따로 맞추므로 목록에서 뺀다
  val lists = remember(playlists) { playlists.filter { it.name != MusicRepository.SYSTEM_FOLDER_FAVORITES } }
  var includeFav by remember { mutableStateOf(true) }
  val pickedLists = remember { mutableStateListOf<String>().apply { if (playlists.any { it.name == MusicRepository.SYSTEM_FOLDER_BELOVED }) add(MusicRepository.SYSTEM_FOLDER_BELOVED) } }
  // 고른 재생목록은 헤라에서도 곡·재생 순서를 똑같이(기본 켬)
  var exactOrder by remember { mutableStateOf(true) }
  var sendFiles by remember { mutableStateOf(true) }

  // 파일 단위·폴더 단위 보내기
  val pickedTrackIds = remember { mutableStateListOf<String>() }
  val pickedFolders = remember { mutableStateListOf<String>() }
  val deviceFiles = remember { mutableStateListOf<TrackItem>() }
  val deviceFolders = remember { mutableStateListOf<Pair<String, List<TrackItem>>>() }
  var scanning by remember { mutableStateOf(false) }
  val libFolders = remember(tracks) { tracks.filter { it.folderName.isNotBlank() }.groupBy { it.folderName }.toSortedMap(String.CASE_INSENSITIVE_ORDER) }

  val pickFiles =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
      if (uris.isEmpty()) return@rememberLauncherForActivityResult
      scanning = true
      scope.launch {
        val got = withContext(Dispatchers.IO) { DeviceAudio.fromDocuments(context, uris) }
        val have = deviceFiles.map { it.id }.toSet()
        deviceFiles.addAll(got.filter { it.id !in have })
        scanning = false
      }
    }
  val pickTree =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri == null) return@rememberLauncherForActivityResult
      scanning = true
      scope.launch {
        val got = withContext(Dispatchers.IO) { runCatching { DeviceAudio.fromTree(context, uri) }.getOrNull() }
        if (got != null && got.second.isNotEmpty()) {
          deviceFolders.removeAll { it.first == got.first }
          deviceFolders.add(got)
        }
        scanning = false
      }
    }

  val folderTrackCount = pickedFolders.sumOf { libFolders[it]?.size ?: 0 } + deviceFolders.sumOf { it.second.size }
  val fileCount = pickedTrackIds.size + deviceFiles.size
  val hasExtras = fileCount > 0 || folderTrackCount > 0

  // 0 고르기, 1 연결, 2 보내는 중/결과, 10 곡 고르기, 11 폴더 고르기
  var step by remember { mutableStateOf(0) }
  var query by remember { mutableStateOf("") }
  // 마지막에 쓴 헤라 주소·PIN 을 불러온다(헤라 PC 의 IP 가 바뀌면 같은 이름의 헤라를 찾아 새 주소로 바꾼다)
  val saved = remember { HeraWifiPrefs.load(context) }
  var address by remember { mutableStateOf(saved.address) }
  var pin by remember { mutableStateOf(saved.pin) }
  var deviceName by remember { mutableStateOf(saved.name) }
  var savedNote by remember { mutableStateOf("") }
  LaunchedEffect(devices) {
    val d = HeraWifiPrefs.pick(devices, deviceName) ?: return@LaunchedEffect
    val value = "${d.host}:${d.port}"
    if (address != value) {
      address = value
      if (deviceName.isNotBlank()) savedNote = "헤라 PC 주소가 바뀌어 새 주소($value)로 맞췄어요"
    }
    deviceName = d.name
  }
  fun saveHera(note: String) {
    HeraWifiPrefs.save(context, HeraWifiPrefs.Saved(deviceName, address, pin))
    savedNote = note
  }
  // 보내기에 성공하면 그 주소·PIN 을 기억한다
  LaunchedEffect(progress.finished, progress.error) {
    if (step == 2 && progress.finished && progress.error == null && progress.summary.isNotBlank()) saveHera("")
  }
  var job by remember { mutableStateOf<Job?>(null) }
  val running = step == 2 && !progress.finished

  fun buildPlan(): SendPlan {
    val byId = tracks.associateBy { it.id }
    val folderOf = linkedMapOf<String, String>()
    val extra = mutableListOf<TrackItem>()
    pickedTrackIds.mapNotNullTo(extra) { byId[it] }
    extra.addAll(deviceFiles)
    pickedFolders.forEach { f -> libFolders[f].orEmpty().forEach { t -> extra.add(t); folderOf[t.id] = f } }
    deviceFolders.forEach { (f, ts) -> ts.forEach { t -> extra.add(t); folderOf[t.id] = f } }
    return SendPlan(
      includeFavorites = includeFav,
      playlistNames = pickedLists.toList(),
      extraTracks = extra.distinctBy { it.id },
      sendFiles = sendFiles,
      exactPlaylists = if (exactOrder) pickedLists.toList() else emptyList(),
      folderOf = folderOf,
    )
  }

  AlertDialog(
    onDismissRequest = { if (!running) onDismiss() },
    properties = DialogProperties(dismissOnClickOutside = false),
    title = {
      Text(
        when {
          step == 2 && progress.finished -> "보내기 결과"
          step == 10 -> "곡 골라 보내기"
          step == 11 -> "폴더 골라 보내기"
          else -> "와이파이로 헤라에 보내기"
        },
      )
    },
    text = {
      when (step) {
        0 ->
          LazyColumn(Modifier.heightIn(max = 460.dp)) {
            item {
              Text("목록 맞추기", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 4.dp))
              CheckRow(includeFav, "즐겨찾기 (${favCount}곡)") { includeFav = !includeFav }
            }
            items(lists, key = { it.id }) { pl ->
              val on = pl.name in pickedLists
              CheckRow(on, "${pl.name} (${pl.trackIds.size}곡)") { if (on) pickedLists.remove(pl.name) else pickedLists.add(pl.name) }
            }
            item {
              CheckRow(exactOrder, "고른 재생목록은 헤라에서도 곡·재생 순서를 똑같이") { exactOrder = !exactOrder }
              Text(
                if (exactOrder) "헤라의 같은 이름 목록이 쿠팡 목록과 똑같아져요. 헤라에만 있던 곡은 그 목록에서만 빠지고 파일은 그대로예요."
                else "헤라에 있던 곡은 그대로 두고, 보낸 곡을 보낸 순서대로 맨 위에 더해요.",
                style = MaterialTheme.typography.bodySmall,
              )
              HorizontalDivider(Modifier.padding(vertical = 6.dp))
              Text("파일·폴더 보내기", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 4.dp))
              NavRow("곡 골라 보내기", if (fileCount == 0) "한 곡씩 골라 파일을 보내요" else "${fileCount}곡 골랐어요") { query = ""; step = 10 }
              NavRow(
                "폴더 골라 보내기",
                if (folderTrackCount == 0) "폴더째 보내요. 헤라에서도 같은 이름 폴더에 저장돼요"
                else "${pickedFolders.size + deviceFolders.size}개 폴더 · ${folderTrackCount}곡 골랐어요",
              ) { step = 11 }
              HorizontalDivider(Modifier.padding(vertical = 6.dp))
              CheckRow(sendFiles, "목록 곡 중 헤라에 없는 곡은 파일도 보내기") { sendFiles = !sendFiles }
              Text(
                "헤라에 이미 있는 곡은 파일을 다시 보내지 않아요. 골라 보낸 곡·폴더는 이 설정과 상관없이 파일을 보내요.",
                style = MaterialTheme.typography.bodySmall,
              )
            }
          }
        10 -> {
          val shown =
            remember(tracks, query) {
              if (query.isBlank()) tracks else tracks.filter { it.title.contains(query, true) || it.artist.contains(query, true) || it.folderName.contains(query, true) }
            }
          Column(Modifier.heightIn(max = 480.dp)) {
            OutlinedTextField(
              value = query,
              onValueChange = { query = it },
              singleLine = true,
              placeholder = { Text("곡·가수·폴더 검색") },
              modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              TextButton(onClick = {
                val ids = shown.map { it.id }
                if (ids.all { it in pickedTrackIds }) pickedTrackIds.removeAll(ids.toSet()) else ids.filter { it !in pickedTrackIds }.forEach(pickedTrackIds::add)
              }) { Text(if (shown.isNotEmpty() && shown.all { it.id in pickedTrackIds }) "보이는 곡 모두 빼기" else "보이는 곡 모두 고르기") }
              Spacer(Modifier.weight(1f))
              TextButton(enabled = !scanning, onClick = { pickFiles.launch(arrayOf("audio/*")) }) { Text("폰 파일에서") }
            }
            if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyColumn {
              items(deviceFiles.toList(), key = { "d" + it.id }) { t ->
                TrackCheckRow(true, t.title, "폰 파일 · " + t.artist.ifBlank { "가수 모름" }) { deviceFiles.remove(t) }
              }
              items(shown, key = { it.id }) { t ->
                val on = t.id in pickedTrackIds
                TrackCheckRow(on, t.title, listOf(t.artist, t.folderName).filter { it.isNotBlank() }.joinToString(" · ")) {
                  if (on) pickedTrackIds.remove(t.id) else pickedTrackIds.add(t.id)
                }
              }
            }
          }
        }
        11 ->
          Column(Modifier.heightIn(max = 480.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              Text("보관함 폴더", style = MaterialTheme.typography.labelLarge)
              Spacer(Modifier.weight(1f))
              TextButton(enabled = !scanning, onClick = { pickTree.launch(null) }) { Text("폰의 다른 폴더") }
            }
            if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyColumn {
              items(deviceFolders.toList(), key = { "d" + it.first }) { (name, ts) ->
                TrackCheckRow(true, name, "폰 폴더 · ${ts.size}곡") { deviceFolders.removeAll { it.first == name } }
              }
              items(libFolders.keys.toList(), key = { it }) { name ->
                val on = name in pickedFolders
                TrackCheckRow(on, name, "${libFolders[name]?.size ?: 0}곡") { if (on) pickedFolders.remove(name) else pickedFolders.add(name) }
              }
            }
          }
        1 ->
          Column(Modifier.heightIn(max = 460.dp)) {
            Text("같은 와이파이에서 찾은 헤라", style = MaterialTheme.typography.labelLarge)
            if (devices.isEmpty()) {
              Text(
                "찾는 중… 헤라에서 '와이파이로 받기'를 켜 두세요(PC판: 설정 › 와이파이로 받기). 안 보이면 아래에 헤라 화면의 주소를 적어도 돼요.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 6.dp),
              )
            }
            devices.forEach { d ->
              val value = "${d.host}:${d.port}"
              Row(
                Modifier.fillMaxWidth().clickable { address = value; deviceName = d.name }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                RadioButton(selected = address == value, onClick = { address = value; deviceName = d.name })
                Column {
                  Text(d.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text(value, style = MaterialTheme.typography.bodySmall)
                }
              }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
              value = address,
              onValueChange = {
                address = it.trim().removePrefix("http://").removeSuffix("/")
                // 직접 적은 주소는 그대로 쓴다(찾은 헤라 주소로 바꾸지 않음)
                deviceName = devices.firstOrNull { d -> "${d.host}:${d.port}" == address }?.name.orEmpty()
                savedNote = ""
              },
              label = { Text("헤라 주소 (예: 192.168.0.12:8765)") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
              value = pin,
              onValueChange = { v -> pin = v.filter { it.isDigit() }.take(6); savedNote = "" },
              label = { Text("헤라 화면의 PIN 6자리") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
              modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
              TextButton(
                enabled = parseAddress(address) != null && pin.length == 6,
                onClick = { saveHera("주소·PIN 을 저장했어요. 다음에 열면 자동으로 채워져요") },
              ) { Text("주소·PIN 저장") }
            }
            if (savedNote.isNotBlank()) Text(savedNote, style = MaterialTheme.typography.bodySmall)
          }
        else ->
          Column(Modifier.heightIn(max = 460.dp)) {
            if (!progress.finished) {
              Text(progress.stage.ifBlank { "준비 중" }, fontWeight = FontWeight.SemiBold)
              if (progress.total > 0) {
                Text("${progress.done} / ${progress.total}곡", style = MaterialTheme.typography.bodySmall)
                LinearProgressIndicator(
                  progress = { (progress.done.toFloat() / progress.total).coerceIn(0f, 1f) },
                  modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                )
              } else {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 6.dp))
              }
              if (progress.currentTitle.isNotBlank()) {
                Text(progress.currentTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (progress.fileTotal > 0) {
                  LinearProgressIndicator(
                    progress = { (progress.fileBytes.toFloat() / progress.fileTotal).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                  )
                }
              }
              Text("보내는 동안 폰 화면을 켜 두세요.", style = MaterialTheme.typography.bodySmall)
            } else if (progress.error != null) {
              Text(progress.error ?: "", color = MaterialTheme.colorScheme.error)
            } else {
              Text(progress.summary)
              if (progress.failedSongs.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                LazyColumn(Modifier.heightIn(max = 240.dp)) {
                  items(progress.failedSongs) { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
              }
            }
          }
      }
    },
    confirmButton = {
      when (step) {
        0 ->
          Button(enabled = includeFav || pickedLists.isNotEmpty() || hasExtras, onClick = { step = 1 }) { Text("다음") }
        10, 11 -> Button(enabled = !scanning, onClick = { step = 0 }) { Text("완료") }
        1 -> {
          val hostPort = parseAddress(address)
          Button(
            enabled = hostPort != null && pin.length == 6,
            onClick = onClick@{
              val (host, port) = hostPort ?: return@onClick
              val plan = buildPlan()
              sender.reset()
              step = 2
              job =
                scope.launch {
                  sender.send(host = host, port = port, pin = pin, plan = plan, allTracks = tracks, playlists = playlists)
                }
            },
          ) { Text("보내기") }
        }
        else ->
          if (progress.finished) {
            Button(onClick = onDismiss) { Text("닫기") }
          } else {
            TextButton(onClick = { job?.cancel() }) { Text("멈추기") }
          }
      }
    },
    dismissButton = {
      when (step) {
        0 -> TextButton(onClick = onDismiss) { Text("닫기") }
        10 -> TextButton(onClick = { pickedTrackIds.clear(); deviceFiles.clear() }) { Text("모두 빼기") }
        11 -> TextButton(onClick = { pickedFolders.clear(); deviceFolders.clear() }) { Text("모두 빼기") }
        1 -> TextButton(onClick = { step = 0 }) { Text("뒤로") }
        else -> {
          if (progress.finished && progress.error != null) {
            TextButton(onClick = { step = 1 }) { Text("다시 연결") }
          }
        }
      }
    },
  )
}

@Composable
private fun NavRow(title: String, sub: String, onClick: () -> Unit) {
  Row(
    Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f)) {
      Text(title, fontWeight = FontWeight.SemiBold)
      Text(sub, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
  }
}

@Composable
private fun TrackCheckRow(checked: Boolean, title: String, sub: String, onToggle: () -> Unit) {
  Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
    Checkbox(checked = checked, onCheckedChange = null)
    Column(Modifier.padding(start = 8.dp)) {
      Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
      if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

@Composable
private fun CheckRow(checked: Boolean, label: String, onToggle: () -> Unit) {
  Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
    Checkbox(checked = checked, onCheckedChange = null)
    Text(label, modifier = Modifier.padding(start = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

/** "192.168.0.12:8765" 또는 "192.168.0.12" → (주소, 포트) */
fun parseAddress(text: String): Pair<String, Int>? {
  val t = text.trim().removePrefix("http://").removeSuffix("/")
  if (t.isBlank()) return null
  val host = t.substringBefore(':').trim()
  val port = t.substringAfter(':', "").trim().ifBlank { HeraWifi.PORT.toString() }.toIntOrNull() ?: return null
  if (host.isBlank() || port !in 1..65535) return null
  if (!host.all { it.isLetterOrDigit() || it == '.' || it == '-' }) return null
  return host to port
}

// ---------------------------------------------------------------- 받기(헤라 쪽)

@Composable
fun HeraReceiveDialog(onDismiss: () -> Unit) {
  val context = LocalContext.current
  val view = LocalView.current
  val session = remember { HeraReceiveSession(context) }
  var startError by remember { mutableStateOf<String?>(null) }
  var port by remember { mutableStateOf(HeraWifi.PORT) }
  DisposableEffect(Unit) {
    session.start().onSuccess { port = it }.onFailure { startError = it.message ?: "받기를 시작하지 못했어요" }
    view.keepScreenOn = true // 받는 동안 화면이 꺼지면 와이파이가 끊길 수 있어서
    onDispose {
      view.keepScreenOn = false
      session.stop()
    }
  }
  val logs by session.backend.logFlow.collectAsState()
  val ips = remember { HeraReceiverAndroid.localIpAddresses() }

  AlertDialog(
    onDismissRequest = {},
    properties = DialogProperties(dismissOnClickOutside = false, dismissOnBackPress = false),
    title = { Text("와이파이로 받기") },
    text = {
      Column(Modifier.heightIn(max = 480.dp)) {
        if (startError != null) {
          Text(startError ?: "", color = MaterialTheme.colorScheme.error)
          return@Column
        }
        Text("받는 폰: ${session.backend.deviceName}", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(10.dp))
        Text("PIN", style = MaterialTheme.typography.labelLarge)
        Text(session.pin, fontSize = 36.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 6.sp)
        Spacer(Modifier.height(10.dp))
        Text("① 폰연결: 쿠팡 뮤직 플레이어 > 설정 > 음악 전송 > '와이파이로 헤라에 보내기'에서 이 폰을 고르고 PIN을 넣으세요.", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(6.dp))
        Text("② 문서정리함: PC나 다른 폰의 인터넷 창 주소칸에 아래 주소를 넣고 음악 파일을 끌어다 놓으세요.", style = MaterialTheme.typography.bodySmall)
        if (ips.isEmpty()) {
          Text("와이파이 주소를 찾지 못했어요. 와이파이(또는 핫스팟)를 켜 주세요.", color = MaterialTheme.colorScheme.error)
        } else {
          ips.forEach { ip -> Text("http://$ip:$port", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold) }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text("받은 기록", style = MaterialTheme.typography.labelLarge)
        LazyColumn(Modifier.heightIn(max = 200.dp)) {
          items(logs.reversed()) { l ->
            Text(
              l.text,
              style = MaterialTheme.typography.bodySmall,
              color = if (l.ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Text("이 창을 닫으면 받기가 멈춰요. 받은 곡은 Music/HeraTransfer 폴더에 저장돼요.", style = MaterialTheme.typography.bodySmall)
      }
    },
    confirmButton = { Button(onClick = onDismiss) { Text("받기 끝내기") } },
  )
}

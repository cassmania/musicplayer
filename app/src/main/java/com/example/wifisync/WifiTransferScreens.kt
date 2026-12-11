package com.example.wifisync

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
import kotlinx.coroutines.Job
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
            HubRow(Icons.Rounded.Wifi, "와이파이로 헤라에 보내기", "애청곡·즐겨찾기와 음악 파일을 헤라 뮤직 플레이어로 옮기고 맞춥니다") { mode = 2 }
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
  var sendFiles by remember { mutableStateOf(true) }
  var step by remember { mutableStateOf(0) } // 0 고르기, 1 연결, 2 보내는 중/결과
  var address by remember { mutableStateOf("") }
  var pin by remember { mutableStateOf("") }
  var job by remember { mutableStateOf<Job?>(null) }
  val running = step == 2 && !progress.finished

  AlertDialog(
    onDismissRequest = { if (!running) onDismiss() },
    properties = DialogProperties(dismissOnClickOutside = false),
    title = { Text(if (step == 2 && progress.finished) "보내기 결과" else "와이파이로 헤라에 보내기") },
    text = {
      when (step) {
        0 ->
          LazyColumn(Modifier.heightIn(max = 420.dp)) {
            item {
              CheckRow(includeFav, "즐겨찾기 (${favCount}곡)") { includeFav = !includeFav }
              HorizontalDivider(Modifier.padding(vertical = 4.dp))
              Text("재생목록", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 4.dp))
            }
            items(lists, key = { it.id }) { pl ->
              val on = pl.name in pickedLists
              CheckRow(on, "${pl.name} (${pl.trackIds.size}곡)") { if (on) pickedLists.remove(pl.name) else pickedLists.add(pl.name) }
            }
            item {
              HorizontalDivider(Modifier.padding(vertical = 4.dp))
              CheckRow(sendFiles, "헤라에 없는 곡은 음악 파일도 보내기") { sendFiles = !sendFiles }
              Text(
                "헤라에 이미 있는 곡은 파일을 다시 보내지 않고 목록만 맞춰요. 헤라에 있던 곡·목록은 지우지 않아요.",
                style = MaterialTheme.typography.bodySmall,
              )
            }
          }
        1 ->
          Column(Modifier.heightIn(max = 460.dp)) {
            Text("같은 와이파이에서 찾은 헤라", style = MaterialTheme.typography.labelLarge)
            if (devices.isEmpty()) {
              Text(
                "찾는 중… 헤라 폰에서 설정 > 음악 전송 > '와이파이로 받기'를 켜 두세요. 안 보이면 아래에 헤라 화면의 주소를 적어도 돼요.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 6.dp),
              )
            }
            devices.forEach { d ->
              val value = "${d.host}:${d.port}"
              Row(
                Modifier.fillMaxWidth().clickable { address = value }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                RadioButton(selected = address == value, onClick = { address = value })
                Column {
                  Text(d.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text(value, style = MaterialTheme.typography.bodySmall)
                }
              }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
              value = address,
              onValueChange = { address = it.trim().removePrefix("http://").removeSuffix("/") },
              label = { Text("헤라 주소 (예: 192.168.0.12:8765)") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
              value = pin,
              onValueChange = { v -> pin = v.filter { it.isDigit() }.take(6) },
              label = { Text("헤라 화면의 PIN 6자리") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
              modifier = Modifier.fillMaxWidth(),
            )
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
              Text("보내는 동안 두 폰 화면을 켜 두세요.", style = MaterialTheme.typography.bodySmall)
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
          Button(enabled = includeFav || pickedLists.isNotEmpty(), onClick = { step = 1 }) { Text("다음") }
        1 -> {
          val hostPort = parseAddress(address)
          Button(
            enabled = hostPort != null && pin.length == 6,
            onClick = onClick@{
              val (host, port) = hostPort ?: return@onClick
              sender.reset()
              step = 2
              job =
                scope.launch {
                  sender.send(
                    host = host,
                    port = port,
                    pin = pin,
                    plan = SendPlan(includeFavorites = includeFav, playlistNames = pickedLists.toList(), sendFiles = sendFiles),
                    allTracks = tracks,
                    playlists = playlists,
                  )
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

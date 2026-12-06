package com.example.ui.screens


import kotlinx.coroutines.launch
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.model.LanguageMode
import com.example.ui.components.SquircleArtwork
import com.example.ui.components.SquircleShapeLarge
import com.example.ui.components.SquircleShapeMedium
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.EqCrimson
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MacAmpUiState

@Composable
fun OtaUpdateScreen(
  state: MacAmpUiState,
  manifestRaw: String,
  versionsRaw: String,
  onBack: () -> Unit,
  onGoHome: () -> Unit,
  onSaveFeedUrl: (String) -> Unit,
  onCheckUpdates: () -> Unit,
  onInstallBundle: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isEn = state.settings.language == LanguageMode.EN
  val skin = LocalMacAmpSkin.current
  val ota = state.otaStatus
  val ctx = androidx.compose.ui.platform.LocalContext.current
  val scope = androidx.compose.runtime.rememberCoroutineScope()
  val current = com.example.update.AppUpdater.installedVersion(ctx)
  var latest by remember { mutableStateOf<com.example.update.AppUpdater.Release?>(null) }
  var checked by remember { mutableStateOf(false) }
  var checking by remember { mutableStateOf(false) }
  var progress by remember { mutableStateOf<Float?>(null) }
  var installing by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf("") }
  val hasNew = latest?.let { com.example.update.AppUpdater.newer(it.version, current) } == true
  val busy = checking || state.isCheckingOta || progress != null

  fun check() {
    if (busy) return
    checking = true
    error = ""
    onCheckUpdates()
    scope.launch {
      latest = runCatching { com.example.update.AppUpdater.latest() }.getOrNull()
      checked = true
      checking = false
      if (latest == null) error = "확인하지 못했습니다. 인터넷 연결을 확인해 주세요."
    }
  }
  androidx.compose.runtime.LaunchedEffect(Unit) { check() }

  Column(
    modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 28.dp),
  ) {
    SubScreenTopBar(
      title = if (isEn) "Update" else "버전 업데이트",
      onBack = onBack,
      onGoHome = onGoHome,
    )

    Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(SquircleShapeLarge)
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.8.dp, Color.White.copy(alpha = 0.16f), SquircleShapeLarge)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(
            imageVector = if (hasNew) Icons.Rounded.CloudDownload else Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = if (hasNew) EqCrimson else Color(0xFF4ADE80),
          )
          Text(
            text =
              when {
                !checked -> "업데이트를 확인하는 중…"
                hasNew -> "새 버전 v${latest?.version} 이 있습니다"
                latest != null -> "최신 버전입니다"
                else -> "확인하지 못했습니다"
              },
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
          )
        }
        Text("현재 버전 v$current", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        if (hasNew) {
          latest?.notes?.takeIf { it.isNotBlank() }?.let {
            Text(it.take(300), style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
          }
        }

        // 진행률: 확인 중에는 흐르는 막대, 내려받는 중에는 퍼센트
        if (progress != null) {
          androidx.compose.material3.LinearProgressIndicator(
            progress = { progress ?: 0f },
            color = skin.accent,
            modifier = Modifier.fillMaxWidth(),
          )
          Text(
            if (installing) "설치 창을 확인해 주세요" else "내려받는 중 ${((progress ?: 0f) * 100).toInt()}%",
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
          )
        } else if (checking || state.isCheckingOta) {
          androidx.compose.material3.LinearProgressIndicator(color = skin.accent, modifier = Modifier.fillMaxWidth())
          Text("확인하는 중…", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        if (error.isNotEmpty()) Text(error, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFFCA5A5))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedButton(
            onClick = { check() },
            enabled = !busy,
            modifier = Modifier.weight(1f).testTag("ota_check_button"),
          ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("업데이트 확인")
          }
          if (hasNew) {
            Button(
              onClick = {
                val rel = latest ?: return@Button
                error = ""
                progress = 0f
                scope.launch {
                  runCatching {
                    val f = com.example.update.AppUpdater.download(ctx, rel) { progress = it }
                    installing = true
                    com.example.update.AppUpdater.install(ctx, f)
                  }.onFailure { error = it.message ?: it.javaClass.simpleName; progress = null; installing = false }
                }
              },
              enabled = !busy,
              colors = ButtonDefaults.buttonColors(containerColor = EqCrimson),
              modifier = Modifier.weight(1f).testTag("app_update_install_button"),
            ) { Text("업데이트 설치", color = Color.White) }
          }
        }
      }

      if (ota?.hasUpdate == true) {
        Column(
          modifier = Modifier.fillMaxWidth().clip(SquircleShapeLarge).background(Color.White.copy(alpha = 0.06f)).padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text("새 테마·EQ 프리셋이 있습니다", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
          Text(
            "테마 +${ota.availableBundle.themes.size} · EQ 프리셋 +${ota.availableBundle.eqPresets.size}",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
          Button(
            onClick = onInstallBundle,
            enabled = !state.isCheckingOta,
            colors = ButtonDefaults.buttonColors(containerColor = EqCrimson),
            modifier = Modifier.fillMaxWidth().testTag("ota_install_button"),
          ) { Text("테마·EQ 설치", color = Color.White) }
        }
      }
    }
  }
}

@Composable
fun MusicRecapScreen(
  state: MacAmpUiState,
  onBack: () -> Unit,
  onGoHome: () -> Unit,
  onPlayTop: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isEn = state.settings.language == LanguageMode.EN
  val totalPlays = state.tracks.sumOf { it.playCount }
  val topTracks = state.mostPlayedTracks.take(5)
  val totalMin = (state.tracks.sumOf { it.playCount * (it.durationMs / 1000L) }) / 60L

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(bottom = 28.dp),
  ) {
    SubScreenTopBar(
      title = if (isEn) "My Music Recap" else "내 음악 리캡",
      onBack = onBack,
      onGoHome = onGoHome,
    )

    Column(
      modifier = Modifier.padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Box(modifier = Modifier.fillMaxWidth().clip(SquircleShapeLarge)) {
        Image(
          painter = painterResource(R.drawable.img_recap_banner),
          contentDescription = "Music Recap Banner",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
        )
        Column(
          modifier =
            Modifier
              .align(Alignment.BottomStart)
              .background(Color.Black.copy(alpha = 0.45f))
              .fillMaxWidth()
              .padding(14.dp),
        ) {
          Text(
            text = if (isEn) "$totalPlays Total Plays · ${totalMin}m" else "총 ${totalPlays}회 재생 · 약 ${totalMin}분 감상",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
          )
          Text(
            text = "${state.tracks.size} Tracks · ${state.favoriteTracks.size} Favorites",
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.8f),
          )
        }
      }

      Button(
        onClick = onPlayTop,
        colors = ButtonDefaults.buttonColors(containerColor = LocalMacAmpSkin.current.accent),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(if (isEn) "Play My Top Songs" else "최다 재생 믹스 바로 재생", color = Color.White)
      }

      topTracks.forEachIndexed { idx, track ->
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(SquircleShapeMedium)
              .background(Color.White.copy(alpha = 0.06f))
              .padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "#${idx + 1}",
            style = MaterialTheme.typography.titleLarge,
            color = LocalMacAmpSkin.current.accent,
            modifier = Modifier.width(34.dp),
          )
          SquircleArtwork(track = track, size = 48.dp, cornerRadius = 12.dp)
          Spacer(Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(track.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
          }
          Text("${track.playCount}회", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        }
      }
    }
  }
}

@OptIn(UnstableApi::class)
@Composable
fun SleepTimerDialog(
  activeRemainingSec: Int?,
  onDismiss: () -> Unit,
  onSelectMinutes: (Int) -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("수면 타이머") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (activeRemainingSec != null) {
          Text("남은 시간: ${activeRemainingSec / 60}분 ${activeRemainingSec % 60}초", color = EqCrimson)
        }
        listOf(15, 30, 45, 60).forEach { min ->
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
                .clickable {
                  onSelectMinutes(min)
                  onDismiss()
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
          ) {
            Text("${min}분 후 재생 정지", style = MaterialTheme.typography.titleMedium)
          }
        }
      }
    },
    confirmButton = {
      if (activeRemainingSec != null) {
        TextButton(onClick = { onSelectMinutes(0); onDismiss() }) { Text("타이머 해제") }
      }
      TextButton(onClick = onDismiss) { Text("닫기") }
    },
  )
}

@Composable
fun MusicScanDialog(
  onDismiss: () -> Unit,
  onScanMediaStore: () -> Unit,
  onPickVaultFolder: () -> Unit,
  onPickMp3Files: () -> Unit,
  onOpenDownloader: (String) -> Unit = {},
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("음악 가져오기") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        // 유튜브 MP3·MP4 다운로더를 폴더 스캔·파일 추가보다 맨 앞에
        com.example.download.DownloadHomeBar(onSearch = onOpenDownloader, modifier = Modifier.testTag("scan_dialog_downloader"))
        Row(
          modifier = Modifier.fillMaxWidth().clip(SquircleShapeMedium).background(Color.White.copy(alpha = 0.08f)).clickable { onPickVaultFolder(); onDismiss() }.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, tint = LocalMacAmpSkin.current.accent)
          Column {
            Text("폴더 스캔", fontWeight = FontWeight.SemiBold)
            Text("고른 폴더(하위 폴더 포함)의 음악만 가져오기", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth().clip(SquircleShapeMedium).background(Color.White.copy(alpha = 0.08f)).clickable { onPickMp3Files(); onDismiss() }.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = LocalMacAmpSkin.current.accent)
          Column {
            Text("MP3 / 오디오 파일 직접 선택", fontWeight = FontWeight.SemiBold)
            Text("여러 음원 파일을 한 번에 가져오기", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth().clip(SquircleShapeMedium).background(Color.White.copy(alpha = 0.08f)).clickable { onScanMediaStore(); onDismiss() }.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(Icons.Rounded.Storage, contentDescription = null, tint = EqCrimson)
          Column {
            Text("기기 전체 오디오 스캔", fontWeight = FontWeight.SemiBold)
            Text("MediaStore 오디오 라이브러리 색인", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
  )
}

@Composable
fun BackupRestoreDialog(
  lastBackup: String,
  onDismiss: () -> Unit,
  onExportJson: () -> Unit,
  onImportJson: () -> Unit,
  onShareJson: () -> Unit = {},
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("데이터 백업과 복원") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("마지막 백업: $lastBackup", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text("즐겨찾기, 재생목록(애청곡 등 순서 포함), 재생 횟수, 스킨·직접 만든 테마, 10밴드 EQ 설정을 JSON 파일로 저장하거나 복원합니다.")
        Button(onClick = { onShareJson(); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
          Text("이메일·PC로 백업 보내기")
        }
        OutlinedButton(onClick = { onExportJson(); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
          Text("휴대폰에 백업 파일 저장")
        }
        OutlinedButton(onClick = { onImportJson(); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
          Text("백업 JSON 파일에서 복원")
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
  )
}

@Composable
fun FaqDialog(
  onDismiss: () -> Unit,
  isEn: Boolean = false,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (isEn) "Coupang Music Player FAQ" else "쿠팡 뮤직 플레이어 FAQ") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Q. 앱 업데이트는 어떻게 하나요?", fontWeight = FontWeight.Bold)
        Text("설정 > 버전 업데이트에서 '업데이트 확인'을 누르면 새 버전을 찾아 내려받고 설치 창을 띄웁니다.", style = MaterialTheme.typography.bodyMedium)
        Text("Q. 흔들기는 어떻게 쓰나요?", fontWeight = FontWeight.Bold)
        Text("화면이 켜져 있을 때 한 번 흔들면 다음 곡, 짧게 두 번 흔들면 이전 곡입니다.", style = MaterialTheme.typography.bodyMedium)
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(if (isEn) "OK" else "확인") } },
  )
}
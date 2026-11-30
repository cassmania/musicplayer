package com.example.ui.screens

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
  var feedUrl by remember(state.settings.customOtaFeedUrl) {
    mutableStateOf(state.settings.customOtaFeedUrl)
  }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(bottom = 28.dp),
  ) {
    SubScreenTopBar(
      title = if (isEn) "Smartphone OTA Update" else "버전 업데이트 (Obsidian OTA)",
      onBack = onBack,
      onGoHome = onGoHome,
    )

    Column(
      modifier = Modifier.padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Status Card
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(SquircleShapeLarge)
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.8.dp, Color.White.copy(alpha = 0.16f), SquircleShapeLarge)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(
            imageVector = if (ota?.hasUpdate == true) Icons.Rounded.CloudDownload else Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = if (ota?.hasUpdate == true) EqCrimson else Color(0xFF4ADE80),
          )
          Text(
            text =
              if (ota?.hasUpdate == true) {
                if (isEn) "New Preset & Skin Bundle Ready!" else "새로운 스킨·EQ 번들 업데이트 가능"
              } else {
                if (isEn) "Bundle Up to Date" else "최신 번들 적용됨"
              },
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
          )
        }
        Text(
          text = "App: v${ota?.localManifest?.version ?: "1.2.0"}  ·  Installed Bundle: ${state.settings.installedBundleVersion}",
          style = MaterialTheme.typography.labelMedium,
          color = TextSecondary,
        )
        Text(
          text = "Rust Core: ${state.rustEngineBanner} (Verified: ${ota?.rustVerified ?: true})",
          style = MaterialTheme.typography.labelSmall,
          color = skin.accent,
        )
        if (ota != null) {
          Text(
            text = ota.availableBundle.releaseNotes,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
          )
          Text(
            text = "Themes +${ota.availableBundle.themes.size}  ·  EQ Presets +${ota.availableBundle.eqPresets.size}  (${ota.sourceLabel})",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedButton(
            onClick = {
              onSaveFeedUrl(feedUrl)
              onCheckUpdates()
            },
            enabled = !state.isCheckingOta,
            modifier = Modifier.weight(1f).testTag("ota_check_button"),
          ) {
            if (state.isCheckingOta) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
              Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text(if (isEn) "Check Feed" else "업데이트 확인")
            }
          }
          Button(
            onClick = onInstallBundle,
            enabled = !state.isCheckingOta && ota != null,
            colors = ButtonDefaults.buttonColors(containerColor = EqCrimson),
            modifier = Modifier.weight(1f).testTag("ota_install_button"),
          ) {
            Text(
              text =
                if (ota?.hasUpdate == true) {
                  if (isEn) "Install OTA" else "번들 업데이트 설치"
                } else {
                  if (isEn) "Re-apply Bundle" else "번들 다시 적용"
                },
              color = Color.White,
            )
          }
        }
      }

      // Custom Obsidian Raw URL
      OutlinedTextField(
        value = feedUrl,
        onValueChange = { feedUrl = it },
        label = { Text(if (isEn) "Custom Obsidian OTA JSON URL (Optional)" else "사용자 지정 Obsidian OTA JSON URL (선택)") },
        placeholder = { Text("https://raw.githubusercontent.com/.../ota-bundle.json") },
        singleLine = true,
        shape = SquircleShapeMedium,
        modifier = Modifier.fillMaxWidth(),
      )

      // Obsidian manifest.json & versions.json preview
      Text("manifest.json (Obsidian Format)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(SquircleShapeMedium)
            .background(Color(0xFF13161E))
            .border(0.8.dp, Color.White.copy(alpha = 0.1f), SquircleShapeMedium)
            .padding(12.dp),
      ) {
        Text(manifestRaw, style = MaterialTheme.typography.labelSmall, color = Color(0xFFA5F3FC))
      }

      Text("versions.json", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(SquircleShapeMedium)
            .background(Color(0xFF13161E))
            .border(0.8.dp, Color.White.copy(alpha = 0.1f), SquircleShapeMedium)
            .padding(12.dp),
      ) {
        Text(versionsRaw, style = MaterialTheme.typography.labelSmall, color = Color(0xFFFDE68A))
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
fun VideoPlayerScreen(
  state: MacAmpUiState,
  onBack: () -> Unit,
  onGoHome: () -> Unit,
  onPickVideo: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val isEn = state.settings.language == LanguageMode.EN
  var selectedUri by remember(state.videos) { mutableStateOf(state.videos.firstOrNull()?.uriString) }

  val exoPlayer = remember { ExoPlayer.Builder(context).build() }
  DisposableEffect(selectedUri) {
    selectedUri?.let { uri ->
      exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(uri)))
      exoPlayer.prepare()
      exoPlayer.playWhenReady = true
    }
    onDispose { exoPlayer.stop() }
  }
  DisposableEffect(Unit) {
    onDispose { exoPlayer.release() }
  }

  Column(modifier = modifier.fillMaxSize().navigationBarsPadding()) {
    SubScreenTopBar(
      title = if (isEn) "Video Player" else "비디오 플레이어",
      onBack = onBack,
      onGoHome = onGoHome,
      trailingContent = {
        TextButton(onClick = onPickVideo) {
          Text(if (isEn) "Pick Video" else "비디오 선택")
        }
      },
    )

    if (selectedUri != null) {
      AndroidView(
        factory = { ctx -> PlayerView(ctx).apply { player = exoPlayer } },
        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black),
      )
    } else {
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .padding(16.dp)
            .clip(SquircleShapeLarge)
            .background(Color.White.copy(alpha = 0.06f))
            .clickable(onClick = onPickVideo),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = LocalMacAmpSkin.current.accent, modifier = Modifier.size(40.dp))
          Text(
            text = if (isEn) "Tap to pick a local MV with Photo Picker" else "탭하여 기기 내 뮤직비디오 선택 (무권한 Photo Picker)",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
        }
      }
    }

    LazyColumn(
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      items(state.videos, key = { it.id }) { vid ->
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(SquircleShapeMedium)
              .background(Color.White.copy(alpha = 0.07f))
              .clickable { selectedUri = vid.uriString }
              .padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = LocalMacAmpSkin.current.accent)
          Spacer(Modifier.width(12.dp))
          Text(vid.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        }
      }
    }
  }
}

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
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("음악 스캔 (Vault & 기기)") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth().clip(SquircleShapeMedium).background(Color.White.copy(alpha = 0.08f)).clickable { onPickVaultFolder(); onDismiss() }.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, tint = LocalMacAmpSkin.current.accent)
          Column {
            Text("Vault 음악 폴더 스캔 (무권한)", fontWeight = FontWeight.SemiBold)
            Text("옵시디언처럼 선택한 폴더만 안전하게 스캔", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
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
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("데이터 백업과 복원") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("마지막 백업: $lastBackup", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text("즐겨찾기, 재생 횟수, 스킨 테마 및 10밴드 EQ 설정을 JSON 파일로 저장하거나 복원합니다.")
        Button(onClick = { onExportJson(); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
          Text("JSON 파일로 백업 내보내기")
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
        Text("Q. Rust 코어는 어떻게 동작하나요?", fontWeight = FontWeight.Bold)
        Text("rust/sonata_core 크레이트가 10밴드 바이쿼드 EQ 곡선 보간 및 manifest.json 검증을 담당하며, GitHub Actions에서 cargo-ndk로 arm64/x86_64 JNI 라이브러리를 빌드합니다.", style = MaterialTheme.typography.bodyMedium)
        Text("Q. 스마트폰 업데이트는 어떻게 작동하나요?", fontWeight = FontWeight.Bold)
        Text("설정 > 버전 업데이트에서 옵시디언 형식의 manifest.json / versions.json 피드를 조회해 새로운 스쿼클 테마 및 EQ 프리셋 번들을 즉시 적용합니다.", style = MaterialTheme.typography.bodyMedium)
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(if (isEn) "OK" else "확인") } },
  )
}

package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AlbumArtStylePreset
import com.example.ai.MissingMetadataIssue
import com.example.ai.TrackMetadataInspector
import com.example.model.LanguageMode
import com.example.model.TrackItem
import com.example.ui.components.SquircleArtwork
import com.example.ui.components.SquircleShapeLarge
import com.example.ui.components.SquircleShapeMedium
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AiCoverArtState
import com.example.viewmodel.MacAmpUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiCoverStudioScreen(
  state: MacAmpUiState,
  initialTrackId: String?,
  onBack: () -> Unit,
  onGoHome: () -> Unit,
  onGenerateCover: (
    track: TrackItem,
    style: AlbumArtStylePreset,
    titleOverride: String,
    artistOverride: String,
    albumOverride: String,
    genreOverride: String,
  ) -> Unit,
  onGenerateAllMissing: (AlbumArtStylePreset) -> Unit,
  onClearGeneratedArt: (String) -> Unit,
  onSaveTags: (trackId: String, title: String, artist: String, album: String, genre: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val skin = LocalMacAmpSkin.current
  val isEn = state.settings.language == LanguageMode.EN
  val missingTracks = state.tracksMissingMetadata
  val defaultTrack =
    remember(initialTrackId, state.playback.currentTrack?.id, missingTracks, state.tracks) {
      state.tracks.firstOrNull { it.id == initialTrackId }
        ?: missingTracks.firstOrNull()
        ?: state.playback.currentTrack
        ?: state.tracks.firstOrNull()
    }

  var selectedTrackId by rememberSaveable(initialTrackId) { mutableStateOf(defaultTrack?.id) }
  val selectedTrack =
    state.tracks.firstOrNull { it.id == selectedTrackId } ?: defaultTrack

  var selectedStyle by rememberSaveable { mutableStateOf(AlbumArtStylePreset.AUTO) }
  var showMissingOnly by rememberSaveable { mutableStateOf(true) }

  var titleInput by remember(selectedTrack?.id, selectedTrack?.title) {
    mutableStateOf(selectedTrack?.title.orEmpty())
  }
  var artistInput by remember(selectedTrack?.id, selectedTrack?.artist) {
    mutableStateOf(selectedTrack?.artist.orEmpty())
  }
  var albumInput by remember(selectedTrack?.id, selectedTrack?.album) {
    mutableStateOf(selectedTrack?.album.orEmpty())
  }
  var genreInput by remember(selectedTrack?.id, selectedTrack?.genre) {
    mutableStateOf(selectedTrack?.genre.orEmpty())
  }

  LaunchedEffect(initialTrackId) {
    if (!initialTrackId.isNullOrBlank()) {
      selectedTrackId = initialTrackId
      val target = state.tracks.firstOrNull { it.id == initialTrackId }
      if (target != null && !TrackMetadataInspector.needsAiArtwork(target)) {
        showMissingOnly = false
      }
    }
  }

  val displayedTracks =
    if (showMissingOnly && missingTracks.isNotEmpty()) missingTracks else state.tracks

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .navigationBarsPadding(),
  ) {
    SubScreenTopBar(
      title = if (isEn) "AI Cover Studio" else "AI 앨범 커버 스튜디오",
      onBack = onBack,
      onGoHome = onGoHome,
    )

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      if (state.aiRequiresFirebaseSetup) {
        item {
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(SquircleShapeLarge)
                .background(Color(0xFF42210B).copy(alpha = 0.55f))
                .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.55f), SquircleShapeLarge)
                .padding(14.dp)
                .testTag("ai_cover_firebase_notice"),
          ) {
            Row(
              verticalAlignment = Alignment.Top,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = if (isEn) "Firebase required notice" else "Firebase 필요 안내",
                tint = Color(0xFFFBBF24),
                modifier = Modifier.size(22.dp),
              )
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text =
                    if (isEn) "Firebase Required for Real AI Covers"
                    else "실제 Gemini AI 이미지 생성은 Firebase 설정 필요",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  color = Color(0xFFFEF3C7),
                )
                Text(
                  text =
                    if (isEn) {
                      "AI artwork generation currently creates clearly labeled sample placeholder covers from your song title and artist tags. Enable Firebase AI Logic to connect Gemini image generation."
                    } else {
                      "현재는 곡 제목과 아티스트 태그를 기반으로 라벨이 표시된 샘플 플레이스홀더 커버를 생성합니다. Firebase AI Logic을 활성화하면 Gemini 이미지 생성과 연결됩니다."
                    },
                  style = MaterialTheme.typography.bodySmall,
                  color = Color(0xFFFDE68A),
                )
              }
            }
          }
        }
      }

      if (selectedTrack != null) {
        item {
          val issues = TrackMetadataInspector.inspectMissingMetadata(selectedTrack)
          val promptPreview =
            TrackMetadataInspector.buildAlbumArtPrompt(
              title = titleInput.ifBlank { selectedTrack.title },
              artist = artistInput.ifBlank { selectedTrack.artist },
              album = albumInput.ifBlank { selectedTrack.album },
              genre = genreInput.ifBlank { selectedTrack.genre },
              style = selectedStyle,
            )
          val isGeneratingThis =
            state.aiCoverArtState is AiCoverArtState.Generating &&
              state.aiCoverArtState.trackId == selectedTrack.id
          val isGeneratingAny = state.aiCoverArtState is AiCoverArtState.Generating

          StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Box {
                  SquircleArtwork(track = selectedTrack, size = 118.dp, cornerRadius = 22.dp)
                  val badgeText =
                    when {
                      selectedTrack.isAiGeneratedArt -> if (isEn) "SAMPLE AI" else "AI 샘플"
                      selectedTrack.artworkUri.isNullOrBlank() -> if (isEn) "NO ART" else "커버 없음"
                      else -> if (isEn) "ART OK" else "기존 커버"
                    }
                  val badgeBg =
                    when {
                      selectedTrack.isAiGeneratedArt -> skin.accent.copy(alpha = 0.90f)
                      selectedTrack.artworkUri.isNullOrBlank() -> Color(0xFFF59E0B).copy(alpha = 0.92f)
                      else -> Color.Black.copy(alpha = 0.68f)
                    }
                  Box(
                    modifier =
                      Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 6.dp)
                        .clip(CircleShape)
                        .background(badgeBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                  ) {
                    Text(
                      text = badgeText,
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.Bold,
                      color = Color.White,
                    )
                  }
                }

                Column(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(
                    text = selectedTrack.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "${selectedTrack.artist} · ${selectedTrack.album}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (issues.isNotEmpty()) {
                    FlowRow(
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                      verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      issues.take(3).forEach { issue ->
                        MetadataIssueBadge(issue = issue, isEn = isEn)
                      }
                    }
                  } else {
                    Text(
                      text = if (isEn) "Metadata complete" else "메타데이터 완료",
                      style = MaterialTheme.typography.labelSmall,
                      color = Color(0xFF4ADE80),
                    )
                  }
                }
              }

              // Editable Song Title & Artist Tags
              val fieldColors =
                OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = skin.accent,
                  unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                  focusedLabelColor = skin.accent,
                  unfocusedLabelColor = TextSecondary,
                  focusedTextColor = TextPrimary,
                  unfocusedTextColor = TextPrimary,
                )

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                OutlinedTextField(
                  value = titleInput,
                  onValueChange = { titleInput = it },
                  label = { Text(if (isEn) "Song Title Tag" else "곡 제목 태그") },
                  singleLine = true,
                  colors = fieldColors,
                  modifier = Modifier.weight(1f).testTag("ai_cover_title_input"),
                )
                OutlinedTextField(
                  value = artistInput,
                  onValueChange = { artistInput = it },
                  label = { Text(if (isEn) "Artist Tag" else "아티스트 태그") },
                  singleLine = true,
                  colors = fieldColors,
                  modifier = Modifier.weight(1f).testTag("ai_cover_artist_input"),
                )
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                OutlinedTextField(
                  value = albumInput,
                  onValueChange = { albumInput = it },
                  label = { Text(if (isEn) "Album Tag" else "앨범 태그") },
                  singleLine = true,
                  colors = fieldColors,
                  modifier = Modifier.weight(1f).testTag("ai_cover_album_input"),
                )
                OutlinedTextField(
                  value = genreInput,
                  onValueChange = { genreInput = it },
                  label = { Text(if (isEn) "Genre Tag" else "장르 태그") },
                  singleLine = true,
                  colors = fieldColors,
                  modifier = Modifier.weight(1f).testTag("ai_cover_genre_input"),
                )
              }

              // Style Preset Picker
              Text(
                text = if (isEn) "Visual Art Style" else "커버 아트 스타일",
                style = MaterialTheme.typography.labelLarge,
                color = TextSecondary,
              )
              Row(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                AlbumArtStylePreset.entries.forEach { preset ->
                  val active = selectedStyle == preset
                  Box(
                    modifier =
                      Modifier
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .background(if (active) skin.accent else Color.White.copy(alpha = 0.08f))
                        .border(
                          width = 0.8.dp,
                          color = if (active) skin.accent else Color.White.copy(alpha = 0.16f),
                          shape = CircleShape,
                        )
                        .clickable { selectedStyle = preset }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("ai_style_chip_${preset.id}"),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = if (isEn) preset.labelEn else preset.labelKo,
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                      color = if (active) Color.White else TextPrimary,
                    )
                  }
                }
              }

              // Prompt Preview synthesized from Title & Artist tags
              Column(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .clip(SquircleShapeMedium)
                    .background(Color.White.copy(alpha = 0.05f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.12f), SquircleShapeMedium)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  text = if (isEn) "Generated Image Prompt" else "생성 이미지 프롬프트",
                  style = MaterialTheme.typography.labelMedium,
                  color = skin.accent,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = promptPreview,
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                )
              }

              // Active AI State Feedback
              AnimatedVisibility(visible = state.aiCoverArtState !is AiCoverArtState.Idle) {
                when (val artState = state.aiCoverArtState) {
                  is AiCoverArtState.Generating -> {
                    Row(
                      modifier =
                        Modifier
                          .fillMaxWidth()
                          .clip(SquircleShapeMedium)
                          .background(skin.accent.copy(alpha = 0.16f))
                          .padding(12.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                      CircularProgressIndicator(
                        color = skin.accent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp),
                      )
                      Text(
                        text =
                          if (artState.batchIndex != null && artState.batchTotal != null) {
                            if (isEn) {
                              "Generating ${artState.batchIndex}/${artState.batchTotal}: ${artState.trackTitle}..."
                            } else {
                              "${artState.batchIndex}/${artState.batchTotal} 생성 중: ${artState.trackTitle}..."
                            }
                          } else {
                            if (isEn) "Generating cover for ${artState.trackTitle}..."
                            else "${artState.trackTitle} 앨범 커버 생성 중..."
                          },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                      )
                    }
                  }
                  is AiCoverArtState.Success -> {
                    Row(
                      modifier =
                        Modifier
                          .fillMaxWidth()
                          .clip(SquircleShapeMedium)
                          .background(Color(0xFF064E3B).copy(alpha = 0.45f))
                          .border(0.8.dp, Color(0xFF34D399).copy(alpha = 0.45f), SquircleShapeMedium)
                          .padding(12.dp),
                      verticalAlignment = Alignment.Top,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = Color(0xFF34D399),
                        modifier = Modifier.size(20.dp),
                      )
                      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                          text =
                            if (isEn) "Applied cover for \"${artState.trackTitle}\""
                            else "\"${artState.trackTitle}\" 커버 적용 완료",
                          style = MaterialTheme.typography.titleSmall,
                          color = TextPrimary,
                        )
                        Text(
                          text = if (isEn) artState.noticeEn else artState.noticeKo,
                          style = MaterialTheme.typography.bodySmall,
                          color = Color(0xFFA7F3D0),
                        )
                      }
                    }
                  }
                  is AiCoverArtState.Error -> {
                    Row(
                      modifier =
                        Modifier
                          .fillMaxWidth()
                          .clip(SquircleShapeMedium)
                          .background(Color(0xFF7F1D1D).copy(alpha = 0.45f))
                          .border(0.8.dp, Color(0xFFF87171).copy(alpha = 0.5f), SquircleShapeMedium)
                          .padding(12.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = Color(0xFFFCA5A5),
                        modifier = Modifier.size(20.dp),
                      )
                      Text(
                        text = artState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFEE2E2),
                      )
                    }
                  }
                  AiCoverArtState.Idle -> Unit
                }
              }

              // Primary Action Buttons
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Button(
                  onClick = {
                    onGenerateCover(
                      selectedTrack,
                      selectedStyle,
                      titleInput,
                      artistInput,
                      albumInput,
                      genreInput,
                    )
                  },
                  enabled = !isGeneratingAny,
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = skin.accent,
                      contentColor = Color.White,
                    ),
                  modifier =
                    Modifier
                      .weight(1f)
                      .heightIn(min = 48.dp)
                      .testTag("ai_cover_generate_button"),
                ) {
                  if (isGeneratingThis) {
                    CircularProgressIndicator(
                      color = Color.White,
                      strokeWidth = 2.dp,
                      modifier = Modifier.size(18.dp),
                    )
                  } else {
                    Icon(
                      Icons.Rounded.AutoAwesome,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                  Spacer(Modifier.width(8.dp))
                  Text(
                    text =
                      if (selectedTrack.isAiGeneratedArt || !selectedTrack.artworkUri.isNullOrBlank()) {
                        if (isEn) "Regenerate Cover" else "커버 다시 생성"
                      } else {
                        if (isEn) "Generate Cover Art" else "AI 앨범 커버 생성"
                      },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }

                IconButton(
                  onClick = {
                    onSaveTags(
                      selectedTrack.id,
                      titleInput,
                      artistInput,
                      albumInput,
                      genreInput,
                    )
                  },
                  modifier =
                    Modifier
                      .minimumInteractiveComponentSize()
                      .clip(CircleShape)
                      .background(Color.White.copy(alpha = 0.08f))
                      .testTag("ai_cover_save_tags_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Save,
                    contentDescription = if (isEn) "Save metadata tags" else "메타데이터 태그 저장",
                    tint = TextPrimary,
                  )
                }

                if (selectedTrack.isAiGeneratedArt) {
                  IconButton(
                    onClick = { onClearGeneratedArt(selectedTrack.id) },
                    modifier =
                      Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .testTag("ai_cover_revert_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Restore,
                      contentDescription = if (isEn) "Revert generated cover" else "생성된 커버 초기화",
                      tint = TextPrimary,
                    )
                  }
                }
              }

              if (missingTracks.isNotEmpty()) {
                OutlinedButton(
                  onClick = { onGenerateAllMissing(selectedStyle) },
                  enabled = !isGeneratingAny,
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .heightIn(min = 48.dp)
                      .testTag("ai_cover_batch_generate_button"),
                ) {
                  Icon(
                    Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = skin.accent,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(8.dp))
                  Text(
                    text =
                      if (isEn) "Generate All Missing (${missingTracks.size} Tracks)"
                      else "메타데이터/커버 누락 곡 일괄 생성 (${missingTracks.size}곡)",
                    color = TextPrimary,
                  )
                }
              }
            }
          }
        }
      }

      // Filter Header for Track Picker
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          FilterTabPill(
            label =
              if (isEn) "Missing Metadata (${missingTracks.size})"
              else "메타데이터/커버 누락 (${missingTracks.size})",
            selected = showMissingOnly,
            accentColor = skin.accent,
            onClick = { showMissingOnly = true },
            modifier = Modifier.weight(1f).testTag("ai_filter_missing_tab"),
          )
          FilterTabPill(
            label =
              if (isEn) "All Tracks (${state.tracks.size})"
              else "전체 트랙 (${state.tracks.size})",
            selected = !showMissingOnly,
            accentColor = skin.accent,
            onClick = { showMissingOnly = false },
            modifier = Modifier.weight(1f).testTag("ai_filter_all_tab"),
          )
        }
      }

      if (displayedTracks.isEmpty()) {
        item {
          StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
              text =
                if (isEn) "All tracks have artwork and metadata tags. Switch to All Tracks to regenerate any cover."
                else "모든 곡에 앨범 아트와 태그가 존재합니다. 전체 트랙 탭에서 커버를 다시 생성할 수 있습니다.",
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary,
            )
          }
        }
      } else {
        items(displayedTracks, key = { it.id }) { track ->
          val issues = TrackMetadataInspector.inspectMissingMetadata(track)
          val isSelected = selectedTrack?.id == track.id
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(SquircleShapeMedium)
                .background(
                  if (isSelected) skin.accent.copy(alpha = 0.18f)
                  else Color.White.copy(alpha = 0.05f),
                )
                .border(
                  width = if (isSelected) 1.2.dp else 0.7.dp,
                  color = if (isSelected) skin.accent else Color.White.copy(alpha = 0.12f),
                  shape = SquircleShapeMedium,
                )
                .clickable { selectedTrackId = track.id }
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("ai_track_row_${track.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            SquircleArtwork(track = track, size = 50.dp, cornerRadius = 12.dp)
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "${track.artist} · ${track.album}",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (issues.isNotEmpty()) {
                val summary =
                  issues.joinToString(" · ") { if (isEn) it.labelEn else it.labelKo }
                Text(
                  text = summary,
                  style = MaterialTheme.typography.labelSmall,
                  color = Color(0xFFFBBF24),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              } else if (track.isAiGeneratedArt) {
                Text(
                  text = if (isEn) "AI Sample Cover Applied" else "AI 샘플 커버 적용됨",
                  style = MaterialTheme.typography.labelSmall,
                  color = skin.accent,
                )
              }
            }
            IconButton(
              onClick = {
                selectedTrackId = track.id
                onGenerateCover(
                  track,
                  selectedStyle,
                  track.title,
                  track.artist,
                  track.album,
                  track.genre,
                )
              },
              enabled = state.aiCoverArtState !is AiCoverArtState.Generating,
              modifier =
                Modifier
                  .minimumInteractiveComponentSize()
                  .testTag("ai_quick_gen_${track.id}"),
            ) {
              Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = if (isEn) "Generate cover for ${track.title}" else "${track.title} 커버 생성",
                tint = skin.accent,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun MetadataIssueBadge(
  issue: MissingMetadataIssue,
  isEn: Boolean,
) {
  Row(
    modifier =
      Modifier
        .clip(CircleShape)
        .background(Color(0xFFF59E0B).copy(alpha = 0.16f))
        .border(0.7.dp, Color(0xFFF59E0B).copy(alpha = 0.45f), CircleShape)
        .padding(horizontal = 8.dp, vertical = 3.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Icon(
      imageVector = Icons.Rounded.WarningAmber,
      contentDescription = null,
      tint = Color(0xFFFBBF24),
      modifier = Modifier.size(12.dp),
    )
    Text(
      text = if (isEn) issue.labelEn else issue.labelKo,
      style = MaterialTheme.typography.labelSmall,
      color = Color(0xFFFDE68A),
    )
  }
}

@Composable
private fun FilterTabPill(
  label: String,
  selected: Boolean,
  accentColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier =
      modifier
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(14.dp))
        .background(if (selected) accentColor else Color.White.copy(alpha = 0.08f))
        .border(
          width = 0.8.dp,
          color = if (selected) accentColor else Color.White.copy(alpha = 0.14f),
          shape = RoundedCornerShape(14.dp),
        )
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      color = if (selected) Color.White else TextPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun StudioGlassCard(
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val skin = LocalMacAmpSkin.current
  Box(
    modifier =
      modifier
        .clip(SquircleShapeLarge)
        .background(skin.glassSurface)
        .border(0.8.dp, skin.glassBorder, SquircleShapeLarge)
        .padding(16.dp),
  ) {
    content()
  }
}

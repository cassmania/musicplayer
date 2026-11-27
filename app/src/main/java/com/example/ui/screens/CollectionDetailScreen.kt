package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.LanguageMode
import com.example.model.TrackItem
import com.example.ui.components.SquircleArtwork
import com.example.ui.components.SubScreenTopBar
import com.example.ui.components.TrackListRow
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CollectionDetailScreen(
  title: String,
  tracks: List<TrackItem>,
  showPlayCounts: Boolean,
  activeTrackId: String?,
  language: LanguageMode,
  onBack: () -> Unit,
  onGoHome: () -> Unit,
  onPlayTracks: (List<TrackItem>, Int, Boolean) -> Unit,
  onToggleFavorite: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val isEn = language == LanguageMode.EN
  var showSearch by remember { mutableStateOf(false) }
  var query by remember { mutableStateOf("") }

  val filtered =
    remember(tracks, query) {
      if (query.isBlank()) tracks
      else tracks.filter {
        it.title.contains(query, ignoreCase = true) || it.artist.contains(query, ignoreCase = true)
      }
    }

  Box(modifier = modifier.fillMaxSize()) {
    // Ambient warm top glow matching screenshot _12
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(340.dp)
          .background(
            Brush.verticalGradient(
              colors = listOf(Color(0xFF7D3B26), Color(0xFF231312), Color.Transparent),
            ),
          ),
    )

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = 148.dp),
    ) {
      item {
        SubScreenTopBar(
          title = "",
          onBack = onBack,
          onGoHome = onGoHome,
          trailingContent = {
            IconButton(
              onClick = { showSearch = !showSearch },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(Icons.Rounded.Search, contentDescription = "검색", tint = TextPrimary)
            }
          },
        )
      }

      if (showSearch) {
        item {
          OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(if (isEn) "Filter tracks..." else "곡 필터링...") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
          )
        }
      }

      item {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          // Stacked rotated squircle hero artwork matching screenshot _12
          Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 12.dp)) {
            Box(
              modifier =
                Modifier
                  .size(168.dp)
                  .rotate(7f)
                  .alpha(0.35f)
                  .clip(RoundedCornerShape(26.dp))
                  .background(Color.White),
            )
            SquircleArtwork(
              track = filtered.firstOrNull() ?: tracks.firstOrNull(),
              size = 176.dp,
              cornerRadius = 26.dp,
            )
          }
          Spacer(Modifier.height(10.dp))
          Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
          )
          Spacer(Modifier.height(14.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (isEn) "${filtered.size} Songs" else "${filtered.size} 노래",
              style = MaterialTheme.typography.titleMedium,
              color = TextSecondary,
            )
            Icon(
              Icons.AutoMirrored.Rounded.QueueMusic,
              contentDescription = null,
              tint = TextPrimary,
            )
          }
          Spacer(Modifier.height(12.dp))
          ShuffleAndPlayButtons(
            isEn = isEn,
            onShuffle = { onPlayTracks(filtered, 0, true) },
            onPlay = { onPlayTracks(filtered, 0, false) },
          )
          Spacer(Modifier.height(12.dp))
        }
      }

      itemsIndexed(filtered, key = { _, t -> t.id }) { idx, track ->
        TrackListRow(
          track = track,
          isActive = track.id == activeTrackId,
          showPlayCount = showPlayCounts,
          onClick = { onPlayTracks(filtered, idx, false) },
          onFavoriteClick = { onToggleFavorite(track.id) },
          onMoreClick = { onToggleFavorite(track.id) },
          modifier = Modifier.padding(horizontal = 8.dp),
        )
      }
    }
  }
}

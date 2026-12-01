package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.TrackItem

/** 설정 > 음악 전송: 곡을 골라 mp3 파일 자체를 카카오톡 등으로 보낸다. */
@Composable
fun TransferMusicDialog(
  tracks: List<TrackItem>,
  initialId: String?,
  onDismiss: () -> Unit,
  onSend: (List<TrackItem>) -> Unit,
) {
  var query by remember { mutableStateOf("") }
  val picked = remember { mutableStateListOf<String>().apply { initialId?.let(::add) } }
  val shown =
    if (query.isBlank()) tracks
    else tracks.filter { it.title.contains(query, true) || it.artist.contains(query, true) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("음악 전송") },
    text = {
      Column {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          singleLine = true,
          placeholder = { Text("곡·가수 검색") },
          modifier = Modifier.fillMaxWidth(),
        )
        LazyColumn(Modifier.heightIn(max = 380.dp).padding(top = 8.dp)) {
          items(shown, key = { it.id }) { t ->
            val on = t.id in picked
            Row(
              Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                if (on) picked.remove(t.id) else if (picked.size < MAX_SEND) picked.add(t.id)
              },
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Checkbox(checked = on, onCheckedChange = null)
              Column(Modifier.padding(start = 8.dp)) {
                Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(t.artist, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        enabled = picked.isNotEmpty(),
        onClick = {
          val ids = picked.toSet()
          onSend(tracks.filter { it.id in ids })
          onDismiss()
        },
      ) { Text("보내기 (${picked.size}곡)") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
  )
}

// ponytail: 한 번에 30곡까지(캐시에 복사하므로), 더 필요하면 올릴 것
private const val MAX_SEND = 30

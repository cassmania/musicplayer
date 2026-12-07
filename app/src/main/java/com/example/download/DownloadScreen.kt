package com.example.download

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/** 홈 검색창에서 넘어온 검색어로 열리는 받기 화면. 결과는 세로로 길게. */
@Composable
fun DownloadScreen(
  initialQuery: String,
  onBack: () -> Unit,
  onGoHome: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val ctx = LocalContext.current
  val accent = LocalMacAmpSkin.current.accent
  val st by DlHub.state.collectAsState()
  var q by remember { mutableStateOf(initialQuery) }
  var pending by remember { mutableStateOf<DlItem?>(null) }

  LaunchedEffect(Unit) {
    DlHub.init(ctx)
    if (initialQuery.isNotBlank() && DlHub.state.value.query != initialQuery.trim()) DlHub.search(initialQuery)
  }

  val pickFolder =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree: Uri? ->
      if (tree != null) {
        runCatching {
          ctx.contentResolver.takePersistableUriPermission(
            tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
          )
        }
        DlHub.setFolder(tree)
        pending?.let { DlHub.get(it) }
      }
      pending = null
    }

  // 이미 보관함으로 쓰는 폴더 위치에서 열어 준다
  fun libraryStart(): Uri? =
    ctx.contentResolver.persistedUriPermissions
      .filter { it.isReadPermission && android.provider.DocumentsContract.isTreeUri(it.uri) }
      .maxByOrNull { it.persistedTime }?.uri
      ?.let { runCatching { android.provider.DocumentsContract.buildDocumentUri(it.authority, android.provider.DocumentsContract.getTreeDocumentId(it)) }.getOrNull() }

  fun request(item: DlItem) {
    if (!DlHub.state.value.folderSet) { pending = item; pickFolder.launch(libraryStart()) } else DlHub.get(item)
  }

  val listState = rememberLazyListState()
  LaunchedEffect(listState, st.items.size) {
    snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
      .collect { last -> if (st.items.isNotEmpty() && last >= listState.layoutInfo.totalItemsCount - 4) DlHub.more() }
  }

  Column(modifier = modifier.fillMaxSize()) {
    SubScreenTopBar(title = "다운로드", onBack = onBack, onGoHome = onGoHome)
    Column(modifier = Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 16.dp)) {
      SearchField(q, onChange = { q = it }, onGo = { DlHub.search(q) })
      Spacer(Modifier.size(10.dp))
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()),
      ) {
        Chip("음원", st.src == "ytm", accent) { DlHub.setSrc("ytm"); if (q.isNotBlank()) DlHub.search(q) }
        Chip("영상", st.src == "yt", accent) { DlHub.setSrc("yt"); if (q.isNotBlank()) DlHub.search(q) }
        // 사운드클라우드는 소리만 있다 → 고르면 MP3 로
        Chip("사운드클라우드", st.src == "sc", accent) { DlHub.setSrc("sc"); DlHub.setMode("mp3"); if (q.isNotBlank()) DlHub.search(q) }
        Spacer(Modifier.width(6.dp))
        Chip("MP3", st.mode == "mp3", accent) { DlHub.setMode("mp3") }
        Chip("MP4", st.mode == "mp4", accent) { DlHub.setMode("mp4") }
        Chip("4K", st.mode == "mp4hi", accent) { DlHub.setMode("mp4hi") }
      }
      Row(modifier = Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        TypeBadge(dlModeLabel(st.mode), formatColor(st.mode))
        Text(
          "  " + when (st.mode) {
            "mp4" -> "영상+소리 · 최대 1080p"
            "mp4hi" -> "영상+소리 · 최대 2160p (4K가 없는 영상은 가장 높은 화질)"
            else -> "소리만 · 영상 없음"
          },
          color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          if (st.folderSet) "저장 폴더 · ${st.folderLabel}" else "저장 폴더가 아직 없습니다 (처음 다운할 때 고릅니다)",
          color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { pending = null; pickFolder.launch(libraryStart()) }) { Text("바꾸기", color = accent) }
      }
      val active = st.jobs.filter { it.st == "run" || it.st == "wait" }
      if (active.isNotEmpty()) {
        val all = active.sumOf { it.p.toDouble() }.toFloat() / active.size
        Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.16f)).padding(12.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text("다운로드 중 ${active.size}개", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("${(all * 100).toInt()}%", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
          }
          LinearProgressIndicator(progress = { all }, color = accent, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        }
      }
      if (st.jobs.isNotEmpty()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Text("다운 목록 ${st.jobs.size}", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
          TextButton(onClick = { DlHub.clearFinished() }) { Text("끝난 것 지우기", color = accent, fontSize = 12.sp) }
        }
      }
      if (st.error.isNotEmpty() && st.items.isEmpty()) {
        Text(st.error, color = TextSecondary, modifier = Modifier.padding(vertical = 16.dp))
      }
      LazyColumn(state = listState, modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        st.items.forEach { r ->
          val ex = if (r.isPlaylist) st.expanded[r.url] else null
          item(key = r.url) {
            val job = st.jobs.firstOrNull { it.url == r.url && it.mode == st.mode && it.st != "error" && it.st != "stop" }
            Column {
              ResultRow(
                r, job, st.mode, accent, expanded = ex != null,
                onGet = { request(r) }, onCancel = { job?.let { DlHub.cancel(it.id) } }, onToggle = { DlHub.toggleExpand(r) },
              )
              JobError(st.jobs, r.url, st.mode)
            }
          }
          if (ex != null) {
            when {
              ex.loading -> item(key = "${r.url}#loading") {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                  CircularProgressIndicator(color = accent, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                  Text("  곡 목록 불러오는 중…", color = TextSecondary, fontSize = 12.sp)
                }
              }
              ex.error.isNotEmpty() -> item(key = "${r.url}#error") {
                Text(ex.error, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 24.dp, top = 4.dp, bottom = 4.dp))
              }
              else -> {
                item(key = "${r.url}#head") {
                  Row(Modifier.fillMaxWidth().padding(start = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${ex.tracks.size}곡", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { request(r) }) { Text("모두 ${dlModeLabel(st.mode)} 다운", color = accent, fontSize = 12.sp) }
                  }
                }
                items(ex.tracks, key = { "${r.url}|${it.url}" }) { t ->
                  val job = st.jobs.firstOrNull { it.url == t.url && it.mode == st.mode && it.st != "error" && it.st != "stop" }
                  Column {
                    ResultRow(
                      t, job, st.mode, accent, modifier = Modifier.padding(start = 24.dp),
                      onGet = { request(t) }, onCancel = { job?.let { DlHub.cancel(it.id) } },
                    )
                    JobError(st.jobs, t.url, st.mode)
                  }
                }
              }
            }
          }
        }
        if (st.busy) item { Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = accent, strokeWidth = 2.dp, modifier = Modifier.size(22.dp)) } }
      }
    }
  }
}

/** 가장 최근 받기가 실패했으면 그 이유를 줄 아래에 보여 준다(전엔 실패가 조용히 사라짐). */
@Composable
private fun JobError(jobs: List<DlJob>, url: String, mode: String) {
  val last = jobs.firstOrNull { it.url == url && it.mode == mode } ?: return
  if (last.st != "error") return
  Text("받기 실패: " + last.msg, color = Color(0xFFFF6B6B), fontSize = 12.sp, modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp))
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, onGo: () -> Unit) {
  androidx.compose.foundation.text.BasicTextField(
    value = value,
    onValueChange = onChange,
    singleLine = true,
    textStyle = androidx.compose.ui.text.TextStyle(color = TextPrimary, fontSize = 16.sp),
    cursorBrush = androidx.compose.ui.graphics.SolidColor(TextPrimary),
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    keyboardActions = KeyboardActions(onSearch = { onGo() }),
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.10f)).padding(horizontal = 14.dp, vertical = 12.dp),
    decorationBox = { inner -> if (value.isEmpty()) Text(coupangColored(DL_HINT), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1); inner() },
  )
}

@Composable
private fun Chip(text: String, on: Boolean, accent: Color, onClick: () -> Unit) {
  Text(
    text, fontSize = 13.sp, color = if (on) Color.White else TextSecondary, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) accent else Color.White.copy(alpha = 0.10f))
      .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
  )
}

@Composable
private fun ResultRow(
  item: DlItem,
  job: DlJob?,
  mode: String,
  accent: Color,
  modifier: Modifier = Modifier,
  expanded: Boolean = false,
  onGet: () -> Unit,
  onCancel: () -> Unit,
  onToggle: () -> Unit = {},
) {
  Row(
    modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = if (expanded) 0.12f else 0.07f))
      .clickable(enabled = item.isPlaylist, onClick = onToggle).padding(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box {
      AsyncImage(
        model = item.thumb, contentDescription = null, contentScale = ContentScale.Crop,
        modifier = Modifier.size(width = 96.dp, height = 54.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.08f)),
      )
      TypeBadge(kindLabel(item), kindColor(item), Modifier.align(Alignment.BottomStart).padding(3.dp))
    }
    Spacer(Modifier.width(10.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(item.title, color = TextPrimary, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
      val sub = buildString {
        append(item.channel)
        if (item.isPlaylist && item.count > 0) append(" · ${item.count}곡")
        else if (item.duration > 0) append(" · %d:%02d".format(item.duration / 60, item.duration % 60))
      }
      Text(sub, color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
      if (job != null && (job.st == "run" || job.st == "wait")) {
        LinearProgressIndicator(progress = { job.p }, color = formatColor(job.mode), modifier = Modifier.fillMaxWidth().padding(top = 5.dp))
        Text("${dlModeLabel(job.mode)} · ${job.msg} · ${(job.p * 100).toInt()}%", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
      } else if (job != null && job.st == "done") {
        Text("${dlModeLabel(job.mode)}로 받음", color = formatColor(job.mode), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
      }
    }
    Spacer(Modifier.width(8.dp))
    val running = job != null && (job.st == "run" || job.st == "wait")
    val done = job?.st == "done"
    val label = when {
      item.isPlaylist -> if (expanded) "접기 ▴" else "곡 보기 ▾"
      running -> "취소"
      done -> "완료 ✓"
      else -> when (mode) { "mp4" -> "MP4 다운"; "mp4hi" -> "4K 다운"; else -> "MP3 다운" }
    }
    val bg = when {
      item.isPlaylist -> Color.White.copy(alpha = 0.16f)
      done || running -> Color.White.copy(alpha = 0.12f)
      else -> formatColor(mode)
    }
    Text(
      label,
      color = if (done) TextSecondary else Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
      modifier = Modifier.clip(RoundedCornerShape(50)).background(bg)
        .clickable(enabled = item.isPlaylist || !done) {
          when { item.isPlaylist -> onToggle(); running -> onCancel(); else -> onGet() }
        }.padding(horizontal = 14.dp, vertical = 8.dp),
    )
  }
}

/** 작은 꼬리표(영상·음원·앨범·형식). */
@Composable
private fun TypeBadge(text: String, color: Color, modifier: Modifier = Modifier) {
  Text(
    text, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1,
    modifier = modifier.clip(RoundedCornerShape(4.dp)).background(color).padding(horizontal = 5.dp, vertical = 1.dp),
  )
}

private val VideoColor = Color(0xFF2F80ED)   // 영상(MP4·4K)
private val AudioColor = Color(0xFF27AE60)   // 음원(MP3)
private val ListColor = Color(0xFF8E6CEF)    // 앨범·재생목록

private fun kindLabel(item: DlItem) = when {
  item.isPlaylist -> if (item.src == "ytm") "앨범" else "재생목록"
  item.src == "yt" -> "영상"
  item.src == "sc" -> "SoundCloud"
  else -> "음원"
}

private fun kindColor(item: DlItem) = when {
  item.isPlaylist -> ListColor
  item.src == "yt" -> VideoColor
  item.src == "sc" -> Color(0xFFFF5500)   // 사운드클라우드 주황
  else -> AudioColor
}

private fun formatColor(mode: String) = if (dlModeIsVideo(mode)) VideoColor else AudioColor

/** 홈 화면 칸: 검색창 한 줄. 누르거나 검색하면 받기 화면으로 간다. */
@Composable
fun DownloadHomeBar(onSearch: (String) -> Unit, modifier: Modifier = Modifier) {
  var q by remember { mutableStateOf("") }
  val st by DlHub.state.collectAsState()
  val active = st.jobs.filter { it.st == "run" || it.st == "wait" }
  Column(modifier = modifier) {
    SearchFieldHome(q, { q = it }, { onSearch(q) }, Modifier)
    if (active.isNotEmpty()) {
      val all = active.sumOf { it.p.toDouble() }.toFloat() / active.size
      Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp).clickable { onSearch("") }, verticalAlignment = Alignment.CenterVertically) {
        LinearProgressIndicator(progress = { all }, color = LocalMacAmpSkin.current.accent, modifier = Modifier.weight(1f))
        Text("  다운로드 ${active.size}개 ${(all * 100).toInt()}%", color = TextSecondary, fontSize = 12.sp)
      }
    }
  }
}

@Composable
private fun SearchFieldHome(value: String, onChange: (String) -> Unit, onGo: () -> Unit, modifier: Modifier) {
  androidx.compose.foundation.text.BasicTextField(
    value = value,
    onValueChange = onChange,
    singleLine = true,
    textStyle = androidx.compose.ui.text.TextStyle(color = TextPrimary, fontSize = 15.sp),
    cursorBrush = androidx.compose.ui.graphics.SolidColor(TextPrimary),
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    keyboardActions = KeyboardActions(onSearch = { onGo() }),
    modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.10f)).padding(horizontal = 18.dp, vertical = 12.dp),
    decorationBox = { inner ->
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
          if (value.isEmpty()) Text(coupangColored(DL_HINT), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
          inner()
        }
        Text("검색", color = LocalMacAmpSkin.current.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { onGo() })
      }
    },
  )
}

private const val DL_HINT = "MP3 MP4 유튜브 영상 다운로더"

/** 글자마다 쿠팡 로고 색(갈·빨·노·초·파)을 차례로 칠한다(상단 제목과 같은 방식). */
private fun coupangColored(s: String) =
  androidx.compose.ui.text.buildAnnotatedString {
    var n = 0
    s.forEach { ch ->
      if (ch == ' ') append(ch)
      else {
        val c = com.example.ui.theme.CoupangLogoColors
        pushStyle(androidx.compose.ui.text.SpanStyle(color = c[n % c.size])); append(ch); pop()
        n++
      }
    }
  }

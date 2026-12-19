package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalMacAmpSkin
import kotlinx.coroutines.launch

/**
 * 목록 오른쪽 아래 둥근 단추들.
 * - 재생 중인 곡으로 가기: 지금 재생 중인 곡이 이 목록에 있으면 보인다(한 번 누르면 그 곡이 화면 가운데쯤 오게).
 * - 맨 위·맨 아래로: 곡이 많을 때(25줄 넘게)만 보인다.
 *
 * [playingIndexInList] 는 곡 목록 안에서의 번호(0부터, 없으면 -1), [listSize] 는 곡 목록 길이.
 * 곡 줄이 LazyColumn 맨 끝에 이어져 있다고 보고, 앞쪽 머리 줄 수는 (전체 줄 수 - 곡 수)로 센다.
 */
@Composable
fun ScrollJumpButtons(
  listState: LazyListState,
  isEn: Boolean,
  modifier: Modifier = Modifier,
  playingIndexInList: Int = -1,
  listSize: Int = 0,
) {
  val scope = rememberCoroutineScope()
  val playingIdx by rememberUpdatedState(playingIndexInList)
  val size by rememberUpdatedState(listSize)
  val scrollable by remember { derivedStateOf { listState.canScrollForward || listState.canScrollBackward } }
  val showEdges by remember { derivedStateOf { listState.layoutInfo.totalItemsCount > 25 && scrollable } }
  val showLocate = playingIndexInList >= 0 && scrollable
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    AnimatedVisibility(visible = showLocate, enter = fadeIn(), exit = fadeOut()) {
      JumpButton(
        Icons.Rounded.MyLocation,
        if (isEn) "Go to the playing song" else "재생 중인 곡으로",
        "jump_now_playing",
        background = LocalMacAmpSkin.current.accent.copy(alpha = 0.92f),
      ) {
        val idx = playingIdx
        if (idx >= 0) {
          scope.launch {
            val head = (listState.layoutInfo.totalItemsCount - size).coerceAtLeast(0)
            val target = playingLazyIndex(head, idx, listState.layoutInfo.totalItemsCount)
            // 화면 가운데쯤(위에서 1/3 아래)에 오게 한다
            val offset = -(listState.layoutInfo.viewportSize.height / 3)
            listState.scrollToItem(target, offset)
          }
        }
      }
    }
    AnimatedVisibility(visible = showEdges, enter = fadeIn(), exit = fadeOut()) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        JumpButton(Icons.Rounded.VerticalAlignTop, if (isEn) "Scroll to top" else "맨 위로", "jump_top") {
          scope.launch { listState.scrollToItem(0) }
        }
        JumpButton(Icons.Rounded.VerticalAlignBottom, if (isEn) "Scroll to bottom" else "맨 아래로", "jump_bottom") {
          scope.launch { listState.scrollToItem((listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)) }
        }
      }
    }
  }
}

/** 머리 줄 수 + 곡 번호를 LazyColumn 줄 번호로(범위 밖이면 끝으로 자른다). 시험용으로 따로 둔다. */
internal fun playingLazyIndex(headCount: Int, indexInList: Int, totalItems: Int): Int =
  (headCount + indexInList).coerceIn(0, (totalItems - 1).coerceAtLeast(0))

@Composable
private fun JumpButton(
  icon: ImageVector,
  label: String,
  tag: String,
  background: Color = Color(0xE6181A20),
  onClick: () -> Unit,
) {
  Box(
    modifier =
      Modifier
        .size(48.dp)
        .clip(CircleShape)
        .background(background)
        .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape)
        .clickable(onClickLabel = label, onClick = onClick)
        .testTag(tag),
    contentAlignment = Alignment.Center,
  ) {
    Icon(icon, contentDescription = label, tint = Color.White)
  }
}

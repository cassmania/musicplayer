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
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** 곡이 많은 목록에서 맨 위·맨 아래로 바로 가는 둥근 단추 두 개(목록이 길 때만 보임). */
@Composable
fun ScrollJumpButtons(listState: LazyListState, isEn: Boolean, modifier: Modifier = Modifier) {
  val scope = rememberCoroutineScope()
  val show by remember {
    derivedStateOf { listState.layoutInfo.totalItemsCount > 25 && (listState.canScrollForward || listState.canScrollBackward) }
  }
  AnimatedVisibility(visible = show, modifier = modifier, enter = fadeIn(), exit = fadeOut()) {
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

@Composable
private fun JumpButton(icon: ImageVector, label: String, tag: String, onClick: () -> Unit) {
  Box(
    modifier =
      Modifier
        .size(48.dp)
        .clip(CircleShape)
        .background(Color(0xE6181A20))
        .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape)
        .clickable(onClickLabel = label, onClick = onClick)
        .testTag(tag),
    contentAlignment = Alignment.Center,
  ) {
    Icon(icon, contentDescription = label, tint = Color.White)
  }
}

package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.printToString
import com.example.model.LanguageMode
import com.example.model.TrackItem
import com.example.playback.QueueManager
import com.example.ui.components.playingLazyIndex
import com.example.ui.screens.CollectionDetailScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 재생목록 화면: 길게 눌러 선택 → 위·아래·맨 위·맨 아래·빼기·되돌리기, 재생 중인 곡으로 가기. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class CollectionSelectionUiTest {
  @get:Rule val rule = createComposeRule()

  private fun track(i: Int) =
    TrackItem(
      id = "t$i",
      title = "곡 $i",
      artist = "가수 $i",
      album = "앨범",
      folderName = "폴더",
      uriString = "content://x/$i",
      durationMs = 180_000L,
    )

  private val original = (0 until 40).map(::track)
  private var tracks by mutableStateOf(original)
  private var active by mutableStateOf<String?>(null)
  private var deleted = emptyList<String>()
  private var lastSaved: List<String>? = null

  private fun ids() = tracks.map { it.id }

  // 앱(뷰모델)과 같은 규칙으로 옮긴다: 선택한 곡끼리 순서는 그대로, 끝에 닿으면 그대로
  private fun step(selected: Set<String>, up: Boolean) {
    val out = tracks.toMutableList()
    val order = if (up) out.indices else out.indices.reversed()
    for (i in order) {
      val j = if (up) i - 1 else i + 1
      if (out[i].id in selected && j in out.indices && out[j].id !in selected) java.util.Collections.swap(out, i, j)
    }
    tracks = out
  }

  private fun setScreen(reorderable: Boolean = true, canDelete: Boolean = true, withUndo: Boolean = true) {
    rule.setContent {
      CollectionDetailScreen(
        title = "애청곡",
        tracks = tracks,
        showPlayCounts = false,
        activeTrackId = active,
        language = LanguageMode.KO,
        onBack = {},
        onGoHome = {},
        onPlayTracks = { _, _, _ -> },
        onToggleFavorite = {},
        canDeleteTracks = canDelete,
        isReorderable = reorderable,
        onDeleteSelectedTracks = { ids ->
          deleted = ids
          tracks = tracks.filterNot { it.id in ids }
        },
        onMoveSelected = { sel, up -> step(sel, up) },
        onMoveSelectedToEdge = { sel, top ->
          val (picked, rest) = tracks.partition { it.id in sel }
          tracks = if (top) picked + rest else rest + picked
        },
        onMoveTrackById = { _, order -> lastSaved = order },
        onRestoreRemoved =
          if (withUndo) ({ _ -> tracks = original.filter { it.id in ids() || it.id in deleted } }) else null,
      )
    }
  }

  private fun longPress(tag: String) {
    rule.onNodeWithTag("collection_detail_list").performScrollToNode(hasTestTag(tag))
    rule.onNodeWithTag(tag).performTouchInput { longClick() }
    rule.waitForIdle()
  }

  @Test
  fun longPressSelects_thenMoveUpDownTopBottom() {
    setScreen()
    longPress("collection_track_row_5")
    rule.onNodeWithTag("collection_selection_bar").assertIsDisplayed()
    rule.onNodeWithTag("collection_select_row_5").assertExists()

    rule.onNodeWithTag("collection_move_up_button").performClick()
    rule.waitForIdle()
    assertEquals(4, ids().indexOf("t5"))
    rule.onNodeWithTag("collection_move_up_button").performClick()
    rule.waitForIdle()
    assertEquals(3, ids().indexOf("t5"))
    rule.onNodeWithTag("collection_move_down_button").performClick()
    rule.waitForIdle()
    assertEquals(4, ids().indexOf("t5"))

    rule.onNodeWithTag("collection_move_bottom_button").performClick()
    rule.waitForIdle()
    assertEquals(39, ids().indexOf("t5"))
    // 맨 아래로 간 곡을 따라 목록이 내려가 그 곡이 화면에 보인다
    rule.onNodeWithTag("collection_select_row_39").assertIsDisplayed()

    rule.onNodeWithTag("collection_move_top_button").performClick()
    rule.waitForIdle()
    assertEquals(0, ids().indexOf("t5"))
    // 나머지 곡 순서는 그대로
    assertEquals(original.map { it.id }.filter { it != "t5" }, ids().drop(1))
  }

  @Test
  fun multiSelect_movesTogether_keepingTheirOrder() {
    setScreen()
    longPress("collection_track_row_10")
    // 선택 중에는 다른 곡을 누르면 더 고른다
    rule.onNodeWithTag("collection_detail_list").performScrollToNode(hasTestTag("collection_select_row_12"))
    rule.onNodeWithTag("collection_select_row_12").performClick()
    rule.waitForIdle()
    rule.onNodeWithTag("collection_move_up_button").performClick()
    rule.waitForIdle()
    assertEquals(listOf("t8", "t10", "t9", "t12", "t11"), ids().subList(8, 13))
    rule.onNodeWithTag("collection_move_top_button").performClick()
    rule.waitForIdle()
    assertEquals(listOf("t10", "t12", "t0"), ids().take(3))
  }

  @Test
  fun removeSelected_showsUndo_andUndoRestores() {
    setScreen()
    longPress("collection_track_row_3")
    rule.onNodeWithTag("collection_delete_selected_button").performClick()
    rule.waitForIdle()
    assertEquals(listOf("t3"), deleted)
    assertFalse("t3" in ids())
    rule.onNodeWithTag("collection_undo_bar").assertIsDisplayed()
    rule.onNodeWithTag("collection_undo_button").performClick()
    rule.waitForIdle()
    assertEquals(original.map { it.id }, ids())
  }

  @Test
  fun removeWithoutUndo_asksFirst() {
    setScreen(reorderable = false, withUndo = false)
    longPress("collection_track_row_2")
    rule.onNodeWithTag("collection_delete_selected_button").performClick()
    rule.waitForIdle()
    // 확인 전에는 지우지 않는다
    assertTrue("t2" in ids())
    rule.onNode(androidx.compose.ui.test.hasText("지우기")).performClick()
    rule.waitForIdle()
    assertFalse("t2" in ids())
  }

  @Test
  fun playingButton_jumpsToThePlayingSong() {
    active = "t33"
    setScreen()
    rule.onNodeWithTag("collection_track_row_33").assertDoesNotExist()
    rule.onNodeWithTag("jump_now_playing").assertIsDisplayed().performClick()
    rule.waitForIdle()
    rule.onNodeWithTag("collection_track_row_33").assertIsDisplayed()
  }

  @Test
  fun dragHandleTap_stillOpensMenu() {
    setScreen()
    rule.onNodeWithTag("collection_drag_handle_t1", useUnmergedTree = true).performTouchInput { click() }
    rule.waitForIdle()
    val n = rule.onAllNodes(androidx.compose.ui.test.hasText("위로 한 칸"), useUnmergedTree = true).fetchSemanticsNodes().size
    if (n == 0) {
      val roots = rule.onAllNodes(androidx.compose.ui.test.isRoot())
      val dump = (0 until roots.fetchSemanticsNodes().size).joinToString("\n----\n") { roots[it].printToString(maxDepth = 3) }
      throw AssertionError("menu not found; roots=\n" + dump.take(6000))
    }
  }

  @Test
  fun pureHelpers() {
    assertEquals(listOf("a", "c"), QueueManager.restoredPlaylistOrder(listOf("a", "x", "c", "a"), listOf("c", "a", "z")))
    assertEquals(7, playingLazyIndex(3, 4, 50))
    assertEquals(49, playingLazyIndex(3, 60, 50))
    assertEquals(0, playingLazyIndex(0, 0, 0))
  }
}

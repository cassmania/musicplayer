package com.example

import com.example.model.TrackItem
import com.example.playback.QueueManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class QueueManagerTest {

  private fun track(id: String) =
    TrackItem(
      id = id,
      title = "Track $id",
      artist = "Artist $id",
      album = "Album",
      folderName = "Music",
      uriString = "content://media/$id",
      durationMs = 120_000L,
    )

  @Test
  fun moveUpcomingItems_reordersUpcomingWhileMaintainingCurrentTrackIndex() {
    val initial = QueueManager.createQueue(listOf(track("A"), track("B"), track("C"), track("D")), startIndex = 1)
    assertEquals("B", initial.currentEntry?.track?.id)

    val moved = QueueManager.moveItem(initial.entries, initial.currentIndex, fromIndex = 3, toIndex = 2)
    assertEquals(listOf("A", "B", "D", "C"), moved.tracks.map { it.id })
    assertEquals(1, moved.currentIndex)
    assertEquals("B", moved.currentEntry?.track?.id)
    assertEquals(listOf("D", "C"), moved.upcomingEntries.map { it.track.id })
  }

  @Test
  fun moveItemAcrossCurrentIndex_updatesCurrentIndexToKeepSamePlayingTrack() {
    val initial = QueueManager.createQueue(listOf(track("A"), track("B"), track("C"), track("D")), startIndex = 1)
    val moved = QueueManager.moveItem(initial.entries, initial.currentIndex, fromIndex = 3, toIndex = 0)
    assertEquals(listOf("D", "A", "B", "C"), moved.tracks.map { it.id })
    assertEquals(2, moved.currentIndex)
    assertEquals("B", moved.currentEntry?.track?.id)
  }

  @Test
  fun removeItem_cannotRemoveCurrentPlayingTrack_andAdjustsIndexForPastRemovals() {
    val initial = QueueManager.createQueue(listOf(track("A"), track("B"), track("C"), track("D")), startIndex = 1)

    val unchanged = QueueManager.removeItem(initial.entries, initial.currentIndex, removeIndex = 1)
    assertEquals(listOf("A", "B", "C", "D"), unchanged.tracks.map { it.id })
    assertEquals(1, unchanged.currentIndex)

    val removedUpcoming = QueueManager.removeItem(initial.entries, initial.currentIndex, removeIndex = 2)
    assertEquals(listOf("A", "B", "D"), removedUpcoming.tracks.map { it.id })
    assertEquals(1, removedUpcoming.currentIndex)
    assertEquals("B", removedUpcoming.currentEntry?.track?.id)

    val removedPast = QueueManager.removeItem(removedUpcoming.entries, removedUpcoming.currentIndex, removeIndex = 0)
    assertEquals(listOf("B", "D"), removedPast.tracks.map { it.id })
    assertEquals(0, removedPast.currentIndex)
    assertEquals("B", removedPast.currentEntry?.track?.id)
  }

  @Test
  fun clearUpcoming_playNext_andAppend_maintainCurrentIndexAndUniqueInstanceIds() {
    val initial = QueueManager.createQueue(listOf(track("A"), track("B"), track("C")), startIndex = 1)

    val cleared = QueueManager.clearUpcoming(initial.entries, initial.currentIndex)
    assertEquals(listOf("A", "B"), cleared.tracks.map { it.id })
    assertEquals(1, cleared.currentIndex)

    val withNext = QueueManager.insertPlayNext(cleared.entries, cleared.currentIndex, track("B"))
    assertEquals(listOf("A", "B", "B"), withNext.tracks.map { it.id })
    assertEquals(1, withNext.currentIndex)
    assertNotEquals(withNext.entries[1].instanceId, withNext.entries[2].instanceId)

    val withEnd = QueueManager.appendToEnd(withNext.entries, withNext.currentIndex, track("X"))
    assertEquals(listOf("A", "B", "B", "X"), withEnd.tracks.map { it.id })
    assertEquals(1, withEnd.currentIndex)
  }
}

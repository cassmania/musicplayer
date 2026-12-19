package com.example.playback

import com.example.model.TrackItem
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

data class QueueEntry(
  val instanceId: Long,
  val track: TrackItem,
)

data class QueueState(
  val entries: List<QueueEntry>,
  val currentIndex: Int,
) {
  val tracks: List<TrackItem>
    get() = entries.map { it.track }

  val currentEntry: QueueEntry?
    get() = entries.getOrNull(currentIndex)

  val upcomingEntries: List<QueueEntry>
    get() =
      if (currentIndex in entries.indices && currentIndex + 1 < entries.size) {
        entries.subList(currentIndex + 1, entries.size)
      } else {
        emptyList()
      }

  val previousEntries: List<QueueEntry>
    get() =
      if (currentIndex in 1..entries.size) {
        entries.subList(0, currentIndex.coerceAtMost(entries.size))
      } else {
        emptyList()
      }
}

object QueueManager {
  /**
   * 목록에서 뺀 곡을 되돌린 뒤의 순서: 빼기 전 순서 가운데 지금 목록에 있는 곡만 그 자리대로.
   * (그 사이 새로 들어온 곡은 저장할 때 맨 위에 남는다.)
   */
  fun restoredPlaylistOrder(before: List<String>, now: List<String>): List<String> {
    val present = now.toHashSet()
    return before.distinct().filter { it in present }
  }

  private val nextInstanceId = AtomicLong(1L)

  fun createQueue(tracks: List<TrackItem>, startIndex: Int = 0): QueueState {
    val entries = tracks.map { QueueEntry(instanceId = nextInstanceId.getAndIncrement(), track = it) }
    val safeIndex = if (entries.isEmpty()) 0 else startIndex.coerceIn(0, entries.lastIndex)
    return QueueState(entries = entries, currentIndex = safeIndex)
  }

  fun wrapEntry(track: TrackItem): QueueEntry =
    QueueEntry(instanceId = nextInstanceId.getAndIncrement(), track = track)

  fun moveItem(
    entries: List<QueueEntry>,
    currentIndex: Int,
    fromIndex: Int,
    toIndex: Int,
  ): QueueState {
    if (fromIndex !in entries.indices || toIndex !in entries.indices || fromIndex == toIndex) {
      return QueueState(entries, currentIndex)
    }
    val mutable = entries.toMutableList()
    val moved = mutable.removeAt(fromIndex)
    mutable.add(toIndex, moved)

    val updatedCurrentIndex =
      when {
        fromIndex == currentIndex -> toIndex
        fromIndex < currentIndex && toIndex >= currentIndex -> currentIndex - 1
        fromIndex > currentIndex && toIndex <= currentIndex -> currentIndex + 1
        else -> currentIndex
      }.coerceIn(0, mutable.lastIndex.coerceAtLeast(0))

    return QueueState(entries = mutable, currentIndex = updatedCurrentIndex)
  }

  fun removeItem(
    entries: List<QueueEntry>,
    currentIndex: Int,
    removeIndex: Int,
  ): QueueState {
    if (removeIndex !in entries.indices || removeIndex == currentIndex) {
      return QueueState(entries, currentIndex)
    }
    val mutable = entries.toMutableList()
    mutable.removeAt(removeIndex)
    val updatedCurrentIndex =
      when {
        mutable.isEmpty() -> 0
        removeIndex < currentIndex -> (currentIndex - 1).coerceAtLeast(0)
        else -> currentIndex.coerceIn(0, mutable.lastIndex)
      }
    return QueueState(entries = mutable, currentIndex = updatedCurrentIndex)
  }

  fun insertAt(
    entries: List<QueueEntry>,
    currentIndex: Int,
    entry: QueueEntry,
    targetIndex: Int,
  ): QueueState {
    if (entries.isEmpty()) {
      return QueueState(entries = listOf(entry), currentIndex = 0)
    }
    val safeTarget = targetIndex.coerceIn(0, entries.size)
    val mutable = entries.toMutableList()
    mutable.add(safeTarget, entry)
    val safeCurrent = currentIndex.coerceIn(0, entries.lastIndex)
    val updatedCurrentIndex =
      if (safeTarget <= safeCurrent) (safeCurrent + 1).coerceIn(0, mutable.lastIndex)
      else safeCurrent
    return QueueState(entries = mutable, currentIndex = updatedCurrentIndex)
  }

  fun clearUpcoming(entries: List<QueueEntry>, currentIndex: Int): QueueState {
    if (entries.isEmpty() || currentIndex !in entries.indices || currentIndex >= entries.lastIndex) {
      return QueueState(entries, currentIndex)
    }
    return QueueState(
      entries = entries.take(currentIndex + 1),
      currentIndex = currentIndex,
    )
  }

  fun insertPlayNext(
    entries: List<QueueEntry>,
    currentIndex: Int,
    track: TrackItem,
  ): QueueState {
    val newEntry = wrapEntry(track)
    if (entries.isEmpty()) {
      return QueueState(entries = listOf(newEntry), currentIndex = 0)
    }
    val safeCurrent = currentIndex.coerceIn(0, entries.lastIndex)
    val insertAt = (safeCurrent + 1).coerceIn(0, entries.size)
    val mutable = entries.toMutableList()
    mutable.add(insertAt, newEntry)
    return QueueState(entries = mutable, currentIndex = safeCurrent)
  }

  fun appendToEnd(
    entries: List<QueueEntry>,
    currentIndex: Int,
    track: TrackItem,
  ): QueueState {
    val newEntry = wrapEntry(track)
    if (entries.isEmpty()) {
      return QueueState(entries = listOf(newEntry), currentIndex = 0)
    }
    val safeCurrent = currentIndex.coerceIn(0, entries.lastIndex)
    return QueueState(entries = entries + newEntry, currentIndex = safeCurrent)
  }

  fun refreshTrackMetadata(
    entries: List<QueueEntry>,
    tracksById: Map<String, TrackItem>,
  ): List<QueueEntry> =
    entries.map { entry ->
      val latest = tracksById[entry.track.id]
      if (latest != null && latest != entry.track) entry.copy(track = latest) else entry
    }

  fun shuffleQueue(
    entries: List<QueueEntry>,
    currentIndex: Int,
    random: Random = Random.Default,
  ): QueueState {
    if (entries.size <= 1 || currentIndex !in entries.indices) {
      return QueueState(entries, currentIndex.coerceIn(0, entries.lastIndex.coerceAtLeast(0)))
    }
    val current = entries[currentIndex]
    val others = entries.filterIndexed { index, _ -> index != currentIndex }
    val shuffledOthers =
      if (others.size <= 1) {
        others
      } else {
        var candidate = others.shuffled(random)
        if (candidate.map { it.instanceId } == others.map { it.instanceId }) {
          candidate = candidate.drop(1) + candidate.first()
        }
        candidate
      }
    return QueueState(
      entries = listOf(current) + shuffledOthers,
      currentIndex = 0,
    )
  }

  fun restoreUnshuffledQueue(
    currentEntries: List<QueueEntry>,
    currentIndex: Int,
    originalOrder: List<QueueEntry>,
  ): QueueState {
    if (currentEntries.isEmpty()) return QueueState(emptyList(), 0)
    val safeCurrent = currentEntries.getOrNull(currentIndex)
    if (originalOrder.isEmpty()) {
      return QueueState(currentEntries, currentIndex.coerceIn(0, currentEntries.lastIndex))
    }

    val currentByInstance = currentEntries.associateBy { it.instanceId }
    val restored = mutableListOf<QueueEntry>()
    val seenIds = mutableSetOf<Long>()

    originalOrder.forEach { orig ->
      val live = currentByInstance[orig.instanceId]
      if (live != null && seenIds.add(live.instanceId)) {
        restored.add(live)
      }
    }
    currentEntries.forEach { entry ->
      if (seenIds.add(entry.instanceId)) {
        restored.add(entry)
      }
    }

    val restoredIndex =
      safeCurrent?.let { cur ->
        restored.indexOfFirst { it.instanceId == cur.instanceId }.takeIf { it >= 0 }
      } ?: 0

    return QueueState(
      entries = restored,
      currentIndex = restoredIndex.coerceIn(0, restored.lastIndex.coerceAtLeast(0)),
    )
  }

  fun moveTrackId(
    trackIds: List<String>,
    fromIndex: Int,
    toIndex: Int,
  ): List<String> {
    if (fromIndex !in trackIds.indices || toIndex !in trackIds.indices || fromIndex == toIndex) {
      return trackIds
    }
    val mutable = trackIds.toMutableList()
    val moved = mutable.removeAt(fromIndex)
    mutable.add(toIndex, moved)
    return mutable
  }

  fun reorderQueueEntriesToMatchIds(
    entries: List<QueueEntry>,
    currentIndex: Int,
    orderedTrackIds: List<String>,
  ): QueueState {
    if (entries.isEmpty()) return QueueState(emptyList(), 0)
    val safeCurrent = entries.getOrNull(currentIndex)
    val buckets = entries.groupBy { it.track.id }.mapValues { it.value.toMutableList() }
    val reordered = mutableListOf<QueueEntry>()
    val consumedIds = mutableSetOf<Long>()

    orderedTrackIds.forEach { trackId ->
      val nextMatch = buckets[trackId]?.firstOrNull { consumedIds.add(it.instanceId) }
      if (nextMatch != null) {
        reordered.add(nextMatch)
      }
    }
    entries.forEach { entry ->
      if (consumedIds.add(entry.instanceId)) {
        reordered.add(entry)
      }
    }

    val updatedIndex =
      safeCurrent?.let { cur ->
        reordered.indexOfFirst { it.instanceId == cur.instanceId }.takeIf { it >= 0 }
      } ?: 0

    return QueueState(
      entries = reordered,
      currentIndex = updatedIndex.coerceIn(0, reordered.lastIndex.coerceAtLeast(0)),
    )
  }

  fun removeTracksByIds(
    entries: List<QueueEntry>,
    currentIndex: Int,
    deletedIds: Set<String>,
  ): QueueState {
    if (entries.isEmpty() || deletedIds.isEmpty()) {
      return QueueState(entries, currentIndex.coerceIn(0, entries.lastIndex.coerceAtLeast(0)))
    }
    val currentInstanceId = entries.getOrNull(currentIndex)?.instanceId
    val remaining = entries.filter { it.track.id !in deletedIds }
    if (remaining.isEmpty()) {
      return QueueState(emptyList(), 0)
    }
    val newIndex =
      currentInstanceId?.let { id ->
        remaining.indexOfFirst { it.instanceId == id }.takeIf { it >= 0 }
      } ?: currentIndex.coerceIn(0, remaining.lastIndex)
    return QueueState(entries = remaining, currentIndex = newIndex)
  }
}

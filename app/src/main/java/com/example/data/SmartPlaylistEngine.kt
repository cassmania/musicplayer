package com.example.data

import com.example.model.LibrarySorter
import com.example.model.SmartPlaylistRuleType
import com.example.model.TrackItem

object SmartPlaylistEngine {
  fun resolveTracks(
    ruleType: SmartPlaylistRuleType,
    filterValue: String? = null,
    minPlayCount: Int = 0,
    maxTracks: Int = 25,
    allTracks: List<TrackItem>,
  ): List<TrackItem> {
    val limit = maxTracks.coerceAtLeast(1)
    return when (ruleType) {
      SmartPlaylistRuleType.MOST_PLAYED -> {
        allTracks
          .filter { it.playCount > 0 }
          .sortedWith(
            compareByDescending<TrackItem> { it.playCount }
              .thenByDescending { it.lastPlayedAt }
              .thenBy { it.title.lowercase() },
          )
          .take(limit)
      }

      SmartPlaylistRuleType.RECENTLY_ADDED -> {
        allTracks
          .sortedWith(
            compareByDescending<TrackItem> { LibrarySorter.effectiveDateAdded(it) }
              .thenBy { it.title.lowercase() },
          )
          .take(limit)
      }

      SmartPlaylistRuleType.GENRE -> {
        val targetGenre = filterValue?.trim().orEmpty()
        if (targetGenre.isEmpty()) {
          emptyList()
        } else {
          allTracks
            .filter { it.genre.trim().equals(targetGenre, ignoreCase = true) }
            .sortedWith(
              compareByDescending<TrackItem> { it.playCount }
                .thenByDescending { it.lastPlayedAt }
                .thenBy { it.title.lowercase() },
            )
            .take(limit)
        }
      }

      SmartPlaylistRuleType.PLAY_FREQUENCY -> {
        val threshold = minPlayCount.coerceAtLeast(0)
        allTracks
          .filter { it.playCount >= threshold }
          .sortedWith(
            compareByDescending<TrackItem> { it.playCount }
              .thenByDescending { it.lastPlayedAt }
              .thenBy { it.title.lowercase() },
          )
          .take(limit)
      }

      SmartPlaylistRuleType.ARTIST_POPULARITY -> {
        val artistTotalPlays =
          allTracks
            .groupBy { it.artist }
            .mapValues { (_, list) -> list.sumOf { it.playCount } }
        val filtered =
          filterValue?.trim()?.takeIf { it.isNotEmpty() }?.let { targetArtist ->
            allTracks.filter { it.artist.equals(targetArtist, ignoreCase = true) }
          } ?: allTracks
        filtered
          .sortedWith(
            compareByDescending<TrackItem> { artistTotalPlays[it.artist] ?: 0 }
              .thenByDescending { it.playCount }
              .thenBy { it.title.lowercase() },
          )
          .take(limit)
      }
    }
  }

  fun discoverTopGenres(tracks: List<TrackItem>, limit: Int = 3): List<String> {
    if (tracks.isEmpty() || limit <= 0) return emptyList()
    return tracks
      .mapNotNull { track ->
        val clean = track.genre.trim()
        if (clean.isEmpty() || clean.equals("Unknown", ignoreCase = true)) null else clean to track
      }
      .groupBy { (genre, _) -> genre.lowercase() }
      .values
      .sortedWith(
        compareByDescending<List<Pair<String, TrackItem>>> { group -> group.sumOf { it.second.playCount } }
          .thenByDescending { group -> group.size }
          .thenBy { group -> group.first().first.lowercase() },
      )
      .take(limit)
      .map { group -> group.first().first }
  }

  fun extractAvailableGenres(tracks: List<TrackItem>): List<String> {
    return tracks
      .map { it.genre.trim() }
      .filter { it.isNotEmpty() && !it.equals("Unknown", ignoreCase = true) }
      .distinctBy { it.lowercase() }
      .sortedBy { it.lowercase() }
  }

  fun formatSubtitle(
    ruleType: SmartPlaylistRuleType,
    filterValue: String?,
    minPlayCount: Int,
    trackCount: Int,
    isEn: Boolean,
  ): String {
    val countLabel = if (isEn) "$trackCount songs" else "${trackCount}곡"
    return when (ruleType) {
      SmartPlaylistRuleType.MOST_PLAYED -> {
        if (isEn) "By Play Count · $countLabel" else "누적 재생순 · $countLabel"
      }
      SmartPlaylistRuleType.RECENTLY_ADDED -> {
        if (isEn) "By Date Added · $countLabel" else "최근 추가순 · $countLabel"
      }
      SmartPlaylistRuleType.GENRE -> {
        val g = filterValue?.takeIf { it.isNotBlank() } ?: if (isEn) "All" else "전체"
        if (isEn) "Genre: $g · $countLabel" else "장르: $g · $countLabel"
      }
      SmartPlaylistRuleType.ARTIST_POPULARITY -> {
        if (isEn) "By Artist Popularity · $countLabel" else "아티스트 인기도순 · $countLabel"
      }
      SmartPlaylistRuleType.PLAY_FREQUENCY -> {
        if (minPlayCount > 0) {
          if (isEn) "Play Freq ≥ $minPlayCount · $countLabel" else "재생 ${minPlayCount}회 이상 · $countLabel"
        } else {
          if (isEn) "Most Played · $countLabel" else "재생 빈도순 · $countLabel"
        }
      }
    }
  }

  fun formatMetadataSubtitle(
    ruleType: SmartPlaylistRuleType,
    filterValue: String?,
    minPlayCount: Int,
    tracks: List<TrackItem>,
    isEn: Boolean,
  ): String {
    val countLabel = if (isEn) "${tracks.size} songs" else "${tracks.size}곡"
    return when (ruleType) {
      SmartPlaylistRuleType.MOST_PLAYED -> {
        val topPlays = tracks.firstOrNull()?.playCount ?: 0
        if (topPlays > 0) {
          if (isEn) "Top $topPlays plays · $countLabel" else "최다 ${topPlays}회 재생 · $countLabel"
        } else {
          formatSubtitle(ruleType, filterValue, minPlayCount, tracks.size, isEn)
        }
      }
      SmartPlaylistRuleType.RECENTLY_ADDED -> {
        val latest = tracks.firstOrNull()
        if (latest != null) {
          if (isEn) "Newest: ${latest.title} · $countLabel" else "최신: ${latest.title} · $countLabel"
        } else {
          formatSubtitle(ruleType, filterValue, minPlayCount, tracks.size, isEn)
        }
      }
      else -> formatSubtitle(ruleType, filterValue, minPlayCount, tracks.size, isEn)
    }
  }
}

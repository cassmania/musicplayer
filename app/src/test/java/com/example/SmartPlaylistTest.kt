package com.example

import com.example.data.SmartPlaylistEngine
import com.example.model.SmartPlaylistRuleType
import com.example.model.TrackItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartPlaylistTest {
  private fun track(
    id: String,
    title: String,
    artist: String,
    genre: String,
    playCount: Int,
    lastPlayedAt: Long = 1000L,
    dateAdded: Long = 0L,
  ) =
    TrackItem(
      id = id,
      title = title,
      artist = artist,
      album = "Album",
      folderName = "Vault",
      genre = genre,
      uriString = "file:///$id.mp3",
      durationMs = 180_000L,
      playCount = playCount,
      lastPlayedAt = lastPlayedAt,
      dateAdded = dateAdded,
    )

  private val sampleLibrary =
    listOf(
      track("t1", "Alpha Pulse", "Artist A", "Synthwave", playCount = 120, lastPlayedAt = 5000L, dateAdded = 100L),
      track("t2", "Beta Drift", "Artist A", "Ambient", playCount = 110, lastPlayedAt = 4000L, dateAdded = 500L),
      track("t3", "Gamma Echo", "Artist B", "Electronic", playCount = 200, lastPlayedAt = 3000L, dateAdded = 300L),
      track("t4", "Delta Night", "Artist C", "Synthwave", playCount = 45, lastPlayedAt = 2000L, dateAdded = 900L),
      track("t5", "Epsilon Horizon", "Artist D", "Unknown", playCount = 90, lastPlayedAt = 1000L, dateAdded = 200L),
      track("t6", "Zero Plays Newest", "Artist E", "Synthwave", playCount = 0, lastPlayedAt = 0L, dateAdded = 1200L),
    )

  @Test
  fun mostPlayedRuleRanksPlayedTracksAndExcludesUnplayed() {
    val result =
      SmartPlaylistEngine.resolveTracks(
        ruleType = SmartPlaylistRuleType.MOST_PLAYED,
        maxTracks = 10,
        allTracks = sampleLibrary,
      )
    assertEquals(listOf("t3", "t1", "t2", "t5", "t4"), result.map { it.id })
  }

  @Test
  fun recentlyAddedRuleRanksByEffectiveDateAddedDescending() {
    val withFallback =
      sampleLibrary +
        track("t7", "Fallback Timestamp", "Artist F", "Ambient", playCount = 1, lastPlayedAt = 1100L, dateAdded = 0L)
    val result =
      SmartPlaylistEngine.resolveTracks(
        ruleType = SmartPlaylistRuleType.RECENTLY_ADDED,
        maxTracks = 5,
        allTracks = withFallback,
      )
    assertEquals(listOf("t6", "t7", "t4", "t2", "t3"), result.map { it.id })
  }

  @Test
  fun genreRuleFiltersCaseInsensitivelyAndSortsByPlays() {
    val result =
      SmartPlaylistEngine.resolveTracks(
        ruleType = SmartPlaylistRuleType.GENRE,
        filterValue = "synthwave",
        maxTracks = 10,
        allTracks = sampleLibrary,
      )
    assertEquals(listOf("t1", "t4", "t6"), result.map { it.id })
  }

  @Test
  fun playFrequencyRuleAppliesMinThresholdAndLimit() {
    val result =
      SmartPlaylistEngine.resolveTracks(
        ruleType = SmartPlaylistRuleType.PLAY_FREQUENCY,
        minPlayCount = 100,
        maxTracks = 2,
        allTracks = sampleLibrary,
      )
    assertEquals(listOf("t3", "t1"), result.map { it.id })
  }

  @Test
  fun artistPopularityRanksByAggregateArtistPlays() {
    // Artist A total = 120 + 110 = 230; Artist B total = 200; Artist D = 90; Artist C = 45; Artist E = 0
    val result =
      SmartPlaylistEngine.resolveTracks(
        ruleType = SmartPlaylistRuleType.ARTIST_POPULARITY,
        maxTracks = 6,
        allTracks = sampleLibrary,
      )
    assertEquals(listOf("t1", "t2", "t3", "t5", "t4", "t6"), result.map { it.id })
  }

  @Test
  fun discoverTopGenresExcludesUnknownAndOrdersByTotalPlays() {
    // Electronic = 200, Synthwave = 165, Ambient = 110, Unknown ignored
    val genres = SmartPlaylistEngine.discoverTopGenres(sampleLibrary, limit = 3)
    assertEquals(listOf("Electronic", "Synthwave", "Ambient"), genres)
  }

  @Test
  fun extractAvailableGenresDeduplicatesAndSorts() {
    val withDupes =
      sampleLibrary + track("t8", "Zeta", "Artist C", "synthwave", playCount = 5)
    val available = SmartPlaylistEngine.extractAvailableGenres(withDupes)
    assertEquals(listOf("Ambient", "Electronic", "Synthwave"), available)
  }

  @Test
  fun formatSubtitleAndMetadataSubtitleLocalizeRuleSummaries() {
    val en =
      SmartPlaylistEngine.formatSubtitle(
        ruleType = SmartPlaylistRuleType.PLAY_FREQUENCY,
        filterValue = null,
        minPlayCount = 50,
        trackCount = 4,
        isEn = true,
      )
    val ko =
      SmartPlaylistEngine.formatSubtitle(
        ruleType = SmartPlaylistRuleType.GENRE,
        filterValue = "Synthwave",
        minPlayCount = 0,
        trackCount = 2,
        isEn = false,
      )
    val mostPlayedMeta =
      SmartPlaylistEngine.formatMetadataSubtitle(
        ruleType = SmartPlaylistRuleType.MOST_PLAYED,
        filterValue = null,
        minPlayCount = 1,
        tracks = listOf(sampleLibrary[2], sampleLibrary[0]),
        isEn = true,
      )
    val recentMeta =
      SmartPlaylistEngine.formatMetadataSubtitle(
        ruleType = SmartPlaylistRuleType.RECENTLY_ADDED,
        filterValue = null,
        minPlayCount = 0,
        tracks = listOf(sampleLibrary[5]),
        isEn = true,
      )
    assertTrue(en.contains("50") && en.contains("4 songs"))
    assertTrue(ko.contains("Synthwave") && ko.contains("2곡"))
    assertTrue(mostPlayedMeta.contains("200") && mostPlayedMeta.contains("2 songs"))
    assertTrue(recentMeta.contains("Zero Plays Newest") && recentMeta.contains("1 songs"))
  }
}

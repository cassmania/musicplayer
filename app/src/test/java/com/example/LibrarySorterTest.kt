package com.example

import com.example.model.LibrarySorter
import com.example.model.SearchFilterScope
import com.example.model.SortOrder
import com.example.model.TrackItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySorterTest {

  private fun track(
    id: String,
    title: String,
    artist: String,
    album: String,
    dateAdded: Long = 0L,
    lastPlayedAt: Long = 0L,
    playCount: Int = 0,
  ) =
    TrackItem(
      id = id,
      title = title,
      artist = artist,
      album = album,
      folderName = "Music",
      uriString = "content://media/$id",
      durationMs = 180_000L,
      playCount = playCount,
      lastPlayedAt = lastPlayedAt,
      dateAdded = dateAdded,
    )

  private val sampleTracks =
    listOf(
      track("1", "Zebra Song", "Beta Artist", "Gamma Album", dateAdded = 1_000L, lastPlayedAt = 500L, playCount = 10),
      track("2", "Alpha Song", "alpha artist", "beta album", dateAdded = 3_000L, lastPlayedAt = 100L, playCount = 50),
      track("3", "Middle Song", "Alpha Artist", "Alpha Album", dateAdded = 2_000L, lastPlayedAt = 900L, playCount = 25),
      track("4", "No Date Fallback", "Gamma Artist", "Alpha Album", dateAdded = 0L, lastPlayedAt = 4_000L, playCount = 5),
    )

  @Test
  fun sortByDateAdded_descendingAndAscending_usesFallbackWhenZero() {
    val desc = LibrarySorter.sortAndFilter(sampleTracks, "", SortOrder.DATE_ADDED, ascending = false)
    assertEquals(listOf("4", "2", "3", "1"), desc.map { it.id })

    val asc = LibrarySorter.sortAndFilter(sampleTracks, "", SortOrder.DATE_ADDED, ascending = true)
    assertEquals(listOf("1", "3", "2", "4"), asc.map { it.id })
  }

  @Test
  fun sortByAlbum_isCaseInsensitiveAndBreaksTiesByArtistThenTitle() {
    val asc = LibrarySorter.sortAndFilter(sampleTracks, "", SortOrder.ALBUM, ascending = true)
    assertEquals(listOf("3", "4", "2", "1"), asc.map { it.id })

    val desc = LibrarySorter.sortAndFilter(sampleTracks, "", SortOrder.ALBUM, ascending = false)
    assertEquals(listOf("1", "2", "3", "4"), desc.map { it.id })
  }

  @Test
  fun sortByArtist_isCaseInsensitiveAndBreaksTiesByAlbumThenTitle() {
    val asc = LibrarySorter.sortAndFilter(sampleTracks, "", SortOrder.ARTIST, ascending = true)
    assertEquals(listOf("3", "2", "1", "4"), asc.map { it.id })

    val desc = LibrarySorter.sortAndFilter(sampleTracks, "", SortOrder.ARTIST, ascending = false)
    assertEquals(listOf("4", "1", "3", "2"), desc.map { it.id })
  }

  @Test
  fun sortByTitleMostPlayedAndRecent_respectsDirectionAndQuery() {
    val filteredByArtist =
      LibrarySorter.sortAndFilter(sampleTracks, "alpha artist", SortOrder.TITLE, ascending = true)
    assertEquals(listOf("2", "3"), filteredByArtist.map { it.id })

    val mostPlayedDesc =
      LibrarySorter.sortAndFilter(sampleTracks, "", SortOrder.MOST_PLAYED, ascending = false)
    assertEquals(listOf("2", "3", "1", "4"), mostPlayedDesc.map { it.id })

    val recentDesc =
      LibrarySorter.sortAndFilter(sampleTracks, "", SortOrder.RECENT, ascending = false)
    assertEquals(listOf("4", "3", "1", "2"), recentDesc.map { it.id })
  }

  @Test
  fun scopedSearch_filtersTracksAlbumsAndArtistsIndependently() {
    val trackOnly =
      LibrarySorter.sortAndFilter(sampleTracks, "alpha", SearchFilterScope.TRACKS, SortOrder.TITLE, true)
    assertEquals(listOf("2"), trackOnly.map { it.id })

    val albumOnly =
      LibrarySorter.sortAndFilter(sampleTracks, "gamma", SearchFilterScope.ALBUMS, SortOrder.TITLE, true)
    assertEquals(listOf("1"), albumOnly.map { it.id })

    val artistOnly =
      LibrarySorter.sortAndFilter(sampleTracks, "gamma", SearchFilterScope.ARTISTS, SortOrder.TITLE, true)
    assertEquals(listOf("4"), artistOnly.map { it.id })

    val groupedAll = LibrarySorter.searchGrouped(sampleTracks, "beta", SearchFilterScope.ALL)
    assertEquals(listOf("2", "1"), groupedAll.tracks.map { it.id })
    assertEquals(listOf("beta album"), groupedAll.albums.map { it.key })
    assertEquals(listOf("Beta Artist"), groupedAll.artists.map { it.key })

    val groupedAlbumsOnly = LibrarySorter.searchGrouped(sampleTracks, "beta", SearchFilterScope.ALBUMS)
    assertTrue(groupedAlbumsOnly.tracks.isEmpty())
    assertEquals(listOf("beta album"), groupedAlbumsOnly.albums.map { it.key })
    assertTrue(groupedAlbumsOnly.artists.isEmpty())

    assertEquals(listOf("Gamma Album"), LibrarySorter.filterAlbums(sampleTracks, "Gamma Album").map { it.key })
    assertEquals(listOf("Gamma Artist"), LibrarySorter.filterArtists(sampleTracks, "gamma").map { it.key })
  }
}

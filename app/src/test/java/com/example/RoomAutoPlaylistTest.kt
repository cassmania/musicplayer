package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.MacAmpDatabase
import com.example.data.MusicRepository
import com.example.data.SettingsStore
import com.example.data.TrackEntity
import com.example.model.SmartPlaylistRuleType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomAutoPlaylistTest {
  private lateinit var context: Context
  private lateinit var db: MacAmpDatabase
  private lateinit var repository: MusicRepository

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db =
      Room.inMemoryDatabaseBuilder(context, MacAmpDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    repository = MusicRepository(context, db, SettingsStore(context))
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun daoQueriesRankMostPlayedAndRecentlyAddedUsingRoomMetadata() = runTest {
    val dao = db.trackDao()
    dao.upsertTracks(
      listOf(
        TrackEntity(
          id = "a",
          title = "Older Hit",
          artist = "Artist 1",
          album = "Album 1",
          folderName = "Vault",
          genre = "Synthwave",
          uriString = "file:///a.mp3",
          durationMs = 120_000L,
          playCount = 15,
          lastPlayedAt = 2_000L,
          dateAdded = 1_000L,
        ),
        TrackEntity(
          id = "b",
          title = "Fresh Track",
          artist = "Artist 2",
          album = "Album 2",
          folderName = "Vault",
          genre = "Ambient",
          uriString = "file:///b.mp3",
          durationMs = 140_000L,
          playCount = 0,
          lastPlayedAt = 0L,
          dateAdded = 9_000L,
        ),
        TrackEntity(
          id = "c",
          title = "Top Anthem",
          artist = "Artist 3",
          album = "Album 3",
          folderName = "Vault",
          genre = "Electronic",
          uriString = "file:///c.mp3",
          durationMs = 160_000L,
          playCount = 42,
          lastPlayedAt = 3_000L,
          dateAdded = 5_000L,
        ),
      ),
    )

    val mostPlayed = dao.queryMostPlayedTracks(limit = 10)
    assertEquals(listOf("c", "a"), mostPlayed.map { it.id })

    val recentlyAdded = dao.queryRecentlyAddedTracks(limit = 10)
    assertEquals(listOf("b", "c", "a"), recentlyAdded.map { it.id })
  }

  @Test
  fun repositoryAutoGeneratesMostPlayedAndRecentlyAddedAndUpdatesReactively() = runTest {
    db.trackDao().upsertTracks(
      listOf(
        TrackEntity(
          id = "t1",
          title = "First Added",
          artist = "Artist A",
          album = "Album A",
          folderName = "Vault",
          genre = "Synthwave",
          uriString = "file:///t1.mp3",
          durationMs = 100_000L,
          playCount = 2,
          lastPlayedAt = 1_000L,
          dateAdded = 1_000L,
        ),
        TrackEntity(
          id = "t2",
          title = "Second Added",
          artist = "Artist B",
          album = "Album B",
          folderName = "Vault",
          genre = "Ambient",
          uriString = "file:///t2.mp3",
          durationMs = 100_000L,
          playCount = 3,
          lastPlayedAt = 2_000L,
          dateAdded = 2_000L,
        ),
      ),
    )

    val created = repository.autoGenerateSmartPlaylistsFromLibrary()
    assertTrue(created >= 2)

    val initialPlaylists = repository.smartPlaylistsFlow.first()
    val mostPlayed = initialPlaylists.firstOrNull { it.ruleType == SmartPlaylistRuleType.MOST_PLAYED }
    val recentlyAdded =
      initialPlaylists.firstOrNull { it.ruleType == SmartPlaylistRuleType.RECENTLY_ADDED }

    assertNotNull(mostPlayed)
    assertNotNull(recentlyAdded)
    assertEquals("Most Played", mostPlayed?.titleEn)
    assertEquals("Recently Added", recentlyAdded?.titleEn)
    assertEquals(listOf("t2", "t1"), mostPlayed?.tracks?.map { it.id })
    assertEquals(listOf("t2", "t1"), recentlyAdded?.tracks?.map { it.id })

    // Playing t1 multiple times promotes it to #1 in Most Played; adding t3 puts it #1 in Recently Added
    repository.recordTrackPlayed("t1")
    repository.recordTrackPlayed("t1")
    db.trackDao().upsertTracks(
      listOf(
        TrackEntity(
          id = "t3",
          title = "Newest Import",
          artist = "Artist C",
          album = "Album C",
          folderName = "Vault",
          genre = "Electronic",
          uriString = "file:///t3.mp3",
          durationMs = 100_000L,
          playCount = 0,
          lastPlayedAt = 0L,
          dateAdded = 9_999L,
        ),
      ),
    )

    val updatedPlaylists = repository.smartPlaylistsFlow.first()
    val updatedMostPlayed =
      updatedPlaylists.first { it.ruleType == SmartPlaylistRuleType.MOST_PLAYED }
    val updatedRecentlyAdded =
      updatedPlaylists.first { it.ruleType == SmartPlaylistRuleType.RECENTLY_ADDED }

    assertEquals(listOf("t1", "t2"), updatedMostPlayed.tracks.map { it.id })
    assertEquals(listOf("t3", "t2", "t1"), updatedRecentlyAdded.tracks.map { it.id })
  }
}

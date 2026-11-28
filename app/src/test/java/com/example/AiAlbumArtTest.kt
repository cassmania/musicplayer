package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.ai.AlbumArtGenerationRequest
import com.example.ai.AlbumArtStylePreset
import com.example.ai.MissingMetadataIssue
import com.example.ai.PlaceholderAiAlbumArtRepository
import com.example.ai.TrackMetadataInspector
import com.example.data.MacAmpDatabase
import com.example.model.TrackItem
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class AiAlbumArtTest {

  @Test
  fun inspectMissingMetadata_flagsMissingArtworkAndUnknownTags() {
    val incompleteTrack =
      TrackItem(
        id = "track_missing_1",
        title = "Midnight Skyline",
        artist = "Unknown Artist",
        album = "Unknown Album",
        folderName = "Downloads",
        genre = "Unknown",
        uriString = "content://media/external/audio/1",
        durationMs = 210_000L,
        artworkUri = null,
      )

    val issues = TrackMetadataInspector.inspectMissingMetadata(incompleteTrack)
    assertTrue(issues.contains(MissingMetadataIssue.MISSING_ARTWORK))
    assertTrue(issues.contains(MissingMetadataIssue.UNKNOWN_ARTIST))
    assertTrue(issues.contains(MissingMetadataIssue.UNKNOWN_ALBUM))
    assertTrue(issues.contains(MissingMetadataIssue.UNKNOWN_GENRE))
    assertTrue(TrackMetadataInspector.needsAiArtwork(incompleteTrack))

    val completeTrack =
      incompleteTrack.copy(
        artist = "Neon Sailors",
        album = "Coastline",
        genre = "Synthwave",
        artworkUri = "content://media/external/audio/albumart/99",
      )
    assertEquals(emptyList<MissingMetadataIssue>(), TrackMetadataInspector.inspectMissingMetadata(completeTrack))
    assertFalse(TrackMetadataInspector.needsAiArtwork(completeTrack))
  }

  @Test
  fun buildAlbumArtPrompt_usesTitleAndArtistTagsAndHandlesUnknownGracefully() {
    val promptWithTags =
      TrackMetadataInspector.buildAlbumArtPrompt(
        title = "Velvet Horizons",
        artist = "Solaris Collective",
        album = "Glass Tape",
        genre = "Ambient",
        style = AlbumArtStylePreset.LIQUID_GLASS,
      )
    assertTrue(promptWithTags.contains("Velvet Horizons"))
    assertTrue(promptWithTags.contains("Solaris Collective"))
    assertTrue(promptWithTags.contains("Ambient"))

    val promptWithoutArtist =
      TrackMetadataInspector.buildAlbumArtPrompt(
        title = "Untitled Night Demo",
        artist = "Unknown Artist",
        album = "Unknown Album",
        genre = "Unknown",
        style = AlbumArtStylePreset.AUTO,
      )
    assertTrue(promptWithoutArtist.contains("Untitled Night Demo"))
    assertFalse(promptWithoutArtist.contains("Unknown Artist"))
  }

  @Test
  fun placeholderRepository_generatesLabeledSampleCoversDeterministically() = runTest {
    val repository = PlaceholderAiAlbumArtRepository()
    assertTrue(repository.requiresFirebaseSetup)

    val resultA =
      repository.generateAlbumArt(
        AlbumArtGenerationRequest(
          trackId = "t1",
          title = "Midnight Pulse",
          artist = "Sonata Core Lab",
          album = "macOS Glass Sessions",
          genre = "Synthwave",
          style = AlbumArtStylePreset.NEON_SYNTH,
        ),
      )

    val resultB =
      repository.generateAlbumArt(
        AlbumArtGenerationRequest(
          trackId = "t2",
          title = "Aurora Drift",
          artist = "Sequoia Ensemble",
          album = "Obsidian Tape",
          genre = "Ambient",
          style = AlbumArtStylePreset.DREAMSCAPE,
        ),
      )

    assertTrue(resultA.isPlaceholder)
    assertTrue(resultA.noticeEn.contains("Firebase", ignoreCase = true))
    assertEquals(512, resultA.bitmap.width)
    assertEquals(512, resultA.bitmap.height)
    assertEquals(512, resultB.bitmap.width)
    assertEquals(512, resultB.bitmap.height)
    assertTrue(resultA.prompt.contains("Midnight Pulse"))
    assertTrue(resultA.prompt.contains("Sonata Core Lab"))
    assertTrue(resultB.prompt.contains("Aurora Drift"))
    assertTrue(resultB.prompt.contains("Sequoia Ensemble"))
    val paletteA = PlaceholderAiAlbumArtRepository.selectPalette("Midnight Pulse", "Sonata Core Lab", AlbumArtStylePreset.NEON_SYNTH.id)
    val paletteB = PlaceholderAiAlbumArtRepository.selectPalette("Aurora Drift", "Sequoia Ensemble", AlbumArtStylePreset.DREAMSCAPE.id)
    assertFalse(paletteA == paletteB)
  }

  @Test
  fun macAmpDatabase_recoversFromMismatchedVersion5AndMigratesVersion4() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbFile = context.getDatabasePath("macamp_library.db")
    dbFile.parentFile?.mkdirs()

    // Simulate legacy pre-bump v5 database with old identity hash (exact emulator crash trigger)
    SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { legacyV5 ->
      legacyV5.execSQL("DROP TABLE IF EXISTS tracks")
      legacyV5.execSQL(
        "CREATE TABLE tracks (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT NOT NULL, folderName TEXT NOT NULL, genre TEXT NOT NULL, uriString TEXT NOT NULL, durationMs INTEGER NOT NULL, playCount INTEGER NOT NULL, isFavorite INTEGER NOT NULL, lastPlayedAt INTEGER NOT NULL, dateAdded INTEGER NOT NULL, fallbackArtRes INTEGER NOT NULL, artworkUri TEXT)",
      )
      legacyV5.execSQL(
        "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)",
      )
      legacyV5.execSQL(
        "INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, '88426eb328125fc65a4f98a5b397f691')",
      )
      legacyV5.version = 5
    }

    val db = MacAmpDatabase.getInstance(context)
    // Triggers Room onOpen + destructive fallback from mismatched v5 -> v6 without IllegalStateException
    assertEquals(0, db.trackDao().countTracks())
    MacAmpDatabase.clearInstanceForTesting()

    dbFile.delete()
    SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { legacyV4 ->
      legacyV4.execSQL(
        """
        CREATE TABLE tracks (
          id TEXT NOT NULL PRIMARY KEY,
          title TEXT NOT NULL,
          artist TEXT NOT NULL,
          album TEXT NOT NULL,
          folderName TEXT NOT NULL,
          genre TEXT NOT NULL,
          uriString TEXT NOT NULL,
          durationMs INTEGER NOT NULL,
          playCount INTEGER NOT NULL,
          isFavorite INTEGER NOT NULL,
          lastPlayedAt INTEGER NOT NULL,
          dateAdded INTEGER NOT NULL,
          fallbackArtRes INTEGER NOT NULL,
          artworkUri TEXT
        )
        """.trimIndent(),
      )
      legacyV4.execSQL(
        "CREATE TABLE playlists (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, createdAt INTEGER NOT NULL)",
      )
      legacyV4.execSQL(
        "CREATE TABLE playlist_tracks (playlistId INTEGER NOT NULL, trackId TEXT NOT NULL, sortOrder INTEGER NOT NULL, PRIMARY KEY(playlistId, trackId))",
      )
      legacyV4.execSQL(
        "CREATE TABLE ota_themes (id TEXT NOT NULL PRIMARY KEY, nameKo TEXT NOT NULL, nameEn TEXT NOT NULL, topGradientHex TEXT NOT NULL, bottomGradientHex TEXT NOT NULL, swatchStartHex TEXT NOT NULL, swatchEndHex TEXT NOT NULL, accentHex TEXT NOT NULL)",
      )
      legacyV4.execSQL(
        "CREATE TABLE ota_presets (id TEXT NOT NULL PRIMARY KEY, nameKo TEXT NOT NULL, nameEn TEXT NOT NULL, bands10Json TEXT NOT NULL, bassBoost INTEGER NOT NULL, virtualizer INTEGER NOT NULL, reverbIndex INTEGER NOT NULL)",
      )
      legacyV4.execSQL(
        "CREATE TABLE videos (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, uriString TEXT NOT NULL, addedAt INTEGER NOT NULL)",
      )
      legacyV4.execSQL(
        "CREATE TABLE lyrics_cache (trackId TEXT NOT NULL PRIMARY KEY, matchedTitle TEXT NOT NULL, matchedArtist TEXT NOT NULL, syncedLyrics TEXT, plainLyrics TEXT, isInstrumental INTEGER NOT NULL, sourceLabel TEXT NOT NULL, fetchedAt INTEGER NOT NULL)",
      )
      legacyV4.execSQL(
        "CREATE TABLE smart_playlists (id TEXT NOT NULL PRIMARY KEY, titleKo TEXT NOT NULL, titleEn TEXT NOT NULL, ruleType TEXT NOT NULL, filterValue TEXT, minPlayCount INTEGER NOT NULL, maxTracks INTEGER NOT NULL, isSystemPreset INTEGER NOT NULL, createdAt INTEGER NOT NULL)",
      )
      legacyV4.execSQL(
        "INSERT INTO tracks (id, title, artist, album, folderName, genre, uriString, durationMs, playCount, isFavorite, lastPlayedAt, dateAdded, fallbackArtRes, artworkUri) VALUES ('keep_1', 'Migrated Song', 'Artist', 'Album', 'Folder', 'Synthwave', 'file:///x.mp3', 120000, 3, 1, 1000, 2000, 0, NULL)",
      )
      legacyV4.version = 4
    }

    val migratedDb = MacAmpDatabase.getInstance(context)
    val snapshot = migratedDb.trackDao().getAllTracksSnapshot()
    assertEquals(1, snapshot.size)
    assertEquals("keep_1", snapshot.first().id)
    assertFalse(snapshot.first().isAiGeneratedArt)
    MacAmpDatabase.clearInstanceForTesting()
  }
}

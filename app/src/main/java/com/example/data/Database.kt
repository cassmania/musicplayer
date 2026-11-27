package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.R
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "tracks")
data class TrackEntity(
  @PrimaryKey val id: String,
  val title: String,
  val artist: String,
  val album: String,
  val folderName: String,
  val genre: String = "Unknown",
  val uriString: String,
  val durationMs: Long,
  val playCount: Int = 0,
  val isFavorite: Boolean = false,
  val lastPlayedAt: Long = 0L,
  val dateAdded: Long = 0L,
  val fallbackArtRes: Int = R.drawable.img_album_midnight,
  val artworkUri: String? = null,
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "playlist_tracks", primaryKeys = ["playlistId", "trackId"])
data class PlaylistTrackCrossRef(
  val playlistId: Long,
  val trackId: String,
  val sortOrder: Int = 0,
)

@Entity(tableName = "ota_themes")
data class OtaThemeEntity(
  @PrimaryKey val id: String,
  val nameKo: String,
  val nameEn: String,
  val topGradientHex: String,
  val bottomGradientHex: String,
  val swatchStartHex: String,
  val swatchEndHex: String,
  val accentHex: String,
)

@Entity(tableName = "ota_presets")
data class OtaPresetEntity(
  @PrimaryKey val id: String,
  val nameKo: String,
  val nameEn: String,
  val bands10Json: String,
  val bassBoost: Int,
  val virtualizer: Int,
  val reverbIndex: Int,
)

@Entity(tableName = "videos")
data class VideoEntity(
  @PrimaryKey val id: String,
  val title: String,
  val uriString: String,
  val addedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "lyrics_cache")
data class LyricsCacheEntity(
  @PrimaryKey val trackId: String,
  val matchedTitle: String,
  val matchedArtist: String,
  val syncedLyrics: String?,
  val plainLyrics: String?,
  val isInstrumental: Boolean,
  val sourceLabel: String,
  val fetchedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "smart_playlists")
data class SmartPlaylistEntity(
  @PrimaryKey val id: String,
  val titleKo: String,
  val titleEn: String,
  val ruleType: String,
  val filterValue: String? = null,
  val minPlayCount: Int = 0,
  val maxTracks: Int = 25,
  val isSystemPreset: Boolean = true,
  val createdAt: Long = System.currentTimeMillis(),
)

@Dao
interface TrackDao {
  @Query("SELECT * FROM tracks ORDER BY title ASC")
  fun observeAllTracks(): Flow<List<TrackEntity>>

  @Query("SELECT * FROM tracks")
  suspend fun getAllTracksSnapshot(): List<TrackEntity>

  @Query("SELECT COUNT(*) FROM tracks")
  suspend fun countTracks(): Int

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertTracksIgnore(tracks: List<TrackEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertTracks(tracks: List<TrackEntity>)

  @Query("UPDATE tracks SET isFavorite = NOT isFavorite WHERE id = :trackId")
  suspend fun toggleFavorite(trackId: String)

  @Query("UPDATE tracks SET isFavorite = :favorite WHERE id = :trackId")
  suspend fun setFavorite(trackId: String, favorite: Boolean)

  @Query("UPDATE tracks SET playCount = playCount + 1, lastPlayedAt = :playedAt WHERE id = :trackId")
  suspend fun recordPlay(trackId: String, playedAt: Long)

  @Query("UPDATE tracks SET playCount = :count WHERE id = :trackId")
  suspend fun setPlayCount(trackId: String, count: Int)

  @Query("DELETE FROM tracks WHERE id = :trackId")
  suspend fun deleteTrack(trackId: String)

  @Query("UPDATE tracks SET genre = :genre WHERE id = :id AND (genre = 'Unknown' OR genre = '')")
  suspend fun updateGenreIfUnknown(id: String, genre: String)

  @Query("SELECT * FROM tracks WHERE LOWER(genre) = LOWER(:genre) ORDER BY playCount DESC, lastPlayedAt DESC, title ASC LIMIT :limit")
  suspend fun queryTracksByGenre(genre: String, limit: Int): List<TrackEntity>

  @Query("SELECT * FROM tracks WHERE playCount >= :minPlays ORDER BY playCount DESC, lastPlayedAt DESC, title ASC LIMIT :limit")
  suspend fun queryTracksByPlayFrequency(minPlays: Int, limit: Int): List<TrackEntity>

  @Query(
    """
    SELECT t.* FROM tracks t
    INNER JOIN (
      SELECT artist, SUM(playCount) AS totalPlays
      FROM tracks
      GROUP BY artist
    ) a ON t.artist = a.artist
    ORDER BY a.totalPlays DESC, t.playCount DESC, t.title ASC
    LIMIT :limit
    """,
  )
  suspend fun queryTracksByArtistPopularity(limit: Int): List<TrackEntity>

  @Query(
    """
    SELECT * FROM tracks
    WHERE playCount > 0
    ORDER BY playCount DESC, lastPlayedAt DESC, title ASC
    LIMIT :limit
    """,
  )
  suspend fun queryMostPlayedTracks(limit: Int): List<TrackEntity>

  @Query(
    """
    SELECT * FROM tracks
    ORDER BY CASE WHEN dateAdded > 0 THEN dateAdded ELSE lastPlayedAt END DESC, title ASC
    LIMIT :limit
    """,
  )
  suspend fun queryRecentlyAddedTracks(limit: Int): List<TrackEntity>
}

@Dao
interface LibraryDao {
  @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
  fun observePlaylists(): Flow<List<PlaylistEntity>>

  @Query("SELECT * FROM playlist_tracks ORDER BY sortOrder ASC")
  fun observePlaylistRefs(): Flow<List<PlaylistTrackCrossRef>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPlaylist(playlist: PlaylistEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPlaylistTrack(ref: PlaylistTrackCrossRef)

  @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
  suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String)

  @Query("DELETE FROM playlists WHERE id = :playlistId")
  suspend fun deletePlaylist(playlistId: Long)

  @Query("SELECT * FROM ota_themes")
  fun observeOtaThemes(): Flow<List<OtaThemeEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertOtaThemes(themes: List<OtaThemeEntity>)

  @Query("SELECT * FROM ota_presets")
  fun observeOtaPresets(): Flow<List<OtaPresetEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertOtaPresets(presets: List<OtaPresetEntity>)

  @Query("SELECT * FROM videos ORDER BY addedAt DESC")
  fun observeVideos(): Flow<List<VideoEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertVideos(videos: List<VideoEntity>)

  @Query("SELECT * FROM smart_playlists ORDER BY isSystemPreset DESC, createdAt DESC")
  fun observeSmartPlaylists(): Flow<List<SmartPlaylistEntity>>

  @Query("SELECT COUNT(*) FROM smart_playlists")
  suspend fun countSmartPlaylists(): Int

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertSmartPlaylistsIgnore(playlists: List<SmartPlaylistEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSmartPlaylist(playlist: SmartPlaylistEntity)

  @Query("DELETE FROM smart_playlists WHERE id = :id")
  suspend fun deleteSmartPlaylist(id: String)
}

@Dao
interface LyricsDao {
  @Query("SELECT * FROM lyrics_cache WHERE trackId = :trackId LIMIT 1")
  suspend fun getLyricsForTrack(trackId: String): LyricsCacheEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLyrics(entity: LyricsCacheEntity)

  @Query("DELETE FROM lyrics_cache WHERE trackId = :trackId")
  suspend fun deleteLyricsForTrack(trackId: String)
}

@Database(
  entities = [
    TrackEntity::class,
    PlaylistEntity::class,
    PlaylistTrackCrossRef::class,
    OtaThemeEntity::class,
    OtaPresetEntity::class,
    VideoEntity::class,
    LyricsCacheEntity::class,
    SmartPlaylistEntity::class,
  ],
  version = 5,
  exportSchema = false,
)
abstract class MacAmpDatabase : RoomDatabase() {
  abstract fun trackDao(): TrackDao
  abstract fun libraryDao(): LibraryDao
  abstract fun lyricsDao(): LyricsDao

  companion object {
    @Volatile
    private var instance: MacAmpDatabase? = null

    private val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS lyrics_cache (
              trackId TEXT NOT NULL PRIMARY KEY,
              matchedTitle TEXT NOT NULL,
              matchedArtist TEXT NOT NULL,
              syncedLyrics TEXT,
              plainLyrics TEXT,
              isInstrumental INTEGER NOT NULL,
              sourceLabel TEXT NOT NULL,
              fetchedAt INTEGER NOT NULL
            )
            """.trimIndent(),
          )
        }
      }

    private val MIGRATION_2_3 =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE tracks ADD COLUMN dateAdded INTEGER NOT NULL DEFAULT 0")
        }
      }

    private val MIGRATION_3_4 =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE tracks ADD COLUMN genre TEXT NOT NULL DEFAULT 'Unknown'")
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS smart_playlists (
              id TEXT NOT NULL PRIMARY KEY,
              titleKo TEXT NOT NULL,
              titleEn TEXT NOT NULL,
              ruleType TEXT NOT NULL,
              filterValue TEXT,
              minPlayCount INTEGER NOT NULL DEFAULT 0,
              maxTracks INTEGER NOT NULL DEFAULT 25,
              isSystemPreset INTEGER NOT NULL DEFAULT 1,
              createdAt INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
          )
        }
      }

    private val MIGRATION_4_5 =
      object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
          val now = System.currentTimeMillis()
          db.execSQL(
            """
            INSERT OR IGNORE INTO smart_playlists
              (id, titleKo, titleEn, ruleType, filterValue, minPlayCount, maxTracks, isSystemPreset, createdAt)
            VALUES
              ('smart_most_played', '최다 재생', 'Most Played', 'MOST_PLAYED', NULL, 1, 25, 1, ${now + 2000L}),
              ('smart_recently_added', '최근 추가된 곡', 'Recently Added', 'RECENTLY_ADDED', NULL, 0, 25, 1, ${now + 1000L})
            """.trimIndent(),
          )
        }
      }

    fun getInstance(context: Context): MacAmpDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
              context.applicationContext,
              MacAmpDatabase::class.java,
              "macamp_library.db",
            )
              .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
              .build()
              .also { instance = it }
        }
    }
  }
}

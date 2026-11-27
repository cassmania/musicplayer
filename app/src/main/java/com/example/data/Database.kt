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
  ],
  version = 3,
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

    fun getInstance(context: Context): MacAmpDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
              context.applicationContext,
              MacAmpDatabase::class.java,
              "macamp_library.db",
            )
              .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
              .build()
              .also { instance = it }
        }
    }
  }
}

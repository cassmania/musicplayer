package com.example.model

import androidx.annotation.DrawableRes
import com.example.R
import kotlinx.serialization.Serializable

enum class LanguageMode(val code: String, val displayName: String) {
  KO("ko", "한국어"),
  EN("en", "English"),
}

enum class LibraryTab(val labelKo: String, val labelEn: String) {
  FOR_YOU("나를 위한", "For You"),
  SONGS("노래", "Songs"),
  PLAYLISTS("플레이리스트", "Playlists"),
  FOLDERS("폴더", "Folders"),
  ALBUMS("앨범", "Albums"),
  ARTISTS("아티스트", "Artists"),
}

enum class SortOrder(
  val labelKo: String,
  val labelEn: String,
  val defaultAscending: Boolean,
) {
  DATE_ADDED("추가된 날짜순", "Date Added", defaultAscending = false),
  ALBUM("앨범순", "Album", defaultAscending = true),
  ARTIST("아티스트순", "Artist", defaultAscending = true),
  TITLE("제목순", "Title", defaultAscending = true),
  MOST_PLAYED("최다 재생순", "Most Played", defaultAscending = false),
  RECENT("최근 재생순", "Recently Played", defaultAscending = false),
}

enum class RepeatMode {
  OFF,
  ALL,
  ONE,
}

enum class ReverbPreset(val index: Int, val labelKo: String, val labelEn: String) {
  NONE(0, "없음", "None"),
  SMALL_ROOM(1, "작은 방", "Small Room"),
  MEDIUM_ROOM(2, "중간 방", "Medium Room"),
  LARGE_ROOM(3, "큰 방", "Large Room"),
  MEDIUM_HALL(4, "중간 전당", "Medium Hall"),
  LARGE_HALL(5, "큰 전당", "Large Hall"),
  PLATE(6, "접시", "Plate"),
}

data class TrackItem(
  val id: String,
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
  @DrawableRes val fallbackArtRes: Int = R.drawable.img_album_midnight,
  val artworkUri: String? = null,
)

object LibrarySorter {
  fun effectiveDateAdded(track: TrackItem): Long =
    if (track.dateAdded > 0L) track.dateAdded else track.lastPlayedAt

  fun sortAndFilter(
    tracks: List<TrackItem>,
    query: String,
    sortOrder: SortOrder,
    ascending: Boolean,
  ): List<TrackItem> {
    val q = query.trim().lowercase()
    val filtered =
      if (q.isEmpty()) tracks
      else tracks.filter {
        it.title.lowercase().contains(q) ||
          it.artist.lowercase().contains(q) ||
          it.album.lowercase().contains(q) ||
          it.folderName.lowercase().contains(q)
      }

    val comparator: Comparator<TrackItem> =
      when (sortOrder) {
        SortOrder.DATE_ADDED ->
          primaryComparator(ascending) { effectiveDateAdded(it) }
            .thenBy { it.title.lowercase() }
            .thenBy { it.id }
        SortOrder.ALBUM ->
          primaryComparator(ascending) { it.album.lowercase() }
            .thenBy { it.artist.lowercase() }
            .thenBy { it.title.lowercase() }
            .thenBy { it.id }
        SortOrder.ARTIST ->
          primaryComparator(ascending) { it.artist.lowercase() }
            .thenBy { it.album.lowercase() }
            .thenBy { it.title.lowercase() }
            .thenBy { it.id }
        SortOrder.TITLE ->
          primaryComparator(ascending) { it.title.lowercase() }
            .thenBy { it.artist.lowercase() }
            .thenBy { it.id }
        SortOrder.MOST_PLAYED ->
          primaryComparator(ascending) { it.playCount }
            .thenBy { it.title.lowercase() }
            .thenBy { it.id }
        SortOrder.RECENT ->
          primaryComparator(ascending) { it.lastPlayedAt }
            .thenBy { it.title.lowercase() }
            .thenBy { it.id }
      }

    return filtered.sortedWith(comparator)
  }

  private fun <T : Comparable<T>> primaryComparator(
    ascending: Boolean,
    selector: (TrackItem) -> T,
  ): Comparator<TrackItem> =
    if (ascending) compareBy(selector) else compareByDescending(selector)
}

data class PlaylistItem(
  val id: Long,
  val name: String,
  val trackIds: List<String>,
)

data class VideoItem(
  val id: String,
  val title: String,
  val uriString: String,
  val addedAt: Long,
)

data class LyricLine(
  val timestampMs: Long?,
  val text: String,
)

sealed interface LyricsState {
  data object Idle : LyricsState

  data class Loading(
    val trackId: String,
    val queryTitle: String,
    val queryArtist: String,
  ) : LyricsState

  data class Loaded(
    val trackId: String,
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val isInstrumental: Boolean,
    val sourceLabel: String,
    val matchedTitle: String,
    val matchedArtist: String,
  ) : LyricsState

  data class NotFound(
    val trackId: String,
    val queryTitle: String,
    val queryArtist: String,
  ) : LyricsState

  data class Error(
    val trackId: String,
    val message: String,
    val queryTitle: String,
    val queryArtist: String,
  ) : LyricsState
}

@Serializable
data class EqPresetModel(
  val id: String,
  val nameKo: String,
  val nameEn: String,
  val bands10: List<Float>,
  val bassBoost: Int = 350,
  val virtualizer: Int = 300,
  val reverbIndex: Int = 0,
  val isOta: Boolean = false,
)

@Serializable
data class SkinThemeModel(
  val id: String,
  val nameKo: String,
  val nameEn: String,
  val topGradientHex: String,
  val bottomGradientHex: String,
  val swatchStartHex: String,
  val swatchEndHex: String,
  val accentHex: String,
  val isOta: Boolean = false,
)

@Serializable
data class RustCoreMeta(
  val crate: String = "sonata_core",
  val version: String = "0.2.0",
  val abiTargets: List<String> = listOf("arm64-v8a", "armeabi-v7a", "x86_64"),
)

@Serializable
data class ObsidianManifest(
  val id: String = "macamp-rust-player",
  val name: String = "MacAmp",
  val version: String = "1.2.0",
  val minAppVersion: String = "1.0.0",
  val bundleVersion: String = "2026.11.2",
  val description: String = "",
  val author: String = "MacAmp Audio Lab",
  val isDesktopOnly: Boolean = false,
  val rustCore: RustCoreMeta = RustCoreMeta(),
  val otaFeedUrl: String = "",
  val bundleUrl: String = "",
)

@Serializable
data class ObsidianVersionEntry(
  val minAppVersion: String,
  val bundleVersion: String,
  val releaseNotes: String,
  val bundleTag: String,
)

@Serializable
data class OtaBundlePayload(
  val bundleVersion: String,
  val minAppVersion: String,
  val releaseNotes: String,
  val themes: List<SkinThemeModel> = emptyList(),
  val eqPresets: List<EqPresetModel> = emptyList(),
)

data class PlayerSettings(
  val activeSkinId: String = "royal_blue",
  val eqEnabled: Boolean = true,
  val activeEqPresetId: String = "electronic",
  val is10BandMode: Boolean = true,
  val customBands10: List<Float> = listOf(4f, 4f, 3f, 2f, -1f, 1.5f, 2.5f, 3.5f, 4.5f, 4f),
  val reverbIndex: Int = 5,
  val bassBoost: Int = 650,
  val virtualizer: Int = 700,
  val concurrentPlayback: Boolean = false,
  val crossfadeEnabled: Boolean = false,
  val crossfadeDurationSec: Int = 4,
  val gaplessEnabled: Boolean = true,
  val pauseOnDisconnect: Boolean = true,
  val notificationsEnabled: Boolean = true,
  val dockFloatingGlow: Boolean = true,
  val language: LanguageMode = LanguageMode.KO,
  val librarySortOrder: SortOrder = SortOrder.TITLE,
  val librarySortAscending: Boolean = true,
  val lastBackupTimestamp: String = "백업 기록 없음",
  val installedBundleVersion: String = "2026.11.2",
  val customOtaFeedUrl: String = "",
)

@Serializable
data class BackupSnapshot(
  val exportedAt: String,
  val appVersion: String,
  val activeSkinId: String,
  val activeEqPresetId: String,
  val eqEnabled: Boolean,
  val is10BandMode: Boolean,
  val customBands10: List<Float>,
  val reverbIndex: Int,
  val bassBoost: Int,
  val virtualizer: Int,
  val favoriteTrackIds: List<String>,
  val playCounts: Map<String, Int>,
  val playlists: Map<String, List<String>>,
)

object BuiltinCatalog {
  val bands10Labels = listOf("31Hz", "62Hz", "125Hz", "250Hz", "500Hz", "1kHz", "2kHz", "4kHz", "8kHz", "16kHz")
  val bands5Labels = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")
  val bands10Hz = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
  val bands5Hz = floatArrayOf(60f, 230f, 910f, 3600f, 14000f)

  val defaultSkins: List<SkinThemeModel> =
    listOf(
      SkinThemeModel("crimson", "크림슨 스튜디오", "Crimson Studio", "#3A1012", "#0B0C10", "#6B1A1D", "#250A0B", "#E52521"),
      SkinThemeModel("royal_blue", "로열 블루 (macOS)", "Royal Blue", "#0F2F63", "#090D16", "#2563EB", "#0E2D6B", "#3B82F6"),
      SkinThemeModel("violet", "네온 바이올렛", "Neon Violet", "#3B1261", "#0B0A14", "#8B5CF6", "#3B0764", "#A855F7"),
      SkinThemeModel("bronze", "웜 브론즈", "Warm Bronze", "#472C1B", "#0D0B0A", "#A67C52", "#452715", "#D97706"),
      SkinThemeModel("teal", "오션 틸", "Ocean Teal", "#0B3A3D", "#080D10", "#14B8A6", "#0F4C5C", "#2DD4BF"),
      SkinThemeModel("berry", "베리 글래스", "Berry Glass", "#4C1232", "#0D090E", "#EC4899", "#6D1242", "#F43F5E"),
      SkinThemeModel("slate", "슬레이트 미스트", "Slate Mist", "#1E3446", "#090D12", "#64748B", "#1E293B", "#38BDF8"),
      SkinThemeModel("amber", "앰버 튜브", "Amber Tube", "#452208", "#0E0A07", "#D97706", "#582707", "#F59E0B"),
      SkinThemeModel("graphite", "그래파이트 실버", "Graphite Silver", "#2C303A", "#0A0B0E", "#94A3B8", "#334155", "#E2E8F0"),
      SkinThemeModel("emerald", "에메랄드 포레스트", "Emerald Forest", "#0E3B1D", "#080D0A", "#22C55E", "#14532D", "#4ADE80"),
    )
}

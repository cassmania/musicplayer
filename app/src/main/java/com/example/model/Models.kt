package com.example.model

import androidx.annotation.DrawableRes
import com.example.R
import kotlinx.serialization.Serializable

enum class LanguageMode(val code: String, val displayName: String) {
  KO("ko", "한국어"),
  EN("en", "English"),
}

enum class LibraryTab(val labelKo: String, val labelEn: String) {
  FOR_YOU("홈", "Home"),
  PLAYLISTS("플레이리스트", "Playlists"),
  SONGS("노래", "Songs"),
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

enum class GlassBlurIntensity(
  val labelKo: String,
  val labelEn: String,
  val blurRadiusDp: Float,
  val surfaceAlpha: Float,
  val elevatedAlpha: Float,
  val borderAlpha: Float,
  val sheetAlpha: Float,
  val backdropGlowAlpha: Float,
) {
  CLEAR("투명", "Clear", blurRadiusDp = 0f, surfaceAlpha = 0.04f, elevatedAlpha = 0.07f, borderAlpha = 0.10f, sheetAlpha = 0.97f, backdropGlowAlpha = 0.12f),
  SUBTLE("은은함", "Subtle", blurRadiusDp = 8f, surfaceAlpha = 0.07f, elevatedAlpha = 0.12f, borderAlpha = 0.15f, sheetAlpha = 0.93f, backdropGlowAlpha = 0.22f),
  FROSTED("프로스티드", "Frosted", blurRadiusDp = 18f, surfaceAlpha = 0.11f, elevatedAlpha = 0.18f, borderAlpha = 0.22f, sheetAlpha = 0.88f, backdropGlowAlpha = 0.34f),
  DEEP("딥 블러", "Deep Blur", blurRadiusDp = 30f, surfaceAlpha = 0.16f, elevatedAlpha = 0.25f, borderAlpha = 0.30f, sheetAlpha = 0.80f, backdropGlowAlpha = 0.46f),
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

enum class VisualizerDisplayMode(val labelKo: String, val labelEn: String) {
  SPECTRUM("스펙트럼", "Spectrum"),
  WAVEFORM("파형", "Waveform"),
  DUAL("듀얼", "Dual"),
}

data class TrackItem(
  val id: String,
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
  @DrawableRes val fallbackArtRes: Int = R.drawable.img_album_midnight,
  val artworkUri: String? = null,
  val isAiGeneratedArt: Boolean = false,
)

enum class SearchFilterScope(val labelKo: String, val labelEn: String) {
  ALL("전체", "All"),
  TRACKS("노래", "Tracks"),
  ALBUMS("앨범", "Albums"),
  ARTISTS("아티스트", "Artists"),
}

data class LibrarySearchResults(
  val tracks: List<TrackItem> = emptyList(),
  val albums: List<Map.Entry<String, List<TrackItem>>> = emptyList(),
  val artists: List<Map.Entry<String, List<TrackItem>>> = emptyList(),
) {
  val totalCount: Int
    get() = tracks.size + albums.size + artists.size

  val isEmpty: Boolean
    get() = tracks.isEmpty() && albums.isEmpty() && artists.isEmpty()
}

object LibrarySorter {
  fun effectiveDateAdded(track: TrackItem): Long =
    if (track.dateAdded > 0L) track.dateAdded else track.lastPlayedAt

  fun sortAndFilter(
    tracks: List<TrackItem>,
    query: String,
    sortOrder: SortOrder,
    ascending: Boolean,
  ): List<TrackItem> =
    sortAndFilter(
      tracks = tracks,
      query = query,
      scope = SearchFilterScope.ALL,
      sortOrder = sortOrder,
      ascending = ascending,
    )

  fun sortAndFilter(
    tracks: List<TrackItem>,
    query: String,
    scope: SearchFilterScope,
    sortOrder: SortOrder,
    ascending: Boolean,
  ): List<TrackItem> {
    val q = query.trim().lowercase()
    val fields = { track: TrackItem ->
      when (scope) {
        SearchFilterScope.ALL -> track.title + " " + track.artist + " " + track.album + " " + track.folderName + " " + track.genre + " " + fileNameOf(track)
        SearchFilterScope.TRACKS -> track.title + " " + fileNameOf(track)
        SearchFilterScope.ALBUMS -> track.album
        SearchFilterScope.ARTISTS -> track.artist
      }
    }
    // 검색어 그대로(띄어쓰기 무시) 들어 있는 곡이 있으면 그 곡만, 없으면 낱말이 모두 들어 있는 곡으로 넓힌다
    val filtered =
      if (q.isEmpty()) tracks
      else {
        val phrase = normalizeForSearch(q)
        tracks.filter { normalizeForSearch(fields(it)).contains(phrase) }.ifEmpty { tracks.filter { matchesQuery(fields(it), q) } }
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

  fun filterAlbums(tracks: List<TrackItem>, query: String): List<Map.Entry<String, List<TrackItem>>> {
    val q = query.trim().lowercase()
    return tracks
      .groupBy { it.album }
      .entries
      .filter { (album, list) ->
        q.isEmpty() ||
          album.lowercase().contains(q) ||
          list.any { it.artist.lowercase().contains(q) }
      }
      .sortedBy { it.key.lowercase() }
  }

  fun filterArtists(tracks: List<TrackItem>, query: String): List<Map.Entry<String, List<TrackItem>>> {
    val q = query.trim().lowercase()
    return tracks
      .groupBy { it.artist }
      .entries
      .filter { (artist, _) ->
        q.isEmpty() || artist.lowercase().contains(q)
      }
      .sortedBy { it.key.lowercase() }
  }

  /** 검색어 맞추기: 띄어쓰기·대소문자·기호를 무시하고, 여러 낱말이면 모두 들어 있어야 맞음 ("아이브 kitsch" → 가수+제목) */
  fun matchesQuery(text: String, query: String): Boolean {
    val hay = normalizeForSearch(text)
    val words = query.trim().lowercase().split(Regex("\\s+")).map(::normalizeForSearch).filter { it.isNotEmpty() }
    if (words.isEmpty()) return true
    return words.all { hay.contains(it) }
  }

  private fun normalizeForSearch(s: String): String =
    s.lowercase().filter { it.isLetterOrDigit() }

  private fun fileNameOf(t: TrackItem): String =
    runCatching { java.net.URLDecoder.decode(t.uriString.replace("+", "%2B"), "UTF-8") }.getOrDefault(t.uriString).substringAfterLast('/').substringAfterLast(':').substringBeforeLast('.')

  fun searchGrouped(
    tracks: List<TrackItem>,
    query: String,
    scope: SearchFilterScope,
    sortOrder: SortOrder = SortOrder.TITLE,
    ascending: Boolean = true,
  ): LibrarySearchResults {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return LibrarySearchResults()

    val matchingTracks =
      if (scope == SearchFilterScope.ALL || scope == SearchFilterScope.TRACKS) {
        sortAndFilter(
          tracks = tracks,
          query = q,
          scope = scope,
          sortOrder = sortOrder,
          ascending = ascending,
        )
      } else {
        emptyList()
      }

    val matchingAlbums =
      if (scope == SearchFilterScope.ALL || scope == SearchFilterScope.ALBUMS) {
        tracks
          .groupBy { it.album }
          .entries
          .filter { (album, _) -> matchesQuery(album, q) }
          .sortedBy { it.key.lowercase() }
      } else {
        emptyList()
      }

    val matchingArtists =
      if (scope == SearchFilterScope.ALL || scope == SearchFilterScope.ARTISTS) {
        tracks
          .groupBy { it.artist }
          .entries
          .filter { (artist, _) -> matchesQuery(artist, q) }
          .sortedBy { it.key.lowercase() }
      } else {
        emptyList()
      }

    return LibrarySearchResults(
      tracks = matchingTracks,
      albums = matchingAlbums,
      artists = matchingArtists,
    )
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

enum class SmartPlaylistRuleType(val labelKo: String, val labelEn: String) {
  PLAY_FREQUENCY("재생 빈도", "Play Frequency"),
  ARTIST_POPULARITY("아티스트 인기도", "Artist Popularity"),
  GENRE("장르", "Genre"),
  MOST_PLAYED("최다 재생", "Most Played"),
  RECENTLY_ADDED("최근 추가", "Recently Added"),
}

data class SmartPlaylistItem(
  val id: String,
  val titleKo: String,
  val titleEn: String,
  val ruleType: SmartPlaylistRuleType,
  val filterValue: String? = null,
  val minPlayCount: Int = 0,
  val maxTracks: Int = 25,
  val isSystemPreset: Boolean = true,
  val tracks: List<TrackItem> = emptyList(),
  val subtitleKo: String = "",
  val subtitleEn: String = "",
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
  val isUserCustom: Boolean = false,
  val is10BandPreferred: Boolean = true,
  val updatedAt: Long = 0L,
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
  // 내 사진 테마: 앱 안에 복사해 둔 배경 사진 경로(없으면 색만)
  val photoPath: String? = null,
)

@Serializable
data class RustCoreMeta(
  val crate: String = "sonata_core",
  val version: String = "0.2.0",
  val abiTargets: List<String> = listOf("arm64-v8a", "armeabi-v7a", "x86_64"),
)

@Serializable
data class ObsidianManifest(
  val id: String = "coupang-music-player",
  val name: String = "Coupang Music Player",
  val version: String = "1.2.0",
  val minAppVersion: String = "1.0.0",
  val bundleVersion: String = "2026.11.2",
  val description: String = "",
  val author: String = "Hera Audio Lab",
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

enum class AudioFocusPolicy(
  val labelKo: String,
  val labelEn: String,
  val descriptionKo: String,
  val descriptionEn: String,
) {
  PAUSE_AND_DUCK(
    labelKo = "일시정지 및 볼륨 낮춤 (표준)",
    labelEn = "Pause & Duck (Standard)",
    descriptionKo = "전화·타 앱 재생 시 정지, 알림·내비게이션 안내 중엔 볼륨만 부드럽게 낮춥니다",
    descriptionEn = "Pauses for calls/other media and smoothly ducks volume during alerts or navigation",
  ),
  PAUSE_ON_ALL(
    labelKo = "모든 포커스 손실 시 일시정지",
    labelEn = "Pause on All Interrupts",
    descriptionKo = "알림이나 안내 음성이 나올 때도 볼륨을 낮추지 않고 재생을 일시정지합니다",
    descriptionEn = "Pauses playback even for duckable notifications so nothing talks over your music",
  ),
  CONCURRENT_MIX(
    labelKo = "동시 재생 허용 (포커스 무시)",
    labelEn = "Mix with Other Apps",
    descriptionKo = "다른 오디오 앱과 동시에 재생하며 오디오 포커스를 독점하지 않습니다",
    descriptionEn = "Plays alongside other apps without requesting exclusive audio focus",
  ),
}

enum class CrossfadeCurve(
  val labelKo: String,
  val labelEn: String,
) {
  EQUAL_POWER("등전력 (-3dB)", "Equal-Power"),
  LINEAR("선형 페이드", "Linear"),
  S_CURVE("S-커브 (부드러움)", "S-Curve"),
}

data class PlayerSettings(
  val activeSkinId: String = "coupang",
  val glassBlurIntensity: GlassBlurIntensity = GlassBlurIntensity.FROSTED,
  val eqEnabled: Boolean = true,
  val activeEqPresetId: String = "electronic",
  val is10BandMode: Boolean = true,
  val customBands10: List<Float> = listOf(4f, 4f, 3f, 2f, -1f, 1.5f, 2.5f, 3.5f, 4.5f, 4f),
  val reverbIndex: Int = 5,
  val bassBoost: Int = 650,
  val virtualizer: Int = 700,
  val concurrentPlayback: Boolean = false,
  val audioFocusPolicy: AudioFocusPolicy = AudioFocusPolicy.PAUSE_AND_DUCK,
  val crossfadeEnabled: Boolean = false,
  val crossfadeDurationMs: Int = 4000,
  val crossfadeCurve: CrossfadeCurve = CrossfadeCurve.EQUAL_POWER,
  val crossfadeOnManualSkip: Boolean = true,
  val gaplessEnabled: Boolean = true,
  val pauseResumeFadeEnabled: Boolean = true,
  val pauseRampDurationMs: Int = 320,
  val resumeRampDurationMs: Int = 280,
  val shakeToSkipEnabled: Boolean = true,
  val pauseOnDisconnect: Boolean = true,
  val notificationsEnabled: Boolean = true,
  val dockFloatingGlow: Boolean = true,
  val visualizerMode: VisualizerDisplayMode = VisualizerDisplayMode.SPECTRUM,
  val language: LanguageMode = LanguageMode.KO,
  val librarySortOrder: SortOrder = SortOrder.TITLE,
  val librarySortAscending: Boolean = true,
  val lastBackupTimestamp: String = "백업 기록 없음",
  val installedBundleVersion: String = "2026.11.2",
  val customOtaFeedUrl: String = "",
) {
  val crossfadeDurationSec: Int
    get() = (crossfadeDurationMs / 1000f).toInt().coerceAtLeast(1)
}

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
  /** 사용자가 만든 테마(2026-11-29부터). 예전 백업엔 없으므로 기본값 빈 목록 */
  val customThemes: List<SkinThemeModel> = emptyList(),
  /** 재생목록 순서(이름 목록). 예전 백업엔 없음 */
  val playlistOrder: List<String> = emptyList(),
)

object BuiltinCatalog {
  val bands10Labels = listOf("31Hz", "62Hz", "125Hz", "250Hz", "500Hz", "1kHz", "2kHz", "4kHz", "8kHz", "16kHz")
  val bands5Labels = listOf("60Hz", "250Hz", "1kHz", "4kHz", "16kHz")
  val bands10Hz = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
  val bands5Hz = floatArrayOf(60f, 250f, 1000f, 4000f, 16000f)

  /** 맥OS 유리 스타일 새 템플릿 20종(데스크톱 정리함·문서 정리함과 같은 이름). 폰판은 어두운 화면만 있어 밝은 템플릿도 같은 색감의 어두운 유리로 옮김 */
  val macTemplates: List<SkinThemeModel> =
    listOf(
      SkinThemeModel("mac_aurora", "오로라", "Aurora", "#0D2230", "#050C10", "#0F3A44", "#0A1A24", "#5EF2C2"),
      SkinThemeModel("mac_sonoma", "소노마", "Sonoma", "#1F2E24", "#090D0A", "#5A8F68", "#24362A", "#8FC9A0"),
      SkinThemeModel("mac_lemon", "레몬", "Lemon", "#3A3210", "#0E0C05", "#F5D547", "#5C4A0C", "#F5C518"),
      SkinThemeModel("mac_olive", "올리브", "Olive", "#262A18", "#0B0C07", "#6B7533", "#262A18", "#C2D36B"),
      SkinThemeModel("mac_slate", "슬레이트 블루", "Slate Blue", "#262D36", "#0A0D11", "#4A5868", "#1C232C", "#8FB3FF"),
      SkinThemeModel("mac_frost", "프로스트", "Frost", "#16323C", "#070F13", "#BFE6F2", "#1E4652", "#3CCFEA"),
      SkinThemeModel("mac_wine", "와인", "Wine", "#2E1219", "#0D0507", "#6E1F33", "#2E1219", "#FF4D6D"),
      SkinThemeModel("mac_latte", "라테", "Latte", "#3A2A1E", "#0F0A07", "#C8A27C", "#4A3426", "#D9A97A"),
      SkinThemeModel("mac_espresso", "에스프레소", "Espresso", "#1F1714", "#080605", "#4A3328", "#1F1714", "#D4A373"),
      SkinThemeModel("mac_cherry", "벚꽃", "Sakura", "#3A1A26", "#0F070B", "#F7B6CB", "#5A2438", "#FF7FA8"),
      SkinThemeModel("mac_nightshift", "나이트 시프트", "Night Shift", "#1D1710", "#080604", "#5A3A12", "#1D1710", "#FF9F0A"),
      SkinThemeModel("mac_plum", "플럼", "Plum", "#34182C", "#0D060B", "#C98BB6", "#4A1E3C", "#D877B4"),
      SkinThemeModel("mac_steel", "스틸", "Steel", "#1E2A3A", "#080B10", "#9AA8B8", "#2A3A50", "#7FA6D9"),
      SkinThemeModel("mac_obsidian", "옵시디언", "Obsidian", "#121214", "#000000", "#2A2A30", "#0A0A0C", "#A78BFA"),
      SkinThemeModel("mac_neon", "네온", "Neon", "#0A0A1A", "#030308", "#2B0A4A", "#0A0A1A", "#FF2BD6"),
      SkinThemeModel("mac_sand", "샌드", "Sand", "#3A2C18", "#0E0A06", "#D9C29A", "#4A3820", "#E08A3C"),
      SkinThemeModel("mac_glacier", "글레이셔", "Glacier", "#10222E", "#050B10", "#2E6A85", "#10222E", "#9BE7FF"),
      SkinThemeModel("mac_matcha", "말차", "Matcha", "#26301A", "#0A0D07", "#C8D69A", "#3A4A22", "#A3C43E"),
      SkinThemeModel("mac_mono", "모노", "Mono", "#1C1C1C", "#000000", "#F2F2F2", "#1C1C1C", "#F2F2F2"),
      SkinThemeModel("mac_sunset", "선셋 퍼플", "Sunset Purple", "#2D1530", "#0C060D", "#8A3A6E", "#2D1530", "#FF8A3D"),
    )

  val defaultSkins: List<SkinThemeModel> =
    listOf(
      SkinThemeModel("coupang", "쿠팡 컬러", "Coupang Colors", "#3D2312", "#0E0A08", "#F4542C", "#915028", "#F4542C"),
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
      SkinThemeModel("midnight", "미드나잇 블랙", "Midnight Black", "#1A1A1F", "#000000", "#3F3F46", "#09090B", "#FAFAFA"),
      SkinThemeModel("rose_gold", "로즈 골드", "Rose Gold", "#4A2A2E", "#0F0A0B", "#E8A598", "#5C3236", "#F4B8A8"),
      SkinThemeModel("sunset", "선셋 오렌지", "Sunset Orange", "#4A1E0B", "#0E0805", "#F97316", "#7C2D12", "#FB923C"),
      SkinThemeModel("mint", "민트 프레시", "Mint Fresh", "#0B3B33", "#06100E", "#34D399", "#065F46", "#6EE7B7"),
      SkinThemeModel("lavender", "라벤더 드림", "Lavender Dream", "#2E2350", "#0B0912", "#A78BFA", "#4C1D95", "#C4B5FD"),
      SkinThemeModel("navy_gold", "네이비 골드", "Navy Gold", "#0F1B3D", "#05080F", "#CA8A04", "#1E3A8A", "#FACC15"),
      SkinThemeModel("cherry", "체리 블라썸", "Cherry Blossom", "#4A1D2E", "#0F070B", "#F9A8D4", "#831843", "#F472B6"),
      SkinThemeModel("sky", "스카이 블루", "Sky Blue", "#0C3554", "#050C14", "#38BDF8", "#075985", "#7DD3FC"),
      SkinThemeModel("cyber", "네온 사이버", "Neon Cyber", "#1B0B3A", "#05030C", "#22D3EE", "#701A75", "#E879F9"),
      SkinThemeModel("forest_moss", "포레스트 모스", "Forest Moss", "#253018", "#0A0D07", "#84CC16", "#365314", "#A3E635"),
    ) + macTemplates

  /** 템플릿마다 정해 둔 유리 흐림. 이 템플릿을 고르면 흐림도 함께 바뀜(기존 21종·내 테마는 흐림을 그대로 둠) */
  val templateBlur: Map<String, GlassBlurIntensity> =
    mapOf(
      "mac_aurora" to GlassBlurIntensity.DEEP,
      "mac_sonoma" to GlassBlurIntensity.FROSTED,
      "mac_lemon" to GlassBlurIntensity.FROSTED,
      "mac_olive" to GlassBlurIntensity.SUBTLE,
      "mac_slate" to GlassBlurIntensity.SUBTLE,
      "mac_frost" to GlassBlurIntensity.DEEP,
      "mac_wine" to GlassBlurIntensity.FROSTED,
      "mac_latte" to GlassBlurIntensity.SUBTLE,
      "mac_espresso" to GlassBlurIntensity.SUBTLE,
      "mac_cherry" to GlassBlurIntensity.DEEP,
      "mac_nightshift" to GlassBlurIntensity.SUBTLE,
      "mac_plum" to GlassBlurIntensity.FROSTED,
      "mac_steel" to GlassBlurIntensity.SUBTLE,
      "mac_obsidian" to GlassBlurIntensity.SUBTLE,
      "mac_neon" to GlassBlurIntensity.FROSTED,
      "mac_sand" to GlassBlurIntensity.SUBTLE,
      "mac_glacier" to GlassBlurIntensity.DEEP,
      "mac_matcha" to GlassBlurIntensity.FROSTED,
      "mac_mono" to GlassBlurIntensity.CLEAR,
      "mac_sunset" to GlassBlurIntensity.FROSTED,
    )
}
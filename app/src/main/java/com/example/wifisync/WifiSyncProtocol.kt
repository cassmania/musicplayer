package com.example.wifisync

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 쿠팡 뮤직 플레이어 → 헤라 뮤직 플레이어 와이파이 전송·동기화 약속(프로토콜).
 * 안드로이드 기능을 쓰지 않는 순수 코틀린이라 PC에서도 시험할 수 있다.
 *
 * 받는 쪽(헤라)이 폰 안에 작은 웹 서버를 연다.
 *  - 폰연결 방식: 보내는 폰이 같은 와이파이에서 헤라를 자동으로 찾고(NSD), 6자리 PIN으로 연결
 *  - 문서정리함 방식: PC·다른 폰의 인터넷 창에서 http://헤라폰주소:8765 를 열고 파일을 끌어다 놓기
 */
object HeraWifi {
  const val PORT = 8765
  const val NSD_TYPE = "_heramusic._tcp."
  const val PROTOCOL = 1
  const val PIN_HEADER = "X-Hera-Pin"
  const val META_HEADER = "X-Hera-Meta"
  const val TRANSFER_FOLDER = "HeraTransfer"
  /** 한 파일 최대 크기(2GB) */
  const val MAX_FILE_BYTES = 2L * 1024 * 1024 * 1024
  /** JSON 요청 최대 크기(16MB, 곡 수만 개도 충분) */
  const val MAX_JSON_BYTES = 16 * 1024 * 1024

  val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
  }
}

/** 곡 한 개 정보. key 는 보내는 쪽 곡 ID(쿠팡 쪽 uri_… / ms_…). */
@Serializable
data class SongInfo(
  val key: String = "",
  val title: String = "",
  val artist: String = "",
  val album: String = "",
  val genre: String = "",
  val durationMs: Long = 0L,
  val fileName: String = "",
  val size: Long = -1L,
  /** 폴더 단위로 보낼 때 그 폴더 이름(받는 쪽이 같은 이름의 하위 폴더에 저장). 비어 있으면 기본 저장 폴더 */
  val folder: String = "",
)

@Serializable
data class HelloInfo(
  val app: String = "hera-music",
  val device: String = "",
  val protocol: Int = HeraWifi.PROTOCOL,
  val trackCount: Int = 0,
)

@Serializable
data class CheckRequest(val songs: List<SongInfo> = emptyList())

@Serializable
data class CheckResponse(val need: List<String> = emptyList(), val have: Int = 0)

@Serializable
data class UploadResult(
  val ok: Boolean = false,
  val message: String = "",
  val trackId: String = "",
  val duplicate: Boolean = false,
)

/**
 * 애청곡·즐겨찾기 맞추기 요청. 기본은 지우지 않고 빠진 곡만 더한다(헤라에 있던 곡은 그대로).
 * exactPlaylists 에 든 재생목록은 곡과 재생 순서를 보낸 그대로 똑같이 맞춘다(헤라에만 있던 곡은 그 목록에서만 빠지고 파일은 그대로).
 */
@Serializable
data class SyncRequest(
  val favorites: List<SongInfo> = emptyList(),
  val playlists: Map<String, List<SongInfo>> = emptyMap(),
  val playlistOrder: List<String> = emptyList(),
  val exactPlaylists: List<String> = emptyList(),
)

@Serializable
data class SyncResult(
  val ok: Boolean = true,
  val favoritesMatched: Int = 0,
  val favoritesMissing: Int = 0,
  val playlistMatched: Map<String, Int> = emptyMap(),
  val missingSongs: List<String> = emptyList(),
  val message: String = "",
)

@Serializable
data class ErrorBody(val ok: Boolean = false, val message: String = "")

/** 받은 기록(화면·웹 페이지에 보여 줄 것) */
@Serializable
data class ReceiveLog(val time: Long = 0L, val text: String = "", val ok: Boolean = true)

@Serializable
data class StatusInfo(val device: String = "", val trackCount: Int = 0, val logs: List<ReceiveLog> = emptyList())

/** 헤라에 이미 있는 곡을 가려내는 규칙. 앱의 중복 정리 규칙(제목·가수가 같고 길이 차이 3초 미만)과 맞춘다. */
object SongMatcher {
  private val unknownArtists = setOf("", "unknown artist", "unknown", "<unknown>", "알 수 없는 가수", "알수없음")

  fun strictKey(title: String, artist: String) = title.trim().lowercase() + "|" + artist.trim().lowercase()

  /** 띄어쓰기·기호·괄호 속 꼬리표를 빼고 비교(한글·영문·숫자만 남김) */
  fun looseText(s: String): String =
    s.lowercase()
      .replace(Regex("\\((official|mv|m/v|audio|lyrics?|가사|공식)[^)]*\\)"), "")
      .replace(Regex("\\[(official|mv|m/v|audio|lyrics?|가사|공식)[^]]*]"), "")
      .filter { it.isLetterOrDigit() }

  fun isUnknownArtist(a: String) = a.trim().lowercase() in unknownArtists

  fun durationClose(a: Long, b: Long): Boolean = a <= 0L || b <= 0L || kotlin.math.abs(a - b) < 3_000L

  /** 폴더 이름으로 쓸 수 없는 글자를 빼고 다듬는다(받는 쪽 하위 폴더 이름) */
  fun safeFolderName(name: String): String =
    name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().trim('.').take(80).trim()

  /** 파일 이름 "가수 - 제목.mp3" 에서 제목·가수를 짐작(웹에서 올린 파일처럼 정보가 없을 때) */
  fun guessFromFileName(fileName: String): Pair<String, String> {
    val base = fileName.substringBeforeLast('.').trim()
    val parts = base.split(" - ", limit = 2)
    return if (parts.size == 2) parts[1].trim() to parts[0].trim() else base to ""
  }
}

/** 헤라 쪽 곡 목록에서 짝을 찾는 도구(곡이 많아도 빠르게 찾도록 미리 묶어 둔다). */
class SongIndex<T>(
  items: List<T>,
  private val idOf: (T) -> String,
  private val titleOf: (T) -> String,
  private val artistOf: (T) -> String,
  private val durationOf: (T) -> Long,
) {
  private val strict = items.groupBy { SongMatcher.strictKey(titleOf(it), artistOf(it)) }
  private val loose = items.groupBy { SongMatcher.looseText(titleOf(it)) + "|" + SongMatcher.looseText(artistOf(it)) }
  private val byLooseTitle = items.groupBy { SongMatcher.looseText(titleOf(it)) }

  fun find(song: SongInfo): T? {
    val title = song.title.ifBlank { SongMatcher.guessFromFileName(song.fileName).first }
    val artist = if (song.title.isBlank()) SongMatcher.guessFromFileName(song.fileName).second else song.artist
    if (title.isBlank()) return null
    strict[SongMatcher.strictKey(title, artist)]?.firstOrNull { SongMatcher.durationClose(durationOf(it), song.durationMs) }?.let { return it }
    val lt = SongMatcher.looseText(title)
    if (lt.isEmpty()) return null
    loose[lt + "|" + SongMatcher.looseText(artist)]?.firstOrNull { SongMatcher.durationClose(durationOf(it), song.durationMs) }?.let { return it }
    // 가수 정보가 한쪽에 없을 때만 제목+길이로 찾는다(길이가 둘 다 있어야 함: 엉뚱한 곡을 고르지 않게)
    return byLooseTitle[lt]?.firstOrNull { cand ->
      (SongMatcher.isUnknownArtist(artist) || SongMatcher.isUnknownArtist(artistOf(cand))) &&
        song.durationMs > 0 && durationOf(cand) > 0 && SongMatcher.durationClose(durationOf(cand), song.durationMs)
    }
  }

  fun findId(song: SongInfo): String? = find(song)?.let(idOf)
}

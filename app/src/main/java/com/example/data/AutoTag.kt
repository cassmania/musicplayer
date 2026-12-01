package com.example.data

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONObject

/**
 * 태그 자동 수정(PC판 autotag.rs와 같은 규칙): 파일 이름 같은 제목을 정리하고,
 * 빠른 Deezer 검색을 먼저, 못 찾으면 iTunes(한국 → 미국)로 공식 제목·가수·앨범·장르와 원본 커버를 찾는다.
 * 제목·가수가 맞을 때만 쓰고, 리믹스·라이브·노래방 같은 다른 버전은 거른다.
 */
object AutoTag {
  data class Found(val title: String, val artist: String, val album: String, val genre: String, val artworkUrl: String)

  class RateLimited : Exception("검색 서버 요청 한도")

  // 서버별 최소 간격: iTunes 는 분당 20번 남짓(3초), Deezer 는 5초에 50번(0.11초)
  private const val ITUNES_GAP_MS = 3000L
  private const val DEEZER_GAP_MS = 110L
  private var itunesLast = 0L
  private var deezerLast = 0L
  private val gapLock = Any()

  private fun waitGap(isItunes: Boolean) {
    val sleep =
      synchronized(gapLock) {
        val now = System.currentTimeMillis()
        val last = if (isItunes) itunesLast else deezerLast
        val gap = if (isItunes) ITUNES_GAP_MS else DEEZER_GAP_MS
        val at = maxOf(now, last + gap)
        if (isItunes) itunesLast = at else deezerLast = at
        at - now
      }
    if (sleep > 0) Thread.sleep(sleep)
  }

  /** 비교용: 소문자, 괄호 안·기호·공백 제거 */
  fun norm(s: String): String {
    val out = StringBuilder()
    var depth = 0
    for (c in s) {
      when (c) {
        '(', '[', '{' -> depth++
        ')', ']', '}' -> depth = (depth - 1).coerceAtLeast(0)
        else -> if (depth == 0 && c.isLetterOrDigit()) out.append(c.lowercaseChar())
      }
    }
    return out.toString()
  }

  private val JUNK =
    listOf(
      "mp3_320k", "mp3_128k", "mp3_256k", "320k", "official lyric video", "official music video", "official video",
      "official audio", "lyric video", "lyrics", "color coded lyrics", "가사", "mv", "m/v", "audio", "hd",
    )

  private fun stripJunkBrackets(s: String): String {
    val out = StringBuilder()
    var i = 0
    while (i < s.length) {
      val c = s[i]
      if (c == '(' || c == '[') {
        val close = if (c == '(') ')' else ']'
        val j = s.indexOf(close, i + 1)
        if (j > i) {
          val inner = s.substring(i + 1, j).lowercase()
          if (inner.isBlank() || JUNK.any { inner.contains(it) }) {
            i = j + 1
            continue
          }
        }
      }
      out.append(c)
      i++
    }
    return out.toString()
  }

  private val NUMBERED = Regex("""^(.+?)-(\d{1,3})-\s*(.+)$""")

  /** (가수 또는 null, 제목) */
  fun cleanTitle(raw: String): Pair<String?, String> {
    var s = stripJunkBrackets(raw)
    for (k in listOf("color coded lyrics", "Color Coded Lyrics", "가사", "Lyrics", "lyrics", "_")) s = s.replace(k, " ")
    s = s.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
    s = s.trimStart { it.isDigit() }.trimStart('.', '-', ' ')
    val m = NUMBERED.find(s)
    val (artist, title) =
      when {
        m != null -> m.groupValues[1].trim() to m.groupValues[3].trim()
        s.contains(" - ") -> s.substringBefore(" - ").trim() to s.substringAfter(" - ").trim()
        else -> null to s.trim()
      }
    val t = title.trim('-', ' ', '_')
    return artist?.takeIf { it.isNotEmpty() } to t.ifEmpty { raw.trim() }
  }

  /** 한글 음절(가~힣)이나 자모가 들어 있는지 */
  fun hasHangul(s: String): Boolean = s.any { it.code in 0xAC00..0xD7A3 || it.code in 0x3131..0x318E }

  /** "휘인 (Whee In)" → "Whee In". 괄호 안이 한글이면 null. */
  fun latinAlias(s: String): String? {
    val i = s.indexOf('(').takeIf { it >= 0 } ?: return null
    val j = s.indexOf(')', i).takeIf { it > i } ?: return null
    val a = s.substring(i + 1, j).trim()
    return a.takeIf { it.isNotEmpty() && !hasHangul(it) }
  }

  /** 검색 결과 한 줄(iTunes·Deezer 를 같은 모양으로) */
  data class Candidate(val trackName: String, val artistName: String, val collectionName: String, val genre: String, val artworkUrl100: String)

  private val VARIANT = listOf("version", "remix", "live", "karaoke", "instrumental", "inst.", "sped up", "slowed", "acoustic", "cover", "8d audio", "nightcore")

  /**
   * 제목(그리고 아는 경우 가수)이 맞는 곡 중 가장 잘 맞는 것.
   * 점수: 제목이 똑같으면 +2, 가수가 똑같으면 +2, 가수가 일부 겹치면 +1. 같은 점수면 먼저 나온 것(검색 순위).
   */
  fun pick(results: List<Candidate>, title: String, artist: String?): Found? {
    val nt = norm(title)
    val na = artist?.let(::norm)?.takeIf { it.isNotEmpty() }
    if (nt.isEmpty()) return null
    val tl = title.lowercase()
    var best: Candidate? = null
    var bestScore = -1
    for (r in results) {
      val raw = r.trackName.lowercase()
      // 찾는 제목에 없는 변형(다른 버전·리믹스·라이브·노래방·반주)은 다른 곡으로 본다
      if (VARIANT.any { raw.contains(it) && !tl.contains(it) }) continue
      val rt = norm(r.trackName)
      val ra = norm(r.artistName)
      if (rt.isEmpty()) continue
      val exact = rt == nt
      val titleOk =
        exact || (nt.length >= 4 && (rt.startsWith(nt) || nt.startsWith(rt)) && minOf(rt.length, nt.length) * 10 >= maxOf(rt.length, nt.length) * 6)
      val artistOk = na == null || ra.contains(na) || na.contains(ra)
      if (!titleOk || !artistOk) continue
      val score = (if (exact) 2 else 0) + (if (na != null && ra == na) 2 else if (na != null) 1 else 0)
      if (score > bestScore) {
        best = r
        bestScore = score
      }
    }
    val r = best ?: return null
    return Found(
      title = r.trackName,
      artist = r.artistName,
      album = r.collectionName,
      genre = r.genre,
      artworkUrl = r.artworkUrl100.replace("100x100bb", "600x600bb"),
    )
  }

  private fun get(url: String): ByteArray {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 10_000
    c.readTimeout = 12_000
    c.setRequestProperty("User-Agent", "CoupangMusicPlayer/1.1")
    try {
      if (c.responseCode == 403 || c.responseCode == 429) throw RateLimited()
      if (c.responseCode !in 200..299) throw java.io.IOException("HTTP " + c.responseCode)
      return c.inputStream.use { it.readBytes() }
    } finally {
      c.disconnect()
    }
  }

  private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

  private fun deezer(term: String): List<Candidate> {
    waitGap(isItunes = false)
    val o = JSONObject(String(get("https://api.deezer.com/search?limit=15&q=" + enc(term)), Charsets.UTF_8))
    if (o.has("error")) return emptyList()
    val arr = o.optJSONArray("data") ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
      arr.optJSONObject(i)?.let {
        Candidate(
          it.optString("title"),
          it.optJSONObject("artist")?.optString("name").orEmpty(),
          it.optJSONObject("album")?.optString("title").orEmpty(),
          "", // Deezer 검색 결과엔 장르가 없다(빈 값 = 기존 유지)
          it.optJSONObject("album")?.optString("cover_xl").orEmpty(),
        )
      }
    }
  }

  private fun itunes(term: String, country: String): List<Candidate> {
    waitGap(isItunes = true)
    val body = get("https://itunes.apple.com/search?term=" + enc(term) + "&media=music&entity=song&limit=15&country=" + country)
    val arr: JSONArray = JSONObject(String(body, Charsets.UTF_8)).optJSONArray("results") ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
      arr.optJSONObject(i)?.let {
        Candidate(it.optString("trackName"), it.optString("artistName"), it.optString("collectionName"), it.optString("primaryGenreName"), it.optString("artworkUrl100"))
      }
    }
  }

  /**
   * 빠른 Deezer 를 먼저 찾고, 못 찾으면 iTunes(한국 → 미국, 3초 간격).
   * 한글 가수 이름은 괄호 속 영문 이름("휘인 (Whee In)")으로 찾는다. iTunes 는 한글 가수 이름을 몰라 건너뛴다.
   * 네트워크 스레드에서 부를 것.
   */
  fun lookup(title: String, artist: String?): Found? {
    val alias = artist?.takeIf(::hasHangul)?.let(::latinAlias)
    val a = alias ?: artist
    val term = if (a != null) "$a $title" else title
    runCatching { pick(deezer(term), title, a) }.getOrNull()?.let { return it }
    // 가수 이름으로 못 찾으면 제목만으로 한 번 더(가수 표기가 달라도 제목·가수가 맞으면 고른다)
    if (a != null) runCatching { pick(deezer(title), title, a) }.getOrNull()?.let { return it }
    if (a != null && hasHangul(a)) return null
    // iTunes 는 느리므로(3초 간격) Deezer 로 못 찾았을 때만 쓴다
    for (country in listOf("KR", "US")) {
      pick(itunes(term, country), title, a)?.let { return it }
    }
    return null
  }

  fun download(url: String): ByteArray? = runCatching { get(url) }.getOrNull()?.takeIf { it.size > 1000 }
}

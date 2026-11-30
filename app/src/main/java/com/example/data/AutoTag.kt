package com.example.data

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONObject

/**
 * 태그 자동 수정(PC판 autotag.rs와 같은 규칙): 파일 이름 같은 제목을 정리하고,
 * iTunes 곡 검색으로 공식 제목·가수·앨범·장르와 원본 앨범 커버를 찾는다. 제목·가수가 맞을 때만 쓴다.
 */
object AutoTag {
  data class Found(val title: String, val artist: String, val album: String, val genre: String, val artworkUrl: String)

  class RateLimited : Exception("검색 서버 요청 한도")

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

  /** iTunes 결과 한 줄(JSON에서 꺼낸 값) */
  data class Candidate(val trackName: String, val artistName: String, val collectionName: String, val genre: String, val artworkUrl100: String)

  fun pick(results: List<Candidate>, title: String, artist: String?): Found? {
    val nt = norm(title)
    val na = artist?.let(::norm)?.takeIf { it.isNotEmpty() }
    if (nt.isEmpty()) return null
    for (r in results) {
      val rt = norm(r.trackName)
      val ra = norm(r.artistName)
      if (rt.isEmpty()) continue
      val titleOk =
        rt == nt ||
          (nt.length >= 4 && (rt.startsWith(nt) || nt.startsWith(rt)) && minOf(rt.length, nt.length) * 10 >= maxOf(rt.length, nt.length) * 6)
      val artistOk = na == null || ra.contains(na) || na.contains(ra)
      if (titleOk && artistOk) {
        return Found(
          title = r.trackName,
          artist = r.artistName,
          album = r.collectionName,
          genre = r.genre,
          artworkUrl = r.artworkUrl100.replace("100x100bb", "600x600bb"),
        )
      }
    }
    return null
  }

  private fun get(url: String): ByteArray {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 12_000
    c.readTimeout = 12_000
    c.setRequestProperty("User-Agent", "HeraMusicPlayer/1.0")
    try {
      if (c.responseCode == 403 || c.responseCode == 429) throw RateLimited()
      if (c.responseCode !in 200..299) throw java.io.IOException("HTTP " + c.responseCode)
      return c.inputStream.use { it.readBytes() }
    } finally {
      c.disconnect()
    }
  }

  /** 한국 → 미국 순으로 찾는다. 네트워크 스레드에서 부를 것. */
  fun lookup(title: String, artist: String?): Found? {
    val term = URLEncoder.encode(if (artist != null) "$artist $title" else title, "UTF-8")
    for (country in listOf("KR", "US")) {
      val body = get("https://itunes.apple.com/search?term=$term&media=music&entity=song&limit=10&country=$country")
      val arr: JSONArray = JSONObject(String(body, Charsets.UTF_8)).optJSONArray("results") ?: continue
      val results =
        (0 until arr.length()).mapNotNull { i ->
          arr.optJSONObject(i)?.let {
            Candidate(it.optString("trackName"), it.optString("artistName"), it.optString("collectionName"), it.optString("primaryGenreName"), it.optString("artworkUrl100"))
          }
        }
      pick(results, title, artist)?.let { return it }
    }
    return null
  }

  fun download(url: String): ByteArray? = runCatching { get(url) }.getOrNull()?.takeIf { it.size > 1000 }
}
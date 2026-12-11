package com.example.wifisync

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLEncoder
import java.util.Base64

/**
 * 보내는 쪽(쿠팡 뮤직 플레이어)이 헤라에 말을 거는 도구.
 * 안드로이드는 암호화 안 된 http 주소를 기본으로 막기 때문에(HttpURLConnection) 소켓으로 직접 보낸다.
 * 그래서 앱 설정(매니페스트)을 바꿀 필요가 없다.
 */
class HeraWifiClient(
  val host: String,
  val port: Int = HeraWifi.PORT,
  var pin: String = "",
) {
  class HeraHttpException(val code: Int, message: String) : IOException(message)

  private class Response(val code: Int, val body: String)

  fun hello(): HelloInfo = HeraWifi.json.decodeFromString(request("GET", "/api/hello", null, timeoutMs = 4_000).body)

  /** PIN 이 맞는지만 확인 */
  fun checkPin() {
    request("POST", "/api/pin", ByteArray(0), timeoutMs = 5_000)
  }

  fun check(songs: List<SongInfo>): CheckResponse =
    HeraWifi.json.decodeFromString(request("POST", "/api/check", HeraWifi.json.encodeToString(CheckRequest(songs)).toByteArray()).body)

  fun sync(req: SyncRequest): SyncResult =
    HeraWifi.json.decodeFromString(request("POST", "/api/sync", HeraWifi.json.encodeToString(req).toByteArray(), timeoutMs = 180_000).body)

  /**
   * 파일 하나 올리기. openStream 은 매번 새로 연다(실패 시 다시 시도할 수 있게).
   * onProgress(보낸 바이트, 전체 바이트)
   */
  fun upload(info: SongInfo, length: Long, openStream: () -> InputStream, onProgress: (Long, Long) -> Unit = { _, _ -> }): UploadResult {
    require(length > 0) { "파일 크기를 알 수 없습니다" }
    val meta = Base64.getEncoder().encodeToString(HeraWifi.json.encodeToString(info.copy(size = length)).toByteArray(Charsets.UTF_8))
    val path = "/api/upload?name=" + URLEncoder.encode(info.fileName, "UTF-8")
    Socket().use { s ->
      s.connect(InetSocketAddress(host, port), 5_000)
      s.soTimeout = 120_000
      s.sendBufferSize = 256 * 1024
      val out = s.getOutputStream().buffered(256 * 1024)
      val head =
        "PUT $path HTTP/1.1\r\n" +
          "Host: $host:$port\r\n" +
          "${HeraWifi.PIN_HEADER}: $pin\r\n" +
          "${HeraWifi.META_HEADER}: $meta\r\n" +
          "Content-Type: application/octet-stream\r\n" +
          "Content-Length: $length\r\n" +
          "Connection: close\r\n\r\n"
      out.write(head.toByteArray(Charsets.ISO_8859_1))
      var sent = 0L
      openStream().use { input ->
        val buf = ByteArray(128 * 1024)
        var lastReport = 0L
        while (sent < length) {
          val n = input.read(buf, 0, minOf(buf.size.toLong(), length - sent).toInt())
          if (n < 0) break
          out.write(buf, 0, n)
          sent += n
          if (sent - lastReport > 512 * 1024 || sent == length) {
            onProgress(sent, length)
            lastReport = sent
          }
        }
      }
      if (sent != length) throw IOException("파일을 끝까지 읽지 못했습니다(${sent}/${length})")
      out.flush()
      val res = readResponse(BufferedInputStream(s.getInputStream()))
      val result = runCatching { HeraWifi.json.decodeFromString<UploadResult>(res.body) }.getOrNull()
      if (res.code == 401 || res.code == 429) throw HeraHttpException(res.code, result?.message ?: "PIN이 맞지 않습니다")
      return result ?: UploadResult(false, "헤라 응답을 읽지 못했습니다(${res.code})")
    }
  }

  private fun request(method: String, path: String, body: ByteArray?, timeoutMs: Int = 30_000): Response {
    Socket().use { s ->
      s.connect(InetSocketAddress(host, port), 5_000)
      s.soTimeout = timeoutMs
      val out = s.getOutputStream()
      val sb = StringBuilder()
      sb.append("$method $path HTTP/1.1\r\n")
      sb.append("Host: $host:$port\r\n")
      if (pin.isNotEmpty()) sb.append("${HeraWifi.PIN_HEADER}: $pin\r\n")
      if (body != null) {
        sb.append("Content-Type: application/json; charset=utf-8\r\n")
        sb.append("Content-Length: ${body.size}\r\n")
      }
      sb.append("Connection: close\r\n\r\n")
      out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
      if (body != null) out.write(body)
      out.flush()
      val res = readResponse(BufferedInputStream(s.getInputStream()))
      if (res.code !in 200..299) {
        val msg = runCatching { HeraWifi.json.decodeFromString<ErrorBody>(res.body).message }.getOrNull()
        throw HeraHttpException(res.code, msg?.ifBlank { null } ?: "헤라가 거절했습니다(${res.code})")
      }
      return res
    }
  }

  private fun readResponse(input: InputStream): Response {
    while (true) {
      val head = readHead(input)
      val lines = head.split("\r\n")
      val code = lines.firstOrNull()?.split(" ")?.getOrNull(1)?.toIntOrNull() ?: throw IOException("헤라 응답이 이상합니다")
      if (code == 100) continue // 100 Continue 는 건너뛴다
      val headers = lines.drop(1).filter { it.contains(':') }.associate { it.substringBefore(':').trim().lowercase() to it.substringAfter(':').trim() }
      val len = headers["content-length"]?.toIntOrNull()
      val bytes =
        if (len != null) {
          val buf = ByteArray(len)
          var off = 0
          while (off < len) {
            val n = input.read(buf, off, len - off)
            if (n < 0) break
            off += n
          }
          buf.copyOf(off)
        } else {
          input.readBytes()
        }
      return Response(code, String(bytes, Charsets.UTF_8))
    }
  }

  private fun readHead(input: InputStream): String {
    val buf = ByteArrayOutputStream()
    var state = 0
    while (state < 4) {
      val b = input.read()
      if (b < 0) throw IOException("헤라와 연결이 끊겼습니다")
      buf.write(b)
      state =
        when {
          (state == 0 || state == 2) && b == '\r'.code -> state + 1
          (state == 1 || state == 3) && b == '\n'.code -> state + 1
          b == '\r'.code -> 1
          else -> 0
        }
      if (buf.size() > 32 * 1024) throw IOException("헤라 응답 머리말이 너무 깁니다")
    }
    return buf.toString(Charsets.ISO_8859_1.name()).trimEnd()
  }
}

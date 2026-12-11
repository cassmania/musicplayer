package com.example.wifisync

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder
import java.util.Base64
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** 받는 쪽(헤라)이 실제로 할 일. 안드로이드 구현은 HeraReceiverAndroid.kt, PC 시험용 구현은 따로. */
interface HeraReceiverBackend {
  fun hello(): HelloInfo
  fun check(request: CheckRequest): CheckResponse
  /** 파일 하나 저장. input 에서 정확히 length 바이트를 읽어야 한다. */
  fun receiveFile(info: SongInfo, input: InputStream, length: Long): UploadResult
  fun sync(request: SyncRequest): SyncResult
  fun status(): StatusInfo
}

/**
 * 폰 안의 아주 작은 웹 서버(다른 라이브러리 없이 java.net 만 사용).
 * 화면의 '받기'를 켜 둔 동안만 열리고, 같은 와이파이 안에서 PIN 을 아는 기기만 올릴 수 있다.
 */
class HeraWifiServer(
  private val backend: HeraReceiverBackend,
  val pin: String,
  private val port: Int = HeraWifi.PORT,
  private val onEvent: (String) -> Unit = {},
) {
  private var server: ServerSocket? = null
  private var pool: ExecutorService? = null
  private val running = AtomicBoolean(false)
  private val lock = Any()
  private var wrongPinCount = 0
  private var lockedUntil = 0L

  val isRunning: Boolean get() = running.get()
  val boundPort: Int get() = server?.localPort ?: port

  /** 서버 시작. 포트가 쓰이고 있으면 8766, 8767 … 순서로 다음 번호를 쓴다. 실제 포트를 돌려준다. */
  fun start(): Int {
    if (running.get()) return boundPort
    var lastError: Exception? = null
    for (p in port until port + 10) {
      try {
        val s = ServerSocket()
        s.reuseAddress = true
        s.bind(InetSocketAddress(p))
        server = s
        break
      } catch (e: Exception) {
        lastError = e
      }
    }
    val s = server ?: throw lastError ?: IllegalStateException("포트를 열지 못했습니다")
    running.set(true)
    val workers = Executors.newFixedThreadPool(4)
    pool = workers
    Thread({
      while (running.get()) {
        val client =
          try {
            s.accept()
          } catch (e: SocketException) {
            break
          } catch (e: Exception) {
            continue
          }
        try {
          workers.execute { handle(client) }
        } catch (e: Exception) {
          runCatching { client.close() }
        }
      }
    }, "hera-wifi-accept").apply { isDaemon = true }.start()
    return s.localPort
  }

  fun stop() {
    running.set(false)
    runCatching { server?.close() }
    server = null
    pool?.shutdownNow()
    pool = null
  }

  // ---------------- 요청 처리 ----------------

  private class Request(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    val headers: Map<String, String>,
    val input: InputStream,
  ) {
    val contentLength: Long = headers["content-length"]?.trim()?.toLongOrNull() ?: -1L
  }

  private class HttpError(val code: Int, message: String) : Exception(message)

  private fun handle(socket: Socket) {
    socket.use { s ->
      try {
        s.soTimeout = 60_000
        s.tcpNoDelay = true
        val input = BufferedInputStream(s.getInputStream(), 64 * 1024)
        val out = s.getOutputStream()
        val req = readRequest(input) ?: return
        if (req.headers["expect"]?.equals("100-continue", ignoreCase = true) == true) {
          out.write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
          out.flush()
        }
        try {
          route(req, out)
        } catch (e: HttpError) {
          sendJson(out, e.code, HeraWifi.json.encodeToString(ErrorBody(false, e.message ?: "오류")))
        } catch (e: Exception) {
          sendJson(out, 500, HeraWifi.json.encodeToString(ErrorBody(false, "받는 중 오류: ${e.message ?: e.javaClass.simpleName}")))
        }
      } catch (_: Exception) {
        // 연결이 중간에 끊긴 경우 등: 조용히 닫는다
      }
    }
  }

  private fun readRequest(input: InputStream): Request? {
    val head = ByteArrayOutputStream()
    var matched = 0
    val end = byteArrayOf('\r'.code.toByte(), '\n'.code.toByte(), '\r'.code.toByte(), '\n'.code.toByte())
    while (matched < 4) {
      val b = input.read()
      if (b < 0) return null
      head.write(b)
      matched = if (b.toByte() == end[matched]) matched + 1 else if (b.toByte() == end[0]) 1 else 0
      if (head.size() > 32 * 1024) throw HttpError(431, "요청 머리말이 너무 깁니다")
    }
    val lines = head.toString(Charsets.ISO_8859_1.name()).split("\r\n").filter { it.isNotEmpty() }
    if (lines.isEmpty()) return null
    val first = lines[0].split(" ")
    if (first.size < 2) return null
    val method = first[0].uppercase()
    val target = first[1]
    val path = target.substringBefore('?')
    val query =
      target.substringAfter('?', "").split('&').filter { it.contains('=') }.associate {
        decode(it.substringBefore('=')) to decode(it.substringAfter('='))
      }
    val headers =
      lines.drop(1).filter { it.contains(':') }.associate {
        it.substringBefore(':').trim().lowercase() to it.substringAfter(':').trim()
      }
    return Request(method, path, query, headers, input)
  }

  private fun decode(s: String): String = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)

  private fun route(req: Request, out: OutputStream) {
    when {
      req.method == "GET" && (req.path == "/" || req.path == "/index.html") ->
        send(out, 200, "text/html; charset=utf-8", HeraWebPage.html(backend.hello().device).toByteArray(Charsets.UTF_8))
      req.method == "GET" && req.path == "/api/hello" ->
        sendJson(out, 200, HeraWifi.json.encodeToString(backend.hello()))
      req.method == "GET" && req.path == "/api/status" -> {
        requirePin(req)
        sendJson(out, 200, HeraWifi.json.encodeToString(backend.status()))
      }
      req.method == "POST" && req.path == "/api/pin" -> {
        requirePin(req)
        sendJson(out, 200, HeraWifi.json.encodeToString(ErrorBody(true, "연결됨")))
      }
      req.method == "POST" && req.path == "/api/check" -> {
        requirePin(req)
        val body = readJsonBody(req)
        val request = HeraWifi.json.decodeFromString<CheckRequest>(body)
        sendJson(out, 200, HeraWifi.json.encodeToString(backend.check(request)))
      }
      (req.method == "PUT" || req.method == "POST") && req.path == "/api/upload" -> {
        requirePin(req)
        val length = req.contentLength
        if (length <= 0) throw HttpError(411, "파일 크기(Content-Length)가 없습니다")
        if (length > HeraWifi.MAX_FILE_BYTES) throw HttpError(413, "파일이 너무 큽니다")
        val info = readMeta(req)
        val limited = LimitedInputStream(req.input, length)
        val result = backend.receiveFile(info, limited, length)
        limited.drain() // 저장을 건너뛰었어도 남은 바이트를 비워 연결을 깔끔히 끝낸다
        onEvent(if (result.ok) "받음: ${info.fileName.ifBlank { info.title }}" else "실패: ${info.fileName} (${result.message})")
        sendJson(out, if (result.ok) 200 else 422, HeraWifi.json.encodeToString(result))
      }
      req.method == "POST" && req.path == "/api/sync" -> {
        requirePin(req)
        val body = readJsonBody(req)
        val request = HeraWifi.json.decodeFromString<SyncRequest>(body)
        val result = backend.sync(request)
        onEvent("애청곡·즐겨찾기 맞춤: 즐겨찾기 ${result.favoritesMatched}곡, 재생목록 ${result.playlistMatched.values.sum()}곡")
        sendJson(out, 200, HeraWifi.json.encodeToString(result))
      }
      req.method == "OPTIONS" -> send(out, 204, "text/plain", ByteArray(0))
      else -> throw HttpError(404, "없는 주소입니다")
    }
  }

  private fun requirePin(req: Request) {
    synchronized(lock) {
      val now = System.currentTimeMillis()
      if (now < lockedUntil) throw HttpError(429, "PIN을 여러 번 틀려 잠시 잠겼습니다. 1분 뒤 다시 해 주세요")
      val given = req.headers[HeraWifi.PIN_HEADER.lowercase()]?.trim().orEmpty()
      if (given != pin) {
        wrongPinCount++
        if (wrongPinCount >= 10) {
          lockedUntil = now + 60_000
          wrongPinCount = 0
        }
        throw HttpError(401, "PIN이 맞지 않습니다")
      }
      wrongPinCount = 0
    }
  }

  private fun readMeta(req: Request): SongInfo {
    val raw = req.headers[HeraWifi.META_HEADER.lowercase()]
    val fromHeader =
      raw?.let {
        runCatching {
          val text = String(Base64.getDecoder().decode(it.trim()), Charsets.UTF_8)
          HeraWifi.json.decodeFromString<SongInfo>(text)
        }.getOrNull()
      }
    val name = safeFileName(fromHeader?.fileName?.ifBlank { null } ?: req.query["name"] ?: "music.mp3")
    return (fromHeader ?: SongInfo()).copy(fileName = name, size = req.contentLength)
  }

  private fun readJsonBody(req: Request): String {
    val length = req.contentLength
    if (length < 0) throw HttpError(411, "요청 크기가 없습니다")
    if (length > HeraWifi.MAX_JSON_BYTES) throw HttpError(413, "요청이 너무 큽니다")
    val buf = ByteArray(length.toInt())
    var off = 0
    while (off < buf.size) {
      val n = req.input.read(buf, off, buf.size - off)
      if (n < 0) throw HttpError(400, "요청이 중간에 끊겼습니다")
      off += n
    }
    return String(buf, Charsets.UTF_8)
  }

  private fun sendJson(out: OutputStream, code: Int, body: String) =
    send(out, code, "application/json; charset=utf-8", body.toByteArray(Charsets.UTF_8))

  private fun send(out: OutputStream, code: Int, type: String, body: ByteArray) {
    val reason =
      when (code) {
        200 -> "OK"; 204 -> "No Content"; 400 -> "Bad Request"; 401 -> "Unauthorized"; 404 -> "Not Found"
        411 -> "Length Required"; 413 -> "Payload Too Large"; 422 -> "Unprocessable Entity"; 429 -> "Too Many Requests"
        431 -> "Request Header Fields Too Large"; else -> "Error"
      }
    val head =
      "HTTP/1.1 $code $reason\r\n" +
        "Content-Type: $type\r\n" +
        "Content-Length: ${body.size}\r\n" +
        "Cache-Control: no-store\r\n" +
        "X-Content-Type-Options: nosniff\r\n" +
        "Connection: close\r\n\r\n"
    out.write(head.toByteArray(Charsets.ISO_8859_1))
    out.write(body)
    out.flush()
  }

  companion object {
    /** 폴더 이름·특수문자를 빼서 파일 이름만 남긴다 */
    fun safeFileName(name: String): String {
      val base = name.replace('\\', '/').substringAfterLast('/')
        .replace(Regex("[\\u0000-\\u001f:*?\"<>|]"), "_")
        .trim().trimStart('.')
        .take(150)
      return base.ifBlank { "music.mp3" }
    }

    /** 무작위 6자리 PIN */
    fun newPin(): String = (100000 + java.security.SecureRandom().nextInt(900000)).toString()
  }
}

/** 정해진 바이트 수만큼만 읽게 하는 입력(다음 요청을 잘못 읽지 않도록) */
class LimitedInputStream(private val source: InputStream, private var remaining: Long) : InputStream() {
  override fun read(): Int {
    if (remaining <= 0) return -1
    val b = source.read()
    if (b >= 0) remaining--
    return b
  }

  override fun read(b: ByteArray, off: Int, len: Int): Int {
    if (remaining <= 0) return -1
    val n = source.read(b, off, minOf(len.toLong(), remaining).toInt())
    if (n > 0) remaining -= n
    return n
  }

  override fun available(): Int = minOf(source.available().toLong(), remaining).toInt()

  fun drain() {
    val buf = ByteArray(64 * 1024)
    while (remaining > 0) {
      if (read(buf, 0, buf.size) < 0) break
    }
  }

  override fun close() {
    // 소켓은 서버가 닫는다
  }
}

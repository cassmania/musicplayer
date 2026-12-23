package app.instastyle

import java.io.File
import java.io.IOException
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.schabi.newpipe.extractor.stream.DeliveryMethod

/** 유튜브가 받기 주소를 403 으로 거절하면 새 주소로 다시 시도한다(2026-12-23 실제로 두 번 거절된 뒤 성공). */
class RefusedRetryTest {
  private val go = AtomicBoolean()

  /** 정해진 상태 코드로 한 번 대답하는 서버에서 받아 본다 */
  private fun fetchWith(status: String) {
    ServerSocket(0).use { server ->
      thread(isDaemon = true) {
        server.accept().use { s ->
          val r = s.getInputStream().bufferedReader()
          while (!r.readLine().isNullOrEmpty()) Unit
          s.getOutputStream().write("HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
        }
      }
      val out = File.createTempFile("refused", ".bin")
      try {
        Core.fetch("http://127.0.0.1:${server.localPort}/a", DeliveryMethod.PROGRESSIVE_HTTP, out, go) { _, _ -> }
      } finally {
        out.delete()
      }
    }
  }

  @Test
  fun `403 is told apart from other http errors`() {
    assertThrows(Core.Refused::class.java) { fetchWith("403 Forbidden") }
    val other = assertThrows(IOException::class.java) { fetchWith("500 Server Error") }
    assertEquals(false, other is Core.Refused)
  }

  @Test
  fun `refused twice then succeeds`() {
    val seen = mutableListOf<Int>()
    Core.retryRefused(go, longArrayOf(1, 1, 1)) { n ->
      seen += n
      if (n < 2) throw Core.Refused()
    }
    assertEquals(listOf(0, 1, 2), seen)
  }

  @Test
  fun `gives up after the last wait`() {
    var runs = 0
    assertThrows(Core.Refused::class.java) { Core.retryRefused(go, longArrayOf(1, 1, 1)) { runs++; throw Core.Refused() } }
    assertEquals(4, runs)
  }

  @Test
  fun `other errors and stop are not retried`() {
    var runs = 0
    assertThrows(IOException::class.java) { Core.retryRefused(go, longArrayOf(1, 1)) { runs++; throw IOException("x") } }
    assertEquals(1, runs)
    runs = 0
    assertThrows(IOException::class.java) { Core.retryRefused(go, longArrayOf(60_000)) { runs++; go.set(true); throw Core.Refused() } }
    assertEquals(1, runs)
  }
}

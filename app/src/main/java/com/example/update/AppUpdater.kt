package com.example.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** GitHub 릴리스의 최신 APK 를 확인·내려받아 설치한다. 같은 서명 키로 만든 APK 만 덮어 설치된다. */
object AppUpdater {
  const val REPO = "cassmania/musicplayer"
  private const val ASSET_PREFIX = "CoupangMusicPlayer"

  data class Release(val tag: String, val version: String, val apkUrl: String, val notes: String, val size: Long)

  fun installedVersion(ctx: Context): String =
    runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "0"

  /** "1.10.0" > "1.9.2" 처럼 점으로 나뉜 숫자를 하나씩 비교한다. */
  fun newer(a: String, b: String): Boolean {
    val x = a.removePrefix("v").split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    val y = b.removePrefix("v").split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(x.size, y.size)) {
      val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
      if (d != 0) return d > 0
    }
    return false
  }

  suspend fun latest(): Release? =
    withContext(Dispatchers.IO) {
      val c = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
      try {
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        if (c.responseCode != 200) return@withContext null
        val o = JSONObject(c.inputStream.bufferedReader().readText())
        val assets = o.optJSONArray("assets") ?: return@withContext null
        for (i in 0 until assets.length()) {
          val a = assets.getJSONObject(i)
          val name = a.optString("name")
          if (name.startsWith(ASSET_PREFIX) && name.endsWith(".apk")) {
            val tag = o.optString("tag_name")
            return@withContext Release(tag, tag.removePrefix("v"), a.getString("browser_download_url"), o.optString("body"), a.optLong("size"))
          }
        }
        null
      } finally {
        c.disconnect()
      }
    }

  suspend fun download(ctx: Context, r: Release, onProgress: (Float) -> Unit): File =
    withContext(Dispatchers.IO) {
      val dir = File(ctx.cacheDir, "update").apply { deleteRecursively(); mkdirs() }
      val out = File(dir, "update.apk")
      val c = URL(r.apkUrl).openConnection() as HttpURLConnection // 깃허브가 저장소 주소로 넘겨 주므로 따라간다
      try {
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.instanceFollowRedirects = true
        val total = c.contentLengthLong.takeIf { it > 0 } ?: r.size
        c.inputStream.use { i ->
          out.outputStream().use { o ->
            val buf = ByteArray(64 * 1024)
            var done = 0L
            var last = 0
            while (true) {
              val n = i.read(buf)
              if (n < 0) break
              o.write(buf, 0, n)
              done += n
              val pc = if (total > 0) (done * 100 / total).toInt() else 0
              if (pc != last) { last = pc; onProgress(pc / 100f) }
            }
          }
        }
        out
      } finally {
        c.disconnect()
      }
    }

  /** 시스템 설치 창을 띄운다(처음에는 '이 앱에서 설치 허용'을 한 번 켜야 한다). */
  fun install(ctx: Context, apk: File) {
    val pi = ctx.packageManager.packageInstaller
    val id = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
    pi.openSession(id).use { s ->
      apk.inputStream().use { i -> s.openWrite("apk", 0, apk.length()).use { o -> i.copyTo(o); s.fsync(o) } }
      val intent = Intent(ctx, InstallResultReceiver::class.java).setPackage(ctx.packageName)
      val pend = PendingIntent.getBroadcast(ctx, id, intent, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
      s.commit(pend.intentSender)
    }
  }
}

/** 설치 진행 결과를 받아, 사용자 확인이 필요하면 확인 창을 연다. */
class InstallResultReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1) == PackageInstaller.STATUS_PENDING_USER_ACTION) {
      val confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) ?: return
      context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
  }
}

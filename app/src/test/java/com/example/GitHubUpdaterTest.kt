package com.example

import com.example.ota.AppVersionComparator
import com.example.ota.GitHubSourceKind
import com.example.ota.GitHubUrlResolver
import com.example.ota.OtaUpdateManager
import com.example.ota.ResolvedUpdateSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdaterTest {
  @Test
  fun versionComparator_handlesSemVerAndTagPrefixes() {
    assertTrue(AppVersionComparator.isNewerVersion("v1.0.1", "1.0"))
    assertTrue(AppVersionComparator.isNewerVersion("1.10.0", "1.2.9"))
    assertTrue(AppVersionComparator.isNewerVersion("v2.0", "1.9.5"))
    assertFalse(AppVersionComparator.isNewerVersion("v1.0", "1.0.0"))
    assertFalse(AppVersionComparator.isNewerVersion("v1.0.0-beta1", "1.0.0"))
    assertTrue(
      AppVersionComparator.isNewerVersion(
        remoteVersion = "1.0",
        currentVersion = "1.0",
        remoteVersionCode = 2,
        currentVersionCode = 1,
      ),
    )
  }

  @Test
  fun urlResolver_supportsRepoShorthandUrlsAndRawJson() {
    assertEquals(
      ResolvedUpdateSource.GitHubReleases("cassmania", "hera-music-player"),
      GitHubUrlResolver.resolve("cassmania/hera-music-player"),
    )
    assertEquals(
      ResolvedUpdateSource.GitHubReleases("cassmania", "hera-music-player"),
      GitHubUrlResolver.resolve("https://github.com/cassmania/hera-music-player/releases"),
    )
    assertEquals(
      ResolvedUpdateSource.GitHubReleases("cassmania", "hera-music-player"),
      GitHubUrlResolver.resolve("https://api.github.com/repos/cassmania/hera-music-player/releases/latest"),
    )
    assertEquals(
      ResolvedUpdateSource.CustomJson("https://raw.githubusercontent.com/cassmania/hera-music-player/main/version.json"),
      GitHubUrlResolver.resolve("https://raw.githubusercontent.com/cassmania/hera-music-player/main/version.json"),
    )
    assertEquals(
      ResolvedUpdateSource.DirectApk("https://github.com/cassmania/hera-music-player/releases/download/v1.1.0/app-release.apk"),
      GitHubUrlResolver.resolve("https://github.com/cassmania/hera-music-player/releases/download/v1.1.0/app-release.apk"),
    )
  }

  @Test
  fun githubReleaseDtoParsing_extractsApkAssetAndDetectsUpdate() {
    val payload =
      """
      {
        "tag_name": "v1.2.5",
        "name": "Hera Music Player v1.2.5",
        "body": "FLAC anti-clipping & true gapless support",
        "html_url": "https://github.com/cassmania/hera-music-player/releases/tag/v1.2.5",
        "published_at": "2026-11-30T12:00:00Z",
        "assets": [
          {
            "name": "hera-music-player-release.apk",
            "size": 14680064,
            "content_type": "application/vnd.android.package-archive",
            "browser_download_url": "https://github.com/cassmania/hera-music-player/releases/download/v1.2.5/hera-music-player-release.apk"
          }
        ]
      }
      """.trimIndent()

    val parsed =
      com.example.ota.GitHubReleaseParser.parseGitHubReleaseJson(
        rawJson = payload,
        endpoint = "https://api.github.com/repos/cassmania/hera-music-player/releases/latest",
        fallbackPageUrl = "https://github.com/cassmania/hera-music-player/releases",
        currentAppVersion = "1.0",
        currentVersionCode = 1,
      )
    assertTrue(parsed.hasAppUpdate)
    assertEquals("1.2.5", parsed.latestVersion)
    assertEquals("hera-music-player-release.apk", parsed.apkAssetName)
    assertEquals(14680064L, parsed.apkSizeBytes)
    assertEquals(GitHubSourceKind.GITHUB_RELEASES_API, parsed.sourceKind)
    assertEquals(
      "https://github.com/cassmania/hera-music-player/releases/download/v1.2.5/hera-music-player-release.apk",
      parsed.apkDownloadUrl,
    )

    val customParsed =
      com.example.ota.GitHubReleaseParser.parseCustomJsonRelease(
        rawJson = """{"versionName":"1.3.0","versionCode":3,"apkUrl":"https://github.com/a/b/releases/download/v1.3.0/app.apk","releaseNotes":"Fixed FLAC"}""",
        endpoint = "https://raw.githubusercontent.com/a/b/main/version.json",
        currentAppVersion = "1.2.5",
        currentVersionCode = 2,
      )
    assertTrue(customParsed != null && customParsed.hasAppUpdate)
    assertEquals("1.3.0", customParsed?.latestVersion)
  }
}

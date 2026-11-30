package com.example.ota

import android.content.Context
import com.example.BuildConfig
import com.example.data.MacAmpDatabase
import com.example.data.OtaPresetEntity
import com.example.data.OtaThemeEntity
import com.example.data.SettingsStore
import com.example.model.ObsidianManifest
import com.example.model.ObsidianVersionEntry
import com.example.model.OtaBundlePayload
import com.example.rust.RustAudioBridge
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

enum class GitHubSourceKind {
  UNCONFIGURED,
  GITHUB_RELEASES_API,
  CUSTOM_JSON,
  DIRECT_APK,
}

data class GitHubReleaseUpdate(
  val currentAppVersion: String = BuildConfig.VERSION_NAME,
  val currentVersionCode: Int = BuildConfig.VERSION_CODE,
  val latestVersion: String = BuildConfig.VERSION_NAME,
  val remoteVersionCode: Int? = null,
  val tagName: String = "",
  val releaseTitle: String = "",
  val releaseNotes: String = "",
  val apkDownloadUrl: String? = null,
  val apkAssetName: String? = null,
  val apkSizeBytes: Long = 0L,
  val releasePageUrl: String = "",
  val publishedAt: String = "",
  val hasAppUpdate: Boolean = false,
  val sourceKind: GitHubSourceKind = GitHubSourceKind.UNCONFIGURED,
  val resolvedEndpoint: String = "",
  val errorMessage: String? = null,
)

data class OtaCheckResult(
  val localManifest: ObsidianManifest,
  val versionsMap: Map<String, ObsidianVersionEntry>,
  val availableBundle: OtaBundlePayload,
  val hasUpdate: Boolean,
  val hasBundleUpdate: Boolean,
  val rustVerified: Boolean,
  val sourceLabel: String,
  val appReleaseUpdate: GitHubReleaseUpdate? = null,
)

@Serializable
private data class GitHubReleaseAssetDto(
  val name: String = "",
  val size: Long = 0L,
  val browser_download_url: String = "",
  val content_type: String = "",
)

@Serializable
private data class GitHubReleaseDto(
  val tag_name: String = "",
  val name: String? = null,
  val body: String? = null,
  val html_url: String = "",
  val published_at: String? = null,
  val draft: Boolean = false,
  val prerelease: Boolean = false,
  val assets: List<GitHubReleaseAssetDto> = emptyList(),
)

@Serializable
private data class RemoteAppVersionJsonDto(
  val versionName: String? = null,
  val latestVersion: String? = null,
  val version: String? = null,
  val versionCode: Int? = null,
  val tagName: String? = null,
  val releaseNotes: String? = null,
  val apkUrl: String? = null,
  val downloadUrl: String? = null,
  val releasePageUrl: String? = null,
  val publishedAt: String? = null,
)

sealed interface ResolvedUpdateSource {
  data object Unconfigured : ResolvedUpdateSource
  data class GitHubReleases(val owner: String, val repo: String) : ResolvedUpdateSource
  data class CustomJson(val url: String) : ResolvedUpdateSource
  data class DirectApk(val url: String) : ResolvedUpdateSource
}

object GitHubReleaseParser {
  private val json = Json { ignoreUnknownKeys = true }

  fun parseGitHubReleaseJson(
    rawJson: String,
    endpoint: String,
    fallbackPageUrl: String,
    currentAppVersion: String = BuildConfig.VERSION_NAME,
    currentVersionCode: Int = BuildConfig.VERSION_CODE,
  ): GitHubReleaseUpdate {
    val dto = json.decodeFromString<GitHubReleaseDto>(rawJson)
    return dtoToReleaseUpdate(
      dto = dto,
      endpoint = endpoint,
      fallbackPageUrl = fallbackPageUrl,
      currentAppVersion = currentAppVersion,
      currentVersionCode = currentVersionCode,
    )
  }

  fun parseGitHubReleaseListJson(
    rawJson: String,
    endpoint: String,
    fallbackPageUrl: String,
    currentAppVersion: String = BuildConfig.VERSION_NAME,
    currentVersionCode: Int = BuildConfig.VERSION_CODE,
  ): GitHubReleaseUpdate? {
    val releases = json.decodeFromString<List<GitHubReleaseDto>>(rawJson)
    val first = releases.firstOrNull { !it.draft } ?: return null
    return dtoToReleaseUpdate(
      dto = first,
      endpoint = endpoint,
      fallbackPageUrl = fallbackPageUrl,
      currentAppVersion = currentAppVersion,
      currentVersionCode = currentVersionCode,
    )
  }

  private fun dtoToReleaseUpdate(
    dto: GitHubReleaseDto,
    endpoint: String,
    fallbackPageUrl: String,
    currentAppVersion: String,
    currentVersionCode: Int,
  ): GitHubReleaseUpdate {
    val apkAsset =
      dto.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
        ?: dto.assets.firstOrNull { it.content_type.contains("android.package-archive", ignoreCase = true) }
    val normalizedVer =
      AppVersionComparator.normalizeVersion(
        dto.tag_name.ifBlank { dto.name.orEmpty() },
      )
    val isNewer =
      normalizedVer.isNotBlank() &&
        AppVersionComparator.isNewerVersion(
          remoteVersion = normalizedVer,
          currentVersion = currentAppVersion,
          remoteVersionCode = null,
          currentVersionCode = currentVersionCode,
        )

    return GitHubReleaseUpdate(
      currentAppVersion = currentAppVersion,
      currentVersionCode = currentVersionCode,
      latestVersion = normalizedVer.ifBlank { currentAppVersion },
      tagName = dto.tag_name,
      releaseTitle = dto.name?.takeIf { it.isNotBlank() } ?: dto.tag_name,
      releaseNotes = dto.body?.trim().orEmpty(),
      apkDownloadUrl = apkAsset?.browser_download_url?.takeIf { it.isNotBlank() },
      apkAssetName = apkAsset?.name?.takeIf { it.isNotBlank() },
      apkSizeBytes = apkAsset?.size ?: 0L,
      releasePageUrl = dto.html_url.ifBlank { fallbackPageUrl },
      publishedAt = dto.published_at.orEmpty(),
      hasAppUpdate = isNewer,
      sourceKind = GitHubSourceKind.GITHUB_RELEASES_API,
      resolvedEndpoint = endpoint,
    )
  }

  fun parseCustomJsonRelease(
    rawJson: String,
    endpoint: String,
    currentAppVersion: String = BuildConfig.VERSION_NAME,
    currentVersionCode: Int = BuildConfig.VERSION_CODE,
  ): GitHubReleaseUpdate? {
    val dto = runCatching { json.decodeFromString<RemoteAppVersionJsonDto>(rawJson) }.getOrNull() ?: return null
    val rawVersion = dto.versionName ?: dto.latestVersion ?: dto.version ?: dto.tagName
    val apkUrl = dto.apkUrl ?: dto.downloadUrl
    if (rawVersion.isNullOrBlank() && apkUrl.isNullOrBlank()) return null

    val normalizedVer = AppVersionComparator.normalizeVersion(rawVersion.orEmpty())
    val isNewer =
      if (normalizedVer.isNotBlank() || dto.versionCode != null) {
        AppVersionComparator.isNewerVersion(
          remoteVersion = normalizedVer.ifBlank { currentAppVersion },
          currentVersion = currentAppVersion,
          remoteVersionCode = dto.versionCode,
          currentVersionCode = currentVersionCode,
        )
      } else {
        false
      }

    return GitHubReleaseUpdate(
      currentAppVersion = currentAppVersion,
      currentVersionCode = currentVersionCode,
      latestVersion = normalizedVer.ifBlank { currentAppVersion },
      remoteVersionCode = dto.versionCode,
      tagName = dto.tagName ?: if (normalizedVer.isNotBlank()) "v$normalizedVer" else "",
      releaseTitle = "GitHub Version ${normalizedVer.ifBlank { "Release" }}",
      releaseNotes = dto.releaseNotes.orEmpty(),
      apkDownloadUrl = apkUrl,
      apkAssetName = apkUrl?.substringAfterLast('/')?.takeIf { it.isNotBlank() },
      releasePageUrl = dto.releasePageUrl ?: apkUrl ?: endpoint,
      publishedAt = dto.publishedAt.orEmpty(),
      hasAppUpdate = isNewer,
      sourceKind = GitHubSourceKind.CUSTOM_JSON,
      resolvedEndpoint = endpoint,
    )
  }
}

object AppVersionComparator {
  fun normalizeVersion(raw: String): String {
    val trimmed = raw.trim()
    val withoutPrefix =
      if (trimmed.startsWith("v", ignoreCase = true) && trimmed.length > 1 && trimmed[1].isDigit()) {
        trimmed.substring(1)
      } else {
        trimmed
      }
    return withoutPrefix.trim()
  }

  fun isNewerVersion(
    remoteVersion: String,
    currentVersion: String,
    remoteVersionCode: Int? = null,
    currentVersionCode: Int = 0,
  ): Boolean {
    if (remoteVersionCode != null && currentVersionCode > 0 && remoteVersionCode != currentVersionCode) {
      return remoteVersionCode > currentVersionCode
    }
    return compareVersions(remoteVersion, currentVersion) > 0
  }

  fun compareVersions(remoteRaw: String, currentRaw: String): Int {
    val remoteNorm = normalizeVersion(remoteRaw)
    val currentNorm = normalizeVersion(currentRaw)
    if (remoteNorm.isEmpty() && currentNorm.isEmpty()) return 0
    if (remoteNorm.isEmpty()) return -1
    if (currentNorm.isEmpty()) return 1

    val remoteCore = remoteNorm.substringBefore('-').substringBefore('+')
    val currentCore = currentNorm.substringBefore('-').substringBefore('+')

    val rParts = remoteCore.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    val cParts = currentCore.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    val maxLen = maxOf(rParts.size, cParts.size)
    for (i in 0 until maxLen) {
      val r = rParts.getOrElse(i) { 0 }
      val c = cParts.getOrElse(i) { 0 }
      if (r != c) return r.compareTo(c)
    }

    // Equal numeric core: stable (no '-' prerelease) > prerelease
    val rHasPre = remoteNorm.contains('-')
    val cHasPre = currentNorm.contains('-')
    if (rHasPre != cHasPre) {
      return if (rHasPre) -1 else 1
    }
    return remoteNorm.compareTo(currentNorm, ignoreCase = true)
  }
}

object GitHubUrlResolver {
  private val shorthandRegex = Regex("^([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)$")
  private val githubRepoRegex = Regex("^https?://(?:www\\.)?github\\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)(?:/.*)?$", RegexOption.IGNORE_CASE)
  private val githubApiRegex = Regex("^https?://api\\.github\\.com/repos/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)(?:/.*)?$", RegexOption.IGNORE_CASE)

  fun resolve(input: String): ResolvedUpdateSource {
    val clean = input.trim().removeSuffix("/")
    if (clean.isBlank()) return ResolvedUpdateSource.Unconfigured

    shorthandRegex.matchEntire(clean)?.let { m ->
      return ResolvedUpdateSource.GitHubReleases(
        owner = m.groupValues[1],
        repo = m.groupValues[2].removeSuffix(".git"),
      )
    }

    githubApiRegex.matchEntire(clean)?.let { m ->
      return ResolvedUpdateSource.GitHubReleases(
        owner = m.groupValues[1],
        repo = m.groupValues[2].removeSuffix(".git"),
      )
    }

    // Raw GitHub URL or explicit JSON/APK file URL
    if (clean.endsWith(".json", ignoreCase = true) || clean.contains("raw.githubusercontent.com", ignoreCase = true)) {
      return if (clean.endsWith(".apk", ignoreCase = true)) {
        ResolvedUpdateSource.DirectApk(clean)
      } else {
        ResolvedUpdateSource.CustomJson(clean)
      }
    }

    if (clean.endsWith(".apk", ignoreCase = true)) {
      return ResolvedUpdateSource.DirectApk(clean)
    }

    githubRepoRegex.matchEntire(clean)?.let { m ->
      return ResolvedUpdateSource.GitHubReleases(
        owner = m.groupValues[1],
        repo = m.groupValues[2].removeSuffix(".git"),
      )
    }

    if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
      return ResolvedUpdateSource.CustomJson(clean)
    }

    return ResolvedUpdateSource.Unconfigured
  }
}

class OtaUpdateManager(
  private val context: Context,
  private val db: MacAmpDatabase,
  private val settingsStore: SettingsStore,
) {
  private val json = Json { ignoreUnknownKeys = true }
  private val httpClient =
    OkHttpClient.Builder()
      .connectTimeout(8, TimeUnit.SECONDS)
      .readTimeout(12, TimeUnit.SECONDS)
      .build()

  fun readBundledManifestRaw(): String =
    context.assets.open("manifest.json").bufferedReader().use { it.readText() }

  fun readBundledVersionsRaw(): String =
    context.assets.open("versions.json").bufferedReader().use { it.readText() }

  fun readBundledManifest(): ObsidianManifest =
    json.decodeFromString(readBundledManifestRaw())

  fun readBundledVersions(): Map<String, ObsidianVersionEntry> =
    json.decodeFromString(readBundledVersionsRaw())

  suspend fun checkForUpdates(
    installedBundleVersion: String,
    customFeedUrl: String = "",
  ): OtaCheckResult =
    withContext(Dispatchers.IO) {
      val manifestRaw = readBundledManifestRaw()
      val versionsRaw = readBundledVersionsRaw()
      val manifest = json.decodeFromString<ObsidianManifest>(manifestRaw)
      val versions = json.decodeFromString<Map<String, ObsidianVersionEntry>>(versionsRaw)

      var remoteBundle: OtaBundlePayload? = null
      var appUpdate: GitHubReleaseUpdate? = null
      var source = "Obsidian Release Feed (Bundled Mirror)"

      when (val resolved = GitHubUrlResolver.resolve(customFeedUrl)) {
        is ResolvedUpdateSource.Unconfigured -> {
          appUpdate =
            GitHubReleaseUpdate(
              currentAppVersion = BuildConfig.VERSION_NAME,
              currentVersionCode = BuildConfig.VERSION_CODE,
              latestVersion = BuildConfig.VERSION_NAME,
              sourceKind = GitHubSourceKind.UNCONFIGURED,
            )
        }
        is ResolvedUpdateSource.GitHubReleases -> {
          val fetched = fetchGitHubLatestRelease(resolved.owner, resolved.repo)
          appUpdate = fetched
          source = "GitHub: ${resolved.owner}/${resolved.repo}"
        }
        is ResolvedUpdateSource.DirectApk -> {
          appUpdate =
            GitHubReleaseUpdate(
              currentAppVersion = BuildConfig.VERSION_NAME,
              currentVersionCode = BuildConfig.VERSION_CODE,
              latestVersion = BuildConfig.VERSION_NAME,
              releaseTitle = "Direct GitHub APK",
              releaseNotes = "직접 지정된 APK 다운로드 링크가 설정되어 있습니다.",
              apkDownloadUrl = resolved.url,
              apkAssetName = resolved.url.substringAfterLast('/').ifBlank { "app-release.apk" },
              releasePageUrl = resolved.url,
              hasAppUpdate = true,
              sourceKind = GitHubSourceKind.DIRECT_APK,
              resolvedEndpoint = resolved.url,
            )
          source = "Direct APK: ${resolved.url}"
        }
        is ResolvedUpdateSource.CustomJson -> {
          val (parsedBundle, parsedApp) = fetchCustomJsonFeed(resolved.url)
          if (parsedBundle != null) {
            remoteBundle = parsedBundle
          }
          if (parsedApp != null) {
            appUpdate = parsedApp
          }
          source = "GitHub JSON: ${resolved.url}"
        }
      }

      val bundle =
        remoteBundle
          ?: context.assets.open("ota_bundle_latest.json").bufferedReader().use {
            json.decodeFromString<OtaBundlePayload>(it.readText())
          }

      val verified = RustAudioBridge.verifyObsidianBundle(manifestRaw, versionsRaw, manifest.version)
      val hasBundleUpdate = bundle.bundleVersion != installedBundleVersion
      val hasApkUpdate = appUpdate?.hasAppUpdate == true

      OtaCheckResult(
        localManifest = manifest,
        versionsMap = versions,
        availableBundle = bundle,
        hasUpdate = hasBundleUpdate || hasApkUpdate,
        hasBundleUpdate = hasBundleUpdate,
        rustVerified = verified,
        sourceLabel = source,
        appReleaseUpdate = appUpdate,
      )
    }

  private fun fetchGitHubLatestRelease(owner: String, repo: String): GitHubReleaseUpdate {
    val latestUrl = "https://api.github.com/repos/$owner/$repo/releases/latest"
    val listUrl = "https://api.github.com/repos/$owner/$repo/releases?per_page=1"
    val fallbackPage = "https://github.com/$owner/$repo/releases"

    return runCatching {
      val latestReq =
        Request.Builder()
          .url(latestUrl)
          .header("Accept", "application/vnd.github+json")
          .header("User-Agent", "CoupangMusicPlayer-Android/${BuildConfig.VERSION_NAME}")
          .build()

      httpClient.newCall(latestReq).execute().use { resp ->
        if (resp.isSuccessful) {
          val body = resp.body?.string().orEmpty()
          return@runCatching parseGitHubReleaseJson(
            rawJson = body,
            endpoint = latestUrl,
            fallbackPageUrl = fallbackPage,
          )
        }
        if (resp.code == 404) {
          // Try /releases list in case the user published a prerelease or draft-tagged release
          val listReq =
            Request.Builder()
              .url(listUrl)
              .header("Accept", "application/vnd.github+json")
              .header("User-Agent", "CoupangMusicPlayer-Android/${BuildConfig.VERSION_NAME}")
              .build()
          httpClient.newCall(listReq).execute().use { listResp ->
            if (listResp.isSuccessful) {
              val arrBody = listResp.body?.string().orEmpty()
              val parsedFirst =
                GitHubReleaseParser.parseGitHubReleaseListJson(
                  rawJson = arrBody,
                  endpoint = listUrl,
                  fallbackPageUrl = fallbackPage,
                )
              if (parsedFirst != null) {
                return@runCatching parsedFirst
              }
            }
          }
          return@runCatching GitHubReleaseUpdate(
            currentAppVersion = BuildConfig.VERSION_NAME,
            currentVersionCode = BuildConfig.VERSION_CODE,
            latestVersion = BuildConfig.VERSION_NAME,
            releasePageUrl = fallbackPage,
            sourceKind = GitHubSourceKind.GITHUB_RELEASES_API,
            resolvedEndpoint = latestUrl,
            errorMessage = "GitHub 저장소($owner/$repo)에 아직 게시된 Release가 없습니다.",
          )
        }
        GitHubReleaseUpdate(
          currentAppVersion = BuildConfig.VERSION_NAME,
          currentVersionCode = BuildConfig.VERSION_CODE,
          latestVersion = BuildConfig.VERSION_NAME,
          releasePageUrl = fallbackPage,
          sourceKind = GitHubSourceKind.GITHUB_RELEASES_API,
          resolvedEndpoint = latestUrl,
          errorMessage = "GitHub API 응답 오류 (HTTP ${resp.code})",
        )
      }
    }.getOrElse { err ->
      GitHubReleaseUpdate(
        currentAppVersion = BuildConfig.VERSION_NAME,
        currentVersionCode = BuildConfig.VERSION_CODE,
        latestVersion = BuildConfig.VERSION_NAME,
        releasePageUrl = fallbackPage,
        sourceKind = GitHubSourceKind.GITHUB_RELEASES_API,
        resolvedEndpoint = latestUrl,
        errorMessage = err.localizedMessage ?: "GitHub 연결 실패",
      )
    }
  }

  private fun fetchCustomJsonFeed(url: String): Pair<OtaBundlePayload?, GitHubReleaseUpdate?> {
    return runCatching {
      val req =
        Request.Builder()
          .url(url)
          .header("User-Agent", "CoupangMusicPlayer-Android/${BuildConfig.VERSION_NAME}")
          .build()
      httpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) {
          return@runCatching null to GitHubReleaseUpdate(
            currentAppVersion = BuildConfig.VERSION_NAME,
            currentVersionCode = BuildConfig.VERSION_CODE,
            latestVersion = BuildConfig.VERSION_NAME,
            sourceKind = GitHubSourceKind.CUSTOM_JSON,
            resolvedEndpoint = url,
            errorMessage = "JSON URL 응답 오류 (HTTP ${resp.code})",
          )
        }
        val body = resp.body?.string().orEmpty()
        val bundle = runCatching {
          json.decodeFromString<OtaBundlePayload>(body).takeIf { it.bundleVersion.isNotBlank() }
        }.getOrNull()
        val appRelease = parseCustomJsonRelease(body, endpoint = url)
        bundle to appRelease
      }
    }.getOrElse { err ->
      null to GitHubReleaseUpdate(
        currentAppVersion = BuildConfig.VERSION_NAME,
        currentVersionCode = BuildConfig.VERSION_CODE,
        latestVersion = BuildConfig.VERSION_NAME,
        sourceKind = GitHubSourceKind.CUSTOM_JSON,
        resolvedEndpoint = url,
        errorMessage = err.localizedMessage ?: "원격 JSON 확인 실패",
      )
    }
  }

  internal fun parseGitHubReleaseJson(
    rawJson: String,
    endpoint: String,
    fallbackPageUrl: String,
    currentAppVersion: String = BuildConfig.VERSION_NAME,
    currentVersionCode: Int = BuildConfig.VERSION_CODE,
  ): GitHubReleaseUpdate =
    GitHubReleaseParser.parseGitHubReleaseJson(
      rawJson = rawJson,
      endpoint = endpoint,
      fallbackPageUrl = fallbackPageUrl,
      currentAppVersion = currentAppVersion,
      currentVersionCode = currentVersionCode,
    )

  internal fun parseCustomJsonRelease(
    rawJson: String,
    endpoint: String,
    currentAppVersion: String = BuildConfig.VERSION_NAME,
    currentVersionCode: Int = BuildConfig.VERSION_CODE,
  ): GitHubReleaseUpdate? =
    GitHubReleaseParser.parseCustomJsonRelease(
      rawJson = rawJson,
      endpoint = endpoint,
      currentAppVersion = currentAppVersion,
      currentVersionCode = currentVersionCode,
    )

  suspend fun applyOtaBundle(bundle: OtaBundlePayload) =
    withContext(Dispatchers.IO) {
      val themeEntities =
        bundle.themes.map {
          OtaThemeEntity(
            id = it.id,
            nameKo = it.nameKo,
            nameEn = it.nameEn,
            topGradientHex = it.topGradientHex,
            bottomGradientHex = it.bottomGradientHex,
            swatchStartHex = it.swatchStartHex,
            swatchEndHex = it.swatchEndHex,
            accentHex = it.accentHex,
          )
        }
      val presetEntities =
        bundle.eqPresets.map {
          OtaPresetEntity(
            id = it.id,
            nameKo = it.nameKo,
            nameEn = it.nameEn,
            bands10Json = json.encodeToString(it.bands10),
            bassBoost = it.bassBoost,
            virtualizer = it.virtualizer,
            reverbIndex = it.reverbIndex,
          )
        }
      db.libraryDao().upsertOtaThemes(themeEntities)
      db.libraryDao().upsertOtaPresets(presetEntities)
      settingsStore.setInstalledBundleVersion(bundle.bundleVersion)
    }
}

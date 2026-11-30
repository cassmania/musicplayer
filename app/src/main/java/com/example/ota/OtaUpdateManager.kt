package com.example.ota

import android.content.Context
import com.example.data.MacAmpDatabase
import com.example.data.OtaPresetEntity
import com.example.data.OtaThemeEntity
import com.example.data.SettingsStore
import com.example.model.ObsidianManifest
import com.example.model.ObsidianVersionEntry
import com.example.model.OtaBundlePayload
import com.example.rust.RustAudioBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class OtaCheckResult(
  val localManifest: ObsidianManifest,
  val versionsMap: Map<String, ObsidianVersionEntry>,
  val availableBundle: OtaBundlePayload,
  val hasUpdate: Boolean,
  val rustVerified: Boolean,
  val sourceLabel: String,
)

class OtaUpdateManager(
  private val context: Context,
  private val db: MacAmpDatabase,
  private val settingsStore: SettingsStore,
) {
  private val json = Json { ignoreUnknownKeys = true }
  private val httpClient =
    OkHttpClient.Builder()
      .connectTimeout(6, TimeUnit.SECONDS)
      .readTimeout(8, TimeUnit.SECONDS)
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

      // Try custom remote URL if user configured a GitHub Raw / Obsidian feed URL
      var remoteBundle: OtaBundlePayload? = null
      var source = "Obsidian Release Feed (Bundled Mirror)"

      if (customFeedUrl.isNotBlank() && customFeedUrl.startsWith("http")) {
        runCatching {
          val req = Request.Builder().url(customFeedUrl).build()
          httpClient.newCall(req).execute().use { resp ->
            if (resp.isSuccessful) {
              resp.body?.string()?.let { body ->
                remoteBundle = json.decodeFromString<OtaBundlePayload>(body)
                source = "Remote Feed: $customFeedUrl"
              }
            }
          }
        }
      }

      val bundle =
        remoteBundle
          ?: context.assets.open("ota_bundle_latest.json").bufferedReader().use {
            json.decodeFromString<OtaBundlePayload>(it.readText())
          }

      val verified = RustAudioBridge.verifyObsidianBundle(manifestRaw, versionsRaw, manifest.version)
      val hasUpdate = bundle.bundleVersion != installedBundleVersion

      OtaCheckResult(
        localManifest = manifest,
        versionsMap = versions,
        availableBundle = bundle,
        hasUpdate = hasUpdate,
        rustVerified = verified,
        sourceLabel = source,
      )
    }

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

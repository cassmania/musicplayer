package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.LanguageMode
import com.example.model.PlayerSettings
import com.example.model.SortOrder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "macamp_settings")

class SettingsStore(private val context: Context) {
  private val json = Json { ignoreUnknownKeys = true }

  private object Keys {
    val ACTIVE_SKIN_ID = stringPreferencesKey("active_skin_id")
    val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
    val ACTIVE_EQ_PRESET_ID = stringPreferencesKey("active_eq_preset_id")
    val IS_10_BAND = booleanPreferencesKey("is_10_band")
    val CUSTOM_BANDS_10 = stringPreferencesKey("custom_bands_10")
    val REVERB_INDEX = intPreferencesKey("reverb_index")
    val BASS_BOOST = intPreferencesKey("bass_boost")
    val VIRTUALIZER = intPreferencesKey("virtualizer")
    val CONCURRENT_PLAYBACK = booleanPreferencesKey("concurrent_playback")
    val CROSSFADE_ENABLED = booleanPreferencesKey("crossfade_enabled")
    val CROSSFADE_DURATION = intPreferencesKey("crossfade_duration")
    val GAPLESS_ENABLED = booleanPreferencesKey("gapless_enabled")
    val PAUSE_ON_DISCONNECT = booleanPreferencesKey("pause_on_disconnect")
    val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
    val DOCK_FLOATING_GLOW = booleanPreferencesKey("dock_floating_glow")
    val LANGUAGE_CODE = stringPreferencesKey("language_code")
    val LIBRARY_SORT_ORDER = stringPreferencesKey("library_sort_order")
    val LIBRARY_SORT_ASCENDING = booleanPreferencesKey("library_sort_ascending")
    val LAST_BACKUP_TS = stringPreferencesKey("last_backup_ts")
    val INSTALLED_BUNDLE_VER = stringPreferencesKey("installed_bundle_ver")
    val CUSTOM_OTA_FEED_URL = stringPreferencesKey("custom_ota_feed_url")
  }

  val settingsFlow: Flow<PlayerSettings> =
    context.dataStore.data.map { prefs ->
      val defaultBands = listOf(4f, 4f, 3f, 2f, -1f, 1.5f, 2.5f, 3.5f, 4.5f, 4f)
      val bands =
        prefs[Keys.CUSTOM_BANDS_10]?.let { raw ->
          runCatching { json.decodeFromString<List<Float>>(raw) }.getOrNull()
        }?.takeIf { it.size == 10 } ?: defaultBands

      val savedSort =
        prefs[Keys.LIBRARY_SORT_ORDER]?.let { name ->
          SortOrder.entries.firstOrNull { it.name == name }
        } ?: SortOrder.TITLE
      val savedSortAsc = prefs[Keys.LIBRARY_SORT_ASCENDING] ?: savedSort.defaultAscending

      PlayerSettings(
        activeSkinId = prefs[Keys.ACTIVE_SKIN_ID] ?: "royal_blue",
        eqEnabled = prefs[Keys.EQ_ENABLED] ?: true,
        activeEqPresetId = prefs[Keys.ACTIVE_EQ_PRESET_ID] ?: "electronic",
        is10BandMode = prefs[Keys.IS_10_BAND] ?: true,
        customBands10 = bands,
        reverbIndex = prefs[Keys.REVERB_INDEX] ?: 5,
        bassBoost = prefs[Keys.BASS_BOOST] ?: 650,
        virtualizer = prefs[Keys.VIRTUALIZER] ?: 700,
        concurrentPlayback = prefs[Keys.CONCURRENT_PLAYBACK] ?: false,
        crossfadeEnabled = prefs[Keys.CROSSFADE_ENABLED] ?: false,
        crossfadeDurationSec = prefs[Keys.CROSSFADE_DURATION] ?: 4,
        gaplessEnabled = prefs[Keys.GAPLESS_ENABLED] ?: true,
        pauseOnDisconnect = prefs[Keys.PAUSE_ON_DISCONNECT] ?: true,
        notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
        dockFloatingGlow = prefs[Keys.DOCK_FLOATING_GLOW] ?: true,
        language = if (prefs[Keys.LANGUAGE_CODE] == "en") LanguageMode.EN else LanguageMode.KO,
        librarySortOrder = savedSort,
        librarySortAscending = savedSortAsc,
        lastBackupTimestamp = prefs[Keys.LAST_BACKUP_TS] ?: "백업 기록 없음",
        installedBundleVersion = prefs[Keys.INSTALLED_BUNDLE_VER] ?: "2026.11.2",
        customOtaFeedUrl = prefs[Keys.CUSTOM_OTA_FEED_URL] ?: "",
      )
    }

  suspend fun updateSkin(skinId: String) {
    context.dataStore.edit { it[Keys.ACTIVE_SKIN_ID] = skinId }
  }

  suspend fun updateEqState(
    enabled: Boolean,
    presetId: String,
    is10Band: Boolean,
    bands10: List<Float>,
    reverbIndex: Int,
    bassBoost: Int,
    virtualizer: Int,
  ) {
    context.dataStore.edit {
      it[Keys.EQ_ENABLED] = enabled
      it[Keys.ACTIVE_EQ_PRESET_ID] = presetId
      it[Keys.IS_10_BAND] = is10Band
      it[Keys.CUSTOM_BANDS_10] = json.encodeToString(bands10)
      it[Keys.REVERB_INDEX] = reverbIndex
      it[Keys.BASS_BOOST] = bassBoost
      it[Keys.VIRTUALIZER] = virtualizer
    }
  }

  suspend fun setConcurrentPlayback(enabled: Boolean) {
    context.dataStore.edit { it[Keys.CONCURRENT_PLAYBACK] = enabled }
  }

  suspend fun setCrossfade(enabled: Boolean, durationSec: Int? = null) {
    context.dataStore.edit {
      it[Keys.CROSSFADE_ENABLED] = enabled
      if (durationSec != null) it[Keys.CROSSFADE_DURATION] = durationSec
    }
  }

  suspend fun setGapless(enabled: Boolean) {
    context.dataStore.edit { it[Keys.GAPLESS_ENABLED] = enabled }
  }

  suspend fun setPauseOnDisconnect(enabled: Boolean) {
    context.dataStore.edit { it[Keys.PAUSE_ON_DISCONNECT] = enabled }
  }

  suspend fun setNotifications(enabled: Boolean) {
    context.dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
  }

  suspend fun setDockFloatingGlow(enabled: Boolean) {
    context.dataStore.edit { it[Keys.DOCK_FLOATING_GLOW] = enabled }
  }

  suspend fun setLanguage(language: LanguageMode) {
    context.dataStore.edit { it[Keys.LANGUAGE_CODE] = language.code }
  }

  suspend fun setLibrarySort(sortOrder: SortOrder, ascending: Boolean) {
    context.dataStore.edit {
      it[Keys.LIBRARY_SORT_ORDER] = sortOrder.name
      it[Keys.LIBRARY_SORT_ASCENDING] = ascending
    }
  }

  suspend fun setLastBackupTimestamp(timestamp: String) {
    context.dataStore.edit { it[Keys.LAST_BACKUP_TS] = timestamp }
  }

  suspend fun setInstalledBundleVersion(version: String) {
    context.dataStore.edit { it[Keys.INSTALLED_BUNDLE_VER] = version }
  }

  suspend fun setCustomOtaFeedUrl(url: String) {
    context.dataStore.edit { it[Keys.CUSTOM_OTA_FEED_URL] = url.trim() }
  }
}

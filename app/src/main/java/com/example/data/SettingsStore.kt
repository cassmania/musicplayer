package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AudioFocusPolicy
import com.example.model.CrossfadeCurve
import com.example.model.GlassBlurIntensity
import com.example.model.LanguageMode
import com.example.model.PlayerSettings
import com.example.model.SortOrder
import com.example.model.VisualizerDisplayMode
import com.example.playback.CrossfadeMath
import com.example.playback.PauseResumeGainRampMath
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

private val Context.dataStore by preferencesDataStore(name = "macamp_settings")

class SettingsStore(private val context: Context) {
  private val json = Json { ignoreUnknownKeys = true }

  private object Keys {
    val ACTIVE_SKIN_ID = stringPreferencesKey("active_skin_id_v2")
    val GLASS_BLUR_INTENSITY = stringPreferencesKey("glass_blur_intensity")
    val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
    val ACTIVE_EQ_PRESET_ID = stringPreferencesKey("active_eq_preset_id")
    val IS_10_BAND = booleanPreferencesKey("is_10_band")
    val CUSTOM_BANDS_10 = stringPreferencesKey("custom_bands_10")
    val REVERB_INDEX = intPreferencesKey("reverb_index")
    val BASS_BOOST = intPreferencesKey("bass_boost")
    val VIRTUALIZER = intPreferencesKey("virtualizer")
    val CONCURRENT_PLAYBACK = booleanPreferencesKey("concurrent_playback")
    val AUDIO_FOCUS_POLICY = stringPreferencesKey("audio_focus_policy")
    val CROSSFADE_ENABLED = booleanPreferencesKey("crossfade_enabled")
    val CROSSFADE_DURATION = intPreferencesKey("crossfade_duration")
    val CROSSFADE_DURATION_MS = intPreferencesKey("crossfade_duration_ms")
    val CROSSFADE_CURVE = stringPreferencesKey("crossfade_curve")
    val CROSSFADE_ON_MANUAL_SKIP = booleanPreferencesKey("crossfade_on_manual_skip")
    val GAPLESS_ENABLED = booleanPreferencesKey("gapless_enabled")
    val PAUSE_RESUME_FADE_ENABLED = booleanPreferencesKey("pause_resume_fade_enabled")
    val PAUSE_RAMP_DURATION_MS = intPreferencesKey("pause_ramp_duration_ms")
    val RESUME_RAMP_DURATION_MS = intPreferencesKey("resume_ramp_duration_ms")
    val SHAKE_TO_SKIP_ENABLED = booleanPreferencesKey("shake_to_skip_enabled")
    val PAUSE_ON_DISCONNECT = booleanPreferencesKey("pause_on_disconnect")
    val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
    val DOCK_FLOATING_GLOW = booleanPreferencesKey("dock_floating_glow")
    val VISUALIZER_MODE = stringPreferencesKey("visualizer_mode")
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

      val savedBlur =
        prefs[Keys.GLASS_BLUR_INTENSITY]?.let { name ->
          GlassBlurIntensity.entries.firstOrNull { it.name == name }
        } ?: GlassBlurIntensity.FROSTED

      val savedCrossfadeMs =
        (prefs[Keys.CROSSFADE_DURATION_MS] ?: ((prefs[Keys.CROSSFADE_DURATION] ?: 4) * 1000))
          .coerceIn(CrossfadeMath.MIN_DURATION_MS, CrossfadeMath.MAX_DURATION_MS)

      val legacyConcurrent = prefs[Keys.CONCURRENT_PLAYBACK] ?: false
      val savedFocusPolicy =
        prefs[Keys.AUDIO_FOCUS_POLICY]?.let { name ->
          AudioFocusPolicy.entries.firstOrNull { it.name == name }
        } ?: if (legacyConcurrent) AudioFocusPolicy.CONCURRENT_MIX else AudioFocusPolicy.PAUSE_AND_DUCK

      val savedCrossfadeCurve =
        prefs[Keys.CROSSFADE_CURVE]?.let { name ->
          CrossfadeCurve.entries.firstOrNull { it.name == name }
        } ?: CrossfadeCurve.EQUAL_POWER

      val savedPauseRampMs =
        (prefs[Keys.PAUSE_RAMP_DURATION_MS] ?: PauseResumeGainRampMath.DEFAULT_PAUSE_RAMP_MS)
          .coerceIn(PauseResumeGainRampMath.MIN_DURATION_MS, PauseResumeGainRampMath.MAX_DURATION_MS)

      val savedResumeRampMs =
        (prefs[Keys.RESUME_RAMP_DURATION_MS] ?: PauseResumeGainRampMath.DEFAULT_RESUME_RAMP_MS)
          .coerceIn(PauseResumeGainRampMath.MIN_DURATION_MS, PauseResumeGainRampMath.MAX_DURATION_MS)

      val savedVisualizerMode =
        prefs[Keys.VISUALIZER_MODE]?.let { name ->
          VisualizerDisplayMode.entries.firstOrNull { it.name == name }
        } ?: VisualizerDisplayMode.SPECTRUM

      PlayerSettings(
        activeSkinId = prefs[Keys.ACTIVE_SKIN_ID] ?: "coupang",
        glassBlurIntensity = savedBlur,
        eqEnabled = prefs[Keys.EQ_ENABLED] ?: true,
        activeEqPresetId = prefs[Keys.ACTIVE_EQ_PRESET_ID] ?: "electronic",
        is10BandMode = prefs[Keys.IS_10_BAND] ?: true,
        customBands10 = bands,
        reverbIndex = prefs[Keys.REVERB_INDEX] ?: 5,
        bassBoost = prefs[Keys.BASS_BOOST] ?: 650,
        virtualizer = prefs[Keys.VIRTUALIZER] ?: 700,
        concurrentPlayback = savedFocusPolicy == AudioFocusPolicy.CONCURRENT_MIX,
        audioFocusPolicy = savedFocusPolicy,
        crossfadeEnabled = prefs[Keys.CROSSFADE_ENABLED] ?: false,
        crossfadeDurationMs = savedCrossfadeMs,
        crossfadeCurve = savedCrossfadeCurve,
        crossfadeOnManualSkip = prefs[Keys.CROSSFADE_ON_MANUAL_SKIP] ?: true,
        gaplessEnabled = prefs[Keys.GAPLESS_ENABLED] ?: true,
        pauseResumeFadeEnabled = prefs[Keys.PAUSE_RESUME_FADE_ENABLED] ?: true,
        pauseRampDurationMs = savedPauseRampMs,
        resumeRampDurationMs = savedResumeRampMs,
        shakeToSkipEnabled = prefs[Keys.SHAKE_TO_SKIP_ENABLED] ?: true,
        pauseOnDisconnect = prefs[Keys.PAUSE_ON_DISCONNECT] ?: true,
        notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
        dockFloatingGlow = prefs[Keys.DOCK_FLOATING_GLOW] ?: true,
        visualizerMode = savedVisualizerMode,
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

  suspend fun setGlassBlurIntensity(intensity: GlassBlurIntensity) {
    context.dataStore.edit { it[Keys.GLASS_BLUR_INTENSITY] = intensity.name }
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
    val policy =
      if (enabled) AudioFocusPolicy.CONCURRENT_MIX else AudioFocusPolicy.PAUSE_AND_DUCK
    setAudioFocusPolicy(policy)
  }

  suspend fun setAudioFocusPolicy(policy: AudioFocusPolicy) {
    context.dataStore.edit {
      it[Keys.AUDIO_FOCUS_POLICY] = policy.name
      it[Keys.CONCURRENT_PLAYBACK] = (policy == AudioFocusPolicy.CONCURRENT_MIX)
    }
  }

  suspend fun setCrossfade(enabled: Boolean, durationMs: Int? = null) {
    context.dataStore.edit {
      it[Keys.CROSSFADE_ENABLED] = enabled
      if (durationMs != null) {
        val clamped = durationMs.coerceIn(CrossfadeMath.MIN_DURATION_MS, CrossfadeMath.MAX_DURATION_MS)
        it[Keys.CROSSFADE_DURATION_MS] = clamped
        it[Keys.CROSSFADE_DURATION] = (clamped / 1000f).roundToInt().coerceAtLeast(1)
      }
    }
  }

  suspend fun setCrossfadeCurve(curve: CrossfadeCurve) {
    context.dataStore.edit { it[Keys.CROSSFADE_CURVE] = curve.name }
  }

  suspend fun setCrossfadeOnManualSkip(enabled: Boolean) {
    context.dataStore.edit { it[Keys.CROSSFADE_ON_MANUAL_SKIP] = enabled }
  }

  suspend fun setGapless(enabled: Boolean) {
    context.dataStore.edit { it[Keys.GAPLESS_ENABLED] = enabled }
  }

  suspend fun setPauseResumeFade(
    enabled: Boolean,
    pauseDurationMs: Int? = null,
    resumeDurationMs: Int? = null,
  ) {
    context.dataStore.edit { prefs ->
      prefs[Keys.PAUSE_RESUME_FADE_ENABLED] = enabled
      if (pauseDurationMs != null) {
        prefs[Keys.PAUSE_RAMP_DURATION_MS] =
          PauseResumeGainRampMath.clampDurationMs(pauseDurationMs)
      }
      if (resumeDurationMs != null) {
        prefs[Keys.RESUME_RAMP_DURATION_MS] =
          PauseResumeGainRampMath.clampDurationMs(resumeDurationMs)
      }
    }
  }

  suspend fun setShakeToSkip(enabled: Boolean) {
    context.dataStore.edit { it[Keys.SHAKE_TO_SKIP_ENABLED] = enabled }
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

  suspend fun setVisualizerMode(mode: VisualizerDisplayMode) {
    context.dataStore.edit { it[Keys.VISUALIZER_MODE] = mode.name }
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

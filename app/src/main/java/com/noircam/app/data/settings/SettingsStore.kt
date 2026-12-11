package com.noircam.app.data.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.noircam.app.domain.model.CameraUiState
import kotlinx.coroutines.flow.first

private val Context.noirDataStore by preferencesDataStore(name = "noircam_settings")

object SettingsStore {

    fun snapshot(state: CameraUiState): Map<String, String> = mapOf(
        "capture_mode" to state.captureMode.name,
        "resolution" to state.selectedResolution.name,
        "frame_rate" to state.selectedFrameRate.name,
        "aspect_ratio" to state.aspectRatio.name,
        "flash" to state.flashOption.name,
        "timer" to state.timerOption.name,
        "filter" to state.selectedFilter.name,
        "stabilization" to state.stabilizationEnabled.toString(),
        "live_photo" to state.livePhotoEnabled.toString(),
        "hdr" to state.hdrEnabled.toString(),
        "high_quality" to state.highQualityPhoto.toString(),
        "mirror_front" to state.mirrorFrontPhoto.toString(),
        "grid" to state.gridEnabled.toString(),
        "horizon" to state.horizonLevelEnabled.toString(),
        "shutter_sound" to state.shutterSoundEnabled.toString()
    )

    suspend fun load(context: Context): Map<String, String> = runCatching {
        context.noirDataStore.data.first().asMap().entries.associate { (key, value) ->
            key.name to value.toString()
        }
    }.getOrDefault(emptyMap())

    suspend fun save(context: Context, values: Map<String, String>) {
        runCatching {
            context.noirDataStore.edit { prefs ->
                values.forEach { (key, value) -> prefs[stringPreferencesKey(key)] = value }
            }
        }
    }
}

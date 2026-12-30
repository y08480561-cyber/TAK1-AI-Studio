package com.vibe.app.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vibe.app.data.model.AppSettings
import com.vibe.app.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vibeDataStore: DataStore<Preferences> by preferencesDataStore(name = "vibe_settings")

class SettingDataSource(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val TEMPERATURE = floatPreferencesKey("temperature")
        val MAX_AGENT_STEPS = intPreferencesKey("max_agent_steps")
        val AUTO_BUILD = booleanPreferencesKey("auto_build_after_edit")
        val ACTIVE_PLATFORM_ID = longPreferencesKey("active_platform_id")
        val ACTIVE_MODEL_ID = stringPreferencesKey("active_model_id")
    }

    val settingsFlow: Flow<AppSettings> = context.vibeDataStore.data.map { prefs ->
        AppSettings(
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
            temperature = prefs[Keys.TEMPERATURE] ?: 0.25f,
            maxAgentSteps = prefs[Keys.MAX_AGENT_STEPS] ?: 8,
            autoBuildAfterEdit = prefs[Keys.AUTO_BUILD] ?: true,
            activePlatformId = prefs[Keys.ACTIVE_PLATFORM_ID] ?: 0L,
            activeModelId = prefs[Keys.ACTIVE_MODEL_ID] ?: ""
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.vibeDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.vibeDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setOnboardingCompleted(done: Boolean) {
        context.vibeDataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun setTemperature(value: Float) {
        context.vibeDataStore.edit { it[Keys.TEMPERATURE] = value.coerceIn(0f, 1.5f) }
    }

    suspend fun setMaxAgentSteps(steps: Int) {
        context.vibeDataStore.edit { it[Keys.MAX_AGENT_STEPS] = steps.coerceIn(2, 20) }
    }

    suspend fun setAutoBuildAfterEdit(enabled: Boolean) {
        context.vibeDataStore.edit { it[Keys.AUTO_BUILD] = enabled }
    }

    suspend fun setActiveModel(platformId: Long, modelId: String) {
        context.vibeDataStore.edit {
            it[Keys.ACTIVE_PLATFORM_ID] = platformId
            it[Keys.ACTIVE_MODEL_ID] = modelId
        }
    }
}

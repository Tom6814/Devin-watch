package com.example.data.prefs

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.ApiVersion
import com.example.data.model.DevinConfig
import com.example.data.model.DevinModelMode

class ConfigStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadConfig(): DevinConfig {
        val apiKey = prefs.getString(KEY_API_KEY, "") ?: ""
        val orgId = prefs.getString(KEY_ORG_ID, "") ?: ""
        val baseUrl = prefs.getString(KEY_BASE_URL, DevinConfig.DEFAULT_BASE_URL)
            ?: DevinConfig.DEFAULT_BASE_URL
        val versionName = prefs.getString(KEY_API_VERSION, ApiVersion.AUTO.name) ?: ApiVersion.AUTO.name
        val apiVersion = runCatching { ApiVersion.valueOf(versionName) }.getOrDefault(ApiVersion.AUTO)
        val pollSeconds = prefs.getInt(KEY_POLL_SECONDS, 15)
        val fontScale = prefs.getFloat(KEY_FONT_SCALE, 1.0f).coerceIn(0.85f, 1.25f)
        val defaultModel = DevinModelMode.fromStoredName(prefs.getString(KEY_DEFAULT_MODEL, null))
        val customModelSlug = prefs.getString(KEY_CUSTOM_MODEL_SLUG, "") ?: ""
        val savedModelsRaw = prefs.getString(KEY_SAVED_CUSTOM_MODELS, "") ?: ""
        val savedCustomModels = savedModelsRaw
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        return DevinConfig(
            apiKey = apiKey,
            orgId = orgId,
            baseUrl = baseUrl,
            apiVersion = apiVersion,
            pollIntervalSeconds = pollSeconds,
            fontScale = fontScale,
            defaultModel = defaultModel,
            customModelSlug = customModelSlug,
            savedCustomModels = savedCustomModels
        )
    }

    fun saveConfig(config: DevinConfig) {
        val cleanSaved = config.savedCustomModels
            .map { it.trim().replace("\n", "") }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(12)
        prefs.edit()
            .putString(KEY_API_KEY, config.apiKey.trim())
            .putString(KEY_ORG_ID, config.orgId.trim())
            .putString(KEY_BASE_URL, config.normalizedBaseUrl())
            .putString(KEY_API_VERSION, config.apiVersion.name)
            .putInt(KEY_POLL_SECONDS, config.pollIntervalSeconds)
            .putFloat(KEY_FONT_SCALE, config.fontScale.coerceIn(0.85f, 1.25f))
            .putString(KEY_DEFAULT_MODEL, config.defaultModel.name)
            .putString(KEY_CUSTOM_MODEL_SLUG, config.customModelSlug.trim())
            .putString(KEY_SAVED_CUSTOM_MODELS, cleanSaved.joinToString("\n"))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "devin_watch_prefs"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_ORG_ID = "org_id"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_API_VERSION = "api_version"
        private const val KEY_POLL_SECONDS = "poll_seconds"
        private const val KEY_FONT_SCALE = "font_scale"
        private const val KEY_DEFAULT_MODEL = "default_model"
        private const val KEY_CUSTOM_MODEL_SLUG = "custom_model_slug"
        private const val KEY_SAVED_CUSTOM_MODELS = "saved_custom_models"
    }
}

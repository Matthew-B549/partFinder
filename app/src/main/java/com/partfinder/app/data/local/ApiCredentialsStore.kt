package com.partfinder.app.data.local

import android.content.Context
import com.partfinder.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class DataSourceMode(val displayName: String) {
    DIRECT_API("Direct API (On-Device)"),
    MOCK("Mock Catalog"),
    PROXY("Backend Proxy"),
}

data class ApiSettings(
    val mode: DataSourceMode = DataSourceMode.DIRECT_API,
    val digiKeyClientId: String = "",
    val digiKeyClientSecret: String = "",
    val digiKeyUseSandbox: Boolean = false,
    val mouserApiKey: String = "",
    val proxyBaseUrl: String = BuildConfig.PROXY_BASE_URL,
) {
    val hasDigiKey: Boolean
        get() = digiKeyClientId.isNotBlank() && digiKeyClientSecret.isNotBlank()

    val hasMouser: Boolean
        get() = mouserApiKey.isNotBlank()

    val hasAnyDirectKey: Boolean
        get() = hasDigiKey || hasMouser
}

/**
 * Stores user-entered DigiKey & Mouser credentials locally on the device
 * (private app SharedPreferences). Keys are never hardcoded into the APK.
 */
class ApiCredentialsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<ApiSettings> = _settings.asStateFlow()

    fun save(updated: ApiSettings) {
        val cleaned = updated.copy(
            digiKeyClientId = updated.digiKeyClientId.trim(),
            digiKeyClientSecret = updated.digiKeyClientSecret.trim(),
            mouserApiKey = updated.mouserApiKey.trim(),
            proxyBaseUrl = updated.proxyBaseUrl.trim().ifBlank { BuildConfig.PROXY_BASE_URL },
        )
        prefs.edit()
            .putString(KEY_MODE, cleaned.mode.name)
            .putString(KEY_DK_CLIENT_ID, cleaned.digiKeyClientId)
            .putString(KEY_DK_CLIENT_SECRET, cleaned.digiKeyClientSecret)
            .putBoolean(KEY_DK_SANDBOX, cleaned.digiKeyUseSandbox)
            .putString(KEY_MOUSER_KEY, cleaned.mouserApiKey)
            .putString(KEY_PROXY_URL, cleaned.proxyBaseUrl)
            .apply()
        _settings.value = cleaned
    }

    private fun load(): ApiSettings {
        val modeName = prefs.getString(KEY_MODE, DataSourceMode.DIRECT_API.name)
        val mode = runCatching { DataSourceMode.valueOf(modeName ?: "") }
            .getOrDefault(DataSourceMode.DIRECT_API)
        return ApiSettings(
            mode = mode,
            digiKeyClientId = prefs.getString(KEY_DK_CLIENT_ID, "").orEmpty(),
            digiKeyClientSecret = prefs.getString(KEY_DK_CLIENT_SECRET, "").orEmpty(),
            digiKeyUseSandbox = prefs.getBoolean(KEY_DK_SANDBOX, false),
            mouserApiKey = prefs.getString(KEY_MOUSER_KEY, "").orEmpty(),
            proxyBaseUrl = prefs.getString(KEY_PROXY_URL, BuildConfig.PROXY_BASE_URL)
                .orEmpty()
                .ifBlank { BuildConfig.PROXY_BASE_URL },
        )
    }

    companion object {
        private const val PREFS_NAME = "partfinder_api_credentials"
        private const val KEY_MODE = "mode"
        private const val KEY_DK_CLIENT_ID = "dk_client_id"
        private const val KEY_DK_CLIENT_SECRET = "dk_client_secret"
        private const val KEY_DK_SANDBOX = "dk_sandbox"
        private const val KEY_MOUSER_KEY = "mouser_api_key"
        private const val KEY_PROXY_URL = "proxy_base_url"
    }
}

package com.example.data

import android.content.Context

class ApiKeyStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    fun getApiKey(): String = prefs.getString(KEY_LSE_API_KEY, "")?.trim().orEmpty()

    fun hasApiKey(): Boolean = getApiKey().isNotBlank()

    fun saveApiKey(key: String) {
        prefs.edit().putString(KEY_LSE_API_KEY, key.trim()).apply()
    }

    fun clearApiKey() {
        prefs.edit().remove(KEY_LSE_API_KEY).apply()
    }

    companion object {
        private const val PREFS_NAME = "chartpulse_lse_prefs"
        private const val KEY_LSE_API_KEY = "lse_api_key"
    }
}

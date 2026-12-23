package com.bhavyam.assistant.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * OS Keystore-backed secret storage. Secrets are never logged, backed up, or exported.
 */
class SecretStore(context: Context) {

    private val prefs: SharedPreferences? = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "bhavyam_secrets",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }.getOrNull()

    fun isAvailable(): Boolean = prefs != null

    fun putSecret(key: String, value: String) {
        val p = prefs ?: return
        if (value.isBlank()) {
            p.edit().remove(key).apply()
        } else {
            p.edit().putString(key, value.trim()).apply()
        }
    }

    fun getSecret(key: String): String = prefs?.getString(key, "") ?: ""

    fun hasSecret(key: String): Boolean = getSecret(key).isNotBlank()

    fun clearAll() {
        prefs?.edit()?.clear()?.apply()
    }

    companion object {
        const val KEY_GEMINI_API = "gemini_api_key"
        const val KEY_OPENAI_API = "openai_api_key"
        const val KEY_CLAUDE_API = "claude_api_key"
        const val KEY_DEEPSEEK_API = "deepseek_api_key"
        const val KEY_GMAIL_TOKEN = "gmail_oauth_token"
        const val KEY_CALENDAR_TOKEN = "calendar_oauth_token"
        const val KEY_DRIVE_TOKEN = "drive_oauth_token"
        const val KEY_SHEETS_TOKEN = "sheets_oauth_token"
        const val KEY_YOUTUBE_TOKEN = "youtube_oauth_token"
        const val KEY_VIDIQ_KEY = "vidiq_api_key"
        const val KEY_GITHUB_TOKEN = "github_pat"
        const val KEY_CLOUD_TOKEN = "cloud_sync_token"
    }
}

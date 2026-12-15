package com.sugarcheck.app.data.local.prefs

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys

class SecureAiPreferences(context: Context) {
    private val prefs: SharedPreferences = createEncryptedPrefs(context)

    fun getApiKey(): String? =
        prefs.getString(KEY_GEMINI_API_KEY, null)?.trim()?.takeIf { it.isNotEmpty() }

    fun saveApiKey(apiKey: String) {
        prefs.edit().putString(KEY_GEMINI_API_KEY, apiKey.trim()).apply()
    }

    fun clearApiKey() {
        prefs.edit().remove(KEY_GEMINI_API_KEY).apply()
    }

    fun getModel(): String {
        val saved = prefs.getString(KEY_GEMINI_MODEL, DEFAULT_MODEL)?.trim()?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_MODEL
        return if (saved == "gemini-2.5-flash" || saved == "gemini-3.1-flash-lite") {
            DEFAULT_MODEL
        } else {
            saved
        }
    }

    fun saveModel(model: String) {
        val cleaned = model.trim().removePrefix("models/")
        if (cleaned.isNotEmpty()) {
            prefs.edit().putString(KEY_GEMINI_MODEL, cleaned).apply()
        }
    }

    private fun createEncryptedPrefs(context: Context): SharedPreferences {
        return runCatching {
            val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
            EncryptedSharedPreferences.create(
                PREFS_FILE,
                masterKeyAlias,
                context,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }.getOrElse {
            context.getSharedPreferences(FALLBACK_PREFS_FILE, Context.MODE_PRIVATE)
        }
    }

    companion object {
        private const val PREFS_FILE = "sugar_check_ai_secure_prefs"
        private const val FALLBACK_PREFS_FILE = "sugar_check_ai_fallback_prefs"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        const val DEFAULT_MODEL = "gemini-3.5-flash-lite"
        val SUGGESTED_FLASH_MODELS = listOf(
            "gemini-3.5-flash-lite",
            "gemini-3-flash-preview",
            "gemini-2.5-flash-lite"
        )
    }
}

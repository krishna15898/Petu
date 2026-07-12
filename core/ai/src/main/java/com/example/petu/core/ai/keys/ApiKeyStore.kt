package com.example.petu.core.ai.keys

import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.security.KeyVault
import javax.inject.Inject
import javax.inject.Singleton

private const val NAMESPACE = "ai_provider_keys"
private const val KEY_OPENAI_COMPAT_BASE_URL = "openai_compat_base_url"

@Singleton
class ApiKeyStore @Inject constructor(
    private val keyVault: KeyVault,
) {
    private val prefs get() = keyVault.forNamespace(NAMESPACE)

    fun getKey(provider: ProviderId): String? = prefs.getString(provider.name, null)?.takeIf { it.isNotBlank() }

    fun setKey(provider: ProviderId, key: String) {
        prefs.edit().putString(provider.name, key).apply()
    }

    fun getOpenAiCompatBaseUrl(): String? = prefs.getString(KEY_OPENAI_COMPAT_BASE_URL, null)?.takeIf { it.isNotBlank() }

    fun setOpenAiCompatBaseUrl(baseUrl: String) {
        prefs.edit().putString(KEY_OPENAI_COMPAT_BASE_URL, baseUrl).apply()
    }

    /** Seeds an empty vault entry from a debug-build BuildConfig fallback, without overwriting a user-set key. */
    fun seedIfEmpty(provider: ProviderId, debugSeed: String) {
        if (debugSeed.isBlank()) return
        if (prefs.getString(provider.name, null).isNullOrBlank()) {
            setKey(provider, debugSeed)
        }
    }
}

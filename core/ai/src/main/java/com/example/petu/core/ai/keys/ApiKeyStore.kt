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

    /** Keys are baked into the build (see local.properties.example / android-ci.yml) rather
     * than entered by the user, so on every app start the vault is refreshed to match the
     * current build's key - unlike a user-set value, there's no reason to preserve a stale
     * one across an app update that ships a rotated key. */
    fun seedFromBuild(provider: ProviderId, buildKey: String) {
        if (buildKey.isNotBlank()) setKey(provider, buildKey)
    }

    fun getOpenAiCompatBaseUrl(): String? = prefs.getString(KEY_OPENAI_COMPAT_BASE_URL, null)?.takeIf { it.isNotBlank() }

    fun setOpenAiCompatBaseUrl(baseUrl: String) {
        prefs.edit().putString(KEY_OPENAI_COMPAT_BASE_URL, baseUrl).apply()
    }
}

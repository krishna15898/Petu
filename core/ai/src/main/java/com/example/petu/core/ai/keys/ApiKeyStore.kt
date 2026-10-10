package com.example.petu.core.ai.keys

import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.common.PetuDiagnostics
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

    /**
     * User-entered overrides win immediately; otherwise use the current build seed.
     * The legacy provider-name slot is kept as a fallback for installs upgraded from
     * the pre-audit key layout.
     */
    fun getKey(provider: ProviderId): String? {
        if (hasUserOverride(provider)) {
            return prefs.getString(provider.name, null)?.takeIf { it.isNotBlank() }
        }
        return prefs.getString(buildKeySlot(provider), null)?.takeIf { it.isNotBlank() }
            ?: prefs.getString(provider.name, null)?.takeIf { it.isNotBlank() }
    }

    fun setKey(provider: ProviderId, key: String) {
        require(key.isNotBlank())
        prefs.edit()
            .putString(provider.name, key)
            .putBoolean(overrideFlag(provider), true)
            .apply()
    }

    fun clearUserOverride(provider: ProviderId) {
        prefs.edit()
            .remove(provider.name)
            .remove(overrideFlag(provider))
            .apply()
    }

    fun hasUserOverride(provider: ProviderId): Boolean =
        prefs.getBoolean(overrideFlag(provider), false)

    /**
     * Owner-produced builds still seed Gemini/OpenAI/Claude credentials by explicit owner
     * decision. Store the seed separately from a user override so removing an override
     * falls back immediately instead of requiring an app restart.
     */
    fun seedFromBuild(provider: ProviderId, buildKey: String) {
        try {
            val edit = prefs.edit()
            if (buildKey.isBlank()) edit.remove(buildKeySlot(provider))
            else edit.putString(buildKeySlot(provider), buildKey)
            edit.apply()
        } catch (e: Exception) {
            PetuDiagnostics.failure("ai.key_store", "seed_failed", e)
        }
    }

    fun getOpenAiCompatBaseUrl(): String? =
        prefs.getString(KEY_OPENAI_COMPAT_BASE_URL, null)?.takeIf { it.isNotBlank() }

    fun setOpenAiCompatBaseUrl(baseUrl: String) {
        require(baseUrl.isNotBlank())
        prefs.edit().putString(KEY_OPENAI_COMPAT_BASE_URL, baseUrl).apply()
    }

    fun clearOpenAiCompatBaseUrl() {
        prefs.edit().remove(KEY_OPENAI_COMPAT_BASE_URL).apply()
    }

    private fun overrideFlag(provider: ProviderId) = "${provider.name}_user_override"
    private fun buildKeySlot(provider: ProviderId) = "${provider.name}_build_seed"
}

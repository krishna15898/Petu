package com.example.petu.core.ai.keys

import android.util.Log
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.security.KeyVault
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "ApiKeyStore"
private const val NAMESPACE = "ai_provider_keys"
private const val KEY_OPENAI_COMPAT_BASE_URL = "openai_compat_base_url"

@Singleton
class ApiKeyStore @Inject constructor(
    private val keyVault: KeyVault,
) {
    private val prefs get() = keyVault.forNamespace(NAMESPACE)

    fun getKey(provider: ProviderId): String? = prefs.getString(provider.name, null)?.takeIf { it.isNotBlank() }

    /** Entered by the user in Settings > AI Provider Keys. Always takes precedence over a
     * build-baked key and is never overwritten by [seedFromBuild]. */
    fun setKey(provider: ProviderId, key: String) {
        prefs.edit()
            .putString(provider.name, key)
            .putBoolean(overrideFlag(provider), true)
            .apply()
    }

    fun hasUserOverride(provider: ProviderId): Boolean = prefs.getBoolean(overrideFlag(provider), false)

    /** Keys are baked into the build (see local.properties.example / android-ci.yml) rather
     * than entered by the user, so on every app start the vault is refreshed to match the
     * current build's key - unlike a user-set value, there's no reason to preserve a stale
     * one across an app update that ships a rotated key. Skipped entirely if the user has set
     * their own key in Settings, which always wins over the build-provided one. Runs during
     * app startup, so a device-specific failure reaching the encrypted store (e.g. a Keystore
     * issue) is swallowed here rather than crashing the whole app - AI features just stay
     * unavailable. */
    fun seedFromBuild(provider: ProviderId, buildKey: String) {
        if (buildKey.isBlank()) return
        try {
            if (hasUserOverride(provider)) return
            prefs.edit().putString(provider.name, buildKey).apply()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to seed $provider key into the encrypted key store", e)
        }
    }

    private fun overrideFlag(provider: ProviderId) = "${provider.name}_user_override"

    fun getOpenAiCompatBaseUrl(): String? = prefs.getString(KEY_OPENAI_COMPAT_BASE_URL, null)?.takeIf { it.isNotBlank() }

    fun setOpenAiCompatBaseUrl(baseUrl: String) {
        prefs.edit().putString(KEY_OPENAI_COMPAT_BASE_URL, baseUrl).apply()
    }
}

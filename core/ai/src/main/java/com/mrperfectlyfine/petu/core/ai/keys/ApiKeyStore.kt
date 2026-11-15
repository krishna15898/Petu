package com.mrperfectlyfine.petu.core.ai.keys

import com.mrperfectlyfine.petu.core.ai.provider.ProviderId
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import com.mrperfectlyfine.petu.core.security.KeyVault
import javax.inject.Inject
import javax.inject.Singleton

private const val NAMESPACE = "ai_provider_keys"
private const val KEY_OPENAI_COMPAT_BASE_URL = "openai_compat_base_url"

@Singleton
class ApiKeyStore @Inject constructor(
    private val keyVault: KeyVault,
) {
    private val prefs get() = keyVault.forNamespace(NAMESPACE)

    init {
        // Older owner builds persisted personal defaults. Remove them on upgrade,
        // including unmarked legacy values whose origin cannot be established.
        // Reads below reject these slots even if cleanup cannot be persisted.
        try {
            val edit = prefs.edit()
            ProviderId.entries.forEach { provider ->
                edit.remove(buildKeySlot(provider))
                if (!hasUserOverride(provider)) edit.remove(provider.name)
            }
            edit.apply()
        } catch (e: Exception) {
            PetuDiagnostics.failure("ai.key_store", "legacy_cleanup_failed", e)
        }
    }

    /** Only an explicitly user-entered key may authorize a provider request. */
    fun getKey(provider: ProviderId): String? =
        if (hasUserOverride(provider)) prefs.getString(provider.name, null)?.takeIf { it.isNotBlank() } else null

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

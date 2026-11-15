package com.mrperfectlyfine.petu.core.ai.keys

import com.mrperfectlyfine.petu.core.ai.provider.ProviderId
import com.mrperfectlyfine.petu.core.security.KeyVault
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class ApiKeyStoreTest {
    @Test fun upgradeRemovesBuildSeedsAndUnmarkedLegacyKeysButPreservesDeviceKeys() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("synthetic-keys", 0)
        prefs.edit().clear()
            .putString("OPENAI_build_seed", "synthetic-old-build")
            .putString("GEMINI", "synthetic-legacy-build")
            .putString("ANTHROPIC_build_seed", "synthetic-build")
            .putString("ANTHROPIC", "synthetic-device-key")
            .putBoolean("ANTHROPIC_user_override", true)
            .putString("openai_compat_base_url", "https://example.test/v1")
            .commit()
        val vault = mock<KeyVault>()
        whenever(vault.forNamespace("ai_provider_keys")).thenReturn(prefs)
        val store = ApiKeyStore(vault)
        assertNull(store.getKey(ProviderId.OPENAI))
        assertNull(store.getKey(ProviderId.GEMINI))
        assertEquals("synthetic-device-key", store.getKey(ProviderId.ANTHROPIC))
        assertEquals("https://example.test/v1", store.getOpenAiCompatBaseUrl())
        assertFalse(prefs.contains("OPENAI_build_seed"))
        assertFalse(prefs.contains("ANTHROPIC_build_seed"))
        assertFalse(prefs.contains("GEMINI"))
        store.clearUserOverride(ProviderId.ANTHROPIC)
        assertNull(store.getKey(ProviderId.ANTHROPIC))
        store.setKey(ProviderId.OPENAI, "synthetic-user-openai")
        assertEquals("synthetic-user-openai", ApiKeyStore(vault).getKey(ProviderId.OPENAI))
        store.clearUserOverride(ProviderId.OPENAI)
        assertNull(ApiKeyStore(vault).getKey(ProviderId.OPENAI))
    }

    @Test fun buildSeedWrittenAfterInitializationStillCannotAuthorizeRequests() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("synthetic-late-seed", 0)
        prefs.edit().clear().commit()
        val vault = mock<KeyVault>()
        whenever(vault.forNamespace("ai_provider_keys")).thenReturn(prefs)
        val store = ApiKeyStore(vault)
        prefs.edit().putString("OPENAI_build_seed", "synthetic-seed")
            .putString("OPENAI", "synthetic-unmarked").commit()
        assertNull(store.getKey(ProviderId.OPENAI))
        assertFalse(store.hasUserOverride(ProviderId.OPENAI))
    }
}

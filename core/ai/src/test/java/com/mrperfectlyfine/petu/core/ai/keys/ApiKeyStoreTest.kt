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

    @Test fun compatibleEndpointRequiresAnHttpsBaseUrlOnSaveAndRead() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("synthetic-compatible-url", 0)
        val vault = mock<KeyVault>()
        whenever(vault.forNamespace("ai_provider_keys")).thenReturn(prefs)
        val store = ApiKeyStore(vault)
        val validUrl = "https://model.example.test:8443/v1/café/a%2Fb/"
        assertTrue(store.setOpenAiCompatBaseUrl(" HTTPS://model.example.test:8443/v1/café/a%2Fb/ "))

        val invalid = listOf(
            "http://model.example.test/v1",
            "/v1",
            "https:/v1",
            "https://user@model.example.test/v1",
            "https://model.example.test/v1?option=value",
            "https://model.example.test/v1#fragment",
            "https://model.example.test:65536/v1",
        )
        invalid.forEach { url -> assertFalse(store.setOpenAiCompatBaseUrl(url)) }
        assertEquals(validUrl, store.getOpenAiCompatBaseUrl())

        for (url in invalid) {
            prefs.edit().putString("openai_compat_base_url", url).apply()
            assertNull(store.getOpenAiCompatBaseUrl())
        }
    }
}

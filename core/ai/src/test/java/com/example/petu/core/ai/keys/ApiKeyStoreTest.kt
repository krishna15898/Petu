package com.example.petu.core.ai.keys

import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.security.KeyVault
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
    @Test fun newBuildSeedRotatesWithoutOverwritingAnExplicitDeviceKey() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("synthetic-keys", 0)
        val vault = mock<KeyVault>()
        whenever(vault.forNamespace("ai_provider_keys")).thenReturn(prefs)
        val store = ApiKeyStore(vault)
        store.seedFromBuild(ProviderId.OPENAI, "synthetic-old-build")
        assertEquals("synthetic-old-build", store.getKey(ProviderId.OPENAI))
        store.seedFromBuild(ProviderId.OPENAI, "synthetic-new-build")
        assertEquals("synthetic-new-build", store.getKey(ProviderId.OPENAI))
        assertFalse(store.hasUserOverride(ProviderId.OPENAI))
        store.setKey(ProviderId.OPENAI, "synthetic-device-key")
        store.seedFromBuild(ProviderId.OPENAI, "synthetic-later-build")
        assertEquals("synthetic-device-key", store.getKey(ProviderId.OPENAI))
        store.clearUserOverride(ProviderId.OPENAI)
        assertEquals("synthetic-later-build", store.getKey(ProviderId.OPENAI))
    }
}

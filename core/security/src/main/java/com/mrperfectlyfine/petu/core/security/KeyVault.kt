package com.mrperfectlyfine.petu.core.security

import android.content.Context
import android.content.SharedPreferences
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton


@Singleton
class KeyVault @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val vaults = ConcurrentHashMap<String, SharedPreferences>()

    /** Memoized per [name] - one encrypted-prefs file per namespace. */
    fun forNamespace(name: String): SharedPreferences = vaults.getOrPut(name) { open(name) }

    /** Renewable OAuth credentials must survive temporary Keystore failures.
     * Fail closed, preserving encrypted bytes rather than resetting the session. */
    fun forSensitiveNamespace(name: String): SharedPreferences =
        vaults.getOrPut(name) { createEncryptedPrefs(name) }

    /** A keyset that fails to *decrypt* (as opposed to simply being absent, which Tink
     * handles on its own by generating a new one) means the stored bytes don't match the
     * current Keystore key - e.g. Auto Backup restored this encrypted-prefs file on
     * reinstall, but the hardware-bound Keystore key that originally encrypted it can't be
     * restored along with it. Rather than crash app startup over it, wipe that one
     * corrupted file and start fresh: everything stored here (renewable user-entered API
     * keys) can be supplied again. Sensitive account namespaces use the fail-closed
     * accessor above so an encryption outage never discards their saved binding. */
    private fun open(name: String): SharedPreferences =
        try {
            createEncryptedPrefs(name)
        } catch (e: Exception) {
            PetuDiagnostics.failure("security.keyvault", "encrypted_prefs_reset", e)
            context.deleteSharedPreferences(name)
            createEncryptedPrefs(name)
        }

    private fun createEncryptedPrefs(name: String): SharedPreferences {
        val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
        return EncryptedSharedPreferences.create(
            name,
            masterKeyAlias,
            context,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }
}

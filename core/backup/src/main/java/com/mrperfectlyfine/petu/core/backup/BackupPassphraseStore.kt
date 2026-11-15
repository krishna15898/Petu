package com.mrperfectlyfine.petu.core.backup

import com.mrperfectlyfine.petu.core.security.KeyVault
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Singleton
class BackupPassphraseStore @Inject constructor(
    keyVault: KeyVault,
) {
    private val prefs = keyVault.forNamespace("backup_recovery")
    private val _hasPassphrase = MutableStateFlow(!prefs.getString(KEY, null).isNullOrEmpty())
    val hasPassphrase: StateFlow<Boolean> = _hasPassphrase.asStateFlow()

    fun getPassphrase(): String? = prefs.getString(KEY, null)

    fun setPassphrase(value: String) {
        BackupCrypto.validatePassphrase(value)
        check(prefs.edit().putString(KEY, value).commit()) { "Could not store backup password." }
        _hasPassphrase.value = true
    }

    private companion object {
        const val KEY = "backup_passphrase"
    }
}

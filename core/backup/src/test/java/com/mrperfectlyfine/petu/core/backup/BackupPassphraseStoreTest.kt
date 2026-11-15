package com.mrperfectlyfine.petu.core.backup

import android.content.SharedPreferences
import com.mrperfectlyfine.petu.core.security.KeyVault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class BackupPassphraseStoreTest {
    @Test
    fun `space password stays available after recreating its store`() {
        val prefs = mock<SharedPreferences>()
        val editor = mock<SharedPreferences.Editor>()
        val vault = mock<KeyVault>()
        whenever(vault.forNamespace("backup_recovery")).thenReturn(prefs)
        whenever(prefs.edit()).thenReturn(editor)
        whenever(editor.putString("backup_passphrase", " ")).thenReturn(editor)
        whenever(editor.commit()).thenReturn(true)

        val original = BackupPassphraseStore(vault)
        original.setPassphrase(" ")
        verify(editor).commit()
        assertTrue(original.hasPassphrase.value)

        whenever(prefs.getString("backup_passphrase", null)).thenReturn(" ")
        val reopened = BackupPassphraseStore(vault)
        assertTrue(reopened.hasPassphrase.value)
        assertEquals(" ", reopened.getPassphrase())
    }
}

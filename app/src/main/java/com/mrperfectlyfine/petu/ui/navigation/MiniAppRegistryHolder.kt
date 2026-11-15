package com.mrperfectlyfine.petu.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.edit
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import com.mrperfectlyfine.petu.core.miniapp.MiniAppRegistry
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Thin Hilt entry point so the top-level NavHost composable can read the mini-app registry. */
@HiltViewModel
class MiniAppRegistryHolder @Inject constructor(
    val registry: MiniAppRegistry,
    factory: DataStoreFactory,
) : ViewModel() {
    // Navigation convenience, not portable user records or a backup trigger.
    private val navigation = factory.forFeature("shell_navigation")
    private val recentKey = stringPreferencesKey("recent_mini_app")
    val recentMiniAppId = navigation.data.map { it[recentKey] }
        .catch { if (it is java.io.IOException) emit(null) else throw it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun rememberMiniApp(id: String) {
        if (registry.byId(id)?.manifest?.visibleInShell != true) return
        viewModelScope.launch {
            try { navigation.edit { it[recentKey] = id } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: java.io.IOException) { /* Navigation remains available if its cache cannot be saved. */ }
        }
    }
}

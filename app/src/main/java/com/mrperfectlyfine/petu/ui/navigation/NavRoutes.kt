package com.mrperfectlyfine.petu.ui.navigation

import kotlinx.serialization.Serializable

@Serializable object HomeRoute
@Serializable object AppsRoute
@Serializable object SettingsRoute
@Serializable object ModelSelectionRoute
@Serializable object AiProviderKeysRoute
@Serializable object AiPromptsRoute
@Serializable object AboutUsRoute
@Serializable data class LegalInfoRoute(val document: com.mrperfectlyfine.petu.ui.settings.LegalDocument)
@Serializable object BackupRestoreRoute

@Serializable object WalkthroughRoute

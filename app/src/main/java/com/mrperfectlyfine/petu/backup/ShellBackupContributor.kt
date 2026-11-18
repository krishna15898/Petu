package com.mrperfectlyfine.petu.backup

import com.mrperfectlyfine.petu.core.ai.prompt.AiPromptOverride
import com.mrperfectlyfine.petu.core.ai.prompt.AiPromptStore

import com.mrperfectlyfine.petu.core.ai.settings.AiSettings
import com.mrperfectlyfine.petu.core.ai.settings.AiMiniApp
import com.mrperfectlyfine.petu.core.ai.settings.AiModelSelection
import com.mrperfectlyfine.petu.core.designsystem.theme.AccentColor
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.miniapp.BackupContributor
import com.mrperfectlyfine.petu.core.miniapp.BackupReadContext
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import com.mrperfectlyfine.petu.core.miniapp.LegacyV1BackupImporter
import com.mrperfectlyfine.petu.data.preferences.ThemeSettings
import com.mrperfectlyfine.petu.data.preferences.HomeLayout
import com.mrperfectlyfine.petu.data.preferences.HomeLayoutSettings
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
internal data class ShellBackupPayload(
    val accentColor: String,
    val defaultModelId: String,
    val profileName: String = "Petu user",
    val profilePhotoBase64: String? = null,
    val nearbySharingEnabled: Boolean = false,
    val useSameModelForAll: Boolean = true,
    val miniAppModelIds: Map<String, String> = emptyMap(),
    val homeLayout: HomeLayout = HomeLayout(),
    val aiPromptOverrides: List<AiPromptOverride> = emptyList(),
) {
    fun modelSelection(): AiModelSelection {
        require(defaultModelId.isNotBlank()) { "Missing AI model selection." }
        val apps = AiMiniApp.entries.associateBy { it.id }
        require(miniAppModelIds.keys.all { it in apps } && miniAppModelIds.values.all { it.isNotBlank() }) {
            "Invalid mini-app model selections."
        }
        return AiModelSelection(defaultModelId, useSameModelForAll,
            miniAppModelIds.mapKeys { checkNotNull(apps[it.key]) })
    }
}

/**
 * The shell's own domain in the backup envelope - accent colour + AI settings. Not tied
 * to any mini-app, so it's added directly (see BackupContributorRegistry), not
 * discovered through MiniAppRegistry.
 * The selected model ID is included; API keys, account credentials, device host
 * ID and account-model cache are excluded. Unknown or retired selections remain
 * the owner's choice until explicitly replaced; import never picks another provider.
 *
 * v2: `theme` (LIGHT/DARK/SYSTEM, from the now-removed dark theme) became `accentColor`
 * (AccentColor) when dark theme was dropped - a v1 payload's theme value doesn't map to
 * an accent colour, so it's ignored on import rather than decoded.
 */
@Singleton
class ShellBackupContributor @Inject constructor(
    private val themeSettings: ThemeSettings,
    private val aiSettings: AiSettings,
    private val profileStore: ProfileStore,
    private val homeLayout: HomeLayoutSettings,
    private val promptStore: AiPromptStore,
) : BackupContributor, LegacyV1BackupImporter {

    override val domain: String = "shell"
    override val version: Int = 6

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun export(ctx: BackupWriteContext): JsonElement {
        val profile = profileStore.snapshot()
        val selection = aiSettings.modelSelection.first()
        val payload = ShellBackupPayload(
            accentColor = themeSettings.accentColor.first().name,
            defaultModelId = selection.defaultModelId,
            useSameModelForAll = selection.useSameModelForAll,
            miniAppModelIds = selection.miniAppModelIds.mapKeys { it.key.id },
            profileName = profile.name,
            profilePhotoBase64 = profile.photoBase64,
            nearbySharingEnabled = profile.nearbyEnabled,
            homeLayout = homeLayout.layout.first(),
            aiPromptOverrides = promptStore.observe().first(),
        )
        return json.encodeToJsonElement(payload)
    }

    override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
        if (payloadVersion < 2) {
            // v1's payload only had `theme`/`defaultModelId` - `theme`'s LIGHT/DARK/SYSTEM
            // values don't correspond to an accent colour, so only restore the model id.
            val defaultModelId = (payload as? JsonObject)?.get("defaultModelId") as? JsonPrimitive
            defaultModelId?.contentOrNull?.let { aiSettings.restoreModelSelection(AiModelSelection(it)) }
            homeLayout.restore(HomeLayout())
            promptStore.restore(emptyList())
            return
        }
        val decoded = json.decodeFromJsonElement<ShellBackupPayload>(payload)
        decoded.homeLayout.validate()
        val selection = decoded.modelSelection() // Validate the entire mapping before writing anything.
        AiPromptOverride.validateSnapshot(decoded.aiPromptOverrides)
        runCatching { AccentColor.valueOf(decoded.accentColor) }.getOrNull()?.let { themeSettings.setAccentColor(it) }
        aiSettings.restoreModelSelection(selection)
        profileStore.saveProfile(decoded.profileName, decoded.profilePhotoBase64)
        profileStore.setNearbyEnabled(decoded.nearbySharingEnabled)
        homeLayout.restore(decoded.homeLayout)
        promptStore.restore(decoded.aiPromptOverrides)
    }

    /** v1's bare AppBackup JSON carried `userModelSelection` - the only shell-relevant field it had. */
    override suspend fun tryImportLegacyV1(root: JsonObject, ctx: BackupReadContext): Boolean {
        val userModelSelection = (root["userModelSelection"] as? JsonPrimitive)?.contentOrNull ?: return false
        aiSettings.restoreModelSelection(AiModelSelection(userModelSelection))
        homeLayout.restore(HomeLayout())
        promptStore.restore(emptyList())
        return true
    }
}

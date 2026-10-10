package com.example.petu.backup

import com.example.petu.core.ai.settings.AiSettings
import com.example.petu.core.designsystem.theme.AccentColor
import com.example.petu.core.datastore.profile.ProfileStore
import com.example.petu.core.miniapp.BackupContributor
import com.example.petu.core.miniapp.BackupReadContext
import com.example.petu.core.miniapp.BackupWriteContext
import com.example.petu.core.miniapp.LegacyV1BackupImporter
import com.example.petu.data.preferences.ThemeSettings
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
)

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
) : BackupContributor, LegacyV1BackupImporter {

    override val domain: String = "shell"
    override val version: Int = 3

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun export(ctx: BackupWriteContext): JsonElement {
        val profile = profileStore.snapshot()
        val payload = ShellBackupPayload(
            accentColor = themeSettings.accentColor.first().name,
            defaultModelId = aiSettings.defaultModelId.first(),
            profileName = profile.name,
            profilePhotoBase64 = profile.photoBase64,
            nearbySharingEnabled = profile.nearbyEnabled,
        )
        return json.encodeToJsonElement(payload)
    }

    override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
        if (payloadVersion < 2) {
            // v1's payload only had `theme`/`defaultModelId` - `theme`'s LIGHT/DARK/SYSTEM
            // values don't correspond to an accent colour, so only restore the model id.
            val defaultModelId = (payload as? JsonObject)?.get("defaultModelId") as? JsonPrimitive
            defaultModelId?.contentOrNull?.let { aiSettings.setDefaultModelId(it) }
            return
        }
        val decoded = json.decodeFromJsonElement<ShellBackupPayload>(payload)
        runCatching { AccentColor.valueOf(decoded.accentColor) }.getOrNull()?.let { themeSettings.setAccentColor(it) }
        aiSettings.setDefaultModelId(decoded.defaultModelId)
        profileStore.saveProfile(decoded.profileName, decoded.profilePhotoBase64)
        profileStore.setNearbyEnabled(decoded.nearbySharingEnabled)
    }

    /** v1's bare AppBackup JSON carried `userModelSelection` - the only shell-relevant field it had. */
    override suspend fun tryImportLegacyV1(root: JsonObject, ctx: BackupReadContext): Boolean {
        val userModelSelection = (root["userModelSelection"] as? JsonPrimitive)?.contentOrNull ?: return false
        aiSettings.setDefaultModelId(userModelSelection)
        return true
    }
}

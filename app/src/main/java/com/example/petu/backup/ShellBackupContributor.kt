package com.example.petu.backup

import com.example.petu.core.ai.settings.AiSettings
import com.example.petu.core.miniapp.BackupContributor
import com.example.petu.core.miniapp.BackupReadContext
import com.example.petu.core.miniapp.BackupWriteContext
import com.example.petu.core.miniapp.LegacyV1BackupImporter
import com.example.petu.data.preferences.Theme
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
    val theme: String,
    val defaultModelId: String,
    val financeOnlineLlmAllowed: Boolean,
)

/**
 * The shell's own domain in the backup envelope - theme + AI settings. Not tied to
 * any mini-app, so it's added directly (see BackupContributorRegistry), not
 * discovered through MiniAppRegistry.
 */
@Singleton
class ShellBackupContributor @Inject constructor(
    private val themeSettings: ThemeSettings,
    private val aiSettings: AiSettings,
) : BackupContributor, LegacyV1BackupImporter {

    override val domain: String = "shell"
    override val version: Int = 1

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun export(ctx: BackupWriteContext): JsonElement {
        val payload = ShellBackupPayload(
            theme = themeSettings.theme.first().name,
            defaultModelId = aiSettings.defaultModelId.first(),
            financeOnlineLlmAllowed = aiSettings.financeOnlineLlmAllowed.first(),
        )
        return json.encodeToJsonElement(payload)
    }

    override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
        val decoded = json.decodeFromJsonElement<ShellBackupPayload>(payload)
        themeSettings.setTheme(Theme.valueOf(decoded.theme))
        aiSettings.setDefaultModelId(decoded.defaultModelId)
        aiSettings.setFinanceOnlineLlmAllowed(decoded.financeOnlineLlmAllowed)
    }

    /** v1's bare AppBackup JSON carried `userModelSelection` - the only shell-relevant field it had. */
    override suspend fun tryImportLegacyV1(root: JsonObject, ctx: BackupReadContext): Boolean {
        val userModelSelection = (root["userModelSelection"] as? JsonPrimitive)?.contentOrNull ?: return false
        aiSettings.setDefaultModelId(userModelSelection)
        return true
    }
}

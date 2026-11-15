package com.mrperfectlyfine.petu.core.backup

import com.mrperfectlyfine.petu.core.miniapp.BackupContributor
import com.mrperfectlyfine.petu.core.miniapp.MiniAppRegistry
import javax.inject.Inject
import javax.inject.Singleton

/**
 * All [BackupContributor]s the engine should iterate: one per mini-app that has
 * one (via [MiniAppRegistry]), plus contributors that aren't tied to any mini-app
 * (the shell's own theme/AI-settings contributor - bound into [extraContributors]
 * from `:app` via a Hilt multibinding, since `:core:backup` can't depend on `:app`
 * to reference its concrete type directly).
 */
@Singleton
class BackupContributorRegistry @Inject constructor(
    private val miniAppRegistry: MiniAppRegistry,
    private val extraContributors: Set<@JvmSuppressWildcards BackupContributor>,
) {
    val all: List<BackupContributor>
        get() = miniAppRegistry.apps.mapNotNull { it.backupContributor } + extraContributors
}

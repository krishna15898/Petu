package com.mrperfectlyfine.petu.core.miniapp

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MiniAppRegistry @Inject constructor(
    apps: Set<@JvmSuppressWildcards MiniApp>,
) {
    val apps: List<MiniApp> = apps.sortedBy { it.manifest.order }

    init {
        val dupes = apps.groupBy { it.manifest.id }.filterValues { it.size > 1 }.keys
        require(dupes.isEmpty()) { "Duplicate mini-app ids: $dupes" }

        val blankIds = apps.filter { it.manifest.id.isBlank() }
        require(blankIds.isEmpty()) { "Mini-app(s) with a blank manifest.id: $blankIds" }

        val blankNames = apps.filter { it.manifest.displayName.isBlank() }.map { it.manifest.id }
        require(blankNames.isEmpty()) { "Mini-app(s) with a blank manifest.displayName: $blankNames" }
    }

    fun byId(id: String): MiniApp? = apps.firstOrNull { it.manifest.id == id }
}

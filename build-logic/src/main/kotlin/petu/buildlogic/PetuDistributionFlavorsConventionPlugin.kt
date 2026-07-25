package petu.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * Opt-in "distribution" flavor dimension (`play` / `petuFull`) for the two modules that
 * need it - `:app` and `:feature:finance`. `SmsInboxSource`/`READ_SMS` is `petuFull`-only
 * (Google Play bans `READ_SMS` for expense-tracking apps - see
 * docs/super-app/adr/ADR-005-transaction-ingestion.md); `:app` needs the same dimension
 * declared so its own `play`/`petuFull` variants resolve the matching flavor of
 * `:feature:finance` rather than an ambiguous one. Deliberately not folded into
 * `petu.android.application`/`petu.android.library` - every other module stays
 * single-variant.
 *
 * Mirrors `PetuComposeConventionPlugin`'s `findByType(X::class.java)?.let { }` dance for
 * both extension types, for the same reason: the shared `CommonExtension` surface used
 * by `AndroidCommon.kt` is star-projected and can't take block-configure lambdas, so this
 * plugin configures whichever *concrete* extension (`ApplicationExtension` for `:app`,
 * `LibraryExtension` for a feature module) is actually present - using only property-chain
 * assignment (`create(name).dimension = ...`), no block lambdas, for the same reason.
 * Must be applied *after* `petu.android.application`/`petu.android.feature` in a module's
 * `plugins { }` block - Gradle applies plugins in declared order, and the AGP extension
 * needs to already exist for `findByType` to find it.
 */
class PetuDistributionFlavorsConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        target.extensions.findByType(ApplicationExtension::class.java)?.let { extension ->
            extension.flavorDimensions += DIMENSION
            extension.productFlavors.create(PLAY).dimension = DIMENSION
            extension.productFlavors.create(PETU_FULL).dimension = DIMENSION
        }
        target.extensions.findByType(LibraryExtension::class.java)?.let { extension ->
            extension.flavorDimensions += DIMENSION
            extension.productFlavors.create(PLAY).dimension = DIMENSION
            extension.productFlavors.create(PETU_FULL).dimension = DIMENSION
        }
    }

    companion object {
        const val DIMENSION = "distribution"
        const val PLAY = "play"
        const val PETU_FULL = "petuFull"
    }
}

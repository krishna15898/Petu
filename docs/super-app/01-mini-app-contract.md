# The Mini-App Contract

`:core:miniapp` is the feature/shell boundary. A mini-app implements one interface,
binds it into Hilt's `Set<MiniApp>`, and owns every route and feature-specific
service behind that contract. The shell may aggregate mini-apps, but it must not
import a concrete feature route, repository, ViewModel, or lifecycle service.

## Current contract

```kotlin
interface MiniApp {
    val manifest: MiniAppManifest

    fun NavGraphBuilder.registerNavGraph(navController: NavHostController)

    val dashboardCard: (@Composable (size: DashboardWidgetSize, modifier: Modifier) -> Unit)?
        get() = null

    val appPrompt: MiniAppPrompt?
        get() = null

    val settingsEntries: List<SettingsEntry>
        get() = emptyList()

    val backupContributor: BackupContributor?
        get() = null

    val workers: List<WorkerRegistration>
        get() = emptyList()

    val notificationChannels: List<ChannelSpec>
        get() = emptyList()

    fun onAppForegroundChanged(isForeground: Boolean) = Unit
}

data class MiniAppManifest(
    val id: String,
    val displayName: String,
    val icon: ImageVector,
    val accentColor: Color? = null,
    val entryRoute: Any,
    val order: Int,
    val visibleInShell: Boolean = true,
    val defaultWidgetSize: DashboardWidgetSize = DashboardWidgetSize.COMPACT,
)
```

The shell renders Home and mini-app Settings entries from
`MiniAppRegistry.apps.filter { it.manifest.visibleInShell }`. Nutrition, Spends and
Period are the registered features. Retired features are removed from registration,
routes and backup contributors; the backup engine ignores unregistered domains in
older archives so retained data can still be restored.

`onAppForegroundChanged` is the narrow feature-lifecycle seam. `MainActivity`
broadcasts Activity foreground state to registered mini-apps and the common
`NearbySharingRuntime`. Nearby discovery, People UI and foreground sharing belong
to `:core:sharing`; Spends and Period register domain adapters instead of owning
separate discovery sessions.

## Registration

Every feature binds one implementation with Hilt:

```kotlin
@Module
@InstallIn(SingletonComponent::class)
interface FinanceMiniAppModule {
    @Binds
    @IntoSet
    fun bindMiniApp(impl: FinanceMiniApp): MiniApp
}
```

`MiniAppRegistry` sorts by `manifest.order`, rejects duplicate ids and provides
`byId` for compatibility/deep-link needs. Normal shell composition should iterate
the registry instead of looking up ids by name.

Adding a genuinely new feature module still needs Gradle registration in
`settings.gradle.kts` and `:app`'s aggregation dependency. It should not require a
new Home callback, shell route import, dashboard parameter, Settings parameter, or
Activity service injection.

## Navigation and presentation

Each feature contributes its own type-safe Navigation Compose destinations inside
`registerNavGraph`. The shell only navigates to `manifest.entryRoute`.

A feature supplies `dashboardCard` and owns the data and content shown at each
size. The shell passes a size and the modifier for opening the feature or editing
the widget. It persists widget sizes, order and visibility independently of shortcut
order. The manifest sets the initial widget size and order.

`appPrompt` lets a feature display its own prompt over any destination. The shell
passes notification activation when the deep link matches the feature ID and its
registered prompt path. The feature handles the prompt and its actions.

Feature-specific Settings groups use `settingsEntries`. A `SettingsEntry` can
supply feature-owned composable `content` that receives a generic route-navigation
callback. The shell renders that content under the entry's group heading, exposing
individual settings directly rather than an extra "Open … settings" hop. Feature
ViewModels, permissions, connection actions and routes stay owned by their feature;
the shell never imports them. Entries without content retain their route-row fallback.
The same content is reused on each mini-app's standalone settings page, reached by
its own gear shortcut. Spends puts capture and data settings in one card.
Global profile/theme/AI/backup screens remain shell/core owned. People & sharing
appears once in main Settings as a common destination; Spends' standalone settings
page retains a shortcut to it. The legacy Finance People route/deep link forwards
to that same common screen.

## Backup and background work

The backup contract types live here rather than in `:core:backup` so
`:core:miniapp` does not depend on the concrete backup engine. The engine discovers
`backupContributor` values through the registry. Mini-apps inject their concrete
contributor through `Provider` and resolve it in the property's getter. Building
the manifest, navigation and worker metadata therefore does not construct a
backup-only repository/serialization graph. The backup registry resolves the
contributor list when an export, import or explicit recovery starts. Runtime
hooks and nearby adapters keep their independent lifecycle; deferring a backup
contributor must not defer consent or trusted-key observation.

`workers` and `notificationChannels` are initialized generically by
`MiniAppInitializer`. Runtime permission UX is **not** represented by a speculative
`requiredPermissions` field anymore: Nutrition/Spends/Period already own the screens
and Android settings redirects where permission/access context is meaningful.
Reintroduce a shared permission contract only if multiple real feature flows can use
the same semantics.

## Isolation guarantees

The root `verifyModuleBoundaries` Gradle task runs in CI and enforces:

- `:core:*` must not depend on `:feature:*`;
- one `:feature:*` must not depend on another `:feature:*`;
- `:core:miniapp` remains contract-only.

Inside a single feature, package names such as `domain` and `data` are
organizational rather than separate Gradle-layer contracts. Do not add mapper layers
only to satisfy directory names; create a new module/core contract when isolation has
a real product or build-system benefit.

## Contract tests

`:core:miniapp` tests validate registry invariants (unique lowercase ids, worker
and channel names, backup-domain ownership). CI's module-boundary task complements
those runtime/contract checks with build-graph enforcement.

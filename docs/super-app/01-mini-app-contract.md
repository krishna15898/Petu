# The Mini-App Contract

The extensibility core of the super app. A *mini-app* is a feature module that
implements one interface and registers itself via a Hilt multibinding. The shell
discovers mini-apps at runtime from the injected set — it has no compile-time
knowledge of which apps exist.

Lives in `:core:miniapp`. Interfaces only; no feature code.

> **Deviation from the original draft (P5):** `BackupContributor` / `BackupWriteContext`
> / `BackupReadContext` / `LegacyV1BackupImporter` live here in `:core:miniapp`, not in
> `:core:backup` as first written below. Reason: `MiniApp.backupContributor` needs the
> `BackupContributor` type, and `:core:miniapp` is restricted to depending only on
> `:core:common`/`:core:designsystem`/nav-compose (rule 4, `00-overview.md`) — it can
> never depend on another `:core:*` module, including `:core:backup`. Putting the
> contract types here (alongside `WorkerRegistration`/`PermissionSpec`, which were
> already here) keeps that rule intact; `:core:backup` depends on `:core:miniapp` to
> hold the concrete zip engine that *consumes* these types, not the reverse.

## The contract

```kotlin
interface MiniApp {

    /** Static identity + presentation metadata. */
    val manifest: MiniAppManifest

    /**
     * Contribute this app's nested navigation graph to the root NavHost.
     * The feature owns every route inside its graph; the shell only knows
     * [MiniAppManifest.entryRoute].
     */
    fun NavGraphBuilder.registerNavGraph(navController: NavHostController)

    /**
     * Optional dashboard card rendered on the shell home screen
     * (e.g. "1,430 kcal today", "₹12,400 spent this month", "3 tasks due").
     * Null = the app appears only in the grid.
     */
    val dashboardCard: (@Composable (onOpenApp: () -> Unit) -> Unit)?
        get() = null

    /** Entries appended to the shell's Settings hub, each with its own route. */
    val settingsEntries: List<SettingsEntry>
        get() = emptyList()

    /** Participation in unified backup/export/import. See 02-data-and-backup.md. */
    val backupContributor: BackupContributor?
        get() = null

    /** Periodic/background work this app needs scheduled at startup. */
    val workers: List<WorkerRegistration>
        get() = emptyList()

    /** Runtime permissions and special accesses this app uses, with rationale. */
    val requiredPermissions: List<PermissionSpec>
        get() = emptyList()

    /** Notification channels to register (one namespace per app: "<id>.<channel>"). */
    val notificationChannels: List<ChannelSpec>
        get() = emptyList()
}

data class MiniAppManifest(
    val id: String,                 // "nutrition", "finance", "todo", "notes"
    val displayName: String,
    val icon: ImageVector,
    val accentColor: Color? = null, // optional per-app tint inside the global theme
    val entryRoute: Any,            // type-safe @Serializable route object
    val order: Int,                 // grid/dashboard ordering
)

data class SettingsEntry(
    val title: String,
    val subtitle: String?,
    val icon: ImageVector,
    val route: Any,                 // handled inside the feature's own nav graph
)

data class WorkerRegistration(
    val uniqueName: String,         // "<appId>.<worker>", e.g. "finance.notification-scan"
    val request: () -> PeriodicWorkRequest,
    val policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.KEEP,
)

data class PermissionSpec(
    val permission: String?,        // manifest permission, or null for special access
    val specialAccess: SpecialAccess? = null, // e.g. NOTIFICATION_LISTENER
    val rationale: String,          // shown by the shared permission UI
)
```

Notes on the shape:

- **`entryRoute: Any`** matches type-safe Navigation Compose (2.8+): routes are
  `@Serializable` objects/classes, and `NavGraphBuilder.navigation<T>()` /
  `navController.navigate(route)` accept them as `Any`-typed serializable values.
  This replaces the current string routes + URL-encoded-JSON argument passing in
  `ScreenRoutes.kt` / `AppNavHost.kt` (ADR-007).
- **Defaults on every optional member** keep trivial mini-apps trivial: a minimal app
  implements `manifest` + `registerNavGraph` and nothing else.
- `dashboardCard` is a composable *slot*, not data, so each app renders its own
  summary with its own ViewModel (`hiltViewModel()` works inside the slot because the
  shell hosts it within the composition).

## Registration — Hilt multibindings

Each feature binds its implementation into a set. This is the *only* wiring a
mini-app needs:

```kotlin
// :feature:todo — TodoMiniApp.kt
@Singleton
class TodoMiniApp @Inject constructor(
    private val taskRepository: TaskRepository, // for the dashboard card / workers
) : MiniApp { /* ... */ }

// :feature:todo — di/TodoMiniAppModule.kt
@Module
@InstallIn(SingletonComponent::class)
interface TodoMiniAppModule {
    @Binds @IntoSet
    fun bindMiniApp(impl: TodoMiniApp): MiniApp
}
```

The shell consumes the set through a registry:

```kotlin
// :core:miniapp
@Singleton
class MiniAppRegistry @Inject constructor(
    apps: Set<@JvmSuppressWildcards MiniApp>,
) {
    val apps: List<MiniApp> = apps.sortedBy { it.manifest.order }

    init {
        val dupes = apps.groupBy { it.manifest.id }.filterValues { it.size > 1 }.keys
        require(dupes.isEmpty()) { "Duplicate mini-app ids: $dupes" }
    }

    fun byId(id: String): MiniApp? = apps.firstOrNull { it.manifest.id == id }
}
```

## How the shell composes the pieces

**Navigation** — the root NavHost is assembled entirely from the registry:

```kotlin
// :app — AppNavHost.kt
NavHost(navController, startDestination = HomeRoute) {
    composable<HomeRoute> { DashboardScreen(registry, navController) }
    composable<SettingsHubRoute> { SettingsHubScreen(registry, navController) }
    registry.apps.forEach { app ->
        with(app) { registerNavGraph(navController) }
    }
}
```

**Dashboard home** (decision #5) — a scrollable column of the non-null
`dashboardCard`s in manifest order, followed by an app grid built from
`manifest.icon` / `displayName`; tapping either navigates to `manifest.entryRoute`.

**Settings hub** — global sections first (Theme, AI providers & models, Backup &
Restore — all shell/core owned), then one collapsible section per mini-app from
`settingsEntries`. The existing nutrition settings items (model selection moves to
the shared AI section; targets, saved meals, Fitbit stay under Nutrition).

**Startup wiring** — a `MiniAppInitializer` invoked from `App.onCreate()`:
registers every `notificationChannels` entry, enqueues every `workers` entry with
`WorkManager.enqueueUniquePeriodicWork`, and hands `requiredPermissions` to the
shared permission-request UI (permissions are requested lazily, on first entry into
the owning app, not at startup).

**Backup** — the backup engine iterates `apps.mapNotNull { it.backupContributor }`
(see `02-data-and-backup.md`).

## Deep links & notifications

Each feature declares deep links on its own destinations
(`composable<TodoDetailRoute>(deepLinks = ...)`) inside `registerNavGraph`. A
notification tap builds a `PendingIntent` for `MainActivity` with the deep-link URI;
the shell needs no per-app code. URI namespace: `petu://<appId>/...`
(e.g. `petu://todo/task/42`). The existing `petuapp://logincallback` Fitbit callback
moves into `:core:integrations:fitbit` unchanged.

## Isolation guarantees (what the contract deliberately does NOT allow)

- No mini-app can reference another's classes: enforced by module graph (rule 1 in
  `00-overview.md`).
- No mini-app can see another's data: per-app databases and per-app DataStore files
  (`02-data-and-backup.md`).
- Shared behavior enters only through `:core:*` contracts. If two apps someday need
  to exchange data (e.g. finance shows grocery spend vs nutrition), that becomes an
  explicit `:core:*` interface with a deliberate ADR — never a direct dependency.

## Contract tests (in `:core:miniapp` testFixtures, run per feature)

A small reusable test asserts every registered `MiniApp`:

- `manifest.id` is non-blank, lowercase, unique in the set
- `entryRoute` is `@Serializable`
- `workers` unique names are prefixed with `manifest.id.`
- `notificationChannels` ids are prefixed with `manifest.id.`
- `backupContributor?.domain == manifest.id`

Plus a backup round-trip test per contributor: `export()` → `import()` on a fresh DB
→ re-`export()` produces an equivalent payload.

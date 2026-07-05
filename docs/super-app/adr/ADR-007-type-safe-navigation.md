# ADR-007: Type-Safe Navigation with Per-Feature Nested Graphs

**Status:** Accepted (2026-07-05)

## Context

Navigation today is string routes (`ScreenRoutes` consts) with arguments passed as
URL-encoded JSON stuffed into route strings (`analysis?savedMealJson=...`) — the
single tightest coupling point for extracting features, and fragile (encoding bugs,
no compile-time checks). Navigation Compose 2.8+ (2.9.0 already in the build)
supports `@Serializable` route types.

## Decision

- Every destination and graph becomes a `@Serializable` route class/object owned by
  its feature.
- Each mini-app contributes a **nested graph** via
  `MiniApp.registerNavGraph(NavGraphBuilder, NavHostController)`; the shell's root
  `NavHost` is assembled purely from the registry (`01-mini-app-contract.md`).
- Large-object passing through routes stops: routes carry ids/small values; screens
  load data by id (e.g. `AnalysisRoute(mealId: Long?)` instead of an encoded
  `SavedMeal` JSON blob).
- Deep links (`petu://<appId>/...`) are declared on feature destinations;
  notifications navigate via deep-link `PendingIntent`s.

## Alternatives considered

- **Keep string routes with a naming convention:** no compile-time safety, keeps the
  JSON-in-URL hack; rejected.
- **Third-party navigation (Voyager, Decompose, Compose Destinations):** capable,
  but official type-safe navigation now covers the need without adding a framework
  dependency to every module; rejected.

## Consequences

- Route changes become compile errors instead of runtime crashes.
- The capture→analysis and saved-meals→analysis flows need small rework to pass ids
  rather than serialized objects (P4 scope, behavior-preserving).
- The shell never learns feature routes; only `manifest.entryRoute` crosses the
  boundary.

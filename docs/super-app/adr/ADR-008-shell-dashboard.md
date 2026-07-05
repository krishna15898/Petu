# ADR-008: Shell UX — Dashboard Home with App Grid

**Status:** Accepted (2026-07-05, confirmed by owner)

## Context

The shell needs a way to present 4 mini-apps today and N tomorrow. Candidates:
bottom navigation tabs, navigation drawer, or a launcher-style dashboard.

## Decision

A **dashboard home**: a scrollable column of per-app summary cards (today's
calories, month's spend, tasks due, pinned note) followed by an app grid. Both are
generated from the mini-app registry — cards from `MiniApp.dashboardCard`, grid
tiles from `MiniAppManifest`. Tapping either enters the app at
`manifest.entryRoute`; back returns to the dashboard. Inside a mini-app, that app
owns its own scaffold/navigation entirely.

## Alternatives considered

- **Bottom navigation:** fastest switching but hard-caps near 5 destinations —
  app #6 forces a shell redesign, which contradicts the core extensibility
  requirement; rejected.
- **Navigation drawer:** scales, but hides every app behind a tap and provides no
  at-a-glance value; rejected.
- **Hybrid (bottom nav + "more" overflow):** two navigation systems to maintain and
  an arbitrary favored-apps split; rejected for v1 (could be layered on later as a
  user-pinning feature without contract changes).

## Consequences

- The home screen is also the "glance" surface — dashboard cards give each mini-app
  a reason to surface its single most useful number.
- Switching between two apps costs two taps (via home). Acceptable for distinct
  app domains; revisit with user-pinnable shortcuts if it grates.
- Zero shell changes when apps are added/removed — the invariant the whole design
  serves.

# ADR-001: Gradle Multi-Module Layout with a Hilt-Multibinding Mini-App Contract

**Status:** Accepted (2026-07-05)

## Context

Petu is a single `:app` module with layered packages. The super-app goal makes
extensibility the primary requirement: adding mini-app #5 must not require editing
the shell, navigation, settings, or backup. Package-level discipline cannot enforce
isolation; the compiler can.

## Decision

- Multi-module layout: `:app` (shell), `:core:*` (shared infra), `:feature:*` (one
  per mini-app), with convention plugins in `build-logic/` (see `00-overview.md`).
- A `MiniApp` interface in `:core:miniapp` declares everything the shell needs
  (manifest, nav graph, dashboard card, settings entries, backup contributor,
  workers, permissions, notification channels).
- Features register via `@Binds @IntoSet`; the shell consumes an injected
  `Set<MiniApp>` through `MiniAppRegistry`. Adding an app = new module + set binding
  + two one-line build-file entries.

## Alternatives considered

- **Single module, package discipline:** no enforcement; rejected.
- **Dynamic feature modules (Play Feature Delivery):** on-demand delivery is
  unneeded for a personal app; adds substantial complexity; rejected.
- **Reflection/ServiceLoader discovery:** avoids the two build-file lines but trades
  compile-time safety and Hilt integration for magic; rejected.
- **`api`/`impl` split per feature:** valuable at larger scale to cut build coupling;
  features here have exactly one consumer (`:app`), so deferred until a real need.

## Consequences

- Feature isolation is compiler-enforced; cross-app data sharing requires a
  deliberate `:core:*` contract + ADR.
- Slightly more build machinery (convention plugins) to maintain; new-module cost
  drops to near zero.
- `Set<MiniApp>` ordering is explicit via `manifest.order`; duplicate ids fail fast
  at startup (registry `require`).

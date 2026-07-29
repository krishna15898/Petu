# ADR-010: `:feature:investments` as a Fully Independent Mini-App

**Status:** Accepted (2026-07-26)

## Context

`05-roadmap.md` and `04-feature-specs/finance.md` originally sketched "Investments"
(net worth / instrument tracking) as P9c — a third slice living inside
`:feature:finance` itself, sharing its `finance.db` and reusing `IngestPipeline`
in-process. Building it for real, two options were on the table:

- **Same module, second `MiniApp` identity**: a second `MiniApp` implementation
  (own dashboard tile, icon, settings section) registered from within
  `:feature:finance`, but physically sharing its Gradle module, database, and
  already-running `NotificationListenerService`. This satisfies ADR-002 (no
  cross-database links between mini-apps — Room can't do foreign keys across
  separate `.db` files anyway) and ADR-009's anti-premature-abstraction stance
  (no new shared `:core:*` module needed, since nothing is actually being shared
  across Gradle module boundaries) most cleanly: `Instrument`/`Liability` rows
  could hold real, FK-able references to `Account`/`Txn`, and investment-related
  notifications would be seen by the one listener already running for Spends.
- **A true, fully independent `:feature:investments` module**: own database, own
  `NotificationListenerService`, own template bank, own consent flow — the
  "second concrete source" scenario ADR-009 explicitly named as the trigger for
  eventually reintroducing an ingestion abstraction, should one ever arrive.

The owner chose full independence, after being shown the tradeoff.

## Decision

`:feature:investments` is a new, standalone Gradle module — own `investments_database`
(Room), own `NotificationListenerServiceImpl`, own template bank/relevance filter/
merchant-normalizer, own consent and Sources settings screen, own backup contributor
(`domain = "investments"`). It does not depend on `:feature:finance`, and nothing in
`:feature:finance` is extracted into a new shared `:core:*` module on its behalf.

## Alternatives considered

- **Same-module, second `MiniApp` identity** (described above): rejected by the
  owner despite being the option that best satisfies this repo's own existing
  architecture decisions. Documented here specifically so a future reader
  understands a lower-cost alternative was considered and knowingly passed over,
  not overlooked.
- **True separate module with a shared `:core:*` ingestion extraction**: rejected
  as the same premature-abstraction case ADR-009 already reasoned through —
  `IngestPipeline` has exactly one deep coupling point (`FinanceRepository`/
  `FinanceCategorizer`/`Txn`/`Account`/`Category`), and extracting a generic
  interface around it before a second concern that would actually need the
  extraction was in scope (this ADR is being written *as* that second concern
  arrives) risked over-designing the shared piece to a shape neither consumer
  fully needs.

## Consequences

- **A `BANK_BALANCE` `Instrument` here is not the same thing as a Spends `Account`.**
  No cross-database link is possible (ADR-002), so it needs its own independent
  value-tracking — manual entry, or this module's own independent parsing of
  "available balance" SMS text, duplicating rather than reusing Spends' regex
  logic for the same shape of message.
- **Two independent `NotificationListenerService`s will both receive and
  independently process the same bank SMS/notification** — normal on Android
  (multiple listener services per app are supported), but it means bank messages
  get parsed twice, for two different purposes, and shows up as two separate
  toggles in system Settings > Notification access.
- **A handful of small, genuinely pure files get near-identical independent
  copies** rather than being shared: a relevance filter, a merchant/scheme-name
  normalizer, `InstantSerializer` (no Room-native support for `java.time.Instant`),
  and a currency-formatting helper (`formatMinorAsRupees`'s equivalent isn't
  actually shared infra today either — it's a private helper inside
  `feature/finance/.../ui/home/CurrencyFormat.kt`, so investments needs its own
  copy regardless of this decision).
- `Category.INVESTMENTS` (a Spends transaction category meaning "this debit looks
  like an investment purchase") remains an intentionally decoupled, Spends-only
  concept — it has no link to anything in `:feature:investments`.
- `04-feature-specs/finance.md`'s original `Instrument`/`ValuationSnapshot`/
  Investments-screen sketch is superseded by `04-feature-specs/investments.md`;
  `05-roadmap.md`'s P9c bullet is superseded by a new standalone phase.

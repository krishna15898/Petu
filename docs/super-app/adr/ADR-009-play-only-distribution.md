# ADR-009: Play-Only Distribution — Drop the `petuFull` Sideload Flavor

**Status:** Accepted (2026-07-25)

## Context

ADR-005 shipped two capture paths behind a `play`/`petuFull` Gradle distribution
flavor: `NotificationListenerSource` (all builds, Play-compliant) and
`SmsInboxSource` (`petuFull` only, `READ_SMS`, full historical backfill). The idea
was to keep the store-safe path primary while preserving full SMS access for the
owner's own sideloaded device.

In practice, maintaining `petuFull` cost more than it delivered:

- **Two APKs to build, test, and reason about**, for every change to finance
  ingestion — double the CI matrix, double the manifest-merge risk, double the
  "which build am I even running" confusion during testing.
- **Google Play Protect blocks the sideloaded APK on-device**, independent of Play
  Store review entirely: a debug-signed APK requesting `READ_SMS` plus notification
  listener access gets flagged "App blocked to protect your device... can increase
  the risk of identity theft or financial fraud" by Play Protect's on-device
  scanner, on the owner's own phone, every time it's (re)installed. Play Protect
  runs on any Play-services device regardless of install source - this isn't a
  Play Store submission problem, it's friction on every single test cycle.
- The value `petuFull` actually delivered - full historical SMS backfill and a
  periodic catch-up scan - turned out to be a smaller win than expected once the
  Play Protect friction was weighed against it, especially given the owner's
  device is where this friction actually lands.

## Decision

Drop `petuFull` and `SmsInboxSource` entirely. Petu ships one build:
`NotificationListenerSource` (unchanged from ADR-005) is now the *only* capture
mechanism, permanently, not just the Play-compliant default.

Removed:
- The `petu.distribution.flavors` convention plugin and the `distribution`
  flavor dimension on `:app` and `:feature:finance`.
- `SmsInboxSourceImpl`, its Hilt binding module, and the `petuFull`-scoped
  `AndroidManifest.xml` (`READ_SMS`).
- `TransactionSource`/`TransactionSourceIds` and the `Set<TransactionSource>`
  multibinding - with exactly one capture mechanism, and no other one concretely
  planned, the interface had no remaining implementation to abstract over.
- `FinanceIngestWorker` and `FinanceIngestState` - the periodic backfill scan they
  existed for has no source left to scan; notification capture is push-driven
  (`onNotificationPosted`), nothing to poll.
- The "SMS scan" row, `READ_SMS` runtime-permission request, and
  `ConsentAction.SMS_SCAN` branch in `FinanceSourcesScreen`.
- CI's dual-flavor build/verify/release steps (`assemblePlayDebug` +
  `assemblePetuFullDebug` → plain `assembleDebug`; the two-APK GitHub Release →
  one APK).

## Alternatives considered

- **Keep both, just stop testing `petuFull` as often:** rejected - unused code
  that still compiles and still ships a `READ_SMS`-declaring manifest variant is
  a maintenance trap and a real (if small) Play-policy risk surface, not a
  neutral no-op.
- **Keep `TransactionSource` as an interface for hypothetical future sources**
  (bank-statement PDF, email - both named in `finance.md`'s extensibility note):
  rejected for now - an interface with zero implementations and no concretely
  scheduled consumer is exactly the premature abstraction `AGENTS.md` warns
  against. If/when a second source is actually built, reintroducing a narrow
  interface around `IngestPipeline.process(RawMessage)` is a small, well-scoped
  change - `RawMessage` itself (source-agnostic already) didn't need to move.

## Consequences

- **No historical SMS backfill, ever, on any build.** `NotificationListenerSource`
  has no backfill capability - history starts the moment a user grants notification
  access. This is now a permanent product characteristic, not a Play-only
  limitation with a sideload escape hatch. A manual bank-statement/CSV import
  remains the only path to ever recover historical data, and isn't built.
- **No catch-up if the notification listener is killed or unbound** (OS reboot,
  aggressive OEM battery managers, the service temporarily rebinding). Previously
  `SmsInboxSource`'s periodic scan covered this gap on `petuFull`; there is no
  second source left to reconcile against. A transaction whose notification is
  missed is not recoverable after the fact.
- **Live capture for SMS-originated transactions is unaffected**: the listener
  already reads the *default SMS app's* notifications (not raw SMS), so an
  incoming transaction SMS still gets captured and parsed automatically as long
  as the phone's SMS app posts a notification containing the message - true for
  the large majority of devices/apps, with the caveat that a few OEM SMS apps
  truncate notification previews or let a user hide notification content.
- **One APK, one CI matrix, one manifest.** `READ_SMS` never appears in any build
  Petu ships, closing off the Play Protect friction entirely (on the owner's
  device and any future Play submission both).
- `Txn.categorySource`'s `TxnSource.SMS` enum value is left in place (harmless,
  and a persisted Room enum shouldn't drop a value it may have already written)
  but is no longer produced by any live code path - every capture now tags
  `TxnSource.NOTIFICATION`.

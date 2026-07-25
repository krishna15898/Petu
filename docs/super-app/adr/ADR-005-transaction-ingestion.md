# ADR-005: Notification-Listener-First Transaction Ingestion

**Status:** Superseded by [ADR-009](ADR-009-play-only-distribution.md) (2026-07-25) —
the `petuFull` sideload flavor and `SmsInboxSource` described below were removed
entirely; Petu is Play-only now. Kept as historical record of why the
notification-listener design was chosen as the *primary* path in the first place -
that reasoning still holds. Original status: Accepted (2026-07-05, follows owner's
Play-Store-eventually decision).

## Context

Finance needs transaction messages. Google Play prohibits `READ_SMS` for expense
tracking (removed from permitted use cases in 2019), so an SMS-inbox reader can
never ship to Play. The owner chose "Play Store eventually" — the store-safe path
must be the primary design, but full SMS access remains valuable on the owner's own
sideloaded device (historical backfill especially).

## Decision

One `TransactionSource` interface with three implementations:

- **`NotificationListenerSource` (primary, all builds):** a
  `NotificationListenerService` reading posted notifications from allowlisted bank/
  UPI packages *and the default SMS app* — capturing SMS-borne transaction content
  without any SMS permission. Play-compliant; no historical backfill.
- **`SmsInboxSource` (sideload `petuFull` flavor only):** `content://sms/inbox`
  scans with `READ_SMS` — full backfill + periodic incremental scan. Excluded from
  the `play` flavor at the Hilt-binding level; no other code differs.
- **`ManualEntrySource` (all builds).**

Live capture uses the listener; scheduled scans reconcile; cross-source dedupe
(hash + amount/account/±3min fuzzy match) collapses double-captured transactions.

## Alternatives considered

- **`READ_SMS`-only design:** simplest and richest, but permanently bars Play
  distribution; rejected as the primary path.
- **`RECEIVE_SMS` broadcast receiver:** still a restricted SMS permission with the
  same Play problem, and adds receiver-priority fragility; rejected (periodic scan
  covers the sideload flavor's live gap anyway).
- **User-driven share/forward of messages:** compliant but far too much friction for
  passive spend tracking; kept only implicitly (manual entry).

## Consequences

- The Play build's history starts when the user enables notification access; the
  sideload build backfills years of SMS (the first-ever scan passes `since =
  Instant.EPOCH`, so it already reads the entire inbox in one pass - no separate
  "import history" step needed). For the owner's device, `petuFull` is the
  practical flavor. This backfill gap for Play users is permanent and by design
  (Play's `READ_SMS` ban), not something a future code change can close - a manual
  bank-statement/CSV import would be the only way to backfill history on that
  flavor, and isn't built (see `finance.md`'s extensibility note on future sources).
- Notification listener access is a sensitive special access needing a guided
  opt-in flow and a Play data-safety declaration when the time comes. **The opt-in
  flow is now built**: `FinanceSourcesScreen` shows a one-time consent dialog before
  either mechanism is first enabled, and SMS scan (petuFull) actually requests
  `READ_SMS` at runtime and immediately kicks off a scan once granted, rather than
  waiting for the 6h periodic worker. The Play data-safety *store listing*
  declaration itself is still a release-checklist item, not code.
- Notification text formats differ slightly from SMS bodies; the template bank keys
  patterns per source+sender, and the review queue absorbs the long tail.

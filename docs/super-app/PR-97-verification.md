# PR #97: integrated device-feedback delivery

## Scope and conflict resolution

This PR integrates PR #94 (`e8ecbc50168b9fee60af8499db8a9ffb0d2506ec`) with an actual merge parent, not a second independent split implementation. Its utility seeds, generated-bill regression coverage, specific capture-review fields and user category-rule persistence are retained. Its local-only `TxnSplitPlan` codec and JSON field remain readable for old installs/backups. New sharing uses the durable outbox rather than the old presence-only service.

Finance schema 6 resolves the conflicting schema-5 proposals. Migration 4 -> 5 retains PR #94's `splitPlanJson`; migration 5 -> 6 upgrades both that schema and PR #97's provisional durable-split schema without deleting accounts, transactions, captured messages or receipts. Room schema validation is exercised on Android 10 by the migration tests.

## Implemented behavior

Home shows Nutrition, Spends and Period, with no Todo/Notes/Net Worth widgets and no generic Apps tab or separate Apps page. Hidden modules and their stored data/backups remain intact. Spends shows the month's total without a pie chart.

Profiles have a local editable name and bounded photo thumbnail. Saved people retain a generated UUID across app updates and network address changes, plus a private nickname. No MAC address, device model or account login is used for matching. Both devices must enable nearby sharing and save each other. Profiles are not verified Internet identities; sharing is intended for a trusted Wi-Fi network.

A split commits the sender's personal amount and all pending deliveries in one Room transaction. Equal division uses integer paise, not rounded percentages; retries reuse a fixed operation/transfer ID. Recipient transactions and receipts commit together. A conflicting replay is rejected, and a receipt survives deleting its transaction. Failed delivery never gives an already-sent amount back to the sender. The original notification and total are retained, with sender/participant attribution and private device-local notes. Old ambiguous v1 duplicates are not guessed at or automatically deleted.

The Wi-Fi transport binds outgoing sockets to the Wi-Fi network, restarts discovery after network changes, serializes NSD resolution, re-probes remembered service candidates, limits active sockets and packet sizes, and cleans up listeners/sockets on cancellation. Foreground reconnect is automatic. A bounded WorkManager job also listens on recipients without an outgoing queue; background execution is best-effort and not a promise of instant delivery while both apps are closed or force-stopped.

Finance backups now include pending deliveries and receipts as well as people. Restores replace the ledger and queue atomically, preserve replay tombstones, and pause pending deliveries belonging to another installation rather than sending under its old identity.

Nutrition uses one read/edit value-row component with the same typography, widths and padding, a centered meal name, saved raw editing drafts and validation before saving. Portrait detail lists fill the remaining height above the actions. Landscape and large-font layouts use page scrolling. Daily overflow retains the nutrient's color and adds a darker overflow bar underneath; text-only meals have no thumbnail slot.

## Automated verification

CI runs all module lint checks, all debug JVM unit tests (including Robolectric/Room tests on API 29), and debug APK assembly. Reports include feature modules, not just app reports; the PR debug APK and generated Room schemas are uploaded as artifacts. No release or secrets are published from a PR. Main-only release assembly/publication remains unchanged.

Regression coverage includes exact half splits, odd paise, large values on API 29, atomic rollback on outbox-write failure, concurrent duplicate delivery, lost acknowledgements, deleted-record replay, fixed-operation retries, recipient approval, attribution/source text, schema upgrades from v4 and both v5 variants, and nutrient draft/decimal validation.

## Device acceptance checks

Use current builds on both phones, edit profiles, enable sharing, and save each other. Split a known ₹339.20 payment: each device should count ₹169.60, show the original total and identify the sender. Queue another share while one phone is away, reconnect it to the same Wi-Fi with Petu open, and confirm one recipient entry and a Delivered status. Repeated retries must not change totals. Check photo/name changes, original-message display, private notes, and an in-place APK update retaining people.

On the Nutrition screens, compare reading/editing at normal and enlarged font sizes, edit decimals and temporarily blank an amount, rotate, and verify that invalid text cannot silently save the previous amount. Verify the list/footer with and without a meal photo and keyboard. Physical-device Wi-Fi and screenshot-level checks remain separate from a green CI run.

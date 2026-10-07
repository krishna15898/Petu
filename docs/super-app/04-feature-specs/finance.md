# Feature Spec — Finance (`:feature:finance`)

Spend analysis from transaction messages plus savings/investment tracking. The most
infrastructure-heavy mini-app: it introduces the notification-listener ingestion
path, the deterministic-then-LLM parsing pipeline, and is the primary customer of
the local LLM (decisions #3 and #4).

> **Implementation status** (see `PROGRESS.md`'s P9 entry for the full picture):
> ingestion (§1, notification listener only - see ADR-009), the parsing pipeline
> through the template parser (§2, minus `LlmExtractor`), the consent flow, and the
> screens in §5 are merged to `main` (#66). **Categorization (§3) is now fully
> wired** (`finance.categorize`, PR #67). **As of the 2026-10-06 owner change,
> both Finance AI tasks follow the app-wide selected model**:
> `finance.categorize` and `finance.extract_title` use `RoutingPolicy.DEFAULT`.
> An online selection sends the relevant transaction text to that provider; a
> downloaded local selection stays on-device and can use durable background work.
> There is no cross-provider fallback. See ADR-003's 2026-10-06 update.
> **`finance.extract_title`
> is now also wired in** - a narrower task than the `LlmExtractor` originally
> envisioned here: it extracts only a human-readable title (e.g. "Salary",
> "Uber", "Odyssey Movie Ticket") from the raw message, called once per ingested
> transaction (not cached the way `finance.categorize` is, since a title is
> message-specific). Amount/direction/merchant-candidate/account tail are still
> extracted exclusively by the deterministic template parser - `LlmExtractor`'s
> originally-envisioned full-field extraction (amount/direction/merchant/account
> tail all via one LLM call) remains unbuilt. **`SmsInboxSource`/`READ_SMS`/the
> `petuFull` flavor described in earlier revisions of this doc were removed
> (ADR-009)** - Petu is Play-only, permanently, not a
> Play-default-with-sideload-alternative. Nine implementation details diverge
> from what's written below: the §2 template bank is compiled-in Kotlin, not a
> DB-backed `MessageTemplate` table; `ReviewItem` (§4) is folded into
> `RawMessageRecord.status` rather than a separate table; the §5 Sources/
> Review-queue screens are reached via Finance home's top-bar icons; Finance's
> `settingsEntries` links from the shell Settings page to the separate Spends
> settings hub with capture access, captured notifications, accounts and sharing;
> `finance.categorize` uses JSON-schema mode, not the enum-label mode described in
> §3 (`LlmService` has no enum-label decoding path yet); the mini-app displays
> as **"Spends"** while every code identifier (module, package, classes, DB name,
> backup domain, MiniApp id) stays `finance` - a deliberate display-only rename,
> see `PROGRESS.md`; **§2's template parser now degrades gracefully instead of
> all-or-nothing** - only an amount is mandatory, everything else (direction,
> merchant) falls back to a generic guess and the resulting `Txn` is flagged
> `needsReview` rather than the message going to the review queue with no
> transaction at all; **`Txn` carries a `sourceApp` field** (the capturing app's
> real label, e.g. "SMS"/"Google Pay") not described in §1/§5 below; **accounts are
> now exclusively auto-created** from a parsed `accountTail` (opportunistically
> seeding/updating balance from a parsed balance figure) - there's no "user-created"
> path or dedicated Accounts screen any more, diverging from §4's `Account` comment
> and §5's Accounts row below (a read-only accounts list lives on Finance home
> instead; the transaction editor still lets a manual entry *pick* an existing
> account, just not create one); and **the transaction row/editor treat this field
> as a general "title," not strictly a merchant name** - `merchant`/"Merchant" is
> still the underlying field/DB column name (no rename, to avoid a schema change
> for a display-only shift) but the editor now labels it "Title". **Net Worth and
> its Investments module were removed completely on 2026-10-07**; the old
> Instrument/ValuationSnapshot and Investments-screen sketches are retired.
> **The review queue described in §2/§5 is gone entirely** (owner request) -
> `RawMessage`/`ParsedTxn`/`IngestPipeline` still route through the same relevance
> → dedupe → template-parse pipeline, but a message the template parser can't
> extract even an amount from now creates a `needsReview` stub `Txn` directly
> (amount 0, a defaulted direction) instead of a dead-end `RawMessageRecord` with
> no visible result - the transaction editor is the only review surface now, for
> both this case and a partially-parsed one. `Txn` also carries
> `sourceMessageBody` (the captured text, kept on the transaction itself so
> clearing the raw-message audit trail never removes a transaction's own
> reference to what created it) and `Account` carries `balanceSetAt` for
> capture-derived balance bookkeeping. Balances are intentionally not shown or
> editable in the Accounts UI; tapping an auto-detected account/card only lets the
> user give it a friendly name (for example, "Account •9317" → "SBI Card") while
> retaining its parsed tail for future matching. There is still no dedicated
> account-creation UI. **A Week/Month toggle is
> back on Spends home** (removed once earlier this session for wrapping onto two
> lines) with prev/next navigation into past periods, redesigned - arrows +
> label on their own row, the granularity chips on a separate row - specifically
> to avoid the original wrap bug.

> **On-device filtering refinement (2026-09-18):** notification ingestion is intentionally high-precision. Bare financial product words such as “credit”, “transfer”, “balance transfer”, or EMI marketing do not count as transactions by themselves. A strong completed-event verb (debited/credited/spent/paid/etc.) or a weak financial verb paired with a concrete currency amount is required before parsing/AI runs.


## 2026-09-20 hardening update (PR #99)

The durable #97 split model remains, but transport/pairing is hardened:

- every installation now owns a persistent P-256 identity key protected through
  `:core:security`;
- discovery advertises the public key; saving a person pins that key, and a later
  device-id/name collision cannot silently replace it;
- users can compare a short security fingerprint while pairing;
- split payloads are AES-GCM encrypted with an ECDH-derived key and bind sender,
  recipient and transfer id as authenticated associated data;
- successful acknowledgements carry an HMAC proof derived from the same peer secret;
- pre-hardening saved people with no pinned key must reconnect and be saved again
  before secure delivery proceeds;
- Room receipts/outbox ids remain the replay/idempotency authority; encryption does
  not replace ledger-level dedupe.

Finance notification ingestion also uses `PROCESSING` / `FAILED_RETRYABLE`
states: a transient exception retains a captured message for explicit Track/Retry.
Duplicate notification deliveries never automatically repeat a failed ingest. Fuzzy cross-source matching still uses
amount/direction/time, but when no account tail is known it now also requires a
matching normalized merchant.

## Durable AI enrichment (updated 2026-10-06)

The global selected model is pinned for each job. ChatGPT now uses API-key access
in settings; account sign-in controls are removed (ADR-011). Legacy/restored account
selections remain explicit and never switch to API billing automatically. All failures
stop immediately, including network/auth/plan failures; deterministic transaction
fields remain available with an explanation and explicit Re-analyse action.

Finance keeps deterministic ingestion on the critical path. Slow AI work moves
behind the saved transaction for both online and downloaded local selections:

- relevance, dedupe, amount/direction/date/account parsing and known deterministic
  category rules still run synchronously;
- when an online model is selected or the selected local model is downloaded, the transaction is
  inserted immediately using the deterministic title/category fallback plus
  `PENDING` AI metadata, then title/category enrichment runs in foreground
  WorkManager;
- Spends home/list/editor show that persisted pending/running/failed status. The
  transaction itself is never hidden behind AI latency;
- completion updates the same transaction and can learn the resulting category rule;
  failure leaves deterministic data intact and exposes **Re-analyse transaction**;
- the editor observes saved status/results while open. Analysis and review-warning
  banners are mutually exclusive; a failed AI request explains that existing details
  were kept. Successful completion clears the failure, and incoming results preserve
  unsaved user edits;
- the exact selected model id and a job-generation id are persisted. Every worker checks
  the generation again before writes, so process death, backup import, retry, or
  replace-all cannot let stale output overwrite current finance data;
- explicit Retry captures the current selection with a fresh generation;
- Finance backup includes this state and requeues restored pending work.
  `LlmService.executeWithModelId` still validates the pinned model against the
  task's routing policy so restored/tampered work cannot silently switch providers.

Completion notifications are optional UI delivery only; denying
`POST_NOTIFICATIONS` never blocks capture or background analysis.

## 1. Ingestion (ADR-005, superseded in part by ADR-009)

Petu is Play-only (ADR-009) - `NotificationListenerService` is the sole capture
mechanism, permanently, not a Play-specific default with a sideload alternative:

```kotlin
data class RawMessage(
    val sourceId: String,
    val sender: String,       // notification package
    val body: String,
    val postedAt: Instant,
)
```

| Source | Mechanism |
|---|---|
| `NotificationListenerServiceImpl` | Captures posted notifications from an allowlisted set of packages: bank apps, UPI apps, and the default SMS app (reading the SMS app's *notifications* captures transaction SMS content without `READ_SMS`). User grants Notification Access via a guided settings redirect (`PermissionSpec.specialAccess`), gated by an in-app consent dialog first. Backfill is impossible for notifications ⇒ history starts at enable time, permanently - see ADR-009's Consequences for why this is now an accepted, permanent product characteristic rather than a flavor-specific limitation. |
| Manual entry | In-app form; also the output of the review queue. |

`SmsInboxSource`/`READ_SMS`/the `petuFull` build flavor existed briefly (ADR-005)
and were removed (ADR-009) - two APKs to maintain plus Google Play Protect blocking
the sideloaded build on-device (independent of Play Store review) cost more than
the historical-backfill capability delivered.

### Foreign-currency capture

The transaction parser recognizes common explicit currency prefixes/symbols in
addition to INR (currently SGD, USD, EUR, GBP, AED and THB). A captured foreign
amount is converted to INR paise using Frankfurter's rate endpoint for the
transaction's stated date (or notification date when no date was parsed). Only the
currency pair/date is sent to that rate service; the notification body never leaves
the device for conversion. `Txn.amountMinor`/`currency` remain INR for summaries
and splitting, while `sourceCurrency` + `sourceAmountMinor` preserve what the
notification actually said. If the rate lookup fails, the transaction stays in
review with the original foreign amount visible so the user can enter INR manually.

### Remembered corrections and Analysis Rules

Saving a correction to a captured, non-shared spend saves that spend first, then
offers **Use this correction for similar messages?**. **Just this spend** creates
no preference. **Review rule** opens a reusable-rule editor with its name,
read-only message format, an **Edit format** button and the full editable AI prompt.
The sheet uses **Cancel**, rather than a Just this spend action. Back while typing
clears focus and closes the keyboard, keeping the rule editor open. Notes, account/date edits,
manual entries and shared ledger edits are one-off; an amount correction is
learnable only when it uniquely identifies a currency amount in the source message.
Category edits no longer silently update the merchant cache.

**Spends settings → Analysis Rules** supports creating, reviewing, editing,
enabling/disabling and deleting rules, as well as reviewing a previous version
before saving it as a new revision. The prompt explains how future matching
messages are classified. New rules and explicitly edited rules use format matching
across senders/source apps and may change title, category, amount and type. The
editor has no scope, sender/source, field-selection, example, preview-test or priority
controls. Legacy conditions/field selections continue to work until the owner
explicitly saves an edit; immutable history and applied snapshots are unchanged. Rule changes apply to future captures and do not reprocess history.
The existing full-backup restore replaces the dataset, including rules and history;
there is no separate partial-rule import or historical bulk rewrite.

Rules match a source app/sender plus either a stable message format or a merchant
and debit/credit type. Format matching normalizes changing numbers, explicit
month-name dates and labelled references, while preserving merchant text and event
wording. Amount-only format rules can use `{merchant}` to reuse extraction across
counterparties; title/category corrections keep a literal merchant by default and
never silently widen a cross-merchant extractor. Numeric merchant names must not be
generalized into arbitrary references.
An amount correction stays format-specific; merchant preferences may cross formats.
Priority resolves overlaps per field, followed by literal-format/merchant and
sender/source specificity,
so a format's amount correction can coexist with a merchant's category preference.
An enabled duplicate with the same conditions/priority is rejected for review.
The existing relevance filter still rejects OTP-only notifications.

The prompt is user-owned. Recognized lines such as `Title: Swiggy order`,
`Category: Office lunches`, `Amount field: 2` and `Direction: DEBIT` apply
deterministically. Amount field indices count explicit currency values, including
zero balances, rather than OTP/reference digits. Titles can use `{merchant}`,
`{number:1}` or `{reference:1}` to read changing values; generated suggestions
replace identifiable order numbers/references rather than freezing them. Extra
instructions run through `finance.analyze_rule` against the selected model.
Every matched rule, including one with fixed directives, sends the stable base JSON/
minor-unit/current-message instructions plus the exact saved editable prompt and its
matching message format. Generated prompt text stays brief: `When the message
matches this format:`, Category/Direction and relevant Title/Amount-field correction
lines. Editing compacts only exact old generated boilerplate in the draft; custom
prose and persisted/applied revisions remain unchanged until an explicit save.
The Enabled row is center-aligned; Save/Cancel use full-width shared action pills.
Directives take precedence, selected fields bound the effect, and amount/type
validation rejects impossible output. The request schema uses scalar types supported
by the shared providers, including Gemini's `responseSchema`; empty/zero values for
unselected fields are discarded. Unselected title/category fields retain
ordinary enrichment. Updating an existing rule preserves other prompt instructions
and shows the previous prompt; optimistic revisions prevent stale edits overwriting
newer user changes.

Every analysis failure stops immediately, including ordinary enrichment of a field
outside a remembered rule. Saved input, pinned prompts/model and the error remain
available for explicit Retry. No WorkManager backoff/retry, second enrichment after a
failed call, duplicate-notification retry, or failed-job restart on import occurs.
Failure writes use the same atomic job-generation guard as successful results,
preserving concurrent user edits. Import preserves failed state/error and replaces
job generations; only pending/interrupted jobs resume automatically.

Literal merchant digits stay literal in format matching, and generalized merchant
formats replace only the parsed occurrence. Older saved numeric-merchant formats
recover the literal merchant from their saved example without rewriting prompts or
version snapshots. Amount corrections against merchant
preferences create a separate format rule. Correction proposals select the rule that
owned the corrected field in the spend snapshot, then resolve its current revision
for user review (or propose a new rule when it was deleted); missing capture origin suppresses automatic suggestions.
Deselected amount directives do not affect validation. A spend's applied-rule link
shows its immutable snapshot and revision even after the current rule is edited or
deleted; editing current rules remains available in Analysis Rules settings.

The editor no longer offers example messages or a Test prompt action. Previously
persisted preview deep links can still reopen their drafts; disposable preview data
remains excluded from backups. Rules can be saved using only a format and AI prompt:
fixed Amount field/Direction directives are optional, and all AI amount/type
validation still runs against the actual incoming message. Editing the format does
not depend on a hidden old example matching it. No SMS simulator/debug testing tool
is part of this feature.

Finance Room v13 adds current rules, immutable rule revisions, the preview cache,
capture origin on transactions and the exact applied rule snapshots. Durable
rule mutations request automatic backup. Finance backup v9 retains enabled state,
conditions, full prompts, versions and pending-spend snapshots; earlier payloads
default to no analysis rules. Workers use the captured prompt revisions rather than
the current settings and atomically guard writes by job generation, so a manual
edit or restore cannot be overwritten by stale analysis. Restore assigns a fresh
job generation atomically while retaining the pinned model and prompt snapshots.
Captured spends link back
to each applied rule/version.

### Shared expenses with saved people (same Wi-Fi)

Spends can split a **debit** with Petu users without accounts, phone contacts, or a
cloud service. Each installation owns a random app-generated device ID (never a
phone model or MAC address) plus an optional local username/profile thumbnail. A
nearby encounter is remembered in `saved_people`; the user can assign a private
nickname such as “Rahul's iPhone”. Changing Wi-Fi/IP, username, or profile photo
does not change the saved installation ID.

A split is a durable ledger operation, not a best-effort network copy. The sender
allocates the original amount into integer-paise shares (equal by default, by
user-entered percentages totaling 100, or by exact rupee/paise amounts). In amount
mode every share except the final participant is editable and the final share
recomputes on every keystroke as the exact remainder, so no paise can be lost. The
sender commits **its reduced transaction plus one fixed-ID outbox delivery per
recipient in the same Room transaction**. Saved
people remain selectable while offline. Delivery retries reuse the same transfer
ID, and the receiver commits its transaction and a receipt atomically; losing an
ACK therefore causes a replay/ACK, not a duplicate transaction. A later bank
notification still deduplicates against `Txn.originalAmountMinor`, while period
summaries use the personal `amountMinor` share.

The wire payload carries participant profile names/photos and the original captured
message so a recipient can see “Shared by …” and the source message. Private
nicknames stay local to the person who created them, and free-form notes are not
used as attribution.

Transaction details use one editor layout for manual, captured, sent-split,
and received-split records; only the split panel and write permissions differ.
The sender/creator may edit local transaction metadata (title, category, account,
date and private note). A received shared transaction remains read-only except for
its private device-local note, but it uses the same field geometry as every other
transaction so shared records no longer look like a separate screen.

The sender may also edit the allocation for the existing participant set using
either **percentages or exact amounts**; amount mode again auto-fills the final
participant from the original total. Participant add/remove is deliberately not part
of split editing yet because
removing a participant needs an explicit revocation contract. Every allocation edit
creates a monotonically increasing split revision with a new transfer id per
recipient, persists the previous allocation plus its applied timestamp in the split
history, and queues the new revision. Receivers apply only newer revisions; a late
older revision is acknowledged but cannot roll the ledger backwards. This keeps
ACK-loss retries idempotent while making allocations editable. Pending metadata
edits that do not change allocation still inherit into a transfer only before its
first delivery attempt.

Transactions also retain an immutable original capture/creation timestamp separately
from the user-editable transaction date. The editor shows both the current Date and
the Original timestamp.

Networking is DNS-SD/TCP on Wi-Fi; foreground app sessions
send new, never-failed shares immediately, with a periodic WorkManager discovery
window while backgrounded. Failed deliveries retain their payload and error until
explicit Retry. Periodic work, reconnects, new shares and saved-person edits never
clear another delivery's failure. Failed discovery/probes also require Retry, which
is available on People even without an outgoing share. Session/probe failures
persist across process restarts in device-local preferences; only Retry clears
these gates. New peers remain eligible. These local network-service identities and
pause/error state are deliberately excluded from portable backups. Android may defer background work, so same-Wi-Fi delivery
is eventual rather than real-time when both apps are closed.

## 2. Parsing pipeline (deterministic first, LLM fallback)

```
RawMessage
  → Relevance filter      (cheap keyword/sender heuristics: drop OTPs, promos)
  → Dedupe                (hash + fuzzy)
  → TemplateParser        (regex template bank)      ─ hit → ParsedTxn(confidence=HIGH)
  → LlmExtractor          (task finance.extract_txn, ─ ok  → ParsedTxn(confidence=MEDIUM)
                           local-first, sensitive)
  → ReviewQueue           (user resolves; resolution can persist a new template)
```

- **Template bank**: per-sender regex patterns extracting amount, direction
  (debit/credit), merchant/counterparty, account tail (`XX1234`), optional balance.
  Seeded with common Indian bank/UPI formats (HDFC, ICICI, SBI, Axis, Kotak, GPay/
  PhonePe/Paytm UPI notifications); stored in the DB so new templates can be added
  from review-queue resolutions without an app release.
- **LLM extraction** (`finance.extract_txn`): JSON-schema output
  `{amount, currency, direction, merchant, accountTail, isTransaction}` —
  `isTransaction=false` lets the model reject non-transactional messages the
  relevance filter let through. This full-field extractor remains a design sketch;
  the implemented `finance.extract_title` and `finance.categorize` tasks follow
  the selected model (`03-shared-infra.md` §1.4) and never cross-fallback to a
  different provider.
- **Dedupe**: unique index on `sha256(sender + normalizedBody + dayBucket)` kills
  exact re-scans; a fuzzy pass collapses cross-source duplicates within ±3 min.
  With an account tail it matches amount+direction+account; without an account it
  additionally requires compatible normalized-merchant identity so two unrelated
  same-value purchases are not collapsed.
- **Review queue**: anything unparsed or low-confidence. Resolving an item creates
  the transaction and optionally generalizes into a stored template ("apply to
  similar messages").

## 3. Categorization (rules first, selected LLM second, user always wins)

The transaction editor additionally supports user-created labels (for example Gifts),
stored as `Txn.customCategory` with the built-in enum retained for compatibility.
The picker is a dismissible bottom sheet: four most recently used distinct categories
first, remaining labels alphabetical, and case-insensitive substring search that
preserves that order. A final Add new category action focuses the search field;
a new typed label exposes Add “…” beneath matches. Last explicit use is persisted
separately from the transaction date (`categoryUsedAtEpochMs`); older records fall
back to original capture/creation time. Selection becomes durable when the transaction
is saved. Custom labels appear in summaries, filters, rows, backup and shared expenses.

Category taxonomy (fixed enum v1, per the owner's list + standard extras):
`food_delivery, restaurants, groceries, rent, subscriptions, shopping,
cabs_transport, fuel, utilities, entertainment, health, education, personal_care,
transfers, investments, fees_charges, income, other`.

Pipeline per transaction:

1. **`CategoryRule` dictionary** — normalized-merchant → category mappings, seeded
   with obvious defaults (SWIGGY/ZOMATO → food_delivery, UBER/OLA/RAPIDO →
   cabs_transport, NETFLIX/SPOTIFY → subscriptions, …).
2. **Selected LLM** (`finance.categorize`): called **once per unseen merchant**,
   using the app-wide selected model; result is written back into `CategoryRule` with
   `source=LLM`, so LLM cost is one call per new merchant, not per transaction.
3. **User correction** in the UI updates the transaction *and* upgrades the rule to
   `source=USER` (never overwritten by the LLM). Self-improving loop.

`Transaction.categorySource ∈ {RULE, LLM, USER}` is kept for transparency and for a
"re-categorize LLM-tagged items with a better model" bulk action later.

## 4. Data model (`finance.db`)

```kotlin
@Entity data class Account(              // detected from accountTail or user-created
    @PrimaryKey(autoGenerate = true) val id: Long,
    val name: String, val type: AccountType,          // BANK, CARD, WALLET, CASH
    val accountTail: String?, val isArchived: Boolean,
)

@Entity data class Txn(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val accountId: Long?,
    val amountMinor: Long, val currency: String,      // minor units; INR default
    val direction: Direction,                         // DEBIT, CREDIT
    val merchant: String, val merchantNormalized: String,
    val category: Category, val categorySource: CategorySource,
    val occurredAt: Instant, val note: String?,
    val source: TxnSource,                            // NOTIFICATION, SMS, MANUAL
    val rawMessageHash: String?,                      // dedupe anchor
)

@Entity data class RawMessageRecord(...)              // kept for audit/reparse; body stored locally only
@Entity data class MessageTemplate(...)               // regex template bank
@Entity data class CategoryRule(
    @PrimaryKey val merchantNormalized: String,
    val category: Category, val source: CategorySource,
)
@Entity data class ReviewItem(...)                    // pending queue

// Net Worth/Investments and its separate database were removed on 2026-10-07.
```

## 5. Screens

Spends settings > Capture & notifications > Captured notifications lists every body
received from enabled bank/UPI/default-SMS notification sources, including messages
rejected by the detector. It shows source, time, body and tracking status, with Track
as transaction for unprocessed captures and Open transaction for tracked captures.
Explicit tracking bypasses relevance filtering while preserving parser/dedupe/local-AI
behavior. Grouped MessagingStyle/InboxStyle bodies are captured separately. Android
notification access provides no historical SMS inbox backfill.


| Screen | Contents |
|---|---|
| Finance home (entry route) | Selected-month spend total + category breakdown, up to five recent transactions from that same month with day/month shown on each row, pending shared-expense sync |
| Transactions | Reverse-chronological searchable list; Category dropdown on the left and Account dropdown on the right, usable independently or together; day/month shown at the left of every row |
| Captured notifications | Full capture audit, manual Track as transaction, open tracked transaction, clear-history action with count/confirmation |
| Accounts | Detected bank/card accounts; rename from Spends settings |
| Analysis Rules | Read-only format with Edit format, editable AI prompt, all-field defaults, enable/disable/delete, version review |
| People & sharing | Profile, saved people and nearby pairing |
| Spends settings (via `settingsEntries`) | Notification access plus links to Captured notifications, Analysis Rules, Accounts, and People & sharing. App-wide AI provider/model selection stays in general Settings |

Current Spends home intentionally exposes **monthly aggregation only**. The selected
month can be changed with arrows or a horizontal swipe. Category rows are drill-down
controls into the transaction list with that category preselected, and the Recent
transactions card is scoped to the selected month rather than leaking newer/older
rows from another month.

Recent and all transactions share one row layout: the title has its own line, the
category and signed amount sit beneath it, and review/analysis status and split
details have separate lines with space between them. Category, account and search
filters intersect without resetting one another. Account choices use saved names
and tails, include archived accounts for historical spends, and offer **No account**
for unassigned spends. Filters are screen state only; they never alter transactions
or create backup preferences.

The existing weekly range capability is dormant until roadmap P14; do not show a
Week/Month selector before that follow-up. Pending shared-expense delivery belongs on
Spends home, while People & sharing stays focused on profile, pairing, and saved
people.

Dashboard card: current-month spend + tiny category sparkline; tap → finance home.

## 6. MiniApp wiring

- `workers`: `finance.shared-expense-sync` is a bounded periodic fallback for
  queued same-Wi-Fi deliveries; notification capture itself remains push-driven.
- `settingsEntries`: contributes an **Open Spends settings** row in the shell
  Settings page. It opens the feature-owned hub for notification capture,
  captured-message review, Analysis Rules, Accounts and People & sharing.
- `onAppForegroundChanged`: owns nearby discovery/foreground-service coordination;
  `:app` does not inject Finance network services.
- Runtime notification-listener access is requested/explained by Finance's own
  Sources UI. The unused speculative `MiniApp.requiredPermissions` contract was
  removed in PR #99.
- `backupContributor`: domain `finance` v9, including accounts/transactions,
  captured messages/rules, saved people, outbox and replay receipts. Raw message
  bodies make the exported archive sensitive. Analysis rules, versions and applied
  prompt snapshots are included; disposable preview jobs/results are excluded.
- AI routing: categorization/title extraction are `DEFAULT` tasks and honor the
  selected model. There is no automatic provider switch on failure; deterministic
  handling remains the fallback (ADR-003's 2026-10-06 update).

## 7. Testing focus

The parsing pipeline is the highest-value test surface: a fixture corpus of
anonymized real messages per bank/UPI app, asserted through
template-parser → extractor → categorizer as pure-function tests (no Android deps).
Every review-queue resolution that creates a template also appends its message to
the fixture corpus.

Corrections choose their existing owner from the immutable applied snapshot, ignoring
unowned changed fields when exactly one applied rule owns another changed field.
Multiple distinct owners remain ambiguous; a newly matching live rule is not an owner.

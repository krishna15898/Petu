# Feature Spec — Spends (`:feature:finance`)

## Current scope

Spends owns transactions, capture, accounts, categories, reusable analysis rules and
shared expenses. Code/domain identifiers remain `finance`; the user-facing name is
Spends. Net Worth and Investments are retired. Notification access is the only
message ingestion path; no SMS-history permission or alternative sideload flavor.
The editor is the review surface for partial deterministic results and failed AI.
Selected-model AI enrichment is durable and fails fast without provider fallback.
Rules and user data participate in backup. Project status and future proposals live
in Notion; current behavior follows below.

## Capture and state invariants

The durable #97 split model remains, but transport/pairing is hardened:

- every installation now owns a persistent P-256 identity key protected through
  `:core:security`;
- discovery advertises the public key; saving a person pins that key, and a later
  device-id/name collision cannot silently replace it;
- the pairing UI identifies nearby profiles by name and photo; it does not display
  a security fingerprint;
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

## Durable AI enrichment

The effective Spends model is pinned for each job. ChatGPT now uses API-key access
in settings; account sign-in controls are removed (ADR-011). Legacy/restored account
selections remain explicit and never switch to API billing automatically. All failures
stop immediately, including network/auth/plan failures; deterministic transaction
fields remain available with a saved specific explanation and explicit Retry icon.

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
  failure leaves deterministic data intact and exposes an accessible Retry icon;
  home/list rows and the editor show the saved provider guidance rather than only
  a generic analysis-failed label;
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
| `NotificationListenerServiceImpl` | Captures notifications Android exposes from every other app, including currently active notifications when the listener connects. Petu's own progress/backup notifications are excluded to prevent feedback loops. Capture is local; the editable Tracked apps preferences gate automatic spend creation and AI, not history. No READ_SMS or dismissed-notification/inbox backfill is used. Both posted callbacks and reconnect snapshots require current versioned all-app consent, in addition to Android Notification Access. Legacy consent/history/access alone cannot grant the expanded scope; upgrade and older backup imports pause capture until the user accepts the current disclosure in Spends settings. The concise disclosure explains all-app access, local history, encrypted backups and the online-AI transaction-text exception. Permission changes never grant consent implicitly. |
| Manual entry | In-app form; also the output of the review queue. |

`SmsInboxSource`/`READ_SMS`/the `petuFull` build flavor existed briefly (ADR-005)
and were removed (ADR-009) - two APKs to maintain plus Google Play Protect blocking
the sideloaded build on-device (independent of Play Store review) cost more than
the historical-backfill capability delivered.

### Tracked apps and local notification history

Spends settings > Tracked apps lists recognised finance apps, the default SMS app,
and user-added apps. Checkboxes enable/disable automatic spend consideration; Add
another app opens a searchable multi-app picker. App discovery uses visible launcher
apps and observed notification sources, without QUERY_ALL_PACKAGES. Android exposes
no reliable finance category: known finance packages and conservative readable-label
keywords seed editable defaults. Explicit choices override every default, including
SMS. Newly installed recognised finance apps get the default unless overridden.

Every other app's notifications remain in captured history locally. Unselected
sources use IGNORED_APP_NOT_TRACKED and stop before rule lookup, AI or spend creation;
manual Track is an explicit override. Enabling an app does not replay history or
failed analyses. Linked/deleted/failed capture dedupe semantics remain unchanged.
Currently active notifications can be captured on listener reconnect; dismissed older
notifications and SMS inbox history remain unavailable. Missing notification text is
shown honestly rather than invented. Notification text from enabled sources reaches
an online model only through the disclosed automatic-analysis path.
Bodyless events use Android's stable notification key plus exact posting time for
deduplication, so distinct unavailable-text notifications survive while reconnects
of the same event stay deduplicated. The key is hashed, never shown as message text.

Captured notifications has App and Status filters alongside month and text search.
App is a multi-select limited to sources present in captured history; no selected apps means all apps.
App and Status share one compact row. Month, filters and search collapse as the list
scrolls down and progressively reappear on upward scrolling, even deep in the list.
Status offers All, Tracked (linked to a saved transaction), and Not tracked
(including deleted links, failures and ignored messages). Filters survive screen
recreation/paging, retain exact source identity and do not conflate equal app labels.
The list is newest first across apps, with record ID descending for equal timestamps;
each card retains the human-readable app name. Messages ignored because their app
was untracked offer **Track app** and **Track transaction** in one spaced row.
The app action saves the same
tracked-app preference used in Settings, applies only to future captures and never
replays old messages or calls AI. Once enabled, the old message remains individually
untracked and its app-enable shortcut disappears. Failed preference writes preserve
the history and allow an explicit retry.

App labels are resolved from Android, retained in capture records and used instead
of the old generic SMS caption. An unavailable/uninstalled package may retain its
last known label. Tracked package/name/enabled overrides are portable user settings
in Finance backup v11, with automatic backup requests at their mutation boundary.
Older archives omit overrides and use the current device's editable defaults.
Captured history (including unselected apps) is part of the user's chosen backups.

### Notification retention

Raw captured-notification history keeps the last 30 days by default in this release.
A daily local maintenance worker and listener reconnect prune expired audit rows.
Expired active notifications are not recaptured. Export omits expired captures and
import applies the current retention window even to older archives. Transaction
rows, original source-message snapshots, rules and split history are independent
and remain until explicitly deleted. Existing exported backup copies are not erased.
Cleanup respects the backup restore gate and never retries failed analysis or sync.
Approximate transaction matching and exact-event replay protection remain enabled.

### Foreign-currency capture

The transaction parser recognizes common explicit currency prefixes/symbols in
addition to INR (currently SGD, USD, EUR, GBP, AED and THB). A captured foreign
amount is converted to INR paise using Frankfurter's rate endpoint for the
transaction's stated date (or notification date when no date was parsed). Only the
currency pair/date is sent to that rate service; the notification body never leaves
the device for conversion. `Txn.amountMinor`/`currency` remain INR for summaries
and splitting, while `sourceCurrency` + `sourceAmountMinor` preserve what the
notification actually said. Rates and amounts use exact decimal arithmetic with
half-up rounding to paise; invalid currency pairs/rates, HTTP failures and
out-of-range results return no converted amount. Cancellation propagates without
another request. The privacy policy, capture consent, tracked-app settings,
walkthrough and About disclose the date/currency lookup and connection metadata,
including when local AI is selected. If the rate lookup fails, the transaction stays in
review with the original foreign amount visible so the user can enter INR manually.
A failed conversion does not use the zero review placeholder for approximate
transaction matching; matching of known amounts and exact captures remains active.
The editor labels the retained foreign amount **Original:** and keeps **enter the
INR amount** guidance until a positive INR value is supplied, including during
manual entry.

### Remembered corrections and Analysis Rules

Saving a correction to a captured, non-shared spend saves that spend first, then
offers **Use this correction for similar messages?** by default. **Just this spend**
creates no rule. The optional **Don't show this again** checkbox remembers a global
opt-out from these automatic prompts when either action is chosen or the dialog is
dismissed. An unchecked checkbox leaves the prompt enabled. The choice survives
restart and Finance backup/restore, requests automatic backup, and never disables
existing rules or manual creation under **Spends settings → Analysis Rules**.
Failure to save the choice keeps the already-saved spend and the prompt, with an
explicit retry message. **Review rule** still opens the requested editor even when
the checkbox is checked. The reusable-rule editor contains its name,
read-only message format, an **Edit format** button and the full editable AI prompt.
The full-screen editor returns through **Back** and cannot be dragged down or dismissed by tapping outside. Back while typing
clears focus and closes the keyboard, keeping the rule editor open. Account corrections can be reviewed as a fixed account mapping for future matching messages. Notes/date edits,
manual entries and shared ledger edits are one-off; an amount correction is
learnable only when it uniquely identifies a currency amount in the source message.
Category edits no longer silently update the merchant cache.

Accounts can be created directly from the transaction Account dropdown, with a name and account type. The rule editor offers an optional Account selector and prefills it when the reference transaction has an account. A standalone `Account: Swiggy Money` prompt line also applies to future captures when exactly one active account has that name (case-insensitive). Saving the rule binds that account by ID. Choosing Read from message clears the override. Mappings use stable account IDs, survive account renames and encrypted backups, and apply deterministically before AI without sending the account ID to the model. Both parsed and unparsed captures receive the valid mapping before analysis is queued. Archived or missing mappings are ignored; only normal parsed-account matching can choose an account.

The rule editor keeps validation feedback with its Save action. Fields scroll within the fixed page so an invalid Save explains the error without losing the draft. It shows only the latest rule settings, with no version-history or restore controls. Immutable versions remain stored and included in backups.

**Spends settings → Analysis Rules** supports creating, editing and deleting
rules. Search filters the list by rule name or message format, ignoring case.
Previously disabled rules remain inactive until the user explicitly saves an
edit. Saving a rule applies it to future matching messages. The prompt explains how future matching
messages are classified. New rules and explicitly edited rules use format matching
across senders/source apps and may change title, category, amount and type. The
editor has no scope, sender/source, field-selection, editable-example, preview-test or priority
controls. Legacy conditions/field selections continue to work until the owner
explicitly saves an edit; immutable history and applied snapshots are unchanged. Rule changes apply to future captures and do not reprocess history.
The existing full-backup restore replaces the dataset, including rules and history;
there is no separate partial-rule import or historical bulk rewrite.

**Add rule** opens a searchable message chooser, with newest messages first and
older pages loaded as the user scrolls. It includes retained captured notifications
and older original messages kept with saved transactions, without duplicating an
available capture. It does not read the phone's SMS inbox or extend raw-message
retention. **Create blank rule** keeps manual creation available.

Selecting a message locally fills an unsaved rule's name, message format and
starting prompt, using the saved transaction's current title/category/type when
available and deterministic parsing otherwise. Changing amounts and references
remain placeholders; no sample amount is fixed in the prompt. Selection makes no
AI call, creates no spend and does not save or apply a rule. The user reviews and
edits the draft before Save. The editor shows a copyable, read-only **Original
message** reference for message-based rules, including saved rules. That reference
uses the existing backed-up example field; it does not add a new archive format.
Existing user-written prompts are never regenerated by browsing messages.

**Create analysis rule** on a saved local transaction opens the same editor with
a fresh draft based on the saved transaction and its original message. Without
an original message, the user provides the message format. Saving applies the
new rule to future matching messages and leaves the existing transaction intact.

Compact rule rows show the name and up to two lines of message format, with
Edit and Delete icon buttons on the trailing side. The editor shows the full
format, and deletion asks for confirmation.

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
The relevance filter rejects OTP-only notifications and authorization/payment
requests. If an OTP-bearing notification also confirms exactly one completed
debit or credit with an explicit positive currency amount, it tracks that event.
Its completed amount and direction take precedence over a separate OTP/request
amount; the full original message and applied rule snapshot are retained. Negated,
future, conditional and multiple completed events remain conservative in the
capture audit, where explicit Track as transaction still bypasses relevance.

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
The Enabled row is center-aligned; Save uses a full-width shared action pill, and Back returns from the full-screen editor.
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
shows the rule name and immutable settings snapshot without a revision number even after the current rule is edited or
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
to each applied rule snapshot without displaying its stored version.

### Shared expenses with saved people

Spends home shows a Pending sync button with the number of transactions, rather than individual delivery rows. The destination groups positive, current recipient shares by transaction and opens the original ledger entry across all months. Zero-share and superseded positive deliveries are omitted from the visible list/count, while clearing payloads remain stored for delivery and explicit Retry. The destination retains Retry even when only invisible clearing work remains. Clicking the monthly total opens all categories with nonzero totals for that selected month; category rows open their transactions.

Spends can split a **debit** with Petu users without accounts, phone contacts, or a
cloud service. Each installation owns a random app-generated device ID (never a
phone model or MAC address) plus an optional local username/profile thumbnail. A
nearby encounter is remembered in `saved_people`; the user can assign a private
nickname such as “Rahul's iPhone”. Changing between Wi-Fi and Bluetooth, switching networks or editing a profile
does not change the saved installation ID.

A split is a durable ledger operation, not a best-effort network copy. Choose
Equally, Custom amounts or Percentages in a full-width shared dropdown;
place amount and percentage fields below participant identity so names remain readable
on narrow screens and at larger font sizes;
editing an existing split offers its supported amount/percentage modes in the
same control. The selector stays readable on narrow screens and with larger text.

The sender allocates the original amount into integer-paise shares (equal by default, by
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

The sender may edit **percentages or exact amounts**, including zero shares, and
uncheck any participant (including themselves) to remove that person. At least one
person must remain selected. Amount mode auto-fills the last selected participant;
all shares stay non-negative and total the original expense. Unchecking redistributes
the full total among the remaining people; zero percent does not uncheck a person.
A removed participant stays as an excluded zero-share entry in the revision payload
and history, but is omitted from the current participant summary. The sender queues
that zero-share revision for every original recipient, including removed people, so
their existing transaction is cleared to zero instead of retaining an old expense.
If the recipient has never received that group, a removal is acknowledged without
creating a transaction. Durable receipt metadata retains the received revision and
sender, preventing a delayed original from creating the expense later; a genuinely
newer re-addition can create it. Receipt metadata survives backup and ledger deletion. Upgrades and older-backup
imports hydrate the matching latest legacy receipt while its transaction still
exists, before any replacement can discard that ledger snapshot.
Later edits stop sending to excluded people; an outstanding removal keeps its exact
payload and failed state until explicit Retry, rather than sharing future changes.
The editor includes all saved people, so the sender can add new participants, reselect previous ones or remove current ones. A zero amount/percentage removes the participant. Current revisions contain at most seven active peers plus the sender and up to seven newly removed clearing recipients; older exclusions remain in history and their own pending payloads instead of accumulating indefinitely. Receivers accept changing membership only from the same approved sender with revision/replay checks. Updated peers are required for membership edits. The main transaction page and row show only current positive shares, hide the split summary when no peer has a positive share, and never render split history; immutable revisions remain in the database/backup. Save transaction precedes Split with people/Edit split, followed by Add note. Old payloads default to included, and that default is
omitted from encoding so legacy replay digests remain unchanged. Zero/removal
revisions require updated peers; incompatible peers fail without reallocating shares.
Every allocation or inclusion edit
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

Spends registers its `split` adapter with the common
[nearby transport](../03-shared-infra.md#shared-people-and-nearby-transport).
Finance retains its atomic ledger/outbox/receipt operations and unchanged v3 wire
compatibility. Failed split deliveries retain their exact payload and error until
explicit Retry, which can use another eligible route. New shares, a radio change
and saved-person edits do not clear that failure.
Android may defer background discovery, so delivery is eventual when both apps
are closed. People & sharing is common to all mini-apps.

### Settlements

Below Pending sync, **Pending settlements** opens lifetime unpaid balances per
friend. Outgoing shares contribute what the friend owes and incoming shares
contribute what the user owes the payer. Each row shows the net INR amount,
payment direction and split count below the friend's name. Tap the row or its
chevron to show or hide the transactions and amounts beneath the summary in
the same card. Only one pending balance expands at a time. Pending deliveries count when their share
is present in this device's ledger. A zero net can still clear offsetting shares.

Confirming **Mark as settled** records the reviewed shares atomically after
checking the balance remains current. It records an exchange that already
happened outside Petu. Settlement records are local, do not change spending
totals, and are included in encrypted backups. Each friend's recorded share is
keyed by split group ID, so new expenses start the next balance regardless of
the entered transaction date. A later split edit contributes only the change
from that friend's last settled amount. Settlement history keeps its original
amount and breakdown. Undo is available for the latest settlement per friend.

## Deferred budgets

No budget controls, summaries or progress appear in the current app. Category-wise
budgets are deferred. Preserve existing monthly-budget preference data and its
backup/import compatibility from earlier prereleases; no upgrade clears it.

## 2. Parsing pipeline

The implemented capture path parses currency amounts, debit/credit keywords,
merchant text, account tails and dates locally, applies fixed directives from enabled
matching analysis rules, then saves a transaction before background AI runs. Without
an analysis rule, AI changes the title and only an unresolved Other category without
a cached mapping. A matching rule can change its selected title/category/amount/direction
fields; fixed directives override AI proposals, and an amount must be present in the
new message. Account, date, note and original message are outside this AI result.
Failures preserve parsed values. Explicit editor saves invalidate an older job, and
live results preserve unsaved drafts. The spend badge and applied-rule details show
the rule name without a revision number; stored capture snapshots/history remain intact.
Captured currency amounts convert directly to exact integer minor units. Values
outside the stored signed 64-bit range are rejected rather than rounded or saturated;
no floating-point conversion may lose paise. Unsupported fractional-paise or
exponent-form amounts cannot be tracked by matching just a numeric prefix. An invalid balance does not discard an
otherwise valid spend.
Recognised balance and available-limit amounts never become the transaction amount,
regardless of their position in the message. Multiple unexplained currency amounts
keep a medium-confidence result for user review rather than a high-confidence guess.

The following full-field extractor is a historical design sketch, not the active
capture pipeline:

```
RawMessage
  → Relevance filter      (drop OTP-only/request messages and promos)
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
  exact text re-scans; bodyless events use the notification identity described above
  without changing existing text hashes. A fuzzy pass collapses cross-source duplicates within ±3 min.
  With an account tail it matches amount+direction+account; without an account it
  additionally requires compatible normalized-merchant identity so two unrelated
  same-value purchases are not collapsed.
- **Review queue**: anything unparsed or low-confidence. Resolving an item creates
  the transaction and optionally generalizes into a stored template ("apply to
  similar messages").

## 3. Categorization (rules first, selected LLM second, user always wins)

The transaction editor additionally supports user-created labels (for example Gifts),
stored as `Txn.customCategory` with the built-in enum retained for compatibility.
Open **Spends settings → Spend categories** to add, rename or remove picker
labels, including built-in and previously used categories. The pencil opens
the current name for editing. Saving replaces the picker label in one update.
The trash icon asks for confirmation before hiding a label. Both actions preserve
historical transactions, reports and rules. Adding a hidden name makes it
selectable again. Settings and the editor share this list. Adding a label in
the editor makes it available immediately. History filters include categories
still used by saved transactions.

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
   using the Spends model; result is written back into `CategoryRule` with
   `source=LLM`, so LLM cost is one call per new merchant, not per transaction.
3. **User correction** in the UI updates the transaction *and* upgrades the rule to
   `source=USER` (never overwritten by the LLM). Self-improving loop.

`Transaction.categorySource ∈ {RULE, LLM, USER}` is kept for transparency and for a
"re-categorize LLM-tagged items with a better model" bulk action later.

## 4. Data model (`finance_database`)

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

// Net Worth/Investments and its separate database were removed.
```

## 5. Screens

Spends home observes the shared local-day source. A month rollover or time-zone
refresh changes the totals query, header and recent-transaction range together;
results from the previous query cannot update the newly selected month's totals.
Swipe a recent transaction or a transaction in History left to open the delete
confirmation. The row also offers a Delete transaction accessibility action.
Cancel keeps the transaction. Confirm removes it from Spends and its totals.
Long-press selection in History continues to support bulk deletion.

Spends settings > Captured notifications shows a newest-first list with each source
app's human-readable label, including apps excluded from automatic spend tracking
and messages rejected by the detector. It retains source package identity for
filtering, search, time, body and tracking status, with Track transaction for
unprocessed captures and Open transaction for tracked captures.
Deleting a tracked transaction keeps its captured source body and old link as a
replay tombstone. Backups retain the original stored audit status and link; the
audit marks the message **Not tracked** when the linked transaction is absent.
The capture follows the same 30-day retention window. It offers **Track again**,
and repeated automatic delivery does not recreate the transaction.
Only explicit Track again runs the normal parser and current rule selection to
create or match a transaction and replace the link. A new transaction pins the
current matching rule versions; retracking does not rewrite existing applied
snapshots or rule history. A stale notification or direct link to a missing
transaction shows a terminal Deleted transaction view with Back.
Automatic tracking normally requires an enabled source app and a relevant completed
payment message. Anchored bank “Sent Rs…” debits qualify; OTP-only, authorisation,
pending and promotional messages do not. **Track transaction** asks for **This
message** or **Future matches**. The latter tracks this message and saves a
source-package-scoped normalized format; future matching notifications bypass the
app/relevance gates but still require notification-capture consent and the normal
parser, dedupe and AI policy. Amounts, dates, references and recipients are read from
each new body. Old captured history is never replayed. Saved formats are removable
in Tracked apps and included in encrypted backup (finance payload v13).
Explicit tracking bypasses relevance filtering while preserving parser/dedupe/local-AI
behavior. Grouped MessagingStyle/InboxStyle bodies are captured separately. Android
notification access provides no historical SMS inbox backfill.


| Screen | Contents |
|---|---|
| Finance home (entry route) | Selected-month spend total + category breakdown, up to five recent transactions from that same month with day/month shown on each row, pending shared-expense sync |
| Transactions | One selected month of reverse-chronological history; searchable list with Category on the left and Account on the right, usable independently or together; day/month shown at the left of every row |
| Captured notifications | One selected month, app and tracked/untracked filters, newest first; manual Track transaction and open tracked transaction; no Clear history action |
| Accounts | Detected bank/card accounts; rename from Spends settings |
| Analysis Rules | Full-screen current-rule editor with Back, read-only format and Edit format, editable AI prompt and all-field defaults; edit and delete actions in the list |
| People & sharing | Profile, saved people and nearby pairing |
| Spends settings (via `settingsEntries`) | One group containing Notification access, Captured notifications, Analysis Rules and Accounts directly on main Settings; the standalone page retains a common People & sharing shortcut. App-wide AI selection stays in general Settings |

Current Spends home intentionally exposes **monthly aggregation only**. The selected
month can be changed with arrows or a horizontal swipe. Category rows are drill-down
controls into the transaction list with that category preselected, and the Recent
transactions card is scoped to the selected month rather than leaking newer/older
rows from another month. Both category drill-down and **View all** open history at
the month currently displayed on Home.

History entered without a month starts at the current month. A Home drill-down seeds
Transactions with its absolute month; an already restored history month takes
precedence over that entry seed. Transactions and Captured notifications retain
their absolute selected month and search input in navigation saved state through
rotation and process recreation. Transactions also retain the chosen category and
account filters, including an explicitly cleared category and **No account**.
Transaction selection is not restored. Their month headers share the calendar month
control and accessible arrows. A physical swipe left opens the next month; right opens the previous, including in RTL. Spends home uses the same swipe direction while retaining its
current-month navigation boundary. Each history page stops at that month's start
rather than continuing into older months. Transactions use their occurrence time;
captures use their posting time. Month boundaries follow the device time zone, with
the first instant included and the following month's first instant excluded.
Changing the page retains search and filter inputs, resets the page scroll position,
and clears transaction selection so an off-page row cannot be deleted accidentally.
Search, category and account filters apply only within the selected month; matching
records from another month stay on that month's page.
Captured records remain available for source review and explicit retracking; the UI
does not offer to clear their history. Import still replaces the audit with the
archive's audit records.

Recent and all transactions share one row layout: the title has its own line, the
category and signed amount sit beneath it, and review/analysis status and split
details have separate lines with space between them. Category, account and search
filters intersect without resetting one another. Account choices use saved names
and tails, include archived accounts for historical spends, and offer **No account**
for unassigned spends. Category route arguments initialize a new history entry once;
returning from an editor keeps any filter the user subsequently chose. Filter fields
wrap into separate rows when the viewport or text size cannot fit both. Filters are
screen state only; they never alter transactions or create backup preferences.

The existing weekly range capability is dormant until roadmap P14; do not show a
Week/Month selector before that follow-up. Pending shared-expense delivery belongs on
Spends home, while People & sharing stays focused on profile, pairing, and saved
people.

Dashboard card: current-month spend + tiny category sparkline; tap → finance home.

## 6. MiniApp wiring

- Nearby discovery and bounded periodic work belong to `:core:sharing`;
  notification capture remains push-driven.
- `settingsEntries`: contributes the feature-owned Notification access,
  Captured notifications, Analysis Rules and Accounts group directly to main
  Settings. Capture and data controls share one card, without separate headings.
  Permission/consent handling remains in Finance. Its standalone settings page
  reuses the group and retains a shortcut to common People & sharing.
- Finance supplies a `NearbyDomainAdapter` for splits; the shell supplies
  foreground state to the common runtime without injecting Finance services.
- Runtime notification-listener access is requested/explained by Finance's own
  Sources UI. The unused speculative `MiniApp.requiredPermissions` contract was
  removed in PR #99.
- `backupContributor`: domain `finance` v11, including accounts/transactions,
  captured messages/rules, saved people, outbox and replay receipts. Raw message
  bodies make the exported archive sensitive. Analysis rules, versions and applied
  prompt snapshots and tracked-app choices are included; disposable preview jobs/results are excluded.
- AI routing: categorization/title extraction are `DEFAULT` tasks and honor the
  selected model. There is no automatic provider switch on failure; deterministic
  handling remains the fallback (ADR-003's update).

## 7. Testing focus

The parsing pipeline is the highest-value test surface: a fixture corpus of
anonymized real messages per bank/UPI app, asserted through
template-parser → extractor → categorizer as pure-function tests (no Android deps).
Every review-queue resolution that creates a template also appends its message to
the fixture corpus.

Corrections choose their existing owner from the immutable applied snapshot, ignoring
unowned changed fields when exactly one applied rule owns another changed field.
Multiple distinct owners remain ambiguous; a newly matching live rule is not an owner.

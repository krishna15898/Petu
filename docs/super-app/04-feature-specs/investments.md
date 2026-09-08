# Feature Spec — Investments (`:feature:investments`)

Net worth tracking: assets (bank balance, FD, mutual fund, stock) minus liabilities
(loans, credit cards, EMIs). A fully independent mini-app from Spends
(`:feature:finance`) — own database, own notification-listener capture, own template
bank — see ADR-010 for why, given the two features look similar on the surface.

> **Implementation status**: all six planned PRs are landed - schema + repository
> (PR1), manual UI + dashboard card + backup contributor (PR2), the FD-accrual
> worker (PR3), the deterministic parsing pipeline (PR4), notification-listener
> ingestion (PR5), and Pending Matches + Sources screens (PR6). **The mini-app is
> live in the running app** with a complete manual-or-automatic net-worth loop:
> confidently-parsed messages apply themselves silently, ambiguous ones surface in
> the Pending Matches screen (reachable from the home screen's top bar) to be
> matched, added as new, or dismissed, and notification access is requested through
> the same shared permission UI every other special-access mini-app uses. What's
> left is entirely verification, not code - see §7 and `PROGRESS.md`'s Investments
> entry for exactly what's still unconfirmed (no on-device pass exists in this
> sandbox, and the template bank's regex shapes are still illustrative).

## 1. Scope decisions

Net worth = assets minus liabilities (every competitor researched - INDmoney,
Kuvera, ET Money, Zerodha Console, Money View, Empower, Kubera/Monarch Money -
defines it this way; a v1 without liabilities would just be an asset tracker).
Performance is a simple gain/loss (`currentValueMinor − totalInvestedMinor`), not
XIRR/CAGR - no per-purchase cash-flow ledger. `Instrument.totalInvestedMinor` is one
manually-maintained running total, bumped either by the user directly or by a
confidently-matched parsed purchase (§3). Four asset types for v1 -
`BANK_BALANCE`/`FD`/`MUTUAL_FUND`/`STOCK` - no EPF/PPF/NPS/gold/real estate/crypto.
INR-only, no multi-currency. See ADR-010 for the module-independence decision itself.

## 2. Data model

```kotlin
enum class InstrumentType { BANK_BALANCE, FD, MUTUAL_FUND, STOCK }
enum class LiabilityType { LOAN, CREDIT_CARD, EMI }
enum class CompoundingFrequency { MONTHLY, QUARTERLY, SEMI_ANNUALLY, ANNUALLY }
enum class OwnerType { INSTRUMENT, LIABILITY }
enum class ValueSource { MANUAL, PARSED, COMPUTED }

@Entity data class Instrument(              // single-table, enum-discriminated
    id: Long, type: InstrumentType, name: String,
    currentValueMinor: Long, totalInvestedMinor: Long,
    isArchived: Boolean, note: String?, lastUpdatedAt: Instant, lastUpdateSource: ValueSource,
    // BANK_BALANCE: accountTail
    // FD: principalMinor, interestRateBp, startDate, maturityDate, compounding
    // MUTUAL_FUND / STOCK: identifier, unitsMicro (informational only, no v1 NAV/price lookup)
)

@Entity data class Liability(
    id: Long, type: LiabilityType, name: String, outstandingBalanceMinor: Long,
    isArchived: Boolean, note: String?, lastUpdatedAt: Instant, lastUpdateSource: ValueSource,
    accountTail: String?, originalPrincipalMinor: Long?, interestRateBp: Int?, dueDate: LocalDate?,
)

@Entity data class ValuationSnapshot(       // net-worth time series, both owner tables
    id: Long, ownerType: OwnerType, ownerId: Long, date: LocalDate, valueMinor: Long, source: ValueSource,
)
```

**Current net worth** = `SUM(Instrument.currentValueMinor WHERE !isArchived) −
SUM(Liability.outstandingBalanceMinor WHERE !isArchived)`, computed live off the two
mutable tables — never off `ValuationSnapshot`, which exists purely to feed a
historical chart. A `CapturedMessageRecord` table (ingestion audit/dedupe, mirroring
finance's `RawMessageRecord`) landed in PR5 alongside the ingestion pipeline itself,
via `MIGRATION_1_2` - not part of the v1 schema.

## 3. Ingestion (fully landed, PR4 + PR5 + PR6)

Own copies of finance's already-generic pipeline pieces: `RawMessage`,
`MessageHasher`, `InvestmentsRelevanceFilter`, `InstrumentNameNormalizer` (PR4);
`InvestmentsNotificationSenderAllowlist`, `InvestmentsNotificationListenerAccess`,
`InvestmentsNotificationListenerServiceImpl`, and `InvestmentsConsentState` (PR5) -
all independent, not shared (ADR-010). The listener reads the same two sources
finance's own listener does: an illustrative broker/AMC/bank package allowlist, and
whatever the current default SMS app is. No `:core:ai` dependency anywhere in this
pipeline; v1 is fully deterministic.

`InvestmentMessageTemplate`/`InvestmentMessageTemplates`/`InvestmentsTemplateParser` (PR4,
fully unit-tested) extract a `ParsedInvestmentMessage` - a sealed interface with
three shapes (`BankBalanceUpdate`, `LiabilityBalanceUpdate`, `InstrumentPurchase`),
unlike finance's single flat `ParsedTxn`, since these route to structurally
different outcomes. A bank/liability balance message with no extractable
account-tail digits produces nothing at all (there's no way to know which
instrument/liability it belongs to); a purchase confirmation with no extractable
identifier still parses at `ParseConfidence.MEDIUM` (there's a real amount, it just
can't be auto-matched).

`InvestmentsIngestPipeline` (PR5) implements the matching policy below in full,
including the cross-source dedupe check, and is unit-tested with a fake repository
(`InvestmentsIngestPipelineTest`, 13 cases) the same way finance's `IngestPipeline`
is - `process(message)` is pure orchestration over `InvestmentsRepository`, no
Room/Android dependency.

Matching policy (landed, PR5):

| Message kind | Confident match on an existing owner | No confident match | Never-seen identifier |
|---|---|---|---|
| Bank balance (by `accountTail`) | Overwrite `currentValueMinor`; append `PARSED` snapshot | — | Auto-create a `BANK_BALANCE` instrument |
| Liability statement (by `accountTail`) | Overwrite `outstandingBalanceMinor`; append `PARSED` snapshot | — | Auto-create a `Liability` |
| MF/stock purchase (by normalized `identifier`) | Bump `totalInvestedMinor` (after a ±3-minute cross-source dedupe check against `CapturedMessageRecord`) | File as a pending match | Do not auto-create - file as a pending match |

An overwrite always appends a `ValuationSnapshot` even when the parsed value exactly
matches the existing one (so the daily time series still gets a point), but skips
the redundant `Instrument`/`Liability` row update itself in that case. The
±3-minute dedupe window is checked against the *new* message's own `postedAt`, not
the first message's, so two real, distinct purchases of the same amount more than
three minutes apart are never collapsed into one.

FD messages are relevance-recognized but not structurally parsed - FD's defining
fields (principal/rate/dates) stay manual-entry-only; only its *value* is automatic,
via the accrual worker (§4). An "EMI debited" message with no stated running balance
is not actionable (computing balance by amortization is out of scope). EPF is out of
scope entirely for v1 - not an ingestion target, not an instrument type.

**PR6 closed the loop**: `InvestmentsSourcesScreen` gates notification access behind
a one-time consent dialog (own copy, no AI mention - v1 has no categorization step
to route anywhere) and can clear the captured-message audit trail; every
`PENDING_MATCH` record shows up in `InvestmentsPendingMatchesScreen`, re-parsed on
demand from its stored raw fields rather than persisting the parse separately (safe
since `InvestmentsTemplateParser.parse` is pure - it reproduces exactly what the
pipeline saw). Since balance updates never actually reach `PENDING_MATCH` (both
auto-create/overwrite unconditionally), only unmatched `InstrumentPurchase` parses
carry enough of a hint to offer "match existing" (bumps a chosen instrument's
`totalInvestedMinor`) or "add as new" (prefills the instrument editor); a totally
unparsed message only offers "Dismiss". Both manual resolutions write the same
`CapturedMessageStatus.APPLIED` result fields the automatic pipeline would have.

## 4. FD accrual worker (PR3, landed)

Daily `WorkerRegistration(uniqueName = "investments.fd-accrual", ...)`
(`"finance.fd-accrual"` is a separate, still-unbuilt name reserved in `finance.md` -
deliberately distinct). Compound-interest formula, actual/365 approximation, value
freezes at `maturityDate`. The instrument editor makes `currentValueMinor` read-only
for FD type once this lands, since the worker owns that field.

## 5. Screens

| Screen | Contents | Status |
|---|---|---|
| Investments home (entry route, "Net Worth") | Net-worth headline, asset/liability subtotals, instrument + liability lists | PR2, landed |
| Instrument editor | Type dropdown, name, invested/current value, type-conditional fields | PR2, landed |
| Liability editor | Type dropdown, name, outstanding balance, type-conditional fields | PR2, landed |
| Pending matches (via top-bar icon) | Unmatched parsed messages → match to existing / add as new / dismiss | PR6, landed |
| Sources (via top-bar icon) | Notification-access row + consent, clear captured message history | PR6, landed |

Dashboard card: "Net Worth" label + current number, reusing `FinanceDashboardCard`'s
hand-rolled bar visual rather than a new charting dependency.

## 6. MiniApp wiring

`id = "investments"`, `displayName = "Net Worth"`, `order = 5`. `workers`:
`investments.fd-accrual` (PR3). `requiredPermissions` (landed, PR6):
`NOTIFICATION_LISTENER` special access only - no `POST_NOTIFICATIONS` (v1 has no
posted-notification use case; the pending-matches nudge is a top-bar icon on the
home screen, not a system notification). `backupContributor`: domain `investments`,
v1 = `{instruments, liabilities, valuationSnapshots}` (PR2), v2 (landed, PR5) adds
`capturedMessages`.

**Correction from `00-overview.md`'s "add mini-app" checklist**: the dashboard card
and Apps-grid tile are *not* registry-driven despite that doc's "no shell edits"
claim - `AppNavHost.kt`, `DashboardScreen.kt`, and `AppsScreen.kt` each hand-wire
every mini-app by name. PR2 added the mechanical per-app wiring these three files
needed (a `registry.byId("investments")` lookup, an `onNavigateToInvestments`/
`investmentsDashboardCard` parameter, an `AppIconTile`), following the exact
existing pattern each prior mini-app already established.

## 7. Testing focus

Pure-function and fake-repository unit tests only, matching this repo's convention
(no Robolectric/instrumented tests): `FdAccrualCalculator` known-answer tests per
compounding frequency plus a post-maturity-freeze case; `InvestmentsRelevanceFilter`/
`InstrumentNameNormalizer`/`InvestmentsTemplateParser` fixture tests (flagged risk:
template shapes need real redacted sample messages before being trusted, same
caveat finance's own template bank started with); `InvestmentsIngestPipelineTest`
(a `FakeInvestmentsRepository`, mirroring finance's `IngestPipelineTest` shape)
covering the full matching-policy table plus both dedupe paths - exact-redelivery
(`contentHash`) and cross-source-within-the-window (`findRecentAppliedMessage`),
including one case just outside the ±3-minute window to prove it's a real boundary
rather than an unconditional dedupe. Neither database migration (v1→v2, PR5) has a
local-migration-test precedent in this repo - a manual install/inspect pass is the
verification path, same as finance's, and still outstanding for both. PR6 added no
new tests - it's Compose/ViewModel wiring over already-tested parsing and repository
logic (re-parsing on demand, resolving a `CapturedMessageRecord`), the same category
of change PR2 shipped with zero tests for the same reason.

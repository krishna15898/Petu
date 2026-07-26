# Feature Spec — Investments (`:feature:investments`)

Net worth tracking: assets (bank balance, FD, mutual fund, stock) minus liabilities
(loans, credit cards, EMIs). A fully independent mini-app from Spends
(`:feature:finance`) — own database, own notification-listener capture, own template
bank — see ADR-010 for why, given the two features look similar on the surface.

> **Implementation status**: PR1 (schema + repository), PR2 (manual UI, dashboard
> card, backup contributor), PR3 (FD-accrual worker), and PR4 (parsing pipeline) are
> landed - **the mini-app is live in the running app**, reachable from the dashboard
> and Apps grid, and FD values now update automatically. The §3 parsing pipeline
> below is fully unit-tested but **not yet wired to any live capture path** - that's
> PR5. Bank balance, liability balances, and mutual fund/stock purchases are still
> fully manual until then. PR6 (Pending Matches + Sources screens) remains after
> that. See `PROGRESS.md`'s Investments entry for the full PR sequence and status.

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
finance's `RawMessageRecord`) arrives in PR5 alongside the ingestion pipeline itself,
not in the v1 schema.

## 3. Ingestion (parsing landed PR4; wiring to a live source is PR5)

Own copies of finance's already-generic pipeline pieces: `RawMessage`,
`MessageHasher`, `InvestmentsRelevanceFilter`, `InstrumentNameNormalizer` (all
landed, PR4) - independent, not shared (ADR-010). A sender allowlist and
`NotificationListenerServiceImpl` remain PR5. No `:core:ai` dependency anywhere in
this pipeline; v1 is fully deterministic.

`InvestmentSmsTemplate`/`InvestmentSmsTemplates`/`InvestmentsTemplateParser` (PR4,
landed, fully unit-tested, not yet wired to a live source) extract a
`ParsedInvestmentMessage` - a sealed interface with three shapes
(`BankBalanceUpdate`, `LiabilityBalanceUpdate`, `InstrumentPurchase`), unlike
finance's single flat `ParsedTxn`, since these route to structurally different
outcomes. A bank/liability balance message with no extractable account-tail digits
produces nothing at all (there's no way to know which instrument/liability it
belongs to); a purchase confirmation with no extractable identifier still parses at
`ParseConfidence.MEDIUM` (there's a real amount, it just can't be auto-matched).

Matching policy (PR5, not yet built):

| Message kind | Confident match on an existing owner | No confident match | Never-seen identifier |
|---|---|---|---|
| Bank balance (by `accountTail`) | Overwrite `currentValueMinor`; append `PARSED` snapshot | — | Auto-create a `BANK_BALANCE` instrument |
| Liability statement (by `accountTail`) | Overwrite `outstandingBalanceMinor`; append `PARSED` snapshot | — | Auto-create a `Liability` |
| MF/stock purchase (by normalized `identifier`) | Bump `totalInvestedMinor` (after a ±3-minute cross-source dedupe check against `CapturedMessageRecord`) | File as a pending match | Do not auto-create - file as a pending match |

FD messages are relevance-recognized but not structurally parsed - FD's defining
fields (principal/rate/dates) stay manual-entry-only; only its *value* is automatic,
via the accrual worker (§4). An "EMI debited" message with no stated running balance
is not actionable (computing balance by amortization is out of scope). EPF is out of
scope entirely for v1 - not an ingestion target, not an instrument type.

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
| Pending matches | Unmatched parsed messages → match to existing / add as new / dismiss | PR6, not yet built |
| Sources (via top-bar icon) | Notification-access row + consent, clear captured message history | PR6, not yet built |

Dashboard card: "Net Worth" label + current number, reusing `FinanceDashboardCard`'s
hand-rolled bar visual rather than a new charting dependency.

## 6. MiniApp wiring

`id = "investments"`, `displayName = "Net Worth"`, `order = 5`. `workers`:
`investments.fd-accrual` (PR3). `requiredPermissions` (PR6): `NOTIFICATION_LISTENER`
special access only - no `POST_NOTIFICATIONS` (v1 has no posted-notification use
case; the pending-matches nudge is an in-app badge). `backupContributor`: domain
`investments`, v1 = `{instruments, liabilities, valuationSnapshots}` (landed, PR2),
v2 (PR5) adds `capturedMessages`.

**Correction from `00-overview.md`'s "add mini-app" checklist**: the dashboard card
and Apps-grid tile are *not* registry-driven despite that doc's "no shell edits"
claim - `AppNavHost.kt`, `DashboardScreen.kt`, and `AppsScreen.kt` each hand-wire
every mini-app by name. PR2 added the mechanical per-app wiring these three files
needed (a `registry.byId("investments")` lookup, an `onNavigateToInvestments`/
`investmentsDashboardCard` parameter, an `AppIconTile`), following the exact
existing pattern each prior mini-app already established.

## 7. Testing focus

Pure-function unit tests only, matching this repo's convention (no Robolectric/
instrumented tests): `FdAccrualCalculator` known-answer tests per compounding
frequency plus a post-maturity-freeze case; template-parser fixture tests once PR4
lands (flagged risk: template shapes need real redacted sample messages before being
trusted, same caveat finance's own template bank started with). The new database's
v1 schema has no local-migration-test precedent in this repo either - a manual
install/inspect pass is the verification path, same as finance's.

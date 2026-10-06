# ADR-003: Provider-Pluggable LLM Service with Task Routing and Privacy Gates

**Status:** Accepted (2026-07-05, owner requirement); privacy gate removed
2026-07-26 (see "Update" below) — the router, provider SPI, and task layers below
are otherwise unchanged and still describe the current design.

## Context

AI must be usable from any mini-app, against **any online provider** (OpenAI,
Anthropic, Gemini, arbitrary OpenAI-compatible endpoints) **and** a local on-device
model — with financial text local-first and online only behind an off-by-default
toggle. Today's stack is nutrition-shaped (`NutritionAnalyzer`), selects engines via
a broken hardcoded `when`, embeds prompts in ViewModels, and keeps keys in
`BuildConfig`.

## Decision

`:core:ai` with four layers (detail in `03-shared-infra.md` §1):

1. **Provider SPI** (`LlmProvider.generate(LlmRequest): AppResult<LlmResponse>`) with
   five implementations: Gemini, OpenAI (Responses API), Anthropic (Messages API),
   OpenAI-compatible (user-configured base URL — the "any API" escape hatch), Local.
2. **Structured execution** — native JSON-schema output where the provider supports
   it (Gemini `responseSchema`, OpenAI `text.format`, Anthropic
   `output_config.format`); enum-label decoding and schema-in-prompt + repair-retry
   for the local model.
3. **Typed tasks** (`LlmTask<T>`) owned by features; prompts live with features,
   machinery lives in core.
4. **Router**: per-task user override → task routing policy → global default; plus a
   privacy gate — `sensitiveData` tasks may only route online when the user has
   enabled `finance_online_llm_allowed`.

Keys move to `KeyVault` (EncryptedSharedPreferences) with a Settings > AI UI; the
model catalog becomes data, and unknown ids surface a warning instead of silently
falling back to Gemini.

## Alternatives considered

- **Generalize `NutritionAnalyzer` in place:** keeps the nutrition return type and
  bitmap coupling; rejected.
- **LangChain4j/openai-kotlin style third-party abstraction:** heavier dependencies,
  none cover MediaPipe local inference; a thin in-house SPI over the existing Ktor
  stack is smaller than integrating any of them.
- **Routing inside each feature:** duplicates policy and makes the privacy guarantee
  unauditable; centralizing the gate in the router makes "financial text never goes
  online unless toggled" a one-place invariant.

## Consequences

- Every current and future AI use is one `LlmTask` away from any provider; provider
  additions are one adapter class.
- The privacy promise is enforceable and testable (router table tests).
- Anthropic/OpenAI-compatible support obliges a per-provider key-management UI —
  accepted cost, also fixes the keys-in-APK problem.

## Update (2026-07-26): removed the privacy gate and `LOCAL_FIRST`

Owner decision, after hitting the gate's actual behavior on-device (a `LOCAL_FIRST`
finance task silently preferring a downloaded local model over an explicitly
selected online one, and a local-only native crash never reaching the
online-fallback path it was meant to trigger — see `PROGRESS.md`'s P9b entries):
model selection itself is the user's consent. If a user picks an online model in
Settings > AI Models, that choice should be honored directly, not silently
overridden by a per-task routing policy or gated behind a second, finance-specific
toggle they'd have to separately discover and enable.

Removed entirely: `RoutingPolicy.LOCAL_FIRST`, `LlmTask.sensitiveData`,
`LlmRouter.onlineFallback()`, `AppError.Llm.BlockedByPrivacyPolicy`,
`AiSettings.financeOnlineLlmAllowed` (and its DataStore key, and Finance Sources'
"Allow online AI" toggle UI). `LlmRouter.resolve()` now returns a plain `ModelInfo`
(it can no longer fail) and `LlmService.execute()` calls a provider exactly once -
no cross-provider retry of any kind, for any task. `finance.categorize` and
`finance.extract_title` (a narrower, title-only task than the `finance.extract_txn`
this ADR originally anticipated - see `04-feature-specs/finance.md`) both use plain
`RoutingPolicy.DEFAULT`, same as every other task in the app: whichever model is
selected app-wide is the model that runs, online or local.

Consequence: there is no longer a mechanism that keeps financial text on-device by
default regardless of the user's model choice - "local-first, online opt-in" is
gone, superseded by "whatever you picked, that's what runs." A local-model failure
(not downloaded, or the ADR-004 emulator crash guard) still degrades gracefully to
no result (`Category.OTHER` for `finance.categorize`) rather than silently
retrying online - callers already treat any failure this way, so no fallback logic
was needed to preserve that.


## Update (2026-09-20): audit scope and capability validation

The repo audit re-confirmed the 2026-07-26 routing decision: Finance continues to
honor the app-wide selected model exactly. PR #99 does not reintroduce a
finance-specific privacy gate, change the default model, or add cross-provider
fallback. This is an explicit owner decision for this audit pass.

PR #99 does add model/task capability validation and a same-model local JSON repair
turn. An image-bearing task cannot run on a text-only local model; the service
returns a typed `UnsupportedCapability` failure and asks the user to choose a
compatible model rather than silently switching online.

The original consequence above saying key-management UI "fixes the keys-in-APK
problem" is no longer a statement of current release policy. Petu has encrypted
per-device key overrides, but owner-produced builds still seed Gemini/OpenAI keys
from `BuildConfig` by explicit owner choice. Removing build-baked provider
credentials remains intentionally deferred until that decision is revisited.


## Update (2026-09-21, superseded 2026-10-06): Finance local-only boundary

The owner explicitly changed the 2026-07-26 choice after prioritizing financial-data
privacy over global model consistency. `finance.categorize` and
`finance.extract_title` now declare `RoutingPolicy.LOCAL_ONLY`.

This is stricter than the original local-first design: there is **no online escape
hatch or fallback**. `LlmRouter` also treats `LOCAL_ONLY`/`ONLINE_ONLY` as hard
provider-class constraints, so a stale/per-task override cannot bypass the policy.
If no downloaded local model is usable, Finance falls back to its deterministic
parser/category defaults rather than sending transaction text to an AI company.

Nutrition and other non-finance tasks keep their existing routing behavior. The
app-wide selected model still applies to `DEFAULT` tasks; it simply cannot override
a task that declares a stricter privacy/capability routing policy.

## Update (2026-10-06): one selected model across all mini-apps

The owner explicitly requested the selected model for every mini-app, including
Spends. Finance tasks now use `DEFAULT`; normal routing ignores legacy per-task
overrides and uses the global selection. An online selection sends the analysis
input to that provider. Failure never silently falls back to another model.

Finance persists deterministic transaction data first and pins the selected model
for durable title/category enrichment with the existing job-generation protection.
Nutrition already pins its selected model for text and vision-capable photo jobs.
Explicit retries in both features capture the current selection and a fresh
job generation. Backup formats remain unchanged; restored pending jobs retain their
saved model. UI/progress text uses provider-neutral wording.

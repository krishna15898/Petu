# ADR-003: Shared AI providers and selected-model routing

**Status:** Accepted. Earlier local-first/privacy-gate and Finance-only routing
choices are superseded by per-mini-app selected models, an optional shared model,
and fail-fast execution.

## Context

Nutrition and Spends need typed AI results from online or local models. Provider
logic, credentials and failure handling must not be duplicated in feature screens.

## Decision

`:core:ai` owns provider adapters, catalog, routing and structured execution. Features
own `LlmTask<T>` prompts and result types. Online adapters use supported structured
output; local execution requests JSON and decodes once. Invalid JSON, HTTP errors
and capability failures return immediately without repair retries.

Normal tasks declare their owning mini-app and honor its model selection, ignoring
legacy per-task overrides. AI Model Settings defaults to **Use same model for all
mini apps**; turning it off enables independent Nutrition, Spends and Period
mappings. Period currently has no AI tasks. Turning shared mode back on applies
the displayed mini-app's choice to all apps while retaining the individual choices
for later. Shared mode and mappings survive encrypted backup/import.

Finance uses `DEFAULT`, like Nutrition. Online selections send relevant input to
that provider; local selections keep inference on-device. There is no provider
fallback or Finance-specific consent toggle. Tasks without a mini-app owner use
the default selection. Explicit task routing constraints remain hard boundaries.
Capability validation rejects image tasks for text-only artifacts.

Durable jobs pin the exact model and generation when queued. Explicit Retry captures
that mini-app's current selection with a fresh generation. Restored pending jobs
retain their saved model; stale workers cannot overwrite a newer generation.

API keys are encrypted, user-entered and device-bound. No build bundles provider
credentials. This supersedes the former private owner-build exception. Upgrade
removes persisted build seeds and unmarked legacy keys while preserving explicit
user entries. Missing keys require user setup; clearing a key never enables a
build-time fallback.
Do not silently select API billing when losing another model. ChatGPT account
sign-in is not offered; ADR-011 describes retained account-state boundaries.

## Alternatives and rationale

- Generalizing the original Nutrition analyzer retains feature-shaped coupling.
- A third-party orchestration layer adds weight without covering native runtime.
- Feature-owned routing duplicates consent and failure behavior.
- Earlier privacy gates overrode explicit user model selection; an interim Finance
  local-only policy was also superseded by the owner's consistency decision.

## Consequences

Provider additions stay behind one SPI. Selection determines processing location
and must be explained in capture consent. Deterministic Finance fields can exist
when later AI enrichment fails; status must explain that distinction.

# ADR-003: Provider-Pluggable LLM Service with Task Routing and Privacy Gates

**Status:** Accepted (2026-07-05, owner requirement)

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

# ADR-004: LiteRT-LM for On-Device Models

**Status:** Accepted (2026-07-05); runtime and model swapped 2026-07-25 (see
"Update" below) — superseded MediaPipe LLM Inference with LiteRT-LM and the
originally-named Gemma models with an ungated Qwen2.5 substitute, before any code
had shipped against the original decision.

## Context

Finance categorization must run on-device by default (decision #3), and the owner
wants a local small LLM available app-wide. The codebase already signals intent:
`LocalLlmAnalyzerImpl` is a stub whose comment says "will be filled out with
MediaPipe logic later", `tasks-genai` sits commented-out in the build file, and
`ModelInfo` already carries `downloadUrl`/`fileSizeMb`.

## Decision

Use **LiteRT-LM Android (Kotlin)** (`com.google.ai.edge.litertlm:litertlm-android`)
as the local runtime, wrapped behind the same `LlmProvider` SPI as online providers
so callers can't tell the difference. `ModelManager` handles download (WorkManager,
resumable via unique work, SHA-256-verified), storage in app-private files
(`filesDir/models/`, never external/shared storage), and download-state tracking;
`LocalLlmProvider` owns the `Engine`/`Conversation` lifecycle (lazy init, kept alive
for the process lifetime — reload cost is real at this file size). Default catalog
model: **Qwen2.5 1.5B Instruct (q8, ~1.5 GB)** — the smallest/only ungated
`litert-community` model verified to work with the pinned toolchain.

## Alternatives considered

- **llama.cpp via JNI:** widest model choice (GGUF), but self-maintained native
  build + bindings; overkill for classification-sized tasks.
- **ONNX Runtime GenAI:** viable but weaker small-model Android story and more
  conversion work than a ready `.litertlm` bundle.
- **Gemini Nano via AICore/ML Kit GenAI:** simplest when present, but device-gated
  (Pixel/flagship allowlist) and gives no model choice — unacceptable as the only
  path; could later become an additional provider.

## Consequences

- Local structured output is best-effort: the LiteRT-LM Kotlin API has no
  native response-schema parameter the way Gemini/OpenAI's HTTP APIs do, so
  `LocalLlmProvider` asks for JSON via the system instruction instead. A
  JSON-repair retry (reprompt with the invalid output and an error, one retry
  before falling through to the review queue) and a dedicated enum-label mode for
  classification tasks are still-open follow-ups, not built in the first
  `LocalLlmProvider` implementation.
- Model files are large; download is explicit (`ModelManager.requestDownload`,
  never automatic) and wifi-gated (`NetworkType.UNMETERED`), user-managed from
  Settings > AI Models' "Local models (offline)" section.
- `litertlm` model format lock-in is contained: swapping runtimes later means one
  new provider implementation, nothing above the SPI.

## Update (2026-07-25): runtime and model swap

Two blockers surfaced while actually wiring the original decision in, both found
by decompiling the real AARs/checking live HTTP responses rather than trusting docs
alone — see `PROGRESS.md`'s "Skipped/paused"/Completed entries for the full
investigation trail:

- **Runtime**: Google's current docs (checked 2026-07-05) mark the MediaPipe LLM
  Inference API (`tasks-genai`) maintenance-only, with **LiteRT-LM Android**
  named as the recommended replacement. Swapped before any `tasks-genai` code
  shipped, so this cost nothing to change.
- **Model**: the originally-named Gemma 3 1B/Gemma 2 2B are gated on Hugging Face
  (login + license acceptance required) — no anonymous `downloadUrl` works, and
  baking a personal HF token into a public CI-built APK would let anyone extract
  and reuse it. Replaced with `litert-community/Qwen2.5-1.5B-Instruct`
  (`Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm`, ~1.5 GB), which
  is ungated; its SHA-256 is pinned in `ModelCatalog` from an HTTP HEAD's
  `x-linked-etag`.
- **Toolchain** (not an ADR-level decision, but the reason this took two attempts):
  every published `litertlm-android` build carries Kotlin metadata this project's
  original `kotlin = "2.0.0"` couldn't read, which meant a Gradle 8→9/AGP 8→9/
  Kotlin 2.0→2.3+/KSP toolchain migration had to land first (see `PROGRESS.md`'s
  P8-toolchain entry) before any of the above could actually compile.

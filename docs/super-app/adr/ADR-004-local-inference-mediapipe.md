# ADR-004: MediaPipe LLM Inference for On-Device Models

**Status:** Accepted (2026-07-05)

## Context

Finance categorization must run on-device by default (decision #3), and the owner
wants a local small LLM available app-wide. The codebase already signals intent:
`LocalLlmAnalyzerImpl` is a stub whose comment says "will be filled out with
MediaPipe logic later", `tasks-genai` sits commented-out in the build file, and
`ModelInfo` already carries `downloadUrl`/`fileSizeMb`.

## Decision

Use **MediaPipe LLM Inference** (`com.google.mediapipe:tasks-genai`) as the local
runtime, wrapped behind the same `LlmProvider` SPI as online providers so callers
can't tell the difference. `ModelManager` handles download (WorkManager, resumable,
SHA-256), storage in app-private files, and engine lifecycle. Default catalog model:
**Gemma 3 1B (int4, ~0.5 GB)** — sufficient for enum-label classification and simple
extraction; Gemma 2 2B as the higher-quality option.

## Alternatives considered

- **llama.cpp via JNI:** widest model choice (GGUF), but self-maintained native
  build + bindings; overkill for classification-sized tasks.
- **ONNX Runtime GenAI:** viable but weaker small-model Android story and more
  conversion work than MediaPipe's ready `.task` bundles.
- **Gemini Nano via AICore/ML Kit GenAI:** simplest when present, but device-gated
  (Pixel/flagship allowlist) and gives no model choice — unacceptable as the only
  path; could later become an additional provider.

## Consequences

- Local structured output is best-effort: enum-label mode for classification (the
  dominant finance case) is robust; JSON extraction gets one repair retry then
  falls through to the review queue — the UX is designed for imperfect local models.
- Model files are large; download is explicit, wifi-gated, and user-managed in
  Settings > AI.
- MediaPipe model format lock-in (`.task`/`.litertlm`) is contained: swapping
  runtimes later means one new provider implementation, nothing above the SPI.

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
for the process lifetime — reload cost is real at this file size). Catalog includes **Qwen3 0.6B Direct/no-think (~332 MB)** as the fastest text-first
option, plus Qwen3.5 0.8B and larger alternatives. Qwen2.5 1.5B remains one of several ungated
`litert-community` models verified to work with the pinned toolchain (see the
"local model catalog expanded" update below for the rest of the catalog) — Gemma
isn't among them at any size, see that update for why.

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
  JSON-repair retry is now implemented centrally in `LlmService`: one bounded
  repair turn uses the same selected local model when typed JSON fails to decode.
  Dedicated enum-label decoding is no longer carried as speculative task plumbing;
  classification tasks use the same typed JSON path.
- Model files are large; download is explicit (`ModelManager.requestDownload`,
  never automatic), user-managed from Settings > AI Models' "Local models
  (offline)" section. Not Wi-Fi-restricted (`NetworkType.CONNECTED`, any
  network) - the user decides whether cellular data is worth spending, the app
  doesn't decide for them. Runs as a foreground service for the download's
  duration (see the 2026-07-26 update below) so it survives the app leaving
  the foreground instead of being killed by WorkManager's background-execution
  time limit.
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

## Update (2026-07-26): download survives backgrounding, no longer Wi-Fi-only

Real-device feedback after #65 shipped: leaving the download screen (or the app)
mid-download made it restart from 0% instead of continuing. Root cause -
`ModelDownloadWorker` ran as a plain (non-foreground) `CoroutineWorker`, subject to
WorkManager's ~10-minute background-execution limit; since the download has no
partial-resume support, a kill-and-retry meant starting over. Fixed by calling
`setForeground()` for the download's duration (`ForegroundInfo` with
`FOREGROUND_SERVICE_TYPE_DATA_SYNC`, a low-importance progress notification via
`NotificationCompat`) - the `FOREGROUND_SERVICE_DATA_SYNC` permission and a manifest
override giving WorkManager's `SystemForegroundService` the `dataSync` type both
live in `core/ai/src/main/AndroidManifest.xml` (`:core:ai`'s first manifest). Not
gated on `POST_NOTIFICATIONS` being granted - `setForeground()` still works without
it, the service just runs without a visible notification.

Also, per explicit user request: dropped the `NetworkType.UNMETERED` (Wi-Fi-only)
download constraint in favor of `NetworkType.CONNECTED` (any network) - the app
doesn't get to decide cellular data isn't worth it on the user's behalf.

Two more real-device bugs fixed in the same pass, both in `ModelSelectionScreen`/
`ModelManager`: deleting a downloaded model had no confirmation step, and the row's
displayed state didn't update after a delete (`ModelManager.downloadState()`'s
`Flow` only re-emitted on WorkManager `WorkInfo` changes, and a plain file delete
doesn't touch WorkManager at all - `delete()` now bumps an internal invalidation
counter that's `combine()`d into the flow to force a recompute).

## Update (2026-07-26): local model catalog expanded

Per explicit user request, added more small local models instead of just the one
(Qwen2.5 1.5B) P8 shipped with. Checked Gemma again first, at every size down to
the 270M variant (`litert-community/gemma-3-270m-it`) - every one reports
`gated: "auto"` from the HF API (`https://huggingface.co/api/models/<repo>`), the
same blocker the original 2026-07-25 update found for Gemma 3 1B/Gemma 2 2B. Gemma
stays unavailable here at any size until that changes.

Three more ungated `litert-community` models added instead, each confirmed
ungated (`gated: false`) and confirmed to actually ship a `.litertlm` file - one
candidate, `Qwen2.5-0.5B-Instruct`, was ungated but only had the older MediaPipe
`.task`/`.tflite` formats, incompatible with this project's LiteRT-LM runtime, and
was rejected for that reason:

- **Qwen3 0.6B** (`local-qwen3-0.6b`, mixed int4, ~475 MB) - the fastest/smallest
  option now in the catalog.
- **LFM2.5 1.2B Thinking** (`local-lfm2.5-1.2b-thinking`, int4, ~700 MB) - a
  reasoning-tuned middle ground.
- **SmolLM3 3B** (`local-smollm3-3b`, q4, ~1.9 GB) - the highest-quality local
  option, filling the role Gemma 2 2B was originally meant for.

No structural changes needed to ship this - `ModelManager`/`ModelDownloadWorker`
were already keyed by model id, and `ModelSelectionScreen`'s "Local models
(offline)" section already iterated the full catalog. One real gap the second
catalog entry surfaced: `LlmRouter.localModel()` (the `LOCAL_ONLY` routing
fallback, unused by any shipped task today but real logic) picked the first
`ProviderId.LOCAL` catalog entry unconditionally, regardless of whether it was
actually downloaded. Fixed to prefer a downloaded local model, falling back to
the first entry only if none are downloaded yet.


## Update (2026-09-20): resumable downloads and task capabilities

PR #99 closes two hardening gaps:

- `ModelDownloadWorker` keeps a `.part` file across cancellation/transient
  failures and resumes with HTTP Range when the host supports it (falling back to a
  safe overwrite when it does not). It checks free space before starting and verifies
  the final SHA-256 before rename.
- `LlmTask` declares required capabilities. `nutrition.analyze_image` requires
  vision, and `LlmService` refuses a text-only selected model with a clear
  `UnsupportedCapability` error instead of sending an image into a provider that
  cannot consume it. This does **not** silently route to an online provider.


## Update (2026-09-21): faster text models + LiteRT-LM 0.17.1

The local runtime is bumped from 0.14.0 to **0.17.1**. Two catalog entries are added
specifically for the owner's real-device latency problem on flagship Android:

- **Qwen3 0.6B Direct/no-think INT4** (~332 MB). Its baked no-thinking template avoids
  emitting/reasoning through a `<think>` section and the model card reports roughly
  2× faster CPU responses than the thinking build. This is the first model to try for
  Finance title/category extraction and other short text tasks.
- **Qwen3.5 0.8B text INT8** (~963 MB), a newer hybrid GatedDeltaNet model with a
  smaller long-context memory slope than ordinary full-attention models. It is a
  second quality/speed point, not the fastest default.

Both are text-only in Petu today. Do not route image tasks to them. On Snapdragon
phones, CPU remains the conservative backend: available Qwen3.5 measurements show
GPU startup/memory cost can dominate even when decode later becomes faster. Petu's
provider therefore stays CPU-first until a measured S24-specific backend change
justifies complicating backend selection.

Real-device testing confirmed these models are useful but still too slow to block
interactive UX. Finance therefore still **does not** switch online; P15's first
durable background slice was activated on 2026-09-22 (see the update below).


## Update (2026-09-21): LiteRT-LM 0.17.1 requires coroutines 1.11.0 at runtime

A real-device model download crashed inside Ktor's blocking channel bridge with
`NoSuchMethodError: processNextEventInCurrentThread()`. This was a runtime ABI
mismatch rather than a bad model URL or network failure: Petu still pinned
`kotlinx-coroutines` 1.8.1 while LiteRT-LM 0.17.1 declares
`kotlinx-coroutines-android` 1.11.0.

The fix aligns Petu's global coroutines version to **1.11.0** and adds an explicit
`kotlinx-coroutines-android` dependency in `:core:ai` so the Android runtime
cannot silently lag the LiteRT-LM dependency. The model downloader also stops using
Ktor's blocking `ByteReadChannel.toInputStream()` adapter and copies the response
channel directly to disk, removing the exact event-loop bridge shown in the crash
stack. Small unit regressions cover direct streaming/resume and verify that the
resolved coroutine runtime is **1.11.0**, matching LiteRT-LM 0.17.1's declared
Android dependency. Do not assert the removed internal
`EventLoopKt.processNextEventInCurrentThread` symbol itself: the safe fix is to
avoid that bridge, not to depend on an internal coroutine ABI. `ModelDownloadWorker`
also handles `LinkageError` explicitly so a future ABI mismatch becomes a visible
failed-download state instead of an uncaught WorkManager crash.

When LiteRT-LM is upgraded again, inspect its compile dependencies in the same PR
and keep Kotlin/coroutines runtime versions compatible; compile-green alone is not
enough to prove this path.


## Update (2026-09-22): durable background text inference

Finance's local-only routing below was superseded by ADR-003's 2026-10-06 owner update.

Slow local text inference now uses durable feature-owned WorkManager jobs instead of
screen coroutines for two flows:

- Nutrition typed/voice meal descriptions create a pending `LoggedMeal` immediately,
  then background `nutrition.analyze_text` updates that same row and notifies with
  macro totals.
- Finance deterministic ingestion creates the transaction immediately, then local
  `finance.extract_title` / `finance.categorize` enrichment updates it in the
  background. Finance remains hard `LOCAL_ONLY`.

The durable row stores the original text needed for rerun (Nutrition; Finance already
stores the source message), exact local model id, status/error, and an opaque
job-generation id. WorkManager input and unique-work name carry that generation too.
Workers check it before starting and before terminal writes. That extra identity is
required because WorkManager's own database survives app-domain replace/import and a
stale worker can otherwise encounter a newly restored row with the same numeric id.

`LlmService.executeWithModelId` executes the pinned model but still enforces the
task's provider-class routing policy, so a restored/tampered Finance job cannot pin an
online provider. `LocalLlmProvider` also serializes complete generations across
feature workers around the one cached LiteRT-LM engine; a single-thread coroutine
dispatcher alone does not prevent two suspended conversations from interleaving.

Jobs use foreground WorkManager so they may continue while Petu is backgrounded.
Completion notifications are best-effort and permission-gated; denying notifications
does not cancel the durable job. Backup contributors carry pending job state and
requeue it after restore. Model binaries remain excluded from backup.

Local photo analysis remains intentionally unsupported: image tasks still hit the
capability guard and show an actionable text/voice-or-vision-model error instead of
being queued to a text-only local model.

## 2026-10-06 catalog verification

Added three ungated CPU-compatible LiteRT-LM choices using upstream immutable
revisions, LFS SHA-256 metadata and decimal download sizes: Google Gemma 4 E2B
(2589 MB), Microsoft Phi-4 Mini (3911 MB), and Hugging Face SmolLM2 360M Instruct
(374 MB). Gemma 4's official model card explicitly supports Android/XNNPACK CPU;
the pinned LiteRT-LM 0.17.1 native runtime includes Gemma4DataProcessor support.
No runtime upgrade is needed. Phi's upstream S24 Ultra CPU benchmark reports
about 5.3 GB peak RAM, so it is labeled high RAM. All remain text-only in Petu, whose local provider
does not implement image input.

The older Gemma 2/3 candidates checked previously required license acceptance, but
that does not apply to the new Gemma 4 entry (upstream gated=false, Apache-2.0).
Meta Llama 3.2 3B requires gated access and only its GPU artifact was verified;
Llama 1B metadata remained unavailable. No compatible ChatGPT/Claude local artifact
was verified. Do not add a brand name without an actual supported download.

Artifact metadata and runtime support were verified; complete immutable downloads,
phone inference, memory use and speed comparisons are untested. The new larger
models must not be marketed as faster. Qwen3 0.6B Direct remains the smallest
existing direct-answer bundle; SmolLM2 offers a smaller parameter-count alternative.

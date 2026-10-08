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
4 E2B now joins them as the native text/image option (2026-10-07 update below).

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
  typed JSON failure now returns immediately from `LlmService`; the owner's
  2026-10-07 fail-fast policy supersedes the earlier one-turn repair retry.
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
interactive UX. P15's first durable background slice was activated on 2026-09-22
(see the update below); as of the 2026-10-06 owner change it is used for Finance's
selected online model as well as downloaded local models.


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

Slow local text inference now uses durable feature-owned WorkManager jobs instead of
screen coroutines for two flows:

- Nutrition typed/voice meal descriptions create a pending `LoggedMeal` immediately,
  then background `nutrition.analyze_text` updates that same row and notifies with
  macro totals.
- Finance deterministic ingestion creates the transaction immediately, then
  `finance.extract_title` / `finance.categorize` enrichment updates it in the
  background using the pinned selection. The 2026-10-06 owner update extended this
  to selected online providers as well as downloaded local models.

The durable row stores the original text needed for rerun (Nutrition; Finance already
stores the source message), exact selected model id, status/error, and an opaque
job-generation id. WorkManager input and unique-work name carry that generation too.
Workers check it before starting and before terminal writes. That extra identity is
required because WorkManager's own database survives app-domain replace/import and a
stale worker can otherwise encounter a newly restored row with the same numeric id.

`LlmService.executeWithModelId` executes the pinned model while still enforcing the
task's routing policy. Normal tasks ignore legacy per-task overrides, pending jobs
retain their pinned selection, and explicit retries capture the current selection
with a fresh generation. `LocalLlmProvider` also serializes complete generations across
feature workers around the one cached LiteRT-LM engine; a single-thread coroutine
dispatcher alone does not prevent two suspended conversations from interleaving.

Jobs use foreground WorkManager so they may continue while Petu is backgrounded.
Completion notifications are best-effort and permission-gated; denying notifications
does not cancel the durable job. Backup contributors carry pending job state and
requeue it after restore. Model binaries remain excluded from backup.

Local photo analysis remains intentionally unsupported: image tasks still hit the
capability guard and show an actionable text/voice-or-vision-model error instead of
being queued to a text-only local model.

## Update (2026-10-06): local catalog verification

The local catalog adds three ungated CPU-compatible LiteRT-LM choices using upstream
immutable revisions, LFS SHA-256 metadata and decimal download sizes: Google Gemma
4 E2B (2589 MB, Apache-2.0), Microsoft Phi-4 Mini (3911 MB, MIT), and Hugging Face
SmolLM2 360M Instruct (374 MB). Gemma 4's official model card supports Android/XNNPACK
CPU, and the pinned LiteRT-LM 0.17.1 native runtime includes Gemma4DataProcessor
support. Phi's upstream S24 Ultra CPU benchmark reports about 5.3 GB peak RAM, so
the catalog labels it high RAM. All remain text-only in Petu.

Gemma 4 pins revision `b3ca0d2f076785a8f4b2219ddbd2bdb99954eae1` with SHA-256
`181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c`;
Phi pins `8cd368be75fdb94d5a6f6f5b40f1ab22a6c2543e` with SHA-256
`7764d4deb53800578307be33039476b38a6c370fff71bedb3c0552563e23ab02`;
SmolLM2 pins `507c99cfe6541ba2bcd84818786f7b025935e5e1` with SHA-256
`8e2834da211b439751af968ed650febdde5a8cb8d88bc6c1a3059f049caa5c2e`.

Meta's available Llama 3.2 1B LiteRT-LM bundle remains gated behind license/login
acceptance, so Petu's anonymous in-app downloader cannot offer it without adding a
credential flow. OpenAI and Anthropic do not currently publish compatible
phone-sized LiteRT-LM bundles for GPT/Claude, so those remain online-provider choices.

Artifact metadata and runtime support were verified; complete downloads, phone
inference, memory use and speed comparisons remain untested. The larger models
must not be described as faster without measurements. Qwen3 0.6B Direct remains the
existing direct-answer option; SmolLM2 offers a smaller parameter-count alternative.

## Update (2026-10-07): native Gemma vision and capability controls

The existing immutable Gemma 4 E2B native bundle is multimodal. Its separate web
bundle is text-only; model-family branding alone does not establish a downloaded
artifact's capabilities. Mark only this native catalog entry text-and-image. Other
current local entries stay text-only. AI Models shows this explicitly; Nutrition
disables camera/gallery for a text-only selection while retaining text/voice paths.

Pinned LiteRT-LM 0.17.1 exposes `Content.ImageBytes(ByteArray)` and
`Contents.of(List<Content>)`. Initialize CPU text plus CPU vision backends for
Gemma; preserve ordered text/image parts and original JPEG bytes. Image-only requests
are valid: Nutrition puts the instructions in `system` and sends only an image part.
Cache identity
includes vision configuration, clear old engine identity before replacement, and
serialize complete generations/conversation cleanup. No image stripping, provider
fallback or automatic retries. Regression tests exercise the ordered conversion
seam without loading the Android/native runtime in the JDK 17 test process (the
vendor AAR uses Java 21 bytecode); Android compilation checks actual API binding.

Evidence:

- [Pinned native Gemma model card](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/blob/b3ca0d2f076785a8f4b2219ddbd2bdb99954eae1/README.md)
- [Pinned Kotlin multimodal API](https://github.com/google-ai-edge/LiteRT-LM/blob/v0.17.1/docs/api/kotlin/getting_started.md#5-multi-modality)
- [Native vision encoder/adapter CPU implementation](https://github.com/google-ai-edge/LiteRT-LM/blob/v0.17.1/runtime/executor/vision_litert_compiled_model_executor.cc)
- [Upstream CPU vision tests](https://github.com/google-ai-edge/LiteRT-LM/blob/v0.17.1/runtime/executor/vision_litert_compiled_model_executor_test.cc)

These verify API/artifact capability, not phone nutrition quality or memory/latency.
Physical-device photo inference remains required acceptance; do not run this native
path on the known SIGILL-prone emulator or infer speed from parameter counts.
Local model rows now use a full theme-tinted progress background and accessible
Download/Cancel/Retry/Delete icons. Deleting the selected model retains the model
selection, so a later request fails locally until the user downloads or explicitly
changes it; deletion must not enable online/API billing.

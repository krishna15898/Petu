# ADR-004: LiteRT-LM for on-device models

**Status:** Accepted. LiteRT-LM supersedes the initial MediaPipe proposal.

## Runtime and artifacts

Use `litertlm-android` behind the shared provider SPI. `LocalLlmProvider` owns lazy
Engine/Conversation lifecycle and serializes complete generations. Synchronous generation runs on the dedicated inference thread. Cancelled callers
retain ownership until the blocking call returns and discard late results/errors.
Do not invoke async-only `cancelProcess` on this path; upstream #2422 reports stuck
session teardown after mid-decode cancellation on iOS 0.12; that is not an Android
0.17.1 reproduction. No safe synchronous interrupt path is verified here. Native CPU work
cannot safely be interrupted on the pinned SDK.
Do not depend on single-use async terminal callbacks (upstream #3266 reports failures on 0.17.1).
A cached engine
must match the artifact and satisfy the requested backends; a vision-enabled engine
can also serve text. Clear identity before engine replacement. Load the image
encoder only for image-bearing requests, not for ordinary Gemma text tasks.
The catalog pins immutable revisions, SHA-256 and sizes. Only offer artifacts the
anonymous downloader can access and the adapter can consume; family branding is
insufficient. Text-only choices include Qwen variants, Phi and SmolLM; the native
Gemma 4 E2B artifact supports text and image. Do not describe size as measured speed.

## Download and storage

Models are explicit user-managed downloads in app-private storage, excluded from
backup. Foreground WorkManager allows background progress on any connected network,
including cellular. Notification denial does not cancel the job. Keep partial files
and resume with HTTP Range on a later user attempt where supported; otherwise safely
overwrite. Check space and verify SHA-256 before final rename. Failures stop without
automatic retry. Delete confirmation and observable file-state invalidation keep
rows accurate. Deleting a selected model retains selection, never enables billing.

## Structured output and compatibility

LiteRT-LM 0.18.0 supports JSON Schema constrained decoding. For typed tasks, enable
`ConversationConfig.enableResponseFormat` and pass the task's exact schema through
`ResponseFormat.json` on the same generation. Add only the local llguidance
whitespace annotation described in Shared Infrastructure; semantic task constraints
remain intact. Both 0.17.1 and 0.18.0 build the constraint token table from raw
SP/BPE spellings (upstream #3510). Nutrition's compact ASCII-key numeric object
avoids literal-space labels, repeated unit/name rows and unbounded arrays; its
explicit task serializer converts the wire values to unchanged canonical DTOs.
No runtime-generated repair or missing-value inference occurs during this conversion.
Constrain output tokens per task, avoid duplicating the schema in prompts, use greedy
sampling for structured output, and disable speculative decoding before engine
construction (#3944). These workarounds require actual downloaded-model checks,
including both grammar validity and meaningful values, not just compilation.
Disable optional thinking for these
JSON-only requests so the prompt starts the final answer rather than a thought channel.
Keep prompts consistent with the
JSON contract and validate the returned text with the task serializer. Constraint,
generation and decode errors stop immediately; no unconstrained fallback, repair
inference or provider fallback.
Response-format API availability does not mean every artifact's data processor
supports it. Validate constrained structured tasks on the exact bundle/runtime;
LiteRT-LM 0.17.1's Lfm2DataProcessor rejects constrained decoding for the investigated
LFM2.5 VL fixB bundles in native Linux CPU execution. That is a host compatibility
failure, not physical Android acceptance. Do not disable the task's JSON constraints
or add an unsupported bundle merely because unconstrained generation is possible.
LiteRT-LM 0.18.0 requires aligned coroutines 1.11.0 at runtime. Stream Ktor response
channels directly rather than using its blocking input-stream bridge, which exposed
an internal coroutine ABI mismatch. The shared task boundary catches exceptions and
LinkageError during provider construction and generation as failed tasks, without
retry or replacement. Cancellation still propagates. This cannot recover a native
SIGABRT/SIGSEGV or an OS memory kill; phone crash evidence is required for those.
Local exceptions retain their failure stage (provider startup, model loading,
request preparation, generation or cleanup) and a bounded SDK status in
`AppError.Llm.LocalExecutionFailure`. Screens show a stable `LOCAL_STAGE_STATUS`
diagnostic so a device failure can be investigated without exposing native
messages, model paths, prompts or credentials. An unknown status is explicitly
unknown; it does not establish a damaged download or an unsupported model.
Conversation cleanup runs once and cannot replace the original generation or
cancellation failure. VM failures still propagate. Diagnostics improve failure
evidence; they do not establish successful native inference on a phone.
Inspect runtime/ABI dependencies on future bumps; compilation alone is insufficient.
The vendor AAR uses Java 21 bytecode; JDK 17 tests exercise pure conversion seams.
It also omits consumer R8 rules. `:core:ai` supplies a keep rule for the small
`com.google.ai.edge.litertlm` wrapper package because native code looks up its
configuration getters, input types, constructors and callbacks by name. Removing
`ThinkingConfig.getEnableThinking()` produces an uncatchable JNI `mid == null`
SIGABRT during conversation creation, even though debug inference can work.
The release gate reads defined methods and signatures in every packaged APK DEX,
including thinking/sampler accessors and native callbacks; mapping files or string
references alone do not prove these methods survived. Keep this check aligned with
the pinned JNI implementation when upgrading LiteRT-LM. Do not remove thinking or
JSON constraints to conceal a packaging failure.

The [pinned response-format API](https://github.com/google-ai-edge/LiteRT-LM/blob/v0.18.0/kotlin/java/com/google/ai/edge/litertlm/ResponseFormat.kt)
and [conversation configuration](https://github.com/google-ai-edge/LiteRT-LM/blob/v0.18.0/kotlin/java/com/google/ai/edge/litertlm/Config.kt)
define this constraint support. Compilation verifies the bindings; successful native
Gemma text/photo generation still requires physical-device acceptance.

## Durable feature jobs

Nutrition text/photo and Finance title/category work use feature-owned durable jobs.
Persist original input, selected model, error/status and opaque generation. Check
identity before execution and terminal writes to reject stale retry/delete/import
results. Explicit Retry pins current selection and a fresh generation. Pending jobs
can resume after restore; failed jobs do not automatically restart. Notifications
are best effort; model binaries and device-bound secrets stay excluded from backup.

## Alternatives and rationale

llama.cpp requires maintained JNI/build bindings. ONNX requires conversion work.
AICore is device-gated and cannot be the sole user-selectable path. LiteRT-LM keeps
runtime changes behind one adapter and supports catalog-managed native bundles.
Native emulator inference is guarded after SIGILL; physical-device acceptance is
required for quality, memory and latency. Live measurements belong in Notion.

## native Gemma vision and capability controls

The existing immutable Gemma 4 E2B native bundle is multimodal. Its separate web
bundle is text-only; model-family branding alone does not establish a downloaded
artifact's capabilities. Mark only this native catalog entry text-and-image. Other
current local entries stay text-only. AI Models shows this explicitly; Nutrition
disables camera/gallery for a text-only selection while retaining text/voice paths.

Pinned LiteRT-LM 0.18.0 exposes `Content.ImageBytes(ByteArray)` and
`Contents.of(List<Content>)`. Use CPU text and add CPU vision for image-bearing
Gemma requests; preserve ordered text/image parts and original JPEG bytes. Image-only requests
are valid: Nutrition puts the instructions in `system` and sends only an image part.
Cache identity
checks requested vision capability, clears old engine identity before replacement, and
serialize complete generations/conversation cleanup. No image stripping, provider
fallback or automatic retries. Regression tests exercise the ordered conversion
seam without loading the Android/native runtime in the JDK 17 test process (the
vendor AAR uses Java 21 bytecode); Android compilation checks actual API binding.

Evidence:

- [Pinned native Gemma model card](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/blob/b3ca0d2f076785a8f4b2219ddbd2bdb99954eae1/README.md)
- [Pinned Kotlin multimodal API](https://github.com/google-ai-edge/LiteRT-LM/blob/v0.18.0/docs/api/kotlin/getting_started.md#5-multi-modality)
- [Native vision encoder/adapter CPU implementation](https://github.com/google-ai-edge/LiteRT-LM/blob/v0.18.0/runtime/executor/vision_litert_compiled_model_executor.cc)
- [Upstream CPU vision tests](https://github.com/google-ai-edge/LiteRT-LM/blob/v0.18.0/runtime/executor/vision_litert_compiled_model_executor_test.cc)

These verify API/artifact capability, not phone nutrition quality or memory/latency.
Physical-device photo inference remains required acceptance; do not run this native
path on the known SIGILL-prone emulator or infer speed from parameter counts.
Local model rows now use a full theme-tinted progress background and accessible
Download/Cancel/Retry/Delete icons. Deleting the selected model retains the model
selection, so a later request fails locally until the user downloads or explicitly
changes it; deletion must not enable online/API billing.

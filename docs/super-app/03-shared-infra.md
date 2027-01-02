# Shared Infrastructure

The `:core:*` modules every mini-app builds on. The AI module is the largest section
because it is both the owner's explicit requirement (any online LLM **and** a local
on-device LLM, usable from every mini-app) and the most reusable asset already in the
codebase.

---

## Home widgets and shortcuts

Home packs consecutive compact widgets side by side when space and font scale
allow. Wide and Expanded always use a full row. The default sizes retain the
original dashboard layout. A long press or Customize Home opens editing.
Users can move or remove widgets and add them back. Mini-app shortcuts have
a separate order and remain visible. Mini apps provide their own size-specific
content. Nutrition shows calories, macros and goals as space increases. Spends
adds pending sync and the five highest spending categories. Period adds cycle
averages and available estimated dates. The shell saves Home layout in backup.


## 1. `:core:ai` — the provider-pluggable LLM module (ADR-003, ADR-004)

### Provider module

`:core:ai` owns provider transport, the model catalog, credential access, routing
and structured execution. Features own task prompts and typed results. Online
adapters and native local inference implement the same provider interface:

```
LlmTask (feature-defined)  →  LlmService  →  LlmRouter  →  LlmProvider (one of N)
                                   ↑              ↑
                          structured-output   ModelCatalog + AiSettings
                             execution
```

### Layer 1 — Provider SPI

```kotlin
interface LlmProvider {
    val id: ProviderId   // GEMINI, OPENAI, ANTHROPIC, OPENAI_COMPAT, LOCAL
    suspend fun generate(request: LlmRequest): AppResult<LlmResponse>
}

data class LlmRequest(
    val model: ModelInfo,
    val system: String?,
    val parts: List<LlmPart>,          // LlmPart.Text | LlmPart.Image(jpegBytes)
    val jsonSchema: JsonObject?,       // non-null => structured output requested
    val maxOutputTokens: Int = 4096,
)

data class LlmResponse(val text: String, val usage: TokenUsage?)
```

Providers (all thin Ktor adapters over one shared `HttpClient` from `:core:network`):

| Provider | Source | Notes |
|---|---|---|
| `GeminiProvider` | port of `GeminiAnalyzerImpl` | Add native structured output via `generationConfig.responseSchema` + `responseMimeType: application/json` instead of today's fence-stripping. Key moves from URL query param to `x-goog-api-key` header. |
| `OpenAiProvider` | port of `OpenAiAnalyzerImpl` | Keeps the Responses API two-step flow; adds `text.format` JSON-schema structured output (the request DTO already has the unused fields). |
| `ChatGptProvider` | native account adapter | System-browser ChatGPT login; eligible account-granted models use streaming Responses with `store:false`. Keystore credentials, scope checks, refresh and quota guidance are separate from API keys; see ADR-011. |
| `AnthropicProvider` | new | `POST https://api.anthropic.com/v1/messages`, headers `x-api-key` + `anthropic-version: 2023-06-01`. Structured output via `output_config: {format: {type: "json_schema", schema: ...}}`. Vision via base64 image content blocks. Model IDs are owned by `ModelCatalog`; live availability requires integration acceptance. |
| `OpenAiCompatProvider` | new | Chat-Completions shape against a **user-configured base URL + key**. This satisfies "any API": DeepSeek, Groq, Together, an Ollama/llama.cpp server on the LAN, etc., without app changes. |
| `LocalLlmProvider` | new | See below. |

Online adapters inspect HTTP status before decoding success DTOs. Safe typed failure
reasons distinguish missing/rejected/expired keys, access denial, credits/daily quota,
request limits, busy/unavailable servers, missing models and refusals. Gemini minute
and daily limits share a generic message; inspect structured quota violations before
calling a failure exhausted quota. Ambiguous HTTP 429 replies use request-limit guidance.
No raw provider body or credential enters user-facing errors. Empty, malformed and
explicitly truncated replies fail as incomplete output, even when partial text is
valid JSON. Cancellation propagates; no adapter repeats a failed call. OpenAI's
existing create/retrieve flow checks both HTTP boundaries independently.

**Settings → AI Prompts** lists the Nutrition and Spends task instructions.
Each task defines versioned built-in instructions and a fixed response format.
The shared AI service reads the task's optional Room override at the start of
both interactive and queued calls. Restoring the built-in prompt removes the
override and follows future built-in revisions. Matched Spends rules still
append their own instructions. Provider wrappers, response schemas and the
selected model are independent of prompt customization.

### Layer 2 — Local inference (`LocalLlmProvider` + `ModelManager`)

Runtime: **LiteRT-LM Android 0.21.0** (`com.google.ai.edge.litertlm:litertlm-android`) —
ADR-004. MediaPipe LLM Inference (`tasks-genai`) was the
codebase's original pick, but Google's docs now mark it maintenance-only with
LiteRT-LM as the recommended successor, and the swap happened before any
`tasks-genai` code shipped.

Earlier Gemma 2/3 bundles were gated. The current catalog includes the ungated
**native Gemma 4 E2B** bundle with text/image support; this does not apply to its
separate text-only web bundle. Other local entries support text only. AI Models
groups both dropdown choices and download cards into **Text and picture** first, followed by **Text only**,
and shows capability alongside state/size; a light theme-tinted row fills horizontally
with download progress and exposes Download/Cancel/Retry/Delete icon actions.
Local download offers are alphabetical within each capability group. The text list
limits each lab to a light and a larger option: Qwen3 Direct/Qwen2.5, SmolLM2/SmolLM3,
plus LFM and Phi. Retired Qwen variants are absent from the catalog, downloads,
selection and inference. Existing retired files are ignored; saved selections/jobs
fail with explicit replacement guidance and never choose another provider. There is
no Previous downloads section. Ready rows are selectable; deletion retains a selected local model without billing
fallback. Catalog/download handling remains keyed by model id:

LiteRT-LM requires a 64-bit process (arm64-v8a or x86_64). AI Models labels local
entries incompatible on 32-bit devices and disables selection/download while
retaining Cancel/Delete controls. Download enqueue, already queued workers and
inference also check process bitness. Saved choices and model files are retained;
manual tracking and online models remain available, with no automatic fallback.
Advertised sizes, storage preflight and final checksums remain the download controls;
the owner has declined an additional in-flight transfer byte ceiling.

| Catalog entry | Model | Size | Role |
|---|---|---|---|
| `local-qwen3-0.6b-direct` | Qwen3 0.6B no-think INT4 | ~332 MB | **Fastest text option**; direct answers, no reasoning preamble |
| `local-qwen2.5-1.5b` | Qwen2.5 1.5B Instruct (q8) | ~1.5 GB | Original P8 default |
| `local-lfm2.5-1.2b-thinking` | LFM2.5 1.2B Thinking (int4) | ~700 MB | Reasoning-tuned middle ground |
| `local-smollm3-3b` | SmolLM3 3B (q4) | ~1.9 GB | Larger text option |
| `local-gemma4-e2b` | Gemma 4 E2B (native) | ~2589 MB | Text and image; CPU vision encoder/adapter |
| `local-smollm2-360m` | SmolLM2 360M | ~374 MB | Compact text option |

Adding another local model: confirm it's ungated (`gated: false` from
`https://huggingface.co/api/models/<repo>`) *and* actually ships a `.litertlm`
file (some `litert-community` repos only have the older MediaPipe `.task`/
`.tflite` formats, which this project's LiteRT-LM runtime can't load). Record the
current bundle SHA-256/size from the upstream file/manifest, then pin the download URL
to the exact 40-character Hugging Face commit that contains those bytes. Do not pair a
fixed checksum with `resolve/main`: upstream metadata-only repacks can change the
bundle SHA under the same filename. `ModelCatalogTest` enforces immutable revisions.

`ModelManager` (in `:core:ai`) owns the local-model lifecycle:

- download to `filesDir/models/<id>.litertlm` via WorkManager (unique work,
  `NetworkType.CONNECTED` - any network, not Wi-Fi-restricted; the user decides
  whether spending cellular data on a ~1.5GB download is worth it - running as a
  foreground service via `setForeground()` for the whole transfer, since it
  routinely exceeds WorkManager's ~10-minute background-execution window),
  progress via `WorkInfo`, SHA-256 verify before the file is considered usable,
  delete;
- exposes `Flow<ModelDownloadState>` (`NotDownloaded / Downloading(pct, isQueued) / Downloaded
  / Failed`), consumed by the "Local models (offline)" section of
  `ModelSelectionScreen`. Enqueued or blocked work shows "Queued" with Cancel;
  only running work shows percentage progress, so a waiting network constraint
  is not presented as an active transfer;
- `LocalLlmProvider` lazily creates and caches one LiteRT-LM `Engine`
  per loaded model, with a fresh `Conversation` per request (reload cost is real at this file size); inference runs on a
  dedicated single-thread dispatcher, per ADR-004's stated risk mitigation.

For Gemma, initialize `EngineConfig` with the CPU text backend; add the CPU vision
backend only when the request contains an image. Cache the model identity and
loaded vision capability: a vision-enabled engine can serve text, while a text-only
engine must be replaced for an image request. Map ordered `LlmPart` inputs to
`Content.Text`/`Content.ImageBytes` and send `Contents.of(parts)`, keeping the JPEG
bytes alive until the synchronous native call returns. Generation uses the synchronous
API on the dedicated inference thread to avoid LiteRT 0.17.1 single-use async terminal
callback hangs. Pinned native `CancelProcess` is documented for async inference only;
upstream also reports mid-decode teardown hangs (#2422, iOS 0.12). That report
is not an Android 0.17.1 reproduction, and no synchronous cancellation path is
verified here.
Do not call it for synchronous generation. Cancelled callers discard late results/errors,
while the blocked call must finish normally before closing the conversation or releasing
the serialization mutex. Deletion clears meal notifications immediately, but cannot
safely interrupt native CPU work already in flight on this SDK. Model initialization has no native cancellation API; cancelled callers check cancellation
after initialization and never start generation. Text-only models reject images.
The 0.17.1 APIs and native CPU encoder/adapter support were verified (ADR-004);
actual nutrition-photo accuracy/memory/latency still require phone acceptance.

Local structured output uses LiteRT-LM's constrained decoder: enable
`ConversationConfig.enableResponseFormat` for schema-bearing requests and pass
the task schema through `ResponseFormat.json` to `sendMessage`, with a local
`x-guidance.whitespace_pattern` annotation accepting the raw SentencePiece/BPE
whitespace spellings as well as ordinary JSON whitespace. The runtime otherwise
passes raw vocabulary spellings to llguidance (upstream #3510); required literal
spaces can fail at token commit and ordinary formatting can run to the context limit.
Nutrition's AI wire object uses ASCII nutrient keys and numeric amounts; its task
serializer restores canonical names/units without changing stored DTOs or backups.
Do not repeat the full schema in the system prompt: the constrained decoder already
receives it and small bundles need that context for input/output. Structured calls
use greedy sampling and explicit task output limits. Gemini serializes maxOutputTokens,
OpenAI Responses max_output_tokens, and OpenAI-compatible/Anthropic max_tokens; the
limit remains present with or without a structured schema. Set each engine's
`EngineConfig.speculativeDecodingConfig.mode` to `SpeculativeDecodingMode.OFF` because
MTP can break constrained grammar state (#3944).
Disable thinking on the conversation and explicitly on each constrained message.
Native failures retain a finite stage/status/detail code, including async numeric
SDK statuses; no raw native messages, model paths, token contents or inputs enter UI. Prompts also
request the same JSON shape. Invalid typed output returns `AppError.Llm.UnparseableOutput` immediately,
without a second repair inference. The owner requires fail-fast errors with explicit
user retry. Enumerated-label decoding remains deferred until a real task needs it.

Claude `thinking` and `redacted_thinking` blocks are recognized without retaining
their payloads. They return a classified, safe error explaining that Petu could
not read the reasoning response, with explicit Retry and model-selection guidance.
The adapter does not silently skip those blocks, retry or switch providers. Normal
text-only replies, refusal/HTTP classification and cancellation retain their behavior.

The AI provider dropdown shows Gemini, ChatGPT, Claude and the local option.
ChatGPT now offers API-key use only in the UI (owner decision).
Account sign-in/consent controls are removed; a persisted account-model selection
shows guidance to choose another model explicitly, without automatic API billing.
Legacy provider/pinned-job security boundaries remain intact (ADR-011).

### Layer 3 — Tasks and the structured execution API

Features never touch providers. They define **tasks** and call one service:

```kotlin
class LlmTask<T>(
    val id: String,                     // "nutrition.analyze_image", "finance.categorize"
    val routing: RoutingPolicy,         // DEFAULT | LOCAL_ONLY | ONLINE_ONLY
    val serializer: KSerializer<T>,
    val jsonSchema: JsonObject? = null,
    val requiredCapabilities: Set<LlmCapability> = emptySet(),
)

class LlmService @Inject constructor(
    private val router: LlmRouter,
    private val providers: Map<ProviderId, @JvmSuppressWildcards Provider<LlmProvider>>,
    private val timings: ModelRunTimings,
) {
    suspend fun <T> execute(
        task: LlmTask<T>,
        system: String?,
        parts: List<LlmPart>,
    ): AppResult<T>
}
```

`LlmService` keeps provider factories rather than constructing every adapter when
the service is injected. After model and capability validation, it resolves only
the selected provider. Unselected account providers and their secure stores are
not initialized by this path; construction failure is reported for that attempt,
without retrying or choosing another provider.

ModelRunTimings stores a device-local performance cache for local and online calls.
A monotonic timer covers selected-provider construction, loading/queueing, generation
and typed decoding; routing/capability rejections and cancelled calls are excluded.
Each model/task retains ten completed samples; the model overview uses its last ten
across tasks. Failed calls remain included and labelled. Only model ID, task ID,
duration and success are stored. Cache write failure never changes a task result.
This hardware-specific cache is deliberately excluded from portable backups and is
not an automatic-backup trigger. Import keeps this device's history.

AI Models uses a names-only model dropdown, retaining the downloaded-model selection
gate. No timing summary appears under the selected-model field. Model entries show
averages and a Run times action only after that model has at least one completed
attempt on this device; failures remain clearly labelled. Online providers expose
measured models in their own run-times list. The dialog contains only this device's
overall/task history and a short last-ten-or-fewer explanation. Synthetic Linux CPU references remain in separate benchmark
reports, never in product UI or as a substitute for missing device history.
Online timing comes only from normal user requests; no paid benchmark calls are
authorized. Repeated local timing scenarios remain beside the functional harness.
Model names avoid unmeasured "fastest" or "highest quality" claims; keep model IDs
and download hashes stable while the measured timings inform the user's choice.

The notification listener holds an ingestion-pipeline factory. Callbacks capture
the restore-generation fence before launching IO. System active-notification IPC,
untrusted extras parsing, app-label lookup and ingestion run inside that IO/error
boundary. Service creation does not construct Finance's database or AI providers
on the main thread. Lifecycle diagnostics contain event IDs/counts only.

### Layer 4 — Routing (`LlmRouter`)

Resolution is tried exactly once; there is no cross-provider retry. Routing policy
is a hard provider-class boundary:

Validate the owning mini-app’s effective selection before applying any task policy or override.
An unknown selection blocks routing until the user explicitly selects another model.

1. Read a per-task override, but only honor it when it is compatible with the task's
   `RoutingPolicy`.
2. `LOCAL_ONLY` chooses a downloaded local model when possible (otherwise a local
   catalog entry that will fail locally with `LocalModelUnavailable`); it never
   substitutes an online model.
3. `ONLINE_ONLY` rejects local overrides/defaults and chooses an online model.
4. `DEFAULT` uses the task's mini-app selection and ignores legacy per-task overrides.
   Tasks without a mini-app owner use the shared default.

Finance's text tasks are `DEFAULT`; the user's Spends model is
therefore exactly what runs. An online selection may send the relevant transaction
text to that provider; a downloaded local selection keeps inference on-device.

### Durable AI execution

Interactive callers still use `LlmService.execute()`, but slow AI analysis
that owns a durable domain row may hand off to foreground WorkManager:

1. resolve the selected online model or a downloaded selected local model;
2. persist the domain item immediately with pending status, exact selected model id,
   original text input (or Finance's already-retained source message), and a fresh
   opaque job-generation id;
3. enqueue feature-owned unique work whose name/input includes both row id and
   generation;
4. the worker re-reads the row before starting and again before every terminal write;
   a generation mismatch is a successful no-op, preventing an old WorkManager
   execution from corrupting data after retry/import/replace-all;
5. call `LlmService.executeWithModelId()`, which preserves the task's routing
   boundary even for a pinned/restored model id;
6. update the same row, clear pending metadata, and post a completion/failure
   notification when permission allows.

`LocalLlmProvider` serializes generations across Nutrition and Finance so separate
workers never use the cached LiteRT-LM engine concurrently. Nutrition uses this path
for text/voice and photos with a vision-capable selection; favourite meals need no
inference. Finance uses it for title/category enrichment after deterministic parsing
has created the transaction, with either an online or downloaded local selection.
The profile editor spaces the avatar, photo actions and sharing caption separately.
Photo actions wrap on narrow or large-font screens; username and Save retain their
existing draft/persistence behavior.

Explicit retries capture the current selection and a new generation; pending jobs
retain their pinned model across backup/import.

### Model catalog + key vault

`ModelCatalog` is data (a list, later possibly remote-updatable), replacing
`AnalyzerFactory`'s broken `when`:

```kotlin
data class ModelInfo(
    val id: String,
    val provider: ProviderId,
    val displayName: String,
    val supportsVision: Boolean,
    val local: LocalModelSpec?,   // downloadUrl, sizeMb, sha256 — null for online models
)
```

Unknown or retired model IDs remain stored after migration or restore. AI Models
shows an actionable warning, image capture is disabled for an unknown selection,
and new or pinned requests fail before calling a provider. Only an explicit valid
model selection replaces the saved ID; there is no automatic catalog-default or
provider fallback. A new install with no earlier choice uses the catalog default,
and initial seeding atomically preserves a choice made while legacy storage is read.
Recognized legacy `chatgpt/` IDs retain their account-provider boundary and existing
explicit-replacement guidance; a known local ID whose weights are absent likewise
remains selected until the user downloads it or chooses another model.

API keys are stored through `KeyVault` (`:core:security`,
`EncryptedSharedPreferences`) only after the user enters them. All builds are
key-free: no AI secret BuildConfig fields, local.properties inputs or CI injection.
Upgrade erases old build seeds and unmarked legacy credentials while preserving
explicit user entries. Reads reject seed slots even if physical cleanup fails.
Keys remain device-bound and excluded from backups; clearing one leaves the
provider unconfigured. The catalog and Provider Keys screen offer Gemini, OpenAI
and Anthropic for online use. The retained OpenAI-compatible adapter accepts an
HTTPS base URL with a host and no user info, query or fragment. It is not
selectable in the stock app.
OpenAI uses Responses creation and retrieval; restricted keys need both permissions.
Missing-scope replies retain access-denied guidance even for HTTP 401. Old keys in
already distributed APKs require provider-side revocation, not just a new build.

The Provider Keys info action opens scrollable setup links for Gemini/OpenAI/Claude
and optional OpenAI data-sharing guidance. Describe the 250K daily offer as conditional
on account/model eligibility, a positive balance and provider limits; link official
terms, usage and data controls. Sharing may use online request/response data for
model improvement, is project-scoped and opt-out capable, and is never enabled by
Petu. Do not promise universal free API access or change provider/account settings.


Settings > AI Models has a shared-model switch and, in independent mode, a Mini app
selector for Nutrition, Spends and Period. Existing installs retain their current
model for all apps. Turning off shared mode seeds missing mappings with that model;
turning it on uses the displayed app's choice while preserving individual mappings.
Period currently has no AI tasks. Unknown/restored model IDs stay saved per app until
explicitly replaced; missing local weights never enable an online fallback. Shell
backup v4 carries shared mode and all mappings; old archives restore shared mode and
clear newer mappings atomically.

Model selection remains provider-first: one dropdown selects Google Gemini, OpenAI,
Anthropic, or Local, and a second dropdown is populated only with models for that
provider. The online catalog deliberately exposes a small current tier spread
(fast/balanced/high-quality) rather than only one or two legacy choices. Local entries
stay unselectable until their verified model file is downloaded; rows show model
size, determinate download progress, cancel while downloading, and delete
after download. The download section shows current free storage on the model
filesystem when it is below twice the largest offered local model's estimated
download size. Refresh on entry/resume and download/deletion state changes; unknown
capacity must not be displayed as zero. This is a hint, not a download cap or RAM
requirement. Provider Keys intentionally exposes only Gemini, OpenAI and Anthropic
because those are the online providers surfaced by the selector.

### Who consumes what

| Task id | Owner | Routing | Modality |
|---|---|---|---|
| `nutrition.analyze_image` | nutrition | DEFAULT | vision → JSON (`ParsedNutritionResponse`) |
| `nutrition.analyze_text` | nutrition | DEFAULT | text → JSON |
| `nutrition.edit_with_ai` | nutrition | DEFAULT | text → JSON |
| `nutrition.compute_targets` | nutrition | DEFAULT | text → JSON (`NutritionTargetsResponse`) |
| `finance.extract_title` | finance | DEFAULT | text → JSON (human-readable title only - amount/direction/merchant-candidate/account tail stay regex-only; see `04-feature-specs/finance.md`) |
| `finance.categorize` | finance | DEFAULT | text → enum label (food_delivery, restaurants, rent, subscriptions, shopping, cabs_transport, …) |

Prompts move out of ViewModels into per-feature `*Prompts` objects next to the task
definitions — centralized per feature, not globally (prompts are feature domain
knowledge; only the execution machinery is shared).

---

## 2. `:core:integrations:googlehealth` (decision #7)

Google Health is retained for a future release and disabled by
`GoogleHealthConfig.ENABLED = false`. Production DI supplies an inert repository. The Google Identity Services bridge,
its authorization activity and Maven client dependencies are included only in Debug.
Preview uses the Release dependency variant. UI, authorization, meal
sync and queued deletion execution are inactive; references/outbox data survive.
The remaining integration details describe the retained implementation.

Google Health is the shared connection and typed nutrition client. Feature-owned
`GoogleHealthLogService` coordinates saved meals, edits, attempt fencing and cleanup.
Upgrade removes only the retired Fitbit credential namespace; it never transfers old grants.
The retired Fitbit OAuth endpoints and exported `petuapp://logincallback` activity
are absent from the runtime.

The Android connection uses Google Identity Services `AuthorizationClient` and an
explicit account picker. Register Petu's package and distribution certificate SHA-1
as an Android OAuth client in a Google Cloud project with Google Health API enabled.
Configure consent, test users and the restricted nutrition read/write scopes;
production Google authorization verification is separate from Play registration.
No OAuth client secret, API key, refresh token or client ID is bundled from CI.
Google Play services owns access-token renewal. Petu stores only the verified Google
account binding and Health user ID in its separate, fail-closed encrypted namespace.
These values are installation-bound and excluded from backups. A worker may renew
an existing grant but cannot start consent UI or select another account. Sign-in
verifies both required scopes and `users/me/identity` before replacing a connection.
Read Google's consent-result Intent even when its activity result is not OK: it
can carry an SDK failure rather than user cancellation. Only successful results
can connect. Explicit cancellation stays quiet; authorization failures distinguish
OAuth configuration, network and unavailable Google Play services. Diagnostics use
fixed stages, numeric SDK/HTTP statuses and allowlisted API reasons only, never raw
provider messages, tokens, account names or request URLs.

Disconnect stops future requests; existing remote meals and Google account grants
remain until the user removes them in Google Health/Google account connections.

The client uses Google Health v4 JSON `nutrition-log` creation and `batchDelete`.
Persist canonical server-returned resource names, including their Health owner.
Never delete a record belonging to a different connected account. Meal timestamps
retain their original instant and local UTC offset; a logged instant is represented
as a one-second interval. Quantities preserve fractions; mg/mcg are converted to
Google's grams and energy is kcal. Anonymous meal edits delete the prior resource
before creating its replacement, because Google does not support editing anonymous
nutrition records directly. Only completed successful operations are success;
embedded RPC errors, pending operations and malformed successful responses are not.
There is no automatic API-error replay. Google status guidance is sanitized; raw
responses, tokens and user payloads never enter diagnostics or error toasts.

Legacy Fitbit numeric food IDs have no documented conversion to Google's resource
names. Retain them as compatibility data, without guessing paths or uploading a
second copy. Nutrient details require explicit review/removal of the old remote meal
before clearing that link and sending a replacement. Likewise, interruption after
create admission, an ambiguous transport/server outcome or an unfinished operation
retains an unconfirmed write marker. The user must check/remove a possible remote
copy before explicitly authorizing another create. Google currently ignores
client-assigned IDs, and its published REST reference supplies no operation-polling
method; the adapter does not invent an idempotency key or polling URL.

Primary contracts: [native authorization](https://developer.android.com/identity/authorization),
[Google Health setup](https://developers.google.com/health/setup),
[nutrition](https://developers.google.com/health/data-types/nutrition),
[identity migration](https://developers.google.com/health/migration/data-access),
[resource identity limitations](https://developers.google.com/health/data-management).
Account/device acceptance and release readiness belong in Notion.

---

## 3. `:core:designsystem` and `:core:ui`

**Design system** — extract `ui/theme/` (`PetuTheme`, colors, type) plus the shared
composables currently duplicated inline across screens: screen scaffold with
top bar, list item card (from `LogScreen`'s private `MealCard`), empty state,
loading overlay, confirmation dialog (backup import, deletions), section header,
date/time pickers. `PetuTheme` stops taking a `ThemeViewModel`
(a `:app` concern) and takes plain `Theme` state.

### Reusable control guide

Use one implementation for the same purpose across the shell, Nutrition, Spends
and Period. Extend an existing primitive before adding a feature-local variation.

| Purpose | Shared implementation / rule |
|---|---|
| Primary, secondary, destructive actions | `PetuPillButton`, `PetuOutlinedPillButton`, or slot-based `PetuActionButton` with semantic style; visible themed surface/border and minimum 48dp height |
| Selection fields, filters and inline selectors | `PetuSelectField` or `PetuSelectMenu` + `PetuSelectOption`; read-only anchor, field-width popup, shared typography/white surface/selected tint |
| Detail headings with actions | `PetuTopBar`; retain 48dp icon targets and move actions below the heading when the remaining width would split a title word |
| Inline amount/title/nutrient editing | `PetuEditableRow`; give labels 60% of the row, whole row focuses the value, 56dp field hit area, select-all on initial focus, normal cursor editing after that |
| Date picking | `PetuDatePickerDialog`; feature-specific state/date restrictions stay in the caller; month/year selectors stay between edge-aligned arrows on one compact row, including narrow/large-font layouts |
| Multiple selection | `PetuMultiSelectField` reuses the selection field/menu/options above with checkbox semantics, selected tint and a count; choices stay open until Back/outside dismissal |
| Month browsing | `PetuMonthHeader` with a centered month label and balanced 48dp previous/next arrows; a null callback disables that arrow. Use `petuMonthSwipe` on the chosen month surface: physical left opens the next month and right opens the previous, including RTL; vertical scroll, taps and cancelled gestures do not change months |
| Enabled state | Theme-default `Switch` in a center-aligned row, label weighted to fill remaining width |
| Compact independent actions | `IconButton` with an explicit content description and 48dp target; use Download, Cancel, Retry and Delete icons for local models |
| Paired edit and deletion actions | [`PetuEditDeleteActions`](DEVELOPMENT.md#editing-and-deleting-list-items) in the row's trailing slot |

Save/Cancel/Retry/View all are actions with visible button styling, including in
confirmation dialogs. Do not make a `Text` clickable to mimic a button. Normal
navigation/selection rows, chips and calendar cells retain their existing roles.
Semantic nutrient colors and destructive error colors remain intentional exceptions
to the active accent. Material surface-container colors are coordinated with Petu's
white/cream surfaces so sheets/menus/dialogs do not retain a stock unrelated tint.

Root shell padding is consumed before the navigation child. Embedded Scaffolds
use zero content insets; editable page content applies residual `imePadding()` once,
before scrolling. MainActivity uses `adjustResize` so edge-to-edge Compose receives
IME insets on older Android versions. Modal dialogs/sheets own their window insets. Do not add extra
navigation-bar or IME spacers to compensate for a double-inset bug. Check popup
width, field selection, keyboard gap, enabled/action alignment, theme accents,
large text and RTL on a physical device; compilation does not prove geometry.
Date-picker navigation puts Previous at the leading edge and Next at the trailing
edge, with separate month/year dropdowns on the same row. Compact padding and short
month labels preserve full hit targets and numeric years on narrow/large-font
screens; dropdown entries keep full month names. Do not move the arrows below the
selectors. Other grouped actions may wrap instead of clipping.

**The blessed ViewModel pattern** — today `BaseViewModel`/`UiState` are dead code and
each VM improvises. The standard, in `:core:ui`:

```kotlin
abstract class PetuViewModel<S : Any, E : Any>(initialState: S) : ViewModel() {
    private val _state = MutableStateFlow(initialState)
    val state: StateFlow<S> = _state.asStateFlow()
    protected fun setState(reduce: S.() -> S) = _state.update(reduce)

    private val _effects = Channel<E>(Channel.BUFFERED)
    val effects: Flow<E> = _effects.receiveAsFlow()
    protected fun sendEffect(effect: E) { _effects.trySend(effect) }
}
```

- One immutable `data class` state per screen; `StateFlow` out, `setState {}` in.
- One-shot navigation/snackbar events via the effect channel (formalizing what
  `SavedMealsViewModel`/`TargetSettingViewModel` already do ad hoc).
- A `collectEffects(viewModel) { ... }` composable helper for consumption.
- Delete the unused `BaseViewModel` and generic `UiState<T>`.

---

## 4. `:core:common` — `AppResult`

`ResultWrapper` is dead code; the analyzer stack uses `kotlin.Result` with stringly
errors. The replacement, used at every domain boundary:

```kotlin
sealed interface AppResult<out T> {
    data class Success<T>(val value: T) : AppResult<T>
    data class Failure(val error: AppError) : AppResult<Nothing>
}

sealed interface AppError {
    data class Network(val cause: Throwable?) : AppError
    data class Api(val status: Int, val message: String?, val reason: ApiFailureReason? = null) : AppError
    data class Parsing(val message: String?) : AppError
    sealed interface Llm : AppError {
        data object LocalModelUnavailable : Llm
        data class UnparseableOutput(val raw: String) : Llm
        data class LocalExecutionFailure(
            val modelName: String,
            val stage: LocalExecutionStage,
            val status: LocalRuntimeStatus,
        ) : Llm
    }
    data class Unexpected(val cause: Throwable) : AppError
}
```

Plus mapping helpers (`map`, `onSuccess`, `onFailure`, `getOrElse`) and a single
`AppError.toUserMessage()` mapper in `:core:common`. Typed provider reasons take
precedence over status-only guidance; provider payloads and raw model output are
never displayed. `kotlin.Result` stays fine
*inside* a module; `AppResult` is the cross-boundary currency.

Also here: dispatcher qualifiers (`@IoDispatcher`, `@DefaultDispatcher`) and
currency/date formatting (retained mini-apps need locale-aware formatting; INR by
default for finance).

`LocalDateSource` exposes one current local date and zone snapshot. It samples the
actual clock at the next local midnight and when `MainActivity` starts; scheduling
uses the next local day's start rather than assuming every day has 24 hours.
Current-day summaries rebind their date queries from this snapshot without writing
records or restarting failed work. Chosen historical dates, browsed months and
editor drafts remain absolute. A timezone change can rebind query bounds even
when the date stays the same. The clock, zone supplier and coroutine scope are
injectable internally for deterministic midnight and daylight-saving tests.

---

The shell's About Petu group comes last in Settings, after every mini-app's settings,
and links to About Petu, App walkthrough and Send feedback.
The seven-page walkthrough starts with Nutrition/Spends/Period, then privacy,
password-encrypted backups, About/feedback links, and one scrollable guide per
mini-app. Backup copy distinguishes deleting the recovery file from deleting live
app data, and explains automatic updates/failure status and password responsibility.
Privacy copy discloses optional online AI, disabled Google Health, nearby sharing, backup
destinations and OS speech services; it never promises every operation stays local.
Real bundled screenshots sit inside a visible frame labelled as non-interactive
illustrations, with accessible descriptions and navigation captions. These product
illustrations are separate from PR evidence. About, feedback and legal-document
buttons in the guide work in first-run and Settings replay without completing it.
On first run, the privacy page offers a local model picker with download sizes
and input capabilities. Download and use queues background work and selects the
model for Nutrition, using the existing shared-model setting. Users can continue
while it downloads. At the end, an optional profile form saves a name and photo
for nearby sharing without creating a connection. A full-screen first-run overlay
keeps the existing navigation and deep-link state underneath. Saving or skipping
the profile leads to an optional automatic Spends tracking prompt. Open Spends
settings takes users to Notification access and Tracked apps, where the existing
disclosure and Android permission flow apply. Skipping the guide, opening Spends
settings or choosing Not now on the tracking prompt persists the installation-local
completion flag. Back/Next and page scroll survive recreation.
Settings replay closes back to Settings without writing that flag. Failed flag
writes show feedback and let the user continue without saving; the introduction
may reappear on restart. A failed initial flag read must not block existing data.
About Petu presents the creator's story, privacy motivation, per-app AI choices and
future open-source intent, with accurate local/optional-transfer boundaries. Feedback opens an
ACTION_SENDTO mailto draft addressed to feedback.petu@gmail.com containing the app version, never automatically
attaches personal records/logs, and never sends without the user's email client.

## 5. Cross-cutting infra

**Background work** — Hilt-WorkManager (`androidx.hilt:hilt-work`) added once in
`:app`; features contribute `WorkerRegistration`s via the contract. Users: finance
capture coordination, auto-backup and local-model downloads.

Application initialization runs once in a process-owned supervised IO scope,
without making Activity startup wait. It preserves the order: retire old jobs and
stores, register channels, enqueue retained workers, then initialize nearby sharing.
Deleting retired state requests automatic backup only after successful deletion.
A startup failure emits a privacy-safe diagnostic and one buffered restart message;
it does not automatically reattempt initialization.

**Notifications** — channels registered from the contract
(`ChannelSpec(id = "nutrition.analysis", ...)`); a small `Notifier` helper in `:core:ui`
wraps `NotificationManagerCompat` + the Android 13 `POST_NOTIFICATIONS` runtime
permission (feature-owned permissions).

**Permissions** — `PermissionUtils` (partly dead: it checks storage permissions that
aren't even declared) is replaced by contract-driven `PermissionSpec` + one shared
rationale/request composable. Special accesses (finance's notification-listener
access) get a guided settings-redirect flow.

**Privacy stance (per mini-app, user-visible in Settings > Privacy):**

| App | Leaves the device |
|---|---|
| Nutrition | Meal photos/descriptions to the *user-selected* online LLM; Google Health/Fitbit sync disabled for this release |
| Finance | Explicit nearby expense shares go to saved peers. AI title/category request text goes to the user-selected online provider when one is selected; a downloaded local model keeps inference on-device |
| Period | Dates, symptoms and notes go to an accepted nearby partner after each person opts in to sharing their own stream |
| Shell | Profile name/photo visible to nearby Petu peers while sharing is enabled; no analytics |


## Shared People and nearby transport

`:core:sharing` owns the common People & sharing screen, saved/pinned peer
repository, Wi-Fi DNS-SD/TCP, Bluetooth LE and foreground NFC transfers, notification service
and bounded periodic Wi-Fi discovery. The shell starts `NearbySharingRuntime` once and supplies Activity
foreground state. Finance and Period register `NearbyDomainAdapter` implementations
through Hilt set bindings; the common module has no feature dependencies.

Saving a person's private nickname keeps the editor open until persistence succeeds.
A failed Save retains the draft and shows its error inside the editor; only another
explicit Save retries it. Opening an editor clears an older save error. While a Save
is pending the nickname cannot be changed and another editor cannot open; Cancel
still dismisses the draft, and the pending result cannot close a reopened editor.

When nearby sharing is enabled, a labelled refresh icon above the people list
explicitly searches again, clearing only session/probe failures. Failed expense
and Period deliveries remain paused until their own explicit Retry. The search control has a 48 dp hit area and an accessibility
description. The Connections card shows each radio’s availability and offers
permission, power, settings or search actions when applicable. Opening the screen does not trigger another failed attempt.

The runtime holds a `Provider<NearbySharingNetwork>` and materializes that singleton
once on the supplied IO dispatcher during process initialization. Domain trust
observers still start early, including while no sharing screen is open; Application
and service initialization do not synchronously construct the domain database graph.
After construction, a serialized foreground state controls the common session and
visible-Activity profile observer. Leaving foreground while construction is pending
must not start a late foreground session or service. Repeated initialization keeps
one periodic schedule and one network instance; initialization failure surfaces
feedback without automatically attempting another construction.

Adapters supply exact payload JSON, stable transfer IDs, sender/recipient identity
and digest; they own validation, consent, durable outboxes and replay receipts.
The transport requires a saved peer with the advertised pinned key, encrypts to
that key and verifies a proof binding the transfer ID and digest before marking
delivery. A transport ACK records a domain message; it does not accept a Period
partner invitation. Each domain keeps its own failed delivery paused until an
explicit Retry; unrelated new messages remain eligible.

Nearby sessions observe the backup stability boundary. Import or recovery pauses
discovery and cancels active sessions; resuming a stable generation does not clear
transport or domain failure gates. Each outgoing item and incoming domain receipt
holds a stable lease, re-reading current profile, consent, peer pin and domain data
inside that lease. Stable leases may coexist so simultaneous outgoing messages
can receive acknowledgements without waiting on each other's connection. An
exclusive import waits for all admitted leases and completes rollback before new
messages can enter. Successful acknowledgements require the digest and proof;
an approval refusal before decryption can omit those fields and pauses the
owning delivery with its explicit approval state. Bluetooth and NFC approval refusals
also carry a pinned-key proof bound to that attempt’s encryption nonce.

Discovery combines live routes by Petu profile UUID (wire field `deviceId`)
and compatible public key. Backup restore preserves that UUID for settlement
grouping. It never grants approval to a replacement phone's public key.
A saved person keeps the same approval as they move between radios. The runtime
selects one eligible route before a delivery, preferring Wi-Fi for that peer
and using Bluetooth if the peer has no eligible Wi-Fi route. Without an eligible
route the item remains queued. After a transfer error it records the failure
without attempting the other radio. Explicit delivery Retry reuses the transfer
ID and can select a different route. Discovery refresh clears discovery failures.

The existing Finance v3 envelope/defaults and v2 split payload/digest are unchanged.
DNS-SD remains `_petu-split3._tcp.` for installed peers. Split encryption and ACK
contexts retain their original strings; new domains bind the domain type into
those contexts. Unknown domains are refused. Connections must be on the current
Wi-Fi subnet; this is local device pairing rather than Internet account login.

Each Wi-Fi listener uses a distinct DNS-SD instance name so a cached port
from a previous session cannot identify a new listener. Wi-Fi and Bluetooth
require a hello less than 30 seconds old for delivery after sleep.
Older routes leave work queued until discovery confirms presence again.
The Bluetooth server allows up to three seconds within the exchange deadline
for the client to consume its response and close. No additional frame is sent.

DNS-SD advertises one optional `wifi-addr` TXT numeric endpoint from the current
Wi-Fi link, preferring IPv4 and otherwise non-link-local IPv6. The receiver selects
that endpoint before one connection attempt; only an absent attribute permits the
legacy resolved host. A present malformed, scoped or off-subnet hint is rejected
without DNS lookup or another address attempt. Endpoint admission rejects the
device's own Wi-Fi address and non-link-local aliases on every local interface.
Legacy IPv6 link-local resolution remains eligible only with the selected local
Wi-Fi interface scope, excluding that interface's own address. TXT metadata does
not approve an identity or key; normal peer validation and pinned-key consent still
apply. Endpoint errors use the existing failed-probe gate and explicit Retry.

Bluetooth opens a native Android LE L2CAP connection-oriented channel on API 29
and later. A filtered, connectable advertisement publishes an edition-specific
service UUID, protocol marker and the system-assigned port. It contains no
profile, Petu identity, key or domain data. The app asks for Nearby devices
permissions on Android 12 and later. Android 10 and 11 require foreground location
permission and Location on for BLE scan, so Petu searches and listens on those
versions while visible. Newer Android versions can keep sharing through the
user-visible connected-device service. Bluetooth advertising is scoped to the
global sharing switch and granted permissions. On those terms a separate
classic Bluetooth discoverability prompt or bonding is unnecessary.

The unpaired Bluetooth channel carries the existing bounded v3 frames. A hello
uses a fresh challenge and proof of key possession covering the responder profile
and its approval state. Petu checks the existing pin before adding a Bluetooth
route. The requester’s unauthenticated hello cannot update the directory.
An authenticated hello can continue Period work waiting on mutual People approval.
Payload encryption and authenticated receipts use the shared application protocol
on both radios. A temporary address and port exist only in memory. Bounded
discovery, connection and frame handling release scanner, advertiser, listener and
sockets on loss of ownership, radio change, Pause or restore. WorkManager remains
the bounded Wi-Fi fallback when the foreground service is absent.
[Android Bluetooth reference](https://developer.android.com/reference/android/bluetooth/BluetoothAdapter#listenUsingInsecureL2capChannel()) ·
[Android Bluetooth permissions](https://developer.android.com/develop/connectivity/bluetooth/bt-permissions)

### Tap to share over NFC

Turn on Nearby sharing with the switch in **People & sharing**. The
**Connections** switches in the same card show Android radio availability and
open the system controls when applicable. The Wi-Fi info icon explains that
both phones must join the same network. Wi-Fi sharing works without location
permission.

Open **People & sharing → Connections → Share by NFC** on both unlocked phones.
The receiver starts listening when the dialog opens and needs Android host card
emulation. Choose **Send by tap** on the sending phone, then hold the backs
together. The first contact
can exchange profiles for **Online nearby**. Recent NFC contacts appear there
long enough to be saved. **Saved people** includes contacts whose devices are
offline and supports editing their nicknames and revoking approval. Removing a
person keeps the device ID referenced by past splits and settlements. Saving
the same device again reuses that ID and requires approval again.

Each person must explicitly save the other phone. Queue a split, settlement, or Period update in its mini app,
then tap to deliver it. For a reply such as a Period invitation acceptance,
switch roles on the next tap.

One foreground contact carries the existing v3 envelopes in bounded short
ISO-DEP APDUs. Petu Dev and the standard edition use different NFC AIDs.
The receiver authenticates the reader before remembering its profile using a
fresh challenge. The sender verifies the receiving phone before using its
existing saved pin. NFC uses the same domain outboxes, per-app consent, encrypted
payloads and authenticated receipts as the other routes. It does not add a
discovery endpoint or clear failed deliveries. Leaving the dialog, locking the
screen or losing contact ends the session. Both Wi-Fi and Bluetooth may be off.

### Failure gates and diagnostics

Identity keys remain in `nearby_device_identity`; session/probe failure gates keep
the legacy `finance_nearby_failures` preference namespace for Wi-Fi and Bluetooth.
Bluetooth stores a session flag and up to 64 salted endpoint digests until explicit
refresh. Further failures pause Bluetooth discovery until refresh. Addresses and
ports stay in memory. Starting, foregrounding, radio changes and periodic work do not clear
durable domain failures. Explicit discovery refresh
clears only session/probe gates. A feature's Retry also asks its own domain adapter
to retry failed queue items; the common People refresh leaves failed deliveries paused.
Probe diagnostics record stable failure stages and exception class names, numeric
NSD refusal codes, and resolution timeout events. They exclude peer identities,
addresses, profiles, payloads, exception messages and stack traces. Debuggable
builds also record incoming accept/admission, handler, frame header/body, decode,
stable-state admission, profile/remember, dispatch and reply stages before their
potentially stalled calls. A process-local numeric counter correlates one handler's
stages and failure; it is unrelated to peer identity or content. Successful stage
chatter is disabled in release builds; class-only failures remain available.
Socket read errors caused by local handler cancellation do not report a peer
failure; an active handler still records a remote read failure.
Outgoing reply reads distinguish header and body while retaining the outer read
transition. These observations do not change timeouts, retries or malformed-peer
isolation.

The common periodic registration is `sharing.nearby-sync`. Initialization cancels
`finance.shared-expense-sync`. Old Finance worker/service class names remain thin compatibility
wrappers for persisted jobs and notification actions. The old service handles only
Pause as a regular service, without a foreground-service type, and otherwise stops,
so it cannot release the common network owner or remove
its notification. The notification channel
`petu.nearby.sharing`, Pause action and identity keys are preserved; Pause disables
nearby consent and requests automatic backup. People changes, discovery refresh, delivery Retry and
both current and legacy notification Pause commands capture the backup generation
before launching and reject a stale or unstable command. New notifications open the common
`petu://settings/people` route; `petu://finance/people` still opens the same screen.
Saved peer storage and archive ownership are described in
[Data and backup](02-data-and-backup.md).

## Current infrastructure invariants

- `LlmTask` now declares required capabilities. Image-bearing tasks require vision,
  and a text-only selected model fails with `UnsupportedCapability` rather than
  silently routing elsewhere.
- Local structured JSON fails after its first invalid output; the former bounded repair inference has been removed.
  The unused speculative `outputLabels` field/enum-label branch was removed; add a
  new strategy only when a real task needs it.
- Local model downloads are resumable through `.part` files + HTTP Range, check
  free space before transfer, and keep checksum verification as the final trust
  boundary. Resume appends only when the server's `Content-Range` begins exactly at
  the local file length and requests use identity encoding. If a resumed file still
  fails SHA-256, or a server returns an invalid resume range, Petu deletes the invalid
  partial and reports failure. Failure text uses fixed guidance and can include a
  numeric HTTP status. Only a user Retry starts a fresh transfer.
- Finance follows the same selected-model contract as every other `DEFAULT` task.
  Online selection sends relevant request text to that provider; local selection
  stays on-device. No cross-provider retry/fallback exists. ADR-003 records the
  superseded local-only decision and current rationale.

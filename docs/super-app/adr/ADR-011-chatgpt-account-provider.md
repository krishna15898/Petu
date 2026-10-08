# ADR-011: ChatGPT account provider

Status: account implementation retained; product sign-in UI removed by owner.
The original design below is historical.

## Owner update

Remove ChatGPT account sign-in, consent and account controls from AI Models; keep
ChatGPT via API key. The supplied screenshots show both a plan permission failure
and a workspace access restriction; an upgrade alone does not establish access.
Do not offer account login until the owner revisits that product decision.

Persisted account selections and pinned jobs retain their identity/security boundary;
settings explains that the user must choose another model explicitly. Do not replace
them automatically with OpenAI API billing or add a synthesized API choice solely
from an account entry. Legacy credentials stay device-bound/excluded from backups.
Retained core protocol logic is for existing/pinned state, not a visible login offer.

## Historical sign-in design

The original implementation offered **ChatGPT (my account)** alongside **OpenAI (API key)**. ChatGPT
sign-in is a real, newly documented feature; do not conflate it with older
Codex-only account authentication or assume a ChatGPT subscription is an API key.
The account path uses the user's granted plan allowance; API-key billing remains
a separate, explicit provider choice. No automatic provider/billing fallback exists.

The public OpenAI DevKit describes a direct local-app flow with dynamic client
registration. Its SDK is Node/Electron, not an Android library. Petu implements
the HTTP/OIDC interface independently in Kotlin and does not bundle that SDK or
its noncommercial-licensed source/assets. Public direct integration targets
personal/noncommercial local apps; eligibility for commercial distribution must
be checked with OpenAI before that distribution. This ADR does not grant eligibility.

## Authoritative protocol references

- [User-provided OpenAI announcement](https://help.openai.com/en/articles/20001410-sign-in-with-chatgpt)
- [OpenAI developer documentation](https://developers.openai.com/siwc)
- [Official DevKit](https://github.com/openai/sign-in-with-chatgpt-devkit/tree/f723814abdccec135b519c451fb6e1992ee5e933)
- [OAuth contract](https://github.com/openai/sign-in-with-chatgpt-devkit/blob/f723814abdccec135b519c451fb6e1992ee5e933/packages/local/src/oauth.ts)
- [Model discovery](https://github.com/openai/sign-in-with-chatgpt-devkit/blob/f723814abdccec135b519c451fb6e1992ee5e933/packages/local/src/models.ts)
- [Streaming Responses](https://github.com/openai/sign-in-with-chatgpt-devkit/blob/f723814abdccec135b519c451fb6e1992ee5e933/packages/local/src/responses.ts)

The cloud's current policy blocks the Help Center/developer site. The integration
was checked against OpenAI's public GitHub source. Free-plan inference entitlement
has not been verified against a current official plan matrix or a real account.
The UI promises eligible-account access only, not free tokens. Identity sign-in
alone does not enable inference: returned `chatgpt.tokens.use.direct` and
`resource.invoke` scopes plus usable credentials are required.

## Account boundary

- System-browser authorization at issuer `https://auth.openai.com`; Google sign-in
  is handled by OpenAI, without collecting Google credentials in Petu.
- OIDC discovery must match the issuer and every discovered endpoint must remain
  on its HTTPS origin. The client refuses redirects and does not log credentials.
- A random-port `127.0.0.1` socket is ready before opening the browser. Host, method,
  exact callback path, unique constant-time state, code and issued client ID are
  checked. Wrong/unrelated requests leave the attempt available. Callback codes
  never enter an exported Android deep link. The browser's return link carries
  only `petu://settings/ai-models`; returning to an already-open page retains its VM.
- Fresh PKCE S256 and nonce per attempt. First login uses `dynamic_agent_client`,
  a stable device `urn:uuid:` host ID and Petu name hint; code exchange uses the
  issued client ID and the exact listener redirect URI. Issued registration is
  saved before consuming the one-time authorization code.
  An issuer-confirmed `invalid_client` clears the rejected registration and
  credentials while retaining device host/verified subject for a fresh consented
  reconnect; `invalid_grant` prompts reconnect without automatic grant retries.
- Verify ID-token RS256 signature against issuer-discovered RSA keys (2048-bit
  minimum), issuer, audience/authorized party, expiry/issued-at/not-before, subject
  and nonce. No unsigned JWT parsing authorizes account use.
- One connected account. Reconnect/refresh must preserve its verified subject.
  Sign out explicitly before choosing another account. Lease generations discard
  in-flight model/inference results after disconnect/reconnect.
- Renewable credentials and registration are stored only in the device's Keystore-
  encrypted `chatgpt_account` namespace. Storage failure preserves encrypted bytes
  and fails closed. No plaintext fallback. Disconnect removes local credentials
  first and clears the old account-bound client registration, then attempts remote
  revocation and reports unconfirmed revocation. A later login uses fresh dynamic
  registration, so switching accounts cannot reuse another subject's client ID.
- All account request and stream errors fail immediately; transient/throttled errors
  offer user retry guidance, while explicit usage-limit errors show plan guidance.
  This classification never authorizes automatic WorkManager/API retries.
- Returning-account login does not force consent unless plan access is missing.
  Verified identity-only login succeeds with plan usage disabled and skips model
  discovery. Terminal `invalid_grant` on refresh clears unusable credentials but retains the
  issued registration/verified subject for reconnect; `invalid_client` requires a
  new registration. A rejected authorization code preserves the previous valid
  session. Neither condition automatically replays the failed request.
- Refresh grants are serialized. Rotated credentials with a new ID token are
  checkpointed before signing-key retrieval; after an outage/restart the saved
  response is verified at its receipt time before those credentials become usable.
  If an outage also outlasts that access token, renew with the verified rotated
  refresh grant before sending an API request. This is expiry recovery, not an
  error retry; any failure stops the attempt. Honor `earliest_refresh_at` (epoch
  seconds or ISO timestamp) before renewal. Finish rotating-grant response and
  checkpoint persistence under a separate 60-second timeout despite caller
  cancellation, then honor cancellation before starting the API request.
  Refresh may retain previous scopes only when OAuth omits the unchanged scope
  field. A changed subject or invalid signature never enables the new credentials.
- Before connecting, users explicitly allow account-powered AI including queued
  Nutrition analysis and enabled automatic Spends analysis. Consent is account/
  device-bound and removed with credentials; existing capture consent still applies.

## Shared AI routing and capabilities

`GET https://api.openai.com/v1/models` uses the account bearer token. Its direct
account catalog is `{models:[{slug,display_name,visibility}]}`, not the API-key
`data` catalog. Only valid `visibility: list` entries are selectable. Persisted
IDs use `chatgpt/<slug>` so API-key and account models never collide. Dynamic IDs
resolve through `ModelCatalog.find` after restart/import and in pinned workers;
an unavailable connection produces account guidance, never a Gemini fallback.

`POST /v1/responses` uses `store:false`, `stream:true` and the selected slug. Petu
collects SSE output and requires `response.completed`; deltas, `[DONE]`, failed,
incomplete, malformed or interrupted streams cannot yield a successful result.
Use the suspending `ByteReadChannel.readUTF8Line` reader. Ktor 2.3.11's Java
blocking adapter can call removed coroutines internals under 1.10.x and throw
`NoSuchMethodError: EventLoopKt.processNextEventInCurrentThread`; it can appear to
work when the entire response is already buffered. Fragmented one-byte UTF-8
stream tests cover the real suspension path and LF/CRLF/CR separators.
Task JSON schemas are supplied in instructions rather than assuming support for
API-key-only parameters such as `text.format` or `max_output_tokens`. Existing
typed task decoding validates the resulting JSON.

Text/voice-transcript tasks are supported. Image blocks use the standard Responses
input format only for models already confirmed as vision-capable in Petu's OpenAI
catalog. Unknown account models remain text-only until capability evidence is added.
Real-account image/schema compatibility is an acceptance check, not proven by mocks.
Plan/auth errors give account-specific guidance with a **Manage usage** link to
`https://chatgpt.com/settings/usage`. Auth/scope/quota failures stop automatic
worker retries; temporary connectivity/key outages retain bounded retries.

## Backup and acceptance

The existing shell backup preserves the selected model string, and queued feature
payloads preserve their pinned model IDs. No schema/version change is needed.
OAuth credentials, host/client registration, identity, background consent and the
account-model cache are deliberately excluded. Android Auto Backup remains disabled.
After restore on a new device, reconnect explicitly before ChatGPT jobs can run.

Unit tests use synthetic signed identities and fake network/storage responses.
They cover PKCE, issuer/audience/nonce/time/signature checks, callback spoofing,
issued registration, scope eligibility, refresh rotation across an outage/restart,
account mismatch, sign-out, quota guidance, SSE completion and selected-model backup.
Phone acceptance must exercise Google/browser login, cancellation, process death,
return navigation, secure persistence, expiry/revocation, actual granted models,
text/voice/photo JSON tasks, background consent and real plan limits. CI cannot
establish account eligibility or successful live provider calls.

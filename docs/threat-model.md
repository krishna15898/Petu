# Petu threat model

Scope: the shipped Nutrition, Spends and Period Android app, local backup/sharing,
selected AI providers, account integrations, and GitHub release pipeline.
This is review context, not a security certification. Update it when a data flow,
permission, external endpoint, credential or trust boundary changes.

Set the Codex security-review **Path to threat model file** to
`docs/threat-model.md` (relative to the repository root). Reviewers can then use
these explicit assumptions instead of generating a fresh model each review.

## Assets and assumptions

- Sensitive data: transactions, notification history from other apps, rules, meal text/photos, period
  and symptom history, profiles/shared expenses, and exported archives.
- Secrets: provider keys, OAuth grants, backup password and peer private key on the
  device. GitHub Actions stores release signing credentials. The GitHub APK
  signing secrets are repository-scoped.
- The old shared debug key remains recoverable in history. Treat it as public.
  [Replace old test installs](super-app/SDLC.md#test-a-pull-request-on-your-phone)
  after backing up. Local builds use machine-local debug keys. The owner reviews
  each Dev revision before a separate main-only job signs the Dev package with
  its own private key. Production signing stays in approved release workflows.
- No Petu server or verified Petu user accounts. Android sandbox, device lock and
  Keystore are trusted. Rooted devices, a compromised OS and an attacker controlling
  an already-unlocked app session are outside this boundary.
- Room data is app-private, not independently database-encrypted. Local-first
  storage does not mean all analysis stays offline: the selected online provider
  receives task text/photos, including Spends text. No silent provider/billing fallback.
- Petu disallows cleartext in Android components that honor the manifest policy.
  Its HTTP clients use HTTPS service and download URLs. Nearby sharing uses a
  separate authenticated local-network protocol.
- Device run-time measurements contain model/task IDs, durations and outcomes only;
  they stay local and are excluded from portable backups and feedback drafts.

## Trust boundaries and review priorities

| Boundary / threat | Current controls and what reviews must preserve |
| --- | --- |
| Notifications and external intents: forged messages, unwanted disclosure, navigation abuse | Android notification access plus current versioned all-app consent enables local history from other apps; legacy access/consent, existing records and older backups cannot grant expanded scope. The disclosure covers sensitive text and backup inclusion; Petu's own notifications are excluded. Raw history has a 30-day retention window, applied to cleanup/export/import without deleting saved transactions or their source snapshots. Tracked-app choices gate automatic spend/AI handling, and unselected notifications never start automatic analysis. Treat bodies as untrusted; relevance/dedupe/parsing cannot authenticate a bank or merchant. Exported navigation normalizes host names and never authorizes writes merely because an intent arrived. External meal links accept one positive record ID. Image URIs and parsed results stay internal to the app. |
| LLM input/output: prompt injection, wrong amounts/categories, malformed or partial results | Editable prompts/message text are data, not executable code. Validate typed results and actual-message amounts; preserve review/failure state. Pin the selected model and job generation, reject stale results, and never replay a failed request automatically. No payment execution or arbitrary tool access. |
| Exchange rates: metadata disclosure, invalid rates or monetary overflow | Foreign-currency capture contacts Frankfurter even with local AI, sending only the currency pair/date; the service also sees connection metadata. Keep the amount, merchant, account and notification body out of the request. Disclose this in privacy/setup copy. Validate HTTP status, currency pair and a positive numeric rate, then convert with bounded exact decimal arithmetic and half-up paise rounding. Failed conversion retains the original amount for review; cancellation propagates without retries. |
| OAuth/provider credentials: callback spoofing, token theft, account confusion | Keystore-encrypted per-device namespaces; no credentials in backups/logs. ChatGPT account sign-in is retired from the product; legacy grants remain device-bound. Google Health is disabled for this release through inert production DI and UI/worker admission guards; existing bindings/references are retained. Its future implementation uses native Google authorization, verified Health identity and account-bound remote resource names; the old Fitbit browser callback is removed. Failed/rotated grants must not overwrite another valid account or trigger billing fallback. |
| Feedback/email client: unintended sharing of private records | A user action opens an addressed email draft with the app version only. Petu attaches no records, logs or photos and never sends the email itself. The user's email client controls delivery. |
| Backup import/export: disclosure, wrong password, tampering, traversal, oversized archives, partial restore | New exports use password-derived AES-256-GCM. Any non-empty user-chosen password is accepted exactly, without character-count limits; resistance to offline guessing depends on that choice. Legacy plaintext import remains supported. Large record JSON uses bounded domain-owned files with exact size, digest and syntax validation before mutation; archive/entry limits, staging and rollback still apply. The [backup contract](super-app/02-data-and-backup.md) owns format compatibility and limits. Exclude device-bound secrets/models/network failure gates. Ignore retired domains; delete only their known local stores on upgrade. |
| Nearby Wi-Fi, Bluetooth and NFC: malicious advertisements/peers, impersonation, replay, denial of service | Opt-in LAN and BLE discovery. Bounded frames, timeouts and concurrency, with subnet admission on Wi-Fi. BLE advertises a transient channel port and an app service UUID. Bluetooth and NFC require fresh proof of key possession, and a conflicting key cannot overwrite the saved pin. NFC accepts a single contact while the unlocked Receive screen is armed and has separate AIDs for Dev and standard. Saved peers pin public keys; encrypted payloads and authenticated acknowledgements bind transfer IDs/digests. Versioned transactions/receipts prevent duplicate application. Genuine network/domain failures remain paused until explicit Retry. Only Period setup waits marked as missing People approval can resume after a fresh nonce-bound approval proof verified against the saved peer key; advertisements or replayed proofs never clear failures. Partner calendars use only consented received history and cannot edit personal rows. One peer's failure cannot block unrelated work. |
| Local models/downloads: corrupt files, resource exhaustion, native/runtime failures | Catalog-controlled sources, advertised sizes, storage preflight and post-download checksum verification. A process-bitness gate blocks 32-bit selection, download enqueue/queued execution and inference; saved files remain removable and online/manual features remain available. Keep request capability checks and serialized local inference. Downloads/models are not backup payloads; failures stop and retain explicit retry. |
| Automated PR review | PR text can contain instructions and sensitive data. Trusted main reads blobs without running submitted code. Workers use checksum-pinned local inference with no tools or signing access. The separate publisher checks the run, revision, allowed lines and artifact shape. Public comments use fixed recommendations. Local remote inference is opt-in and sends selected source and context to the configured endpoint. |
| CI/dependencies/releases: untrusted PR code, secret leakage, poisoned candidates/cache | All tests/lint stay local. All builds ship without AI credentials (ADR-003); Google authorization uses installed package/certificate registration, with no compiled OAuth credential. Upgrades remove old seeds/unmarked legacy keys and preserve explicit user keys. Owner-controlled same-repository producers remain required. The checked-in GitHub APK workflow uses signing credentials in its owner-only main job. The credentials are repository-scoped, so treat repository Write access as a signing trust boundary. Review every identity with GitHub Release write access alongside the normal publisher job. Retained artifacts contain only bounded APK/manifest data. Main accepts only successful owner-controlled workflow producers with matching PR/head/run, source/input fingerprints and APK hash; validates actual APK identity/JNI and monotonic versions; then signs and reads back uploaded bytes before publication. Main never compiles a fallback or executes artifact scripts. Preserve signing-key cache isolation and partial-release evidence. Unsigned Release staging is retired. |

## Accepted limits / unresolved risks

- Builds ship without bundled AI keys (ADR-003). Personal keys in older distributed
  APKs remain extractable and must be revoked at their providers; removing a GitHub
  secret or upgrading Petu cannot revoke an old copy.
- The owner declines an in-flight model-download byte ceiling. Advertised sizes are
  estimates, not hard transfer bounds; final checksums do not prevent an unexpectedly
  large response from consuming bandwidth/storage before verification.
- A nearby name/device ID is not a verified human identity. First-contact key
  exchange requires the user to recognize the other person and approve the device.
  Nearby peers can read profile details over Wi-Fi or Bluetooth while sharing is enabled, or during an explicitly opened NFC contact. Bluetooth
  range and discovery advertisements provide no proof of human identity. Cryptography does not prevent
  network jamming or a user approving the wrong peer.
- Backup password loss has no recovery service. Legacy archives and temporary
  rollback/staging files rely on user handling and Android app-private storage.
- Mocks do not establish browser/provider eligibility, OEM permission behavior,
  real network delivery or cryptographic performance on the user's phone.

Verification: [../TESTING.md](../TESTING.md). Protocol details:
[AI routing](super-app/adr/ADR-003-llm-provider-abstraction.md),
[ChatGPT account](super-app/adr/ADR-011-chatgpt-account-provider.md),
[backup](super-app/02-data-and-backup.md), and
[sharing](super-app/04-feature-specs/finance.md).

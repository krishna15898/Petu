# Security

Petu stores sensitive personal information locally, including finance, nutrition,
cycle, and notification-derived data.

When reporting a security problem, do not paste real financial messages, backup
files, API keys, tokens, or other private data into an issue. Reproduce with synthetic
data and describe the affected code path and version/commit.

Security-sensitive changes should preserve these invariants:

- backup archives are bounded, path-safe, version-checked, and rollback-safe;
- encrypted/local credentials never appear in logs;
- nearby-sharing identities are pinned before ledger writes are accepted;
- feature modules do not gain hidden cross-feature dependencies;
- release signing material is only used after a change has passed PR verification.

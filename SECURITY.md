# Security

Petu stores sensitive personal information locally, including finance, nutrition,
cycle, and notification-derived data.

Use [GitHub private vulnerability reporting](https://github.com/krishna15898/Petu/security/advisories/new)
when the repository offers it. If it is unavailable, contact the maintainer privately
to arrange a reporting channel before sending security details.

Use synthetic data and include the affected version or commit and a description
of the behavior. Keep real financial messages, backup files, API keys, tokens,
and other private data out of public issues and reports.

Security-sensitive changes should preserve these invariants:

- backup archives are bounded, path-safe, version-checked, and rollback-safe;
- encrypted/local credentials never appear in logs;
- nearby-sharing identities are pinned before ledger writes are accepted;
- feature modules do not gain hidden cross-feature dependencies;
- release signing material is only used after a change has passed PR verification.
